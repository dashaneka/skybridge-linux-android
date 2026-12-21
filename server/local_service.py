"""Managed localhost llama-server lifecycle, inference streaming, idle unloading, and telemetry.

Runs the user's existing Qwen3.5 4B GGUF via llama-server
strictly bound to 127.0.0.1 with the benchmark-validated parameters from start.sh.
"""

from __future__ import annotations

import asyncio
import json
import logging
import os
import signal
import shutil
import time
import urllib.error
import urllib.request
from dataclasses import dataclass
from pathlib import Path
from typing import Any, AsyncIterator

import httpx

from config import DATA_DIR, load_config, save_config

_log = logging.getLogger("rjnish.local_service")

DEFAULT_MODEL_PATH = os.environ.get("SKY_GGUF", str(Path.home() / "Models/qwen3.5-4b.gguf"))
DEFAULT_RUNNER_PATH = shutil.which("llama-server") or "llama-server"
DEFAULT_HOST = "127.0.0.1"
DEFAULT_PORT = 18575
PID_FILE = DATA_DIR / "local_llm.pid"
LOG_FILE = DATA_DIR / "local_llm.log"

DEFAULT_LOCAL_SETTINGS: dict[str, Any] = {
    "enabled": True,
    "model_path": DEFAULT_MODEL_PATH,
    "runner_path": DEFAULT_RUNNER_PATH,
    "host": DEFAULT_HOST,
    "port": DEFAULT_PORT,
    "threads": 6,
    "ctx_size": 2048,
    "max_ctx_size": 4096,
    "batch_size": 64,
    "ubatch_size": 64,
    "checkpoint_every": 64,
    "ctx_checkpoints": 12,
    "idle_unload_seconds": 600,
    "privacy_mode": "local_first",  # "local_first" | "strict_local" | "ask_before_cloud"
    "auto_escalate_cloud": True,
    "preferred_cloud_model": "",
}


class LocalServiceError(Exception):
    pass


class LocalUnavailableError(LocalServiceError):
    pass


@dataclass
class CompletionStats:
    model_seconds: float
    first_token_seconds: float
    prompt_tokens: int
    cached_tokens: int
    completion_tokens: int
    tokens_per_second: float


def get_local_settings(cfg: dict[str, Any] | None = None) -> dict[str, Any]:
    data = cfg if cfg is not None else load_config()
    raw = data.get("local_llm")
    merged = dict(DEFAULT_LOCAL_SETTINGS)
    if isinstance(raw, dict):
        for k, v in raw.items():
            if k in merged and v is not None:
                merged[k] = v
    # Enforce localhost-only binding ALWAYS (never expose inference port externally)
    merged["host"] = "127.0.0.1"
    merged["port"] = max(1024, min(65535, int(merged.get("port") or DEFAULT_PORT)))
    merged["threads"] = max(1, min(16, int(merged.get("threads") or 6)))
    merged["ctx_size"] = max(1024, min(8192, int(merged.get("ctx_size") or 2048)))
    merged["max_ctx_size"] = max(merged["ctx_size"], min(8192, int(merged.get("max_ctx_size") or 4096)))
    merged["idle_unload_seconds"] = max(0, min(86400, int(merged.get("idle_unload_seconds") or 0)))
    if merged["privacy_mode"] not in ("local_first", "strict_local", "ask_before_cloud"):
        merged["privacy_mode"] = "local_first"
    return merged


def save_local_settings(patch: dict[str, Any]) -> dict[str, Any]:
    cfg = load_config()
    cur = get_local_settings(cfg)
    for k, v in (patch or {}).items():
        if k in DEFAULT_LOCAL_SETTINGS and k != "host" and v is not None:
            cur[k] = v
    cur["host"] = "127.0.0.1"
    cfg["local_llm"] = cur
    save_config(cfg)
    return get_local_settings(cfg)


