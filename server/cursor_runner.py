"""Cursor CLI (cursor-agent) integration and configurable usage cap for the Linux bridge."""

import asyncio
import json
import logging
import os
import re
import shutil
import signal
import urllib.error
import urllib.request
from datetime import datetime, timedelta
from pathlib import Path
from time import monotonic
from typing import Any, AsyncIterator, Callable
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

import database as db
from config import load_config, save_config

MODEL_PREFIX = "cursor/"
SESSION_PREFIX = "cursor:"
CURSOR_BIN = str(Path.home() / ".local" / "bin" / "cursor-agent")
_CURSOR_USAGE_URL = "https://api2.cursor.sh/aiserver.v1.DashboardService/GetCurrentPeriodUsage"
_ANSI_RE = re.compile(r"\x1b\[[0-9;?]*[A-Za-z]")
_log = logging.getLogger("rjnish.cursor")

_metadata_cache: dict[str, tuple[float, list[dict[str, Any]]]] = {}
_metadata_locks: dict[str, asyncio.Lock] = {}
_signed_in_hint: bool | None = None

DEFAULT_CAP: dict[str, Any] = {
    "enabled": False,
    "max_turns": 0,
    "max_tokens": 0,
    "period": "monthly",
}

_FALLBACK_MODELS: list[dict[str, str]] = [
    {"id": "cursor/auto", "label": "Auto (Cursor)"},
    {"id": "cursor/composer-1.5", "label": "Composer 1.5 (Cursor)"},
    {"id": "cursor/claude-4.5-sonnet", "label": "Claude 4.5 Sonnet (Cursor)"},
    {"id": "cursor/gpt-5.2", "label": "GPT-5.2 (Cursor)"},
]


class CursorError(Exception):
    pass


class CursorResumeError(CursorError):
    pass


class CursorCapExceededError(CursorError):
    pass


def resolve_cursor_bin(env: dict[str, str] | None = None, cfg: dict[str, Any] | None = None) -> str | None:
    """Resolve the cursor-agent binary (never `~/.local/bin/agent`, which may be another CLI)."""
    data = cfg if cfg is not None else load_config()
    cand = str(data.get("cursor_bin") or CURSOR_BIN).strip()
    if cand and Path(cand).is_file():
        return cand
    search_path = (env or os.environ).get("PATH")
    found = shutil.which("cursor-agent", path=search_path)
    if found:
        return found
    for directory in (".local/bin", ".npm-global/bin"):
        candidate = Path.home() / directory / "cursor-agent"
        if candidate.is_file():
            return str(candidate)
    return None


def is_signed_in(env=None):
    return bool(_signed_in_hint)


def _format_tokens(count: int) -> str:
    n = max(0, int(count))
    if n >= 1_000_000:
        return f"{n / 1_000_000:.1f}M".replace(".0M", "M")
    if n >= 1_000:
        return f"{n / 1_000:.1f}K".replace(".0K", "K")
    return str(n)


def normalize_cap(raw: dict[str, Any] | None) -> dict[str, Any]:
    data = raw if isinstance(raw, dict) else {}
    try:
        max_turns = max(0, min(100_000, int(data.get("max_turns") or 0)))
    except (ValueError, TypeError):
        max_turns = 0
    try:
        max_tokens = max(0, min(1_000_000_000, int(data.get("max_tokens") or 0)))
    except (ValueError, TypeError):
        max_tokens = 0
    period = "daily" if str(data.get("period") or "monthly").strip().lower() == "daily" else "monthly"
    return {
        "enabled": bool(data.get("enabled", False)),
        "max_turns": max_turns,
        "max_tokens": max_tokens,
        "period": period,
    }


