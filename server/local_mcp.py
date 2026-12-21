"""Dynamic stdio JSON-RPC 2.0 MCP client pool for local Qwen3.5 4B.

Connects lazily to the user's authorized local MCP servers (Pinterest, YouTube, Instagram,
X/Twitter, WhatsApp), discovers tools & schemas dynamically via tools/list, caches compact
descriptions, enforces read-only / confirmation permissions, and auto-recovers on failure.
"""

from __future__ import annotations

import asyncio
import json
import logging
import os
import shutil
import time
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

from local_safety import sanitize_untrusted_output, validate_tool_call

_log = logging.getLogger("rjnish.local_mcp")


@dataclass
class MCPServerSpec:
    name: str
    category: str
    binary: str
    args: list[str]
    read_only_default: bool = True


# No browser profiles or external integrations enabled by default.
DEFAULT_MCP_SERVERS: dict[str, MCPServerSpec] = {}


def _find_binary(name: str) -> str | None:
    extra_dirs = [
        str(Path.home() / ".cargo" / "bin"),
        str(Path.home() / ".local" / "bin"),
        "/usr/local/bin",
        "/usr/bin",
    ]
    path_env = ":".join(extra_dirs + [os.environ.get("PATH", "")])
    return shutil.which(name, path=path_env)


@dataclass
class _MCPClientConn:
    spec: MCPServerSpec
    proc: asyncio.subprocess.Process | None = None
    req_id: int = 0
    tools: list[dict[str, Any]] = field(default_factory=list)
    last_used: float = 0.0
    lock: asyncio.Lock = field(default_factory=asyncio.Lock)

    async def _start_locked(self) -> None:
        if self.proc is not None and self.proc.returncode is None:
            return
        binary = _find_binary(self.spec.binary)
        if not binary:
            raise RuntimeError(f"MCP binary '{self.spec.binary}' is not installed.")
        env = dict(os.environ)
        env["NO_COLOR"] = "1"
        env["LC_ALL"] = "C.UTF-8"
        self.proc = await asyncio.create_subprocess_exec(
            binary,
            *self.spec.args,
            stdin=asyncio.subprocess.PIPE,
            stdout=asyncio.subprocess.PIPE,
            stderr=asyncio.subprocess.DEVNULL,
            env=env,
            limit=8 * 1024 * 1024,
            start_new_session=True,
        )
        self.req_id = 0
        await self._rpc_locked(
            "initialize",
            {
                "protocolVersion": "2025-03-26",
                "capabilities": {},
                "clientInfo": {"name": "rjnish-local", "version": "1.0"},
            },
            timeout=15.0,
        )
        await self._notify_locked("notifications/initialized", {})
        res = await self._rpc_locked("tools/list", {}, timeout=15.0)
        self.tools = list(res.get("tools") or [])
        self.last_used = time.monotonic()

    async def _notify_locked(self, method: str, params: dict[str, Any]) -> None:
        assert self.proc is not None and self.proc.stdin is not None
        payload = json.dumps({"jsonrpc": "2.0", "method": method, "params": params}) + "\n"
        self.proc.stdin.write(payload.encode("utf-8"))
        await self.proc.stdin.drain()

    async def _rpc_locked(self, method: str, params: dict[str, Any], timeout: float = 25.0) -> dict[str, Any]:
        assert self.proc is not None and self.proc.stdin is not None and self.proc.stdout is not None
        self.req_id += 1
        rid = self.req_id
        payload = json.dumps({"jsonrpc": "2.0", "id": rid, "method": method, "params": params}) + "\n"
        self.proc.stdin.write(payload.encode("utf-8"))
        await self.proc.stdin.drain()

        async with asyncio.timeout(timeout):
            while True:
                raw = await self.proc.stdout.readline()
                if not raw:
                    raise RuntimeError(f"MCP server '{self.spec.name}' closed unexpectedly.")
                line = raw.decode("utf-8", errors="replace").strip()
                if not line or not line.startswith("{"):
                    continue
                try:
                    msg = json.loads(line)
                except json.JSONDecodeError:
                    continue
                if msg.get("id") == rid:
                    if "error" in msg:
                        err = msg["error"]
                        raise RuntimeError(err.get("message") if isinstance(err, dict) else str(err))
                    return msg.get("result") or {}

    async def close(self) -> None:
        async with self.lock:
            await self._close_locked()

    async def _close_locked(self) -> None:
        if self.proc is not None:
            if self.proc.returncode is None:
                try:
                    self.proc.terminate()
                    await asyncio.wait_for(self.proc.wait(), timeout=2.0)
                except Exception:
                    try:
                        self.proc.kill()
                        await self.proc.wait()
                    except Exception:
                        pass
            self.proc = None

    async def list_tools(self) -> list[dict[str, Any]]:
        async with self.lock:
            if self.tools and self.proc is not None and self.proc.returncode is None:
                self.last_used = time.monotonic()
                return list(self.tools)
            await self._start_locked()
            return list(self.tools)

    async def call_tool(self, tool_name: str, arguments: dict[str, Any], timeout: float = 28.0) -> dict[str, Any]:
        verdict = validate_tool_call(tool_name, arguments)
        if not verdict.allowed:
            return {
                "ok": False,
                "blocked": not verdict.requires_confirmation,
                "requires_confirmation": verdict.requires_confirmation,
                "error": verdict.reason,
                "confirmation_summary": verdict.confirmation_summary,
            }

        async with self.lock:
            last_exc: Exception | None = None
            for attempt in range(2):
                try:
                    await self._start_locked()
                    res = await self._rpc_locked(
                        "tools/call",
                        {"name": tool_name, "arguments": arguments},
                        timeout=timeout,
                    )
                    self.last_used = time.monotonic()
                    if res.get("isError"):
                        err_txt = _extract_mcp_text(res) or "MCP tool returned an error."
                        return {"ok": False, "error": err_txt, "tool": tool_name, "server": self.spec.name}
                    structured = res.get("structuredContent")
                    text = _extract_mcp_text(res)
                    if structured is None and text:
                        try:
                            structured = json.loads(text)
                        except json.JSONDecodeError:
                            structured = None
                    clean_text, injection_hits = sanitize_untrusted_output(text, source=f"mcp:{self.spec.name}:{tool_name}")
                    return {
                        "ok": True,
                        "server": self.spec.name,
                        "tool": tool_name,
                        "structured": structured,
                        "text": clean_text,
                        "injection_detected": injection_hits,
                    }
                except Exception as exc:
                    last_exc = exc
                    _log.warning("MCP %s/%s failed (attempt %d): %s", self.spec.name, tool_name, attempt + 1, exc)
                    await self._close_locked()
            return {
                "ok": False,
                "server": self.spec.name,
                "tool": tool_name,
                "error": f"MCP server '{self.spec.name}' failed after retry: {last_exc}",
                "recoverable": True,
            }