def _read_system_metrics(server_pid: int | None = None) -> dict[str, Any]:
    """Lightweight /proc-based RAM, CPU, and server RSS reader (no extra dependencies)."""
    mem_total_mb = 0
    mem_avail_mb = 0
    try:
        for line in Path("/proc/meminfo").read_text(encoding="utf-8").splitlines():
            if line.startswith("MemTotal:"):
                mem_total_mb = int(line.split()[1]) // 1024
            elif line.startswith("MemAvailable:"):
                mem_avail_mb = int(line.split()[1]) // 1024
    except OSError:
        pass

    server_rss_mb = 0
    if server_pid and server_pid > 0:
        try:
            for line in Path(f"/proc/{server_pid}/status").read_text(encoding="utf-8").splitlines():
                if line.startswith("VmRSS:"):
                    server_rss_mb = int(line.split()[1]) // 1024
                    break
        except OSError:
            pass

    load_1m = 0.0
    try:
        load_1m = round(os.getloadavg()[0], 2)
    except OSError:
        pass

    cpu_count = os.cpu_count() or 1
    cpu_pct = round(min(100.0, (load_1m / cpu_count) * 100.0), 1)

    return {
        "system_ram_total_mb": mem_total_mb,
        "system_ram_available_mb": mem_avail_mb,
        "server_ram_mb": server_rss_mb,
        "cpu_load_1m": load_1m,
        "cpu_est_pct": cpu_pct,
    }


def _pid_alive(pid: int) -> bool:
    if pid <= 0:
        return False
    try:
        os.kill(pid, 0)
        cmdline = Path(f"/proc/{pid}/cmdline").read_bytes().decode("utf-8", errors="ignore")
        return "llama-server" in cmdline
    except OSError:
        return False