def period_bounds(period: str, tz_name: str = "UTC", now_dt: datetime | None = None) -> tuple[int, int, str]:
    try:
        tz = ZoneInfo(tz_name or "UTC")
    except (ZoneInfoNotFoundError, ValueError):
        tz = ZoneInfo("UTC")
    now = now_dt.astimezone(tz) if now_dt else datetime.now(tz)
    if period == "daily":
        start = now.replace(hour=0, minute=0, second=0, microsecond=0)
        end = start + timedelta(days=1)
        reset_at = end.strftime("%b %-d, %-I:%M %p")
    else:
        start = now.replace(day=1, hour=0, minute=0, second=0, microsecond=0)
        if start.month == 12:
            end = start.replace(year=start.year + 1, month=1)
        else:
            end = start.replace(month=start.month + 1)
        reset_at = end.strftime("%b %-d, %-I:%M %p")
    return int(start.timestamp()), int(end.timestamp()), reset_at


def get_cap_status(cfg: dict[str, Any] | None = None, env: dict[str, str] | None = None) -> dict[str, Any]:
    data = cfg if cfg is not None else load_config()
    cap = normalize_cap(data.get("cursor_usage_cap"))
    tz_name = str(data.get("timezone") or "UTC")
    start_epoch, reset_epoch, reset_at = period_bounds(cap["period"], tz_name)
    usage = db.cursor_usage_since(start_epoch)
    used_turns = usage["turns"]
    used_tokens = usage["tokens"]

    pct_candidates: list[int] = []
    if cap["max_turns"] > 0:
        pct_candidates.append(max(0, min(100, round(100 * (cap["max_turns"] - used_turns) / cap["max_turns"]))))
    if cap["max_tokens"] > 0:
        pct_candidates.append(max(0, min(100, round(100 * (cap["max_tokens"] - used_tokens) / cap["max_tokens"]))))
    remaining_pct = min(pct_candidates) if pct_candidates else 100

    exceeded_reason = ""
    period_word = "today" if cap["period"] == "daily" else "this month"
    if cap["enabled"]:
        if cap["max_turns"] > 0 and used_turns >= cap["max_turns"]:
            exceeded_reason = (
                f"Cursor usage cap reached ({used_turns}/{cap['max_turns']} turns {period_word}). "
                "Adjust or disable the cap in Usage & Models."
            )
        elif cap["max_tokens"] > 0 and used_tokens >= cap["max_tokens"]:
            exceeded_reason = (
                f"Cursor usage cap reached ({_format_tokens(used_tokens)}/{_format_tokens(cap['max_tokens'])} "
                f"tokens {period_word}). Adjust or disable the cap in Usage & Models."
            )

    return {
        **cap,
        "used_turns": used_turns,
        "used_tokens": used_tokens,
        "remaining_pct": remaining_pct,
        "exceeded": bool(exceeded_reason),
        "exceeded_reason": exceeded_reason,
        "reset_epoch": reset_epoch,
        "reset_at": reset_at,
        "signed_in": is_signed_in(env),
        "installed": bool(resolve_cursor_bin(env, data)),
    }


def save_cap_config(patch: dict[str, Any], env: dict[str, str] | None = None) -> dict[str, Any]:
    cfg = load_config()
    merged = normalize_cap({**(cfg.get("cursor_usage_cap") or {}), **patch})
    cfg["cursor_usage_cap"] = merged
    save_config(cfg)
    return get_cap_status(cfg, env)


def cap_quota_rows(cfg: dict[str, Any] | None = None, env: dict[str, str] | None = None) -> list[dict[str, Any]]:
    status = get_cap_status(cfg, env)
    if not status["enabled"]:
        return []
    rows: list[dict[str, Any]] = []
    win = "Daily" if status["period"] == "daily" else "Monthly"
    if status["max_turns"] > 0:
        pct = max(0, min(100, round(100 * (status["max_turns"] - status["used_turns"]) / status["max_turns"])))
        rows.append({
            "family": "Cursor · Cap",
            "window": f"{win} turns",
            "label": f"{status['used_turns']}/{status['max_turns']} turns used",
            "remaining_pct": pct,
            "reset_epoch": status["reset_epoch"],
            "reset_at": status["reset_at"],
        })
    if status["max_tokens"] > 0:
        pct = max(0, min(100, round(100 * (status["max_tokens"] - status["used_tokens"]) / status["max_tokens"])))
        rows.append({
            "family": "Cursor · Cap",
            "window": f"{win} tokens",
            "label": f"{_format_tokens(status['used_tokens'])}/{_format_tokens(status['max_tokens'])} tokens used",
            "remaining_pct": pct,
            "reset_epoch": status["reset_epoch"],
            "reset_at": status["reset_at"],
        })
    return rows