def _extract_mcp_text(res: dict[str, Any]) -> str:
    content = res.get("content")
    if isinstance(content, list):
        parts = []
        for item in content:
            if isinstance(item, dict) and item.get("type") == "text":
                parts.append(str(item.get("text") or ""))
        return "\n".join(parts).strip()
    if isinstance(res.get("structuredContent"), (dict, list)):
        return json.dumps(res["structuredContent"], ensure_ascii=False)
    return ""


class MCPPool:
    def __init__(self) -> None:
        self._conns: dict[str, _MCPClientConn] = {
            name: _MCPClientConn(spec) for name, spec in DEFAULT_MCP_SERVERS.items()
        }

    def available_servers(self) -> list[dict[str, Any]]:
        out = []
        for name, spec in DEFAULT_MCP_SERVERS.items():
            binary = _find_binary(spec.binary)
            out.append({
                "name": name,
                "category": spec.category,
                "binary": spec.binary,
                "installed": bool(binary),
            })
        return out

    async def discover_server_tools(self, server_name: str) -> list[dict[str, Any]]:
        conn = self._conns.get(server_name)
        if not conn:
            return []
        try:
            return await conn.list_tools()
        except Exception as exc:
            _log.warning("Could not list tools for MCP %s: %s", server_name, exc)
            return []

    async def compact_schemas_for(self, server_name: str, read_only_only: bool = True) -> list[dict[str, Any]]:
        """Return compact tool descriptions (name, short desc, required/key params) for small context budgets."""
        tools = await self.discover_server_tools(server_name)
        compact: list[dict[str, Any]] = []
        for t in tools:
            name = str(t.get("name") or "")
            if not name:
                continue
            verdict = validate_tool_call(name, {})
            if read_only_only and not verdict.allowed:
                continue
            schema = t.get("inputSchema") or {}
            props = schema.get("properties") or {}
            required = set(schema.get("required") or [])
            params = {}
            for pk, pv in list(props.items())[:5]:
                if isinstance(pv, dict):
                    ptype = pv.get("type", "string")
                    params[pk] = f"{ptype}{'*' if pk in required else ''}"
            compact.append({
                "name": name,
                "desc": str(t.get("description") or "").split(".")[0][:90],
                "params": params,
            })
        return compact

    async def call(self, server_name: str, tool_name: str, arguments: dict[str, Any], timeout: float = 28.0) -> dict[str, Any]:
        conn = self._conns.get(server_name)
        if not conn:
            return {"ok": False, "error": f"Unknown MCP server '{server_name}'."}
        return await conn.call_tool(tool_name, arguments, timeout=timeout)

    async def close_all(self) -> None:
        await asyncio.gather(*(c.close() for c in self._conns.values()), return_exceptions=True)


mcp_pool = MCPPool()
