"""Codex app-server integration for the Linux bridge."""

import asyncio
import json
import logging
import os
import shutil
import signal
import re
from contextlib import AsyncExitStack, asynccontextmanager
from datetime import datetime
from pathlib import Path
from time import monotonic
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

MODEL_PREFIX = "codex/"
SESSION_PREFIX = "codex:"
_IMAGE_SUFFIXES = {".gif", ".jpeg", ".jpg", ".png", ".webp"}
_log = logging.getLogger(__name__)
_metadata_cache = {}
_metadata_locks: dict[str, asyncio.Lock] = {}


class CodexError(Exception):
    pass


class CodexResumeError(CodexError):
    pass


def _mobile_question(params):
    """Present a tool question as a regular follow-up. No approvals or secret fields."""
    groups = []
    for item in params.get("questions") or []:
        if not isinstance(item, dict) or item.get("isSecret") or item.get("is_secret"):
            continue
        title = str(item.get("question") or item.get("title") or "").strip()
        if not title:
            continue
        lines = [title if title.endswith(("?", "？")) else title + "?"]
        for option in item.get("options") or []:
            label = option.get("label") if isinstance(option, dict) else option
            if isinstance(label, str) and label.strip():
                lines.append("- " + " ".join(label.split()))
        groups.append("\n".join(lines))
    return "\n\n".join(groups)


class _Connection:
    def __init__(self, proc):
        self.proc = proc
        self.request_id = 0
        self.question_thread = None

    async def send(self, message):
        self.proc.stdin.write(json.dumps(message).encode() + b"\n")
        await self.proc.stdin.drain()

    async def request(self, method, params=None):
        self.request_id += 1
        request = {"id": self.request_id, "method": method}
        if params is not None:
            request["params"] = params
        await self.send(request)
        return self.request_id

    async def receive(self):
        raw = await self.proc.stdout.readline()
        if not raw:
            raise CodexError("Codex app-server stopped before it finished.")
        message = json.loads(raw)
        if "id" in message and "method" in message:
            # A choice is submitted by the phone as the next turn. Keep the
            # RPC pending until run_turn returns and closes this subprocess.
            params = message.get("params") or {}
            if (message["method"] == "item/tool/requestUserInput" and self.question_thread
                    and params.get("threadId") == self.question_thread and _mobile_question(params)):
                return message
            await self.send({
                "id": message["id"],
                "error": {"code": -32601, "message": "Interactive requests are unavailable in rjnish."},
            })
        return message

    async def call(self, method, params=None):
        request_id = await self.request(method, params)
        async with asyncio.timeout(20):
            while True:
                message = await self.receive()
                if message.get("id") == request_id and "method" not in message:
                    return _result(message)


def _result(message):
    if "error" in message:
        raise CodexError(message["error"].get("message") or "Codex request failed.")
    return message.get("result") or {}


@asynccontextmanager
async def _connect(env, cwd=None):
    binary = shutil.which("codex", path=env.get("PATH"))
    if not binary:
        for directory in (".npm-global/bin", ".local/bin"):
            binary = shutil.which("codex", path=str(Path.home() / directory))
            if binary:
                break
    if not binary:
        raise CodexError("Codex CLI is unavailable on Linux.")
    proc = await asyncio.create_subprocess_exec(
        binary, "app-server", "--listen", "stdio://",
        stdin=asyncio.subprocess.PIPE,
        stdout=asyncio.subprocess.PIPE,
        stderr=asyncio.subprocess.DEVNULL,
        cwd=cwd,
        env=dict(env),
        limit=8 * 1024 * 1024,
        start_new_session=True,
    )
    connection = _Connection(proc)
    try:
        await connection.call("initialize", {
            "clientInfo": {"name": "rjnish", "title": "rjnish", "version": "1"},
        })
        await connection.send({"method": "initialized"})
        yield connection
    finally:
        if proc.returncode is None:
            try:
                os.killpg(proc.pid, signal.SIGTERM)
            except ProcessLookupError:
                pass
            except OSError:
                try:
                    proc.terminate()
                except ProcessLookupError:
                    pass
            try:
                await asyncio.wait_for(proc.wait(), timeout=3)
            except TimeoutError:
                if proc.returncode is None:
                    try:
                        os.killpg(proc.pid, signal.SIGKILL)
                    except OSError:
                        try:
                            proc.kill()
                        except ProcessLookupError:
                            pass
                await proc.wait()