def parse_models_output(raw_stdout: str) -> list[dict[str, str]]:
    """Parse `cursor-agent --list-models` output into rjnish catalog entries."""
    cleaned = _ANSI_RE.sub("", raw_stdout or "")
    models: list[dict[str, str]] = []
    seen: set[str] = set()
    for raw_line in cleaned.splitlines():
        line = raw_line.split("\r")[-1].strip()
        if not line:
            continue
        low = line.lower()
        if low.startswith((
            "available models",
            "tip:",
            "loading",
            "authentication",
            "error:",
            "usage:",
            "run ",
            "use ",
        )):
            continue
        m = re.match(r"^([A-Za-z0-9][A-Za-z0-9._:/-]{0,80})\s+-\s+(.+)$", line)
        if not m:
            continue
        slug = m.group(1).strip()
        display = re.sub(r"\s*\((?:current|default)\)\s*", " ", m.group(2), flags=re.IGNORECASE)
        display = " ".join(display.split()).strip()
        if not slug or slug in seen:
            continue
        seen.add(slug)
        label = display if "(cursor)" in display.lower() else f"{display or slug} (Cursor)"
        models.append({"id": MODEL_PREFIX + slug, "label": label})
    return models


def _fetch_plan_quota_sync(token: str, timezone: str) -> list[dict[str, Any]]:
    if not token:
        return []
    req = urllib.request.Request(
        _CURSOR_USAGE_URL,
        data=b"{}",
        headers={
            "Authorization": f"Bearer {token}",
            "Content-Type": "application/json",
            "Connect-Protocol-Version": "1",
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=8) as resp:
            payload = json.loads(resp.read().decode("utf-8", errors="replace"))
    except (urllib.error.URLError, TimeoutError, ValueError, OSError):
        return []

    if not isinstance(payload, dict):
        return []
    plan = payload.get("planUsage") if isinstance(payload.get("planUsage"), dict) else payload
    if not isinstance(plan, dict):
        return []

    try:
        tz = ZoneInfo(timezone or "UTC")
    except (ZoneInfoNotFoundError, ValueError):
        tz = ZoneInfo("UTC")

    reset_epoch = 0
    reset_at = ""
    raw_end = (
        payload.get("billingCycleEnd")
        or payload.get("cycleEnd")
        or plan.get("billingCycleEnd")
        or plan.get("cycleEnd")
    )
    if raw_end:
        try:
            if isinstance(raw_end, (int, float)) or (isinstance(raw_end, str) and raw_end.isdigit()):
                ts = float(raw_end)
                if ts > 1e12:
                    ts /= 1000.0
                reset_epoch = int(ts)
                reset_at = datetime.fromtimestamp(reset_epoch, tz).strftime("%b %-d, %-I:%M %p")
            elif isinstance(raw_end, str):
                dt = datetime.fromisoformat(raw_end.replace("Z", "+00:00")).astimezone(tz)
                reset_epoch = int(dt.timestamp())
                reset_at = dt.strftime("%b %-d, %-I:%M %p")
        except Exception:
            reset_epoch = 0
            reset_at = ""

    rows: list[dict[str, Any]] = []
    specs = (
        ("totalPercentUsed", "Plan", "Monthly plan remaining"),
        ("autoPercentUsed", "Auto", "Auto model usage remaining"),
        ("apiPercentUsed", "API", "API model usage remaining"),
    )
    for field, window, label in specs:
        val = plan.get(field)
        if isinstance(val, (int, float)):
            rem = max(0, min(100, round(100.0 - float(val))))
            rows.append({
                "family": "Cursor",
                "window": window,
                "label": label,
                "remaining_pct": rem,
                "reset_epoch": reset_epoch,
                "reset_at": reset_at,
            })
    if not rows:
        limit = plan.get("limit")
        remaining = plan.get("remaining")
        if isinstance(limit, (int, float)) and limit > 0 and isinstance(remaining, (int, float)):
            rem = max(0, min(100, round(100.0 * float(remaining) / float(limit))))
            rows.append({
                "family": "Cursor",
                "window": "Monthly",
                "label": "Plan budget remaining",
                "remaining_pct": rem,
                "reset_epoch": reset_epoch,
                "reset_at": reset_at,
            })
    return rows


async def _terminate_proc(proc: asyncio.subprocess.Process, grace: float = 3.0) -> None:
    if proc.returncode is not None:
        return
    try:
        os.killpg(proc.pid, signal.SIGTERM)
    except ProcessLookupError:
        return
    except OSError:
        try:
            proc.terminate()
        except ProcessLookupError:
            return
    try:
        await asyncio.wait_for(proc.wait(), timeout=grace)
    except asyncio.TimeoutError:
        if proc.returncode is None:
            try:
                os.killpg(proc.pid, signal.SIGKILL)
            except OSError:
                try:
                    proc.kill()
                except ProcessLookupError:
                    return
        try:
            await asyncio.wait_for(proc.wait(), timeout=2.0)
        except Exception:
            pass


async def _drain_stream(stream: asyncio.StreamReader | None, max_bytes: int = 128 * 1024) -> str:
    if stream is None:
        return ""
    buf = bytearray()
    try:
        while True:
            chunk = await stream.read(8192)
            if not chunk:
                break
            if len(buf) < max_bytes:
                buf.extend(chunk[: max_bytes - len(buf)])
    except Exception:
        pass
    return bytes(buf).decode("utf-8", errors="replace").strip()


async def get_metadata(
    kind: str,
    env: dict[str, str],
    force: bool = False,
    timezone: str = "UTC",
) -> list[dict[str, Any]]:
    """Fetch & cache Cursor CLI models or live Cursor plan quota."""
    global _signed_in_hint
    ttl = 300 if kind == "models" else 120
    cached_at, cached = _metadata_cache.get(kind, (float("-inf"), []))
    if not force and monotonic() - cached_at < ttl:
        return cached
    lock = _metadata_locks.setdefault(kind, asyncio.Lock())
    async with lock:
        cached_at, cached = _metadata_cache.get(kind, (float("-inf"), []))
        if not force and monotonic() - cached_at < ttl:
            return cached
        if kind == "models":
            binary = resolve_cursor_bin(env)
            if not binary:
                return []
            proc: asyncio.subprocess.Process | None = None
            try:
                proc = await asyncio.create_subprocess_exec(
                    binary,
                    "--list-models",
                    stdout=asyncio.subprocess.PIPE,
                    stderr=asyncio.subprocess.PIPE,
                    env=dict(env),
                    start_new_session=True,
                )
                stdout_b, stderr_b = await asyncio.wait_for(proc.communicate(), timeout=12)
                parsed = parse_models_output(stdout_b.decode("utf-8", errors="replace"))
                if parsed:
                    _signed_in_hint = True
                    _metadata_cache[kind] = (monotonic(), parsed)
                    return parsed
                err_low = stderr_b.decode("utf-8", errors="replace").lower()
                if "authentication" in err_low or "not logged in" in err_low or "login" in err_low:
                    _signed_in_hint = False
            except (OSError, asyncio.TimeoutError) as err:
                _log.info("Cursor models read failed (%s)", type(err).__name__)
                if proc is not None and proc.returncode is None:
                    await _terminate_proc(proc, grace=1.0)
            fallback = list(_FALLBACK_MODELS)
            _metadata_cache[kind] = (monotonic(), cached or fallback)
            return cached or fallback

        # Authentication belongs to the installed CLI.
        return []


def format_tool_step(evt: dict[str, Any]) -> str | None:
    """Turn a Cursor stream-json tool_call event into a clean timeline label."""
    subtype = str(evt.get("subtype") or "").strip().lower()
    done = subtype in ("completed", "done", "success", "finished")
    tc = evt.get("tool_call") if isinstance(evt.get("tool_call"), dict) else {}
    if not tc:
        return None

    tool_name = str(tc.get("name") or "").strip()
    args = tc.get("arguments") if isinstance(tc.get("arguments"), dict) else {}
    if not tool_name:
        for key, val in tc.items():
            if isinstance(val, dict) and key.endswith("ToolCall"):
                tool_name = key[:-len("ToolCall")]
                inner_args = val.get("args") or val.get("arguments") or val
                if isinstance(inner_args, dict):
                    args = inner_args
                break

    tl = tool_name.lower()
    if not tl:
        return None
    if tl in ("shell", "bash", "run_command", "terminal", "execute"):
        cmd = str(args.get("command") or args.get("cmd") or "").strip()
        first = cmd.split()[0].rsplit("/", 1)[-1] if cmd else ""
        label = f"Running {first}" if first else "Running command"
    elif tl in ("read", "read_file", "readfile"):
        p = str(args.get("path") or args.get("file_path") or args.get("filePath") or "")
        fname = Path(p).name if p else ""
        label = f"Reading {fname}" if fname else "Reading file"
    elif tl in ("write", "edit", "write_file", "edit_file", "strreplace", "patch", "applypatch"):
        p = str(args.get("path") or args.get("file_path") or args.get("filePath") or "")
        fname = Path(p).name if p else ""
        label = f"Editing {fname}" if fname else "Editing file"
    elif tl in ("grep", "glob", "ls", "list", "find", "search", "codebasesearch"):
        label = "Searching files"
    elif tl in ("websearch", "web_search", "webfetch", "fetch"):
        label = "Searching the web"
    elif tl == "mcp":
        mcp_name = str(args.get("toolName") or args.get("name") or "").strip()
        label = f"Using {mcp_name.replace('_', ' ')}" if mcp_name else "Using tool"
    else:
        label = tl.replace("_", " ").strip().capitalize()

    return f"✓ {label}" if done else f"{label}…"


def _extract_assistant_text(evt: dict[str, Any]) -> str:
    msg = evt.get("message")
    if isinstance(msg, dict):
        content = msg.get("content")
        if isinstance(content, str):
            return content
        if isinstance(content, list):
            parts: list[str] = []
            for block in content:
                if isinstance(block, dict) and block.get("type") in ("text", "output_text", None):
                    txt = block.get("text")
                    if isinstance(txt, str) and txt:
                        parts.append(txt)
                elif isinstance(block, str) and block:
                    parts.append(block)
            return "".join(parts)
    txt = evt.get("text")
    return txt if isinstance(txt, str) else ""


def _extract_usage_tokens(evt: dict[str, Any]) -> int:
    usage = evt.get("usage")
    if not isinstance(usage, dict):
        return 0
    total = usage.get("total_tokens") or usage.get("totalTokens") or 0
    if not total:
        inp = usage.get("input_tokens") or usage.get("inputTokens") or 0
        out = usage.get("output_tokens") or usage.get("outputTokens") or 0
        total = int(inp or 0) + int(out or 0)
    return max(0, int(total or 0))


async def run_turn(
    model: str,
    prompt: str,
    session_id: str | None,
    workspace: str,
    env: dict[str, str],
    on_proc: Callable[[asyncio.subprocess.Process | None], None] | None = None,
) -> AsyncIterator[dict[str, Any]]:
    """Stream rjnish events from one `cursor-agent` turn."""
    global _signed_in_hint
    binary = resolve_cursor_bin(env)
    if not binary:
        raise CursorError("Cursor CLI (cursor-agent) is not installed on Linux.")

    cmd = [
        binary,
        "--print",
        "--output-format",
        "stream-json",
        "--stream-partial-output",
        "--approve-mcps",
        "--trust",
        "--workspace",
        workspace,
    ]
    clean_model = (model or "").strip()
    if clean_model and clean_model != "auto":
        cmd.extend(["--model", clean_model])
    if session_id:
        cmd.extend(["--resume", session_id])
    cmd.extend(["--", prompt])

    proc = await asyncio.create_subprocess_exec(
        *cmd,
        stdout=asyncio.subprocess.PIPE,
        stderr=asyncio.subprocess.PIPE,
        cwd=workspace,
        env=dict(env),
        limit=8 * 1024 * 1024,
        start_new_session=True,
    )
    if on_proc:
        on_proc(proc)
    stderr_task = asyncio.create_task(_drain_stream(proc.stderr))

    emitted_sid: str | None = None
    accumulated = ""
    got_result = False
    result_error = ""

    try:
        assert proc.stdout is not None
        while True:
            raw_line = await proc.stdout.readline()
            if not raw_line:
                break
            line = raw_line.decode("utf-8", errors="replace").strip()
            if not line or not line.startswith("{"):
                continue
            try:
                evt = json.loads(line)
            except json.JSONDecodeError:
                continue
            if not isinstance(evt, dict):
                continue

            sid = str(evt.get("session_id") or evt.get("chat_id") or "").strip()
            if sid and sid != emitted_sid:
                emitted_sid = sid
                _signed_in_hint = True
                yield {"type": "init", "session_id": sid}

            etype = str(evt.get("type") or "").strip().lower()
            if etype == "thinking":
                yield {"type": "step", "label": "Thinking…"}
            elif etype == "tool_call":
                label = format_tool_step(evt)
                if label:
                    yield {"type": "step", "label": label}
            elif etype == "assistant":
                chunk = _extract_assistant_text(evt)
                if chunk:
                    # Handle both incremental deltas and cumulative/final replays cleanly
                    if accumulated and chunk == accumulated and (
                        not evt.get("timestamp_ms") or len(chunk) >= 12 or evt.get("subtype") == "final"
                    ):
                        continue
                    if len(accumulated) >= 4 and chunk.startswith(accumulated):
                        delta = chunk[len(accumulated):]
                        accumulated = chunk
                    else:
                        delta = chunk
                        accumulated += chunk
                    if delta:
                        yield {"type": "delta", "text": delta}
            elif etype == "result":
                got_result = True
                total_tokens = _extract_usage_tokens(evt)
                if total_tokens > 0:
                    yield {
                        "type": "usage",
                        "usage": {
                            "last": {"totalTokens": total_tokens},
                            "total": {"totalTokens": total_tokens},
                        },
                    }
                subtype = str(evt.get("subtype") or "").strip().lower()
                if evt.get("is_error") or subtype == "error":
                    result_error = str(evt.get("error") or evt.get("result") or "Cursor request failed.").strip()
                else:
                    final_res = str(evt.get("result") or "")
                    if final_res and not accumulated:
                        accumulated = final_res
                        yield {"type": "delta", "text": final_res}
            elif etype == "error":
                err_val = evt.get("error")
                if isinstance(err_val, dict):
                    result_error = str(err_val.get("message") or err_val).strip()
                else:
                    result_error = str(err_val or evt.get("message") or "Cursor request failed.").strip()

        stderr_text = await stderr_task
        rc = await proc.wait()

        if result_error or (rc != 0 and not got_result):
            err_msg = result_error or stderr_text or f"cursor-agent exited with code {rc}"
            low = err_msg.lower()
            if any(k in low for k in ("authentication required", "not logged in", "unauthorized", "cursor-agent login", "agent login")):
                _signed_in_hint = False
                raise CursorError("Cursor CLI is not signed in on Linux. Run `cursor-agent login` in your terminal once.")
            if session_id and any(k in low for k in ("session", "resume", "not found", "invalid chat")):
                raise CursorResumeError(err_msg)
            raise CursorError(err_msg)
    finally:
        if not stderr_task.done():
            stderr_task.cancel()
        if proc.returncode is None:
            await _terminate_proc(proc)
        if on_proc:
            on_proc(None)