class LocalLLMManager:
    """Singleton manager for the local Qwen3.5 4B llama-server subprocess."""

    def __init__(self) -> None:
        self._proc: asyncio.subprocess.Process | None = None
        self._external_pid: int | None = None
        self._active_ctx: int = 2048
        self._lock = asyncio.Lock()
        self._infer_sem = asyncio.Semaphore(1)  # Single inference slot (-np 1)
        self._last_used: float = 0.0
        self._inflight: int = 0
        self._warmed: bool = False
        self._watchdog_task: asyncio.Task[Any] | None = None
        self._last_error: str = ""
        self._last_stats: dict[str, Any] = {}

    def _base_url(self, settings: dict[str, Any] | None = None) -> str:
        s = settings or get_local_settings()
        return f"http://127.0.0.1:{s['port']}"

    def files_available(self, settings: dict[str, Any] | None = None) -> tuple[bool, str]:
        s = settings or get_local_settings()
        if not s.get("enabled", True):
            return False, "Local Qwen3.5 4B is disabled in settings."
        model_p = Path(s["model_path"])
        runner_p = Path(s["runner_path"])
        if not model_p.is_file():
            return False, f"Local model file missing: {model_p}"
        if not runner_p.is_file() or not os.access(runner_p, os.X_OK):
            return False, f"Local llama-server binary missing or not executable: {runner_p}"
        return True, ""

    def _probe_models_sync(self, port: int, timeout: float = 1.2) -> tuple[bool, str]:
        url = f"http://127.0.0.1:{port}/v1/models"
        try:
            with urllib.request.urlopen(url, timeout=timeout) as resp:
                if resp.status == 200:
                    body = resp.read().decode("utf-8", errors="ignore")
                    return True, body
        except Exception:
            pass
        return False, ""

    def _active_pid(self) -> int | None:
        if self._proc is not None and self._proc.returncode is None:
            return self._proc.pid
        if self._external_pid and _pid_alive(self._external_pid):
            return self._external_pid
        if PID_FILE.is_file():
            try:
                pid = int(PID_FILE.read_text(encoding="utf-8").strip())
                if _pid_alive(pid):
                    self._external_pid = pid
                    return pid
            except (OSError, ValueError):
                pass
        return None

    async def status(self) -> dict[str, Any]:
        s = get_local_settings()
        ok_files, reason = self.files_available(s)
        pid = self._active_pid()
        running, model_json = await asyncio.to_thread(self._probe_models_sync, s["port"], 0.8)
        metrics = _read_system_metrics(pid)

        if not ok_files:
            state = "unavailable" if s.get("enabled", True) else "disabled"
        elif running:
            state = "warm" if self._warmed else "ready"
        elif self._lock.locked():
            state = "starting"
        else:
            state = "standby"

        idle_for = int(max(0.0, time.monotonic() - self._last_used)) if (running and self._last_used > 0) else 0
        return {
            "available": ok_files,
            "enabled": bool(s.get("enabled", True)),
            "running": running,
            "warm": bool(running and self._warmed),
            "state": state,
            "reason": reason or self._last_error,
            "model_id": "local/qwen3.5-4b",
            "model_label": "Local — Qwen3.5 4B",
            "model_file": Path(s["model_path"]).name,
            "port": s["port"],
            "pid": pid,
            "ctx_size": self._active_ctx if running else s["ctx_size"],
            "threads": s["threads"],
            "idle_seconds": idle_for,
            "idle_unload_seconds": s["idle_unload_seconds"],
            "privacy_mode": s["privacy_mode"],
            "auto_escalate_cloud": bool(s["auto_escalate_cloud"]),
            "preferred_cloud_model": s.get("preferred_cloud_model", ""),
            "inflight": self._inflight,
            "last_stats": dict(self._last_stats),
            "loaded_models_ok": "qwen3.5-4b" in model_json.lower() if running else False,
            **metrics,
        }

    def start_watchdog(self) -> None:
        if self._watchdog_task is None or self._watchdog_task.done():
            self._watchdog_task = asyncio.create_task(self._idle_watchdog_loop())

    async def _idle_watchdog_loop(self) -> None:
        while True:
            try:
                await asyncio.sleep(30)
                s = get_local_settings()
                timeout = int(s.get("idle_unload_seconds") or 0)
                if timeout <= 0:
                    continue
                if self._inflight > 0:
                    continue
                if self._last_used <= 0:
                    continue
                if self._active_pid() is None:
                    continue
                if time.monotonic() - self._last_used >= timeout:
                    _log.info("Unloading idle local Qwen3.5 4B server after %ds", timeout)
                    await self.unload()
            except asyncio.CancelledError:
                return
            except Exception as exc:
                _log.warning("Local LLM watchdog error: %s", exc)

    async def ensure_running(self, needed_ctx: int | None = None, warmup_prefix: str = "") -> str:
        """Start (or reuse) localhost llama-server cleanly, avoiding duplicates."""
        s = get_local_settings()
        ok_files, reason = self.files_available(s)
        if not ok_files:
            self._last_error = reason
            raise LocalUnavailableError(reason)

        base = self._base_url(s)
        target_ctx = int(s["ctx_size"])
        if needed_ctx and needed_ctx > target_ctx:
            metrics = _read_system_metrics(self._active_pid())
            # Only expand context beyond 2048 when system RAM permits (>= 3200 MB free)
            if metrics["system_ram_available_mb"] >= 3200:
                target_ctx = min(int(s["max_ctx_size"]), max(target_ctx, needed_ctx))

        async with self._lock:
            self.start_watchdog()
            running, body = await asyncio.to_thread(self._probe_models_sync, s["port"], 1.0)
            if running and "qwen3.5-4b" in body.lower():
                # If already running with enough context, reuse immediately!
                if target_ctx <= self._active_ctx or self._inflight > 0:
                    self._last_used = time.monotonic()
                    self._last_error = ""
                    return base
                # Restart with larger context only when idle
                await self._stop_locked()

            # Prevent duplicate managed processes
            existing_pid = self._active_pid()
            if existing_pid is not None:
                await self._stop_locked()

            # Check minimum RAM headroom (~2.6 GB needed for Q4_K_M 4B model + KV cache)
            metrics = _read_system_metrics()
            if metrics["system_ram_available_mb"] and metrics["system_ram_available_mb"] < 1800:
                msg = f"Low available RAM ({metrics['system_ram_available_mb']} MB). Close some apps before starting local Qwen3.5 4B."
                self._last_error = msg
                raise LocalUnavailableError(msg)

            DATA_DIR.mkdir(parents=True, exist_ok=True)
            cmd = [
                str(s["runner_path"]),
                "-m", str(s["model_path"]),
                "-c", str(target_ctx),
                "-t", str(s["threads"]),
                "-np", "1",
                "--host", "127.0.0.1",
                "--port", str(s["port"]),
                "--jinja",
                "--reasoning", "off",
                "--chat-template-kwargs", '{"enable_thinking":false}',
                "-b", str(s["batch_size"]),
                "-ub", str(s["ubatch_size"]),
                "--cache-prompt",
                "--checkpoint-every-n-tokens", str(s["checkpoint_every"]),
                "--ctx-checkpoints", str(s["ctx_checkpoints"]),
            ]
            log_fh = open(LOG_FILE, "ab")
            try:
                proc = await asyncio.create_subprocess_exec(
                    *cmd,
                    stdin=asyncio.subprocess.DEVNULL,
                    stdout=log_fh,
                    stderr=log_fh,
                    cwd=str(Path(s["model_path"]).parent),
                    start_new_session=True,
                )
            finally:
                log_fh.close()

            self._proc = proc
            self._external_pid = proc.pid
            self._active_ctx = target_ctx
            self._warmed = False
            try:
                PID_FILE.write_text(str(proc.pid), encoding="utf-8")
            except OSError:
                pass

            # Wait up to 45s for localhost health ready
            deadline = time.monotonic() + 45.0
            while time.monotonic() < deadline:
                if proc.returncode is not None:
                    self._last_error = f"llama-server exited early with code {proc.returncode}"
                    raise LocalUnavailableError(self._last_error)
                up, body = await asyncio.to_thread(self._probe_models_sync, s["port"], 1.0)
                if up and "qwen3.5-4b" in body.lower():
                    self._last_used = time.monotonic()
                    self._last_error = ""
                    _log.info("Local Qwen3.5 4B server ready on %s (pid=%d, ctx=%d)", base, proc.pid, target_ctx)
                    if warmup_prefix:
                        asyncio.create_task(self._warmup_bg(warmup_prefix))
                    return base
                await asyncio.sleep(0.4)

            await self._stop_locked()
            self._last_error = "Local Qwen3.5 4B server timed out while loading."
            raise LocalUnavailableError(self._last_error)

    async def _warmup_bg(self, prefix: str) -> None:
        try:
            await self.complete(
                [{"role": "user", "content": prefix}],
                max_tokens=4,
                temperature=0.0,
                cache_prompt=True,
                stop=["\n"],
            )
            self._warmed = True
        except Exception:
            pass

    async def warmup(self, prefix: str = "Reply OK.") -> dict[str, Any]:
        await self.ensure_running()
        t0 = time.monotonic()
        _, stats = await self.complete(
            [{"role": "user", "content": prefix}],
            max_tokens=4,
            temperature=0.0,
            cache_prompt=True,
            stop=["\n"],
        )
        self._warmed = True
        return {
            "warm": True,
            "seconds": round(time.monotonic() - t0, 3),
            "cached_tokens": stats.cached_tokens,
            **(await self.status()),
        }

    async def _stop_locked(self) -> bool:
        pid = self._active_pid()
        stopped = False
        if self._proc is not None and self._proc.returncode is None:
            try:
                os.killpg(self._proc.pid, signal.SIGTERM)
            except OSError:
                try:
                    self._proc.terminate()
                except OSError:
                    pass
            try:
                await asyncio.wait_for(self._proc.wait(), timeout=5.0)
            except TimeoutError:
                try:
                    os.killpg(self._proc.pid, signal.SIGKILL)
                except OSError:
                    try:
                        self._proc.kill()
                    except OSError:
                        pass
                try:
                    await self._proc.wait()
                except Exception:
                    pass
            stopped = True
        elif pid is not None and _pid_alive(pid):
            try:
                os.kill(pid, signal.SIGTERM)
                for _ in range(20):
                    if not _pid_alive(pid):
                        break
                    await asyncio.sleep(0.2)
                if _pid_alive(pid):
                    os.kill(pid, signal.SIGKILL)
                stopped = True
            except OSError:
                pass
        self._proc = None
        self._external_pid = None
        self._warmed = False
        try:
            PID_FILE.unlink(missing_ok=True)
        except OSError:
            pass
        return stopped

    async def unload(self) -> dict[str, Any]:
        async with self._lock:
            stopped = await self._stop_locked()
        return {"unloaded": stopped, **(await self.status())}

    async def shutdown(self) -> None:
        if self._watchdog_task and not self._watchdog_task.done():
            self._watchdog_task.cancel()
        async with self._lock:
            await self._stop_locked()

    async def complete(
        self,
        messages: list[dict[str, str]],
        *,
        max_tokens: int = 120,
        temperature: float = 0.0,
        cache_prompt: bool = True,
        stop: list[str] | None = None,
        timeout: float = 120.0,
        needed_ctx: int | None = None,
    ) -> tuple[str, CompletionStats]:
        """Single non-streaming completion with prompt caching and single-slot serialization."""
        base = await self.ensure_running(needed_ctx=needed_ctx)
        payload: dict[str, Any] = {
            "messages": messages,
            "temperature": temperature,
            "max_tokens": max_tokens,
            "cache_prompt": cache_prompt,
            "stream": False,
        }
        if stop:
            payload["stop"] = stop

        async with self._infer_sem:
            self._inflight += 1
            self._last_used = time.monotonic()
            t0 = time.monotonic()
            try:
                async with httpx.AsyncClient(timeout=httpx.Timeout(timeout, connect=10.0)) as client:
                    resp = await client.post(f"{base}/v1/chat/completions", json=payload)
                    if resp.status_code != 200:
                        raise LocalServiceError(f"llama-server HTTP {resp.status_code}: {resp.text[:200]}")
                    data = resp.json()
            except httpx.ConnectError as exc:
                raise LocalUnavailableError(f"Could not connect to local Qwen3.5 4B server: {exc}") from exc
            except httpx.ReadTimeout as exc:
                raise LocalServiceError("Local Qwen3.5 4B timed out while generating.") from exc
            finally:
                self._inflight = max(0, self._inflight - 1)
                self._last_used = time.monotonic()

            elapsed = max(0.001, time.monotonic() - t0)
            choices = data.get("choices") or []
            text = ""
            if choices:
                msg = choices[0].get("message") or {}
                text = str(msg.get("content") or "").strip()
            usage = data.get("usage") or {}
            pt = int(usage.get("prompt_tokens") or 0)
            ct = int(usage.get("completion_tokens") or 0)
            cached = int((usage.get("prompt_tokens_details") or {}).get("cached_tokens") or 0)
            tps = round(ct / elapsed, 2) if ct > 0 else 0.0
            stats = CompletionStats(
                model_seconds=round(elapsed, 3),
                first_token_seconds=round(elapsed, 3),
                prompt_tokens=pt,
                cached_tokens=cached,
                completion_tokens=ct,
                tokens_per_second=tps,
            )
            self._warmed = True
            self._last_stats = {
                "model_seconds": stats.model_seconds,
                "first_token_seconds": stats.first_token_seconds,
                "prompt_tokens": stats.prompt_tokens,
                "cached_tokens": stats.cached_tokens,
                "completion_tokens": stats.completion_tokens,
                "tokens_per_second": stats.tokens_per_second,
            }
            return text, stats

    async def stream_completion(
        self,
        messages: list[dict[str, str]],
        *,
        max_tokens: int = 512,
        temperature: float = 0.2,
        cache_prompt: bool = True,
        stop: list[str] | None = None,
        timeout: float = 180.0,
        needed_ctx: int | None = None,
    ) -> AsyncIterator[dict[str, Any]]:
        """Stream token deltas from localhost llama-server with instant cancellation support."""
        base = await self.ensure_running(needed_ctx=needed_ctx)
        payload: dict[str, Any] = {
            "messages": messages,
            "temperature": temperature,
            "max_tokens": max_tokens,
            "cache_prompt": cache_prompt,
            "stream": True,
            "stream_options": {"include_usage": True},
        }
        if stop:
            payload["stop"] = stop

        async with self._infer_sem:
            self._inflight += 1
            self._last_used = time.monotonic()
            t0 = time.monotonic()
            first_token_at: float | None = None
            prompt_tokens = 0
            cached_tokens = 0
            completion_tokens = 0
            try:
                async with httpx.AsyncClient(timeout=httpx.Timeout(timeout, connect=10.0)) as client:
                    async with client.stream("POST", f"{base}/v1/chat/completions", json=payload) as resp:
                        if resp.status_code != 200:
                            body = await resp.aread()
                            raise LocalServiceError(f"llama-server HTTP {resp.status_code}: {body.decode('utf-8', errors='ignore')[:200]}")
                        async for line in resp.aiter_lines():
                            if not line or not line.startswith("data:"):
                                continue
                            raw = line[5:].strip()
                            if not raw or raw == "[DONE]":
                                break
                            try:
                                chunk = json.loads(raw)
                            except json.JSONDecodeError:
                                continue
                            usage = chunk.get("usage")
                            if isinstance(usage, dict):
                                prompt_tokens = int(usage.get("prompt_tokens") or prompt_tokens)
                                completion_tokens = int(usage.get("completion_tokens") or completion_tokens)
                                cached_tokens = int((usage.get("prompt_tokens_details") or {}).get("cached_tokens") or cached_tokens)
                            choices = chunk.get("choices") or []
                            if choices:
                                delta = (choices[0].get("delta") or {}).get("content")
                                if delta:
                                    if first_token_at is None:
                                        first_token_at = time.monotonic() - t0
                                    if completion_tokens == 0:
                                        completion_tokens += 1
                                    yield {"type": "delta", "text": delta}
            except asyncio.CancelledError:
                _log.info("Cancelled in-flight local Qwen3.5 4B stream")
                raise
            except httpx.ConnectError as exc:
                raise LocalUnavailableError(f"Could not connect to local Qwen3.5 4B server: {exc}") from exc
            finally:
                self._inflight = max(0, self._inflight - 1)
                self._last_used = time.monotonic()

            elapsed = max(0.001, time.monotonic() - t0)
            ttft = round(first_token_at if first_token_at is not None else elapsed, 3)
            gen_elapsed = max(0.001, elapsed - (first_token_at or 0.0))
            tps = round(completion_tokens / gen_elapsed, 2) if completion_tokens > 0 else 0.0
            stats = CompletionStats(
                model_seconds=round(elapsed, 3),
                first_token_seconds=ttft,
                prompt_tokens=prompt_tokens,
                cached_tokens=cached_tokens,
                completion_tokens=completion_tokens,
                tokens_per_second=tps,
            )
            self._warmed = True
            self._last_stats = {
                "model_seconds": stats.model_seconds,
                "first_token_seconds": stats.first_token_seconds,
                "prompt_tokens": stats.prompt_tokens,
                "cached_tokens": stats.cached_tokens,
                "completion_tokens": stats.completion_tokens,
                "tokens_per_second": stats.tokens_per_second,
            }
            yield {"type": "stats", "stats": stats}


manager = LocalLLMManager()