# One unused initialized process, never a shared thread or a reused conversation.
# A cancelled/interactive turn always closes its own connection.
_warming_enabled = False
_spare = None
_warm_task = None


async def _prepare(env, cwd):
    global _spare
    async with AsyncExitStack() as stack:
        try:
            connection = await stack.enter_async_context(_connect(env, cwd))
        except Exception as error:
            _log.debug("Standby unavailable (%s)", type(error).__name__)
            return
        _spare = (env, cwd, connection, stack)
        try:
            await asyncio.sleep(90)
        finally:
            if _spare and _spare[2] is connection:
                _spare = None


async def close_standby():
    global _warming_enabled
    _warming_enabled = False
    if _warm_task and not _warm_task.done():
        _warm_task.cancel()
        await asyncio.gather(_warm_task, return_exceptions=True)


@asynccontextmanager
async def _turn_connection(env, cwd):
    global _spare, _warm_task
    if (_spare and _spare[:2] == (env, cwd) and _spare[2].proc.returncode is None):
        _, _, connection, stack = _spare
        _spare = None
        owner = stack.pop_all()
        _warm_task.cancel()
        async with owner:
            yield connection
    else:
        async with _connect(env, cwd) as connection:
            yield connection
    if _warming_enabled and (_warm_task is None or _warm_task.done()):
        _warm_task = asyncio.create_task(_prepare(env.copy(), cwd))


async def _catalog(connection):
    models = []
    params = {"limit": 100}
    while True:
        page = await connection.call("model/list", params)
        for item in page.get("data", []):
            model = item.get("model")
            if model and not item.get("hidden"):
                efforts = [x["reasoningEffort"] for x in item.get("supportedReasoningEfforts", []) if x.get("reasoningEffort")]
                fast = next(
                    (
                        t.get("id", "")
                        for t in item.get("serviceTiers", [])
                        if isinstance(t, dict) and (t.get("name", "").lower() == "fast" or t.get("id") == "priority")
                    ),
                    "",
                )
                if not fast and "fast" in item.get("additionalSpeedTiers", []):
                    fast = "priority"
                models.append({"id": MODEL_PREFIX + model, "label": item.get("displayName") or model,
                               "efforts": efforts, "fast_tier": fast, "default_effort": "medium" if "medium" in efforts else item.get("defaultReasoningEffort")})
        cursor = page.get("nextCursor")
        if not cursor:
            return models
        params["cursor"] = cursor


def _quota_rows(result, timezone):
    try:
        tz = ZoneInfo(timezone)
    except (ZoneInfoNotFoundError, ValueError):
        tz = ZoneInfo("UTC")
    snapshots = result.get("rateLimitsByLimitId") or {"codex": result.get("rateLimits")}
    rows = []
    for bucket, snapshot in snapshots.items():
        if not snapshot:
            continue
        family = "Codex" if bucket == "codex" else f"Codex · {snapshot.get('limitName') or bucket}"
        for key in ("primary", "secondary"):
            limit = snapshot.get(key)
            if not limit or limit.get("usedPercent") is None:
                continue
            minutes = limit.get("windowDurationMins")
            if minutes == 10080:
                window = "Weekly"
            elif minutes and minutes % 60 == 0:
                window = f"{minutes // 60}h"
            else:
                window = f"{minutes}m" if minutes else ("Primary" if key == "primary" else "Secondary")
            reset = limit.get("resetsAt")
            reset_at = ""
            if reset:
                try:
                    reset_at = datetime.fromtimestamp(reset, tz).strftime("%b %-d, %-I:%M %p")
                except (OSError, OverflowError, ValueError, TypeError):
                    reset_at = ""
            rows.append({
                "family": family,
                "window": window,
                "label": f"{window} limit remaining",
                "remaining_pct": max(0, min(100, round(100 - limit["usedPercent"]))),
                "reset_epoch": reset or 0,
                "reset_at": reset_at,
            })
    return rows


async def get_metadata(kind, env, force=False, timezone="UTC"):
    """Cache successful reads independently so quota requests never block the picker."""
    ttl = 300 if kind == "models" else 120
    cached_at, cached = _metadata_cache.get(kind, (float("-inf"), []))
    if not force and monotonic() - cached_at < ttl:
        return cached
    lock = _metadata_locks.setdefault(kind, asyncio.Lock())
    async with lock:
        cached_at, cached = _metadata_cache.get(kind, (float("-inf"), []))
        if not force and monotonic() - cached_at < ttl:
            return cached
        try:
            async with asyncio.timeout(15):
                async with _connect(env) as connection:
                    if kind == "models":
                        value = await _catalog(connection)
                    else:
                        value = _quota_rows(await connection.call("account/rateLimits/read"), timezone)
            _metadata_cache[kind] = (monotonic(), value)
            return value
        except (CodexError, OSError, ValueError, KeyError, OverflowError, TimeoutError) as error:
            _log.info("Codex %s read failed (%s)", kind, type(error).__name__)
            return cached if kind == "models" else []


async def run_turn(model, prompt, session_id, workspace, image_paths, env, effort="", fast=False, temporary=False):
    """Yield rjnish stream events from one Codex turn."""
    async with _turn_connection(env, workspace) as connection:
        settings = {"model": model, "cwd": workspace, "approvalPolicy": "never", "sandbox": "workspace-write"}
        cached_at, catalog = _metadata_cache.get("models", (float("-inf"), []))
        selected = next((m for m in catalog if m["id"] == MODEL_PREFIX + model), None)
        if not selected or monotonic() - cached_at > 300:
            catalog = await _catalog(connection)
            selected = next((m for m in catalog if m["id"] == MODEL_PREFIX + model), None)
            if _warming_enabled:
                _metadata_cache["models"] = (monotonic(), catalog)
        if not selected:
            raise CodexError("Model unavailable. Refresh models and choose again.")
        effort = effort or selected.get("default_effort")
        if effort and selected["efforts"] and effort not in selected["efforts"]:
            raise CodexError("This model no longer supports that effort. Choose another level.")
        if fast and not selected["fast_tier"]:
            raise CodexError("Fast is unavailable for this model. Choose Standard.")
        if temporary:
            settings["ephemeral"] = True
            session_id = None
        if session_id:
            try:
                thread = await connection.call("thread/resume", {
                    **settings, "threadId": session_id, "excludeTurns": True,
                })
            except CodexError as error:
                raise CodexResumeError(str(error)) from error
        else:
            thread = await connection.call("thread/start", settings)
        thread_id = thread["thread"]["id"]
        connection.question_thread = thread_id

        inputs = [{"type": "text", "text": prompt, "text_elements": []}]
        inputs.extend(
            {"type": "localImage", "path": path}
            for path in image_paths if Path(path).suffix.lower() in _IMAGE_SUFFIXES
        )
        request_id = await connection.request("turn/start", {
            "threadId": thread_id, "model": model, "input": inputs,
            "effort": effort, "serviceTierForTurn": selected["fast_tier"] if fast else "default",
            "sandboxPolicy": {"type": "workspaceWrite", "networkAccess": True},
        })
        message_ids = set()
        # Keep public progress in the task timeline. Some clients only send
        # phase on completion, so hold unclassified fragments until then.
        phases = {}
        pending = {}
        last_update = ""
        turn_id = None
        emitted_init = False
        while True:
            async with asyncio.timeout(600 if turn_id else 30):
                message = await connection.receive()
            method = message.get("method")
            if not method and message.get("id") == request_id:
                turn_id = _result(message)["turn"]["id"]
                emitted_init = True
                yield {"type": "init", "session_id": thread_id}
                continue
            params = message.get("params") or {}
            if params.get("threadId") != thread_id:
                continue
            if turn_id and params.get("turnId", turn_id) != turn_id:
                continue
            if method == "thread/tokenUsage/updated":
                yield {"type": "usage", "usage": params.get("tokenUsage") or {}}
            elif method == "item/tool/requestUserInput":
                question = _mobile_question(params)
                if question:
                    if not emitted_init:
                        yield {"type": "init", "session_id": thread_id}
                        emitted_init = True
                    for ident, fragments in list(pending.items()):
                        body = "".join(fragments)
                        pending.pop(ident, None)
                        if not body:
                            continue
                        if phases.get(ident) == "commentary":
                            last_update = body
                            yield {"type": "step", "label": "Update: " + body}
                        elif ident not in message_ids:
                            yield {"type": "delta", "text": ("\n\n" if message_ids else "") + body}
                            message_ids.add(ident)
                    yield {"type": "delta", "text": ("\n\n" if message_ids else "") + question}
                    yield {"type": "completed"}
                    return
            elif method in ("item/commandExecution/requestApproval", "item/fileChange/requestApproval"):
                yield {"type": "step", "label": "Approval requested by Codex"}
            elif method == "item/agentMessage/delta":
                delta = params.get("delta")
                if delta:
                    item_id = params.get("itemId")
                    phase = params.get("phase") or phases.get(item_id)
                    if phase != "final_answer":
                        pending.setdefault(item_id, []).append(delta)
                        continue
                    if item_id in pending:
                        delta = "".join(pending.pop(item_id)) + delta
                    separator = "\n\n" if message_ids and item_id not in message_ids else ""
                    message_ids.add(item_id)
                    yield {"type": "delta", "text": separator + delta}
            elif method in ("item/started", "item/completed"):
                item = params.get("item") or {}
                item_type = item.get("type")
                if item_type == "agentMessage" and method == "item/started":
                    phases[item.get("id")] = item.get("phase")
                if method == "item/completed":
                    if item_type == "commandExecution" and re.search(r"\b(?:gradlew?|assembleRelease|assembleDebug|npm run build|cargo build)\b", item.get("command", "")) and item.get("exitCode") is not None:
                        yield {"type": "step", "label": "Build succeeded" if item["exitCode"] == 0 else "Build failed"}
                    if item_type == "agentMessage":
                        ident = item.get("id")
                        phase = item.get("phase") or phases.pop(ident, None)
                        fragments = pending.pop(ident, [])
                        body = item.get("text") or "".join(fragments)
                        if body and ident not in message_ids:
                            if phase == "commentary":
                                last_update = body
                                yield {"type": "step", "label": "Update: " + body}
                            else:
                                separator = "\n\n" if message_ids else ""
                                message_ids.add(ident)
                                yield {"type": "delta", "text": separator + body}
                    continue
                label = {
                    "commandExecution": "Running a command…",
                    "fileChange": "Editing files…",
                    "mcpToolCall": "Using a tool…",
                    "webSearch": "Searching the web…",
                }.get(item_type)
                if item_type == "commandExecution":
                    command = item.get("command") or ""
                    if re.search(r"\b(?:pinmcp|pinterest|my-pin|getpin)\b", command):
                        label = "Browsing Pinterest…"
                    elif re.search(r"\b(?:gradlew?|assembleRelease|assembleDebug)\b", command):
                        label = "Building Android app…"
                    elif re.search(r"\b(?:pytest|unittest)\b", command):
                        label = "Running tests…"
                if label:
                    yield {"type": "step", "label": label}
            elif method == "turn/completed":
                turn = params["turn"]
                if turn.get("status") != "completed":
                    raise CodexError((turn.get("error") or {}).get("message") or "Codex turn was interrupted.")
                for ident, fragments in pending.items():
                    body = "".join(fragments)
                    if phases.get(ident) == "commentary":
                        last_update = body
                        yield {"type": "step", "label": "Update: " + body}
                    elif body and ident not in message_ids:
                        yield {"type": "delta", "text": ("\n\n" if message_ids else "") + body}
                        message_ids.add(ident)
                if not message_ids and last_update:
                    yield {"type": "delta", "text": last_update}
                if not emitted_init:
                    yield {"type": "init", "session_id": thread_id}
                yield {"type": "completed"}
                return
