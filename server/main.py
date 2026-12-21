import asyncio
import gzip
import hmac
import json
import logging
import mimetypes
import os
import re
import time
import uuid
from collections import defaultdict
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from fastapi import Depends, FastAPI, File, Header, HTTPException, Query, Request, UploadFile
from fastapi.responses import FileResponse, Response, StreamingResponse
from pydantic import BaseModel, Field

import agy_runner
import transfers
import codex_runner
import cursor_runner
import database as db
import desktop_reader
import local_mcp
import local_runner
import local_service
import local_skills
import local_tools
import scheduler as sched
import swarm_runner
from config import (
    DATA_DIR,
    discover_local_skills,
    get_agy_version,
    is_sensitive_path,
    load_config,
    resolve_default_model,
    save_config,
)

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
logger = logging.getLogger("rjnish.server")

UPLOADS_DIR = DATA_DIR / "uploads"
AUDIT_LOG_PATH = DATA_DIR / "audit.log"
MAX_UPLOAD_BYTES = 150 * 1024 * 1024  # 150 MB hard cap to prevent disk DoS while supporting videos/APKs


def write_audit(event: str, ip: str, detail: str = "") -> None:
    """Append a structured, 0600-protected security audit line to ~/.skybridge/audit.log (never logs tokens)."""
    try:
        DATA_DIR.mkdir(parents=True, exist_ok=True)
        ts = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        safe_ip = re.sub(r"[^A-Za-z0-9.:_-]+", "", (ip or "unknown"))[:64] or "unknown"
        safe_detail = " ".join(detail.replace("\r", " ").replace("\n", " ").replace("|", "/").split())[:220]
        line = f"{ts} | {event:<16} | ip={safe_ip} | {safe_detail}\n"
        fd = os.open(AUDIT_LOG_PATH, os.O_WRONLY | os.O_CREAT | os.O_APPEND, 0o600)
        with os.fdopen(fd, "a", encoding="utf-8") as f:
            f.write(line)
    except Exception:
        pass

# Brute-force protection: lock out IP for 15 min after 8 failed auth attempts within 5 min
_AUTH_WINDOW_SEC = 300.0
_AUTH_MAX_FAILS = 8
_AUTH_BAN_SEC = 900.0
_auth_fails: dict[str, list[float]] = defaultdict(list)
_auth_banned_until: dict[str, float] = {}
_TRUSTED_PROXIES = {"127.0.0.1", "::1", "localhost"}


def _prune_auth_state(now: float) -> None:
    if len(_auth_banned_until) > 64:
        for k in [ip for ip, until in _auth_banned_until.items() if until <= now]:
            _auth_banned_until.pop(k, None)
    if len(_auth_fails) > 64:
        for k in [ip for ip, ts_list in list(_auth_fails.items()) if not ts_list or (now - ts_list[-1] >= _AUTH_WINDOW_SEC)]:
            _auth_fails.pop(k, None)


def _client_ip(request: Request) -> str:
    peer = request.client.host if request.client else "unknown"
    if peer in _TRUSTED_PROXIES:
        cf_ip = request.headers.get("cf-connecting-ip")
        if cf_ip:
            return cf_ip.strip()[:64]
        xff = request.headers.get("x-forwarded-for")
        if xff:
            return xff.split(",")[0].strip()[:64]
    return peer[:64]


def _is_valid_bearer(authorization: str | None) -> bool:
    if not authorization or not authorization.lower().startswith("bearer "):
        return False
    supplied = authorization[7:].strip()
    return pairing.authorized(supplied)

def _is_sensitive_file(resolved: Path, home: Path) -> bool:
    return is_sensitive_path(resolved, home)


@asynccontextmanager
async def lifespan(_app: FastAPI):
    db.init_db()
    load_config()
    UPLOADS_DIR.mkdir(parents=True, exist_ok=True)
    async def cleanup():
        while True:
            try:
                await asyncio.to_thread(db.expire_temporary, set(agy_runner.active_chat_ids()))
                await asyncio.to_thread(_expire_uploads)
            except Exception as exc:
                logger.warning("Temporary chat cleanup failed: %s", exc)
            await asyncio.sleep(60)
    janitor = asyncio.create_task(cleanup())
    try:
        progress_server = await asyncio.start_unix_server(transfers.monitor, transfers.ADDRESS)
    except OSError:
        progress_server = None
        logger.warning("Laptop download progress unavailable")
    codex_runner._warming_enabled = True
    sched.start_scheduler()
    local_service.manager.start_watchdog()
    logger.info("SkyBridge ready.")
    yield
    if progress_server:
        progress_server.close()
        await progress_server.wait_closed()
    janitor.cancel()
    sched.stop_scheduler()
    await codex_runner.close_standby()
    await local_mcp.mcp_pool.close_all()
    await local_service.manager.shutdown()


# Disable public Swagger/OpenAPI docs so external scanners see zero API surface
app = FastAPI(
    title="rjnish",
    version="1.3.0",
    lifespan=lifespan,
    docs_url=None,
    redoc_url=None,
    openapi_url=None,
)


import pairing
from config import AGY_BIN, DEFAULT_WORKSPACE
app.include_router(pairing.router)

@app.middleware("http")
async def security_headers_middleware(request: Request, call_next):
    response = await call_next(request)
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["X-Frame-Options"] = "DENY"
    response.headers["Referrer-Policy"] = "no-referrer"
    response.headers["X-Robots-Tag"] = "noindex, nofollow"
    if request.url.path.startswith("/api/"):
        response.headers["Cache-Control"] = "no-store"
    # Fast GZip compression ONLY for JSON API responses (never buffers SSE streams or binary files!)
    ctype = response.headers.get("content-type", "")
    accept_enc = request.headers.get("accept-encoding", "")
    if (
        "gzip" in accept_enc
        and "application/json" in ctype
        and "content-encoding" not in response.headers
    ):
        body = b"".join([chunk async for chunk in response.body_iterator])
        if len(body) >= 512:
            compressed = await asyncio.to_thread(gzip.compress, body, compresslevel=3)
            headers = dict(response.headers)
            headers["content-encoding"] = "gzip"
            headers["content-length"] = str(len(compressed))
            headers["vary"] = "Accept-Encoding"
            return Response(content=compressed, status_code=response.status_code, headers=headers, media_type="application/json")
        headers = dict(response.headers)
        headers["content-length"] = str(len(body))
        return Response(content=body, status_code=response.status_code, headers=headers, media_type="application/json")
    return response


def require_auth(
    request: Request,
    authorization: str | None = Header(default=None),
) -> None:
    ip = _client_ip(request)
    now = time.monotonic()
    _prune_auth_state(now)

    ban_until = _auth_banned_until.get(ip, 0.0)
    if ban_until > now:
        raise HTTPException(status_code=429, detail="Too many failed attempts. Try again later.")

    if _is_valid_bearer(authorization):
        _auth_fails.pop(ip, None)
        return

    fails = [ts for ts in _auth_fails[ip] if now - ts < _AUTH_WINDOW_SEC]
    fails.append(now)
    _auth_fails[ip] = fails
    logger.warning("Rejected unauthorized request from %s (%s) [%d/%d]", ip, request.url.path, len(fails), _AUTH_MAX_FAILS)
    write_audit("AUTH_FAIL", ip, f"path={request.url.path} count={len(fails)}/{_AUTH_MAX_FAILS}")
    if len(fails) >= _AUTH_MAX_FAILS:
        _auth_banned_until[ip] = now + _AUTH_BAN_SEC
        _auth_fails.pop(ip, None)
        logger.warning("Temporarily locked out IP %s for %ds", ip, int(_AUTH_BAN_SEC))
        write_audit("AUTH_BAN", ip, f"locked_for={int(_AUTH_BAN_SEC)}s")
        raise HTTPException(status_code=429, detail="Too many failed attempts. Locked out temporarily.")
    raise HTTPException(status_code=401, detail="Unauthorized")


# --- Request Models ---

class BotCreate(BaseModel):
    name: str = Field(..., min_length=1, max_length=60)
    role: str = Field(default="", max_length=120)
    avatar: str = Field(default="⚡", max_length=8)
    accent_color: str = Field(default="#D6684E", max_length=16)
    system_prompt: str = Field(default="")
    model: str = Field(default="")
    workspace: str = Field(default="")
    skills: list[str] = Field(default_factory=list)


class BotUpdate(BaseModel):
    name: str | None = None
    role: str | None = None
    avatar: str | None = None
    accent_color: str | None = None
    system_prompt: str | None = None
    model: str | None = None
    workspace: str | None = None
    skills: list[str] | None = None


class ChatCreate(BaseModel):
    bot_id: str = Field(default="main")
    title: str = Field(default="New Chat", max_length=100)
    model: str = Field(default="")
    workspace: str = Field(default="")
    use_worktree: bool = Field(default=False)


class ChatUpdate(BaseModel):
    effort: str | None = None
    fast: bool | None = None
    title: str | None = None
    model: str | None = None
    starred: bool | None = None
    workspace: str | None = None
    swarm: dict[str, Any] | None = None


class AgentTalkRequest(BaseModel):
    source_chat_id: str = Field(default="")
    target_chat_id: str = Field(default="")
    target_model: str = Field(default="")
    target_effort: str = Field(default="")
    target_fast: bool = False
    target_role: str = Field(default="")
    prompt: str = Field(..., min_length=1)
    post_to_target: bool = False
    post_to_source: bool = False
    depth: int = Field(default=0, ge=0, le=5)


class ChatRequest(BaseModel):
    retry_id: str | None = None
    message: str = Field(..., min_length=1)
    model: str | None = None


class ReactionUpdate(BaseModel):
    reaction: str = Field(default="", max_length=16)


class DefaultModelUpdate(BaseModel):
    model: str = Field(default="")


class CursorCapUpdate(BaseModel):
    enabled: bool | None = None
    max_turns: int | None = Field(default=None, ge=0, le=100000)
    max_tokens: int | None = Field(default=None, ge=0, le=1000000000)
    period: str | None = None


class LocalSettingsUpdate(BaseModel):
    enabled: bool | None = None
    threads: int | None = Field(default=None, ge=1, le=16)
    ctx_size: int | None = Field(default=None, ge=1024, le=8192)
    max_ctx_size: int | None = Field(default=None, ge=1024, le=8192)
    idle_unload_seconds: int | None = Field(default=None, ge=0, le=86400)
    privacy_mode: str | None = None
    auto_escalate_cloud: bool | None = None
    preferred_cloud_model: str | None = None


class MemoryCreate(BaseModel):
    chat_id: str
    content: str = Field(..., min_length=1, max_length=500)
    scope: str = Field(default="bot")


class RoutineCreate(BaseModel):
    bot_id: str
    name: str = Field(..., min_length=1, max_length=80)
    prompt: str = Field(..., min_length=1)
    cron: str = Field(..., min_length=5, max_length=64)
    timezone: str | None = None
    enabled: bool = True


class RoutineUpdate(BaseModel):
    name: str | None = None
    prompt: str | None = None
    cron: str | None = None
    timezone: str | None = None
    enabled: bool | None = None


def _read_battery() -> tuple[int | None, bool]:
    ps = Path("/sys/class/power_supply")
    if not ps.is_dir():
        return None, False
    for bat in sorted(ps.glob("BAT*")):
        cap_file = bat / "capacity"
        stat_file = bat / "status"
        try:
            if cap_file.is_file():
                pct = int(cap_file.read_text().strip())
                status = stat_file.read_text().strip().lower() if stat_file.is_file() else ""
                charging = status in ("charging", "full", "not charging")
                return max(0, min(100, pct)), charging
        except Exception:
            continue
    return None, False


# --- Health (minimal publicly; full metadata only when Bearer-authenticated) ---

@app.get("/health")
async def health(
    request: Request,
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    if not authorization:
        return {"status": "ok"}
    # Enforce rate limiting, lockout, and audit logging whenever credentials are presented
    require_auth(request, authorization)
    cfg = load_config()
    bat_pct, bat_charging = _read_battery()
    agy_ver = await asyncio.to_thread(get_agy_version, cfg.get("agy_bin", AGY_BIN))
    local_st = await local_service.manager.status()
    return {
        "status": "ok",
        "engine": "antigravity-local",
        "hostname": cfg.get("hostname", "linux"),
        "agy_version": agy_ver,
        "active_bots": agy_runner.active_bot_ids(),
        "active_chats": agy_runner.active_chat_ids(),
        "battery_pct": bat_pct,
        "battery_charging": bat_charging,
        "local_llm": {
            "available": local_st["available"],
            "running": local_st["running"],
            "state": local_st["state"],
            "model_id": local_st["model_id"],
            "model_label": local_st["model_label"],
            "server_ram_mb": local_st["server_ram_mb"],
            "privacy_mode": local_st["privacy_mode"],
        },
    }


# --- Models & Skills ---

@app.get("/api/models", dependencies=[Depends(require_auth)])
async def api_models(refresh: bool = False) -> dict[str, Any]:
    env = await asyncio.to_thread(agy_runner._live_desktop_env)
    existing, codex_models, cursor_models, local_models = await asyncio.gather(
        asyncio.to_thread(agy_runner.list_available_models, refresh),
        codex_runner.get_metadata("models", env, refresh),
        cursor_runner.get_metadata("models", env, refresh),
        local_runner.get_model_catalog(),
    )
    merged = [m for m in local_models if m.get("available") and local_models[0].get("available")]
    seen = {m["id"] for m in merged}
    for m in list(existing["models"]) + codex_models + cursor_models:
        if m["id"] not in seen:
            merged.append(m)
            seen.add(m["id"])
    available = {m["id"] for m in merged}
    detected = existing.get("default_model") or ""
    if detected not in available:
        detected = next((m["id"] for m in existing["models"] + codex_models + cursor_models + merged), "")
    os.environ["SKY_DETECTED_MODEL"] = detected
    return {**existing, "models": merged, "default_model": detected}


@app.get("/api/usage", dependencies=[Depends(require_auth)])
async def api_usage(refresh: bool = False) -> dict[str, Any]:
    env = await asyncio.to_thread(agy_runner._live_desktop_env)
    cfg = load_config()
    tz_name = cfg.get("timezone") or "UTC"
    existing, codex_quotas, cursor_quotas = await asyncio.gather(
        asyncio.to_thread(agy_runner.get_usage_quota, refresh),
        codex_runner.get_metadata("quota", env, refresh, tz_name),
        cursor_runner.get_metadata("quota", env, refresh, tz_name),
    )
    cap_status = cursor_runner.get_cap_status(cfg, env)
    cap_rows = cursor_runner.cap_quota_rows(cfg, env)
    return {
        **existing,
        "quotas": existing["quotas"] + codex_quotas + cursor_quotas + cap_rows,
        "cursor_cap": cap_status,
    }


@app.get("/api/cursor/cap", dependencies=[Depends(require_auth)])
async def api_get_cursor_cap() -> dict[str, Any]:
    env = await asyncio.to_thread(agy_runner._live_desktop_env)
    return {"cap": cursor_runner.get_cap_status(load_config(), env)}


@app.post("/api/cursor/cap", dependencies=[Depends(require_auth)])
async def api_set_cursor_cap(request: Request, body: CursorCapUpdate) -> dict[str, Any]:
    patch = body.model_dump(exclude_none=True)
    if "period" in patch:
        p = str(patch["period"]).strip().lower()
        if p not in ("daily", "monthly"):
            raise HTTPException(status_code=400, detail="Period must be 'daily' or 'monthly'")
        patch["period"] = p
    env = await asyncio.to_thread(agy_runner._live_desktop_env)
    cap = cursor_runner.save_cap_config(patch, env)
    write_audit("CURSOR_CAP", _client_ip(request), f"enabled={cap['enabled']} turns={cap['max_turns']} tokens={cap['max_tokens']} period={cap['period']}")
    return {"cap": cap}


@app.post("/api/models/default", dependencies=[Depends(require_auth)])
async def api_set_default_model(body: DefaultModelUpdate) -> dict[str, Any]:
    cfg = load_config()
    cfg["default_model"] = body.model.strip()
    save_config(cfg)
    return {"default_model": cfg["default_model"]}


@app.get("/api/skills", dependencies=[Depends(require_auth)])
async def api_skills() -> dict[str, Any]:
    return {"skills": await asyncio.to_thread(discover_local_skills)}


@app.get("/api/projects", dependencies=[Depends(require_auth)])
async def api_projects() -> dict[str, Any]:
    return {"projects": await asyncio.to_thread(agy_runner.discover_projects)}


# --- Local Qwen3.5 4B Service & Settings ---

@app.get("/api/local/status", dependencies=[Depends(require_auth)])
async def api_local_status() -> dict[str, Any]:
    return {"local": await local_service.manager.status()}


@app.get("/api/local/settings", dependencies=[Depends(require_auth)])
async def api_local_settings_get() -> dict[str, Any]:
    return {"settings": local_service.get_local_settings()}


@app.post("/api/local/settings", dependencies=[Depends(require_auth)])
async def api_local_settings_set(request: Request, body: LocalSettingsUpdate) -> dict[str, Any]:
    patch = body.model_dump(exclude_none=True)
    if "privacy_mode" in patch and patch["privacy_mode"] not in ("local_first", "strict_local", "ask_before_cloud"):
        raise HTTPException(status_code=400, detail="privacy_mode must be local_first, strict_local, or ask_before_cloud")
    saved = local_service.save_local_settings(patch)
    write_audit("LOCAL_SETTINGS", _client_ip(request), f"privacy={saved['privacy_mode']} idle={saved['idle_unload_seconds']}s enabled={saved['enabled']}")
    return {"settings": saved, "local": await local_service.manager.status()}


@app.post("/api/local/warmup", dependencies=[Depends(require_auth)])
async def api_local_warmup() -> dict[str, Any]:
    try:
        res = await local_service.manager.warmup(local_runner._CATEGORY_ROUTER_PREFIX + "hello")
        return {"ok": True, "local": res}
    except local_service.LocalServiceError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc


@app.post("/api/local/unload", dependencies=[Depends(require_auth)])
async def api_local_unload() -> dict[str, Any]:
    res = await local_service.manager.unload()
    return {"ok": True, "local": res}


@app.get("/api/local/tools", dependencies=[Depends(require_auth)])
async def api_local_tools() -> dict[str, Any]:
    return {
        "clis": await asyncio.to_thread(local_tools.discover_available_clis),
        "mcp_servers": local_mcp.mcp_pool.available_servers(),
        "skills": await asyncio.to_thread(local_skills.discover_all_skills),
    }


# --- Files & Uploads ---

def _format_size(num_bytes: int) -> str:
    size = float(max(0, num_bytes))
    for unit in ("B", "KB", "MB", "GB"):
        if size < 1024.0 or unit == "GB":
            return f"{int(size)} {unit}" if unit == "B" else f"{size:.1f} {unit}"
        size /= 1024.0
    return f"{num_bytes} B"


def _resolve_safe_home_path(
    request: Request,
    path: str,
    allow_dir: bool = False,
    search_fallback: bool = False,
) -> Path:
    cleaned = path.strip()
    if cleaned.startswith("file://"):
        cleaned = cleaned[len("file://"):]
    cleaned = cleaned.split("#", 1)[0].split("?", 1)[0]
    if "\x00" in cleaned:
        raise HTTPException(status_code=400, detail="Invalid path")
    p = Path(cleaned).expanduser()
    if not p.is_absolute():
        base = Path(load_config().get("default_workspace", DEFAULT_WORKSPACE))
        p = base / p

    home = Path.home().resolve()
    resolved: Path | None = None
    try:
        resolved = p.resolve(strict=True)
    except FileNotFoundError:
        fname = p.name
        if fname and (search_fallback or not allow_dir):
            fallback_dirs = [
                p.parent / "Videos",
                p.parent / "Images",
                p.parent / "Documents",
                p.parent / "Archives",
                p.parent / "Audio",
                p.parent / "Music",
                home / "Downloads" / "Videos",
                home / "Downloads" / "Images",
                home / "Downloads" / "Documents",
                home / "Downloads" / "Archives",
                home / "Downloads" / "Audio",
                home / "Downloads",
                home / "Pictures",
                home / "Videos",
                home / "Documents" / "System" / "neon-reels" / "thumbnails",
            ]
            for d in fallback_dirs:
                cand = d / fname
                try:
                    if cand.is_file():
                        resolved = cand.resolve(strict=True)
                        break
                except (OSError, RuntimeError):
                    continue
    except (OSError, ValueError, RuntimeError) as exc:
        raise HTTPException(status_code=400, detail="Invalid or unreadable path") from exc

    if resolved is None:
        raise HTTPException(status_code=404, detail="File or folder not found")

    try:
        resolved.relative_to(home)
    except ValueError:
        raise HTTPException(status_code=403, detail="Access restricted to user home directory")

    if _is_sensitive_file(resolved, home):
        write_audit("FILE_BLOCKED", _client_ip(request), f"path={resolved}")
        raise HTTPException(status_code=403, detail="Access to credential/system secret files is blocked")

    return resolved


def _validate_workspace_dir(ws_raw: str) -> Path:
    cleaned = (ws_raw or "").strip()
    if "\x00" in cleaned:
        raise HTTPException(status_code=400, detail="Invalid workspace path")
    try:
        resolved_ws = Path(cleaned).expanduser().resolve()
    except (OSError, ValueError, RuntimeError) as exc:
        raise HTTPException(status_code=400, detail="Invalid workspace path") from exc
    home = Path.home().resolve()
    try:
        resolved_ws.relative_to(home)
    except ValueError as exc:
        raise HTTPException(status_code=403, detail="Workspace must be inside home directory") from exc
    if _is_sensitive_file(resolved_ws, home):
        raise HTTPException(status_code=403, detail="Workspace path is restricted")
    if not resolved_ws.is_dir():
        raise HTTPException(status_code=400, detail="Workspace folder does not exist")
    return resolved_ws


@app.get("/api/files/meta", dependencies=[Depends(require_auth)])
async def api_file_meta(request: Request, path: str = Query(..., min_length=1)) -> dict[str, Any]:
    resolved = _resolve_safe_home_path(request, path, allow_dir=True)
    is_dir = resolved.is_dir()
    size = 0 if is_dir else resolved.stat().st_size
    ext = "" if is_dir else resolved.suffix.lstrip(".").lower()
    return {
        "path": str(resolved),
        "name": resolved.name or str(resolved),
        "is_dir": is_dir,
        "size": size,
        "size_human": "" if is_dir else _format_size(size),
        "ext": ext,
    }


@app.get("/api/files/list", dependencies=[Depends(require_auth)])
async def api_list_dir(request: Request, path: str = Query(..., min_length=1)) -> dict[str, Any]:
    resolved = _resolve_safe_home_path(request, path, allow_dir=True)
    if not resolved.is_dir():
        raise HTTPException(status_code=400, detail="Path is not a directory")

    home = Path.home().resolve()
    entries: list[dict[str, Any]] = []
    try:
        children = list(resolved.iterdir())
    except PermissionError as exc:
        raise HTTPException(status_code=403, detail="Permission denied") from exc

    for child in children:
        if child.name.startswith("."):
            continue
        try:
            c_res = child.resolve(strict=True)
            if _is_sensitive_file(c_res, home):
                continue
            st = c_res.stat()
            is_dir = c_res.is_dir()
            entries.append({
                "name": child.name,
                "path": str(c_res),
                "is_dir": is_dir,
                "size": 0 if is_dir else st.st_size,
                "size_human": "" if is_dir else _format_size(st.st_size),
                "ext": "" if is_dir else child.suffix.lstrip(".").lower(),
                "mtime": int(st.st_mtime),
            })
        except OSError:
            continue

    entries.sort(key=lambda e: (not e["is_dir"], e["name"].lower()))
    parent_path = str(resolved.parent) if resolved != home else ""
    write_audit("DIR_LIST", _client_ip(request), f"dir={resolved.name} items={len(entries)}")
    return {
        "path": str(resolved),
        "name": resolved.name or str(resolved),
        "parent": parent_path,
        "is_dir": True,
        "count": len(entries),
        "entries": entries[:200],
    }


@app.get("/api/files", dependencies=[Depends(require_auth)])
async def api_get_file(request: Request, path: str = Query(..., min_length=1)):
    resolved = _resolve_safe_home_path(request, path, allow_dir=True, search_fallback=True)

    if resolved.is_dir():
        raise HTTPException(status_code=422, detail="IS_DIRECTORY")

    if not resolved.is_file():
        raise HTTPException(status_code=400, detail="Path is not a file")

    write_audit("FILE_DOWNLOAD", _client_ip(request), f"file={resolved.name}")

    media_type, _ = mimetypes.guess_type(str(resolved))
    if not media_type:
        ext_low = resolved.suffix.lower()
        if ext_low == ".heic":
            media_type = "image/heic"
        elif ext_low == ".heif":
            media_type = "image/heif"
        elif ext_low == ".avif":
            media_type = "image/avif"
    return FileResponse(
        path=str(resolved),
        media_type=media_type or "application/octet-stream",
        filename=resolved.name,
        content_disposition_type="inline",
    )


def _expire_uploads():
    for path in (UPLOADS_DIR / "incomplete").glob("*.part"):
        if path.stat().st_mtime < time.time() - 86400:
            path.unlink(missing_ok=True)


# A retried request tells the client the committed offset, even after a lost final response.
_upload_locks = [asyncio.Lock() for _ in range(32)]


def _append_chunk(key, name, offset, total, chunk):
    partial = UPLOADS_DIR / "incomplete"
    partial.mkdir(parents=True, exist_ok=True)
    safe = re.sub(r"[^A-Za-z0-9._-]+", "_", Path(name).name).strip("._")[-120:] or "upload.bin"
    final = UPLOADS_DIR / f"{key}_{safe}"
    part = partial / f"{key}_{total}_{safe}.part"
    if final.exists():
        if final.stat().st_size != total:
            raise HTTPException(409, "Upload size changed")
    else:
        current = part.stat().st_size if part.exists() else 0
        if current == offset:
            with part.open("ab") as out:
                out.write(chunk)
            current += len(chunk)
        if current < total:
            return {"offset": current}
        part.replace(final)
    return {"offset": total, "size": total, "path": str(final), "name": name,
            "mime": mimetypes.guess_type(safe)[0] or "application/octet-stream"}


@app.post("/api/upload/chunk", dependencies=[Depends(require_auth)])
async def upload_chunk(request: Request, key: str, offset: int, total: int, file: UploadFile = File(...)):
    if not re.fullmatch("[a-f0-9]{32}", key) or not 0 <= offset < total <= MAX_UPLOAD_BYTES:
        raise HTTPException(400, "Invalid upload range")
    limit = min(total - offset, 4 * 1024 * 1024)
    chunk = await file.read(limit + 1)
    if not 0 < len(chunk) <= limit:
        raise HTTPException(413, "Invalid chunk length")
    async with _upload_locks[int(key[:2], 16) % len(_upload_locks)]:
        result = await asyncio.to_thread(_append_chunk, key, file.filename or "upload.bin", offset, total, chunk)
    if "path" in result:
        write_audit("FILE_UPLOAD", _client_ip(request), f"bytes={total}")
    return result


@app.post("/api/upload", dependencies=[Depends(require_auth)])
async def api_upload_file(request: Request, file: UploadFile = File(...)) -> dict[str, Any]:
    UPLOADS_DIR.mkdir(parents=True, exist_ok=True)
    orig_name = Path(file.filename or "upload.bin").name
    safe_raw = re.sub(r"[^A-Za-z0-9._-]+", "_", orig_name).strip("._") or "upload.bin"
    if len(safe_raw) > 120:
        stem, ext = os.path.splitext(safe_raw)
        safe_raw = stem[: max(1, 120 - len(ext))] + ext[:20]
    dest = UPLOADS_DIR / f"{int(time.time())}_{uuid.uuid4().hex[:6]}_{safe_raw}"
    total_bytes = 0
    try:
        with dest.open("wb") as out:
            while True:
                chunk = await file.read(1024 * 1024)
                if not chunk:
                    break
                total_bytes += len(chunk)
                if total_bytes > MAX_UPLOAD_BYTES:
                    raise HTTPException(status_code=413, detail="Upload exceeds 150 MB limit")
                await asyncio.to_thread(out.write, chunk)
    except (Exception, asyncio.CancelledError):
        try:
            dest.unlink(missing_ok=True)
        except OSError:
            pass
        raise
    write_audit("FILE_UPLOAD", _client_ip(request), f"name={orig_name} bytes={total_bytes}")
    mime, _ = mimetypes.guess_type(str(dest))
    return {
        "name": orig_name,
        "path": str(dest),
        "size": total_bytes,
        "mime": mime or file.content_type or "application/octet-stream",
    }


@app.get("/api/activity", dependencies=[Depends(require_auth)])
async def activity():
    jobs = []
    for cid in agy_runner.active_chat_ids():
        job = agy_runner.get_active_job(cid)
        if job:
            step = next((v for v in reversed(job.steps) if not v.startswith("Update: ")), "")
            jobs.append({"id": cid, "job": job.job_id, "step": step[:160], "helpers": dict(job.helpers)})
    return {"jobs": jobs, "downloads": transfers.snapshot()}


@app.post("/api/downloads/{key}/cancel", dependencies=[Depends(require_auth)])
async def cancel_download(key: str):
    return {"cancelled": await transfers.cancel(key)}


@app.get("/api/downloads", dependencies=[Depends(require_auth)])
def recent_downloads():
    # Only explicit assistant attachments from retained chats. No filesystem crawl.
    with db.get_conn() as conn:
        rows = conn.execute("""
            SELECT substr(m.content,1,65536) AS text, c.title FROM messages m
            JOIN chats c ON m.chat_id=c.id
            WHERE m.role='assistant' AND c.expires=0
            ORDER BY m.rowid DESC LIMIT 160
        """).fetchall()
    files = {}
    home = Path.home().resolve()
    pattern = re.compile(r'\]\((?:file://)?(/home/[^\s)]+)\)')
    for row in rows:
        for path in pattern.findall(row["text"]):
            if path in files:
                continue
            try:
                target = Path(path).resolve(strict=True)
                if not target.is_relative_to(home) or _is_sensitive_file(target, home) or not target.is_file():
                    continue
                files[path] = {"source": path, "size": target.stat().st_size, "chat": row["title"]}
            except (ValueError, RuntimeError, OSError):
                continue
            if len(files) >= 80:
                return {"files": list(files.values())}
    return {"files": list(files.values())}


# --- Chats (Multi-Chat + Recents) ---

@app.get("/api/chats", dependencies=[Depends(require_auth)])
async def api_list_chats(bot_id: str | None = None, limit: int = 80) -> dict[str, Any]:
    db.prune_duplicate_empty_chats(bot_id=bot_id, exclude_ids=set(agy_runner.active_chat_ids()))
    chats = await asyncio.to_thread(db.list_chats, bot_id=bot_id, limit=limit, preview=True)
    for c in chats:
        c["is_running"] = agy_runner.is_chat_running(c["id"])
        job = agy_runner.get_active_job(c["id"])
        c["live_started_at"] = job.started_at if job else 0
        c["live_step"] = next((step for step in reversed(job.steps) if not step.startswith("Update: ")), "") if job else ""
        c["queued_count"] = len(agy_runner.get_queued_messages(c["id"]))
        c["swarm"] = swarm_runner.normalize_swarm_config(c.get("swarm"))
    return {"chats": chats}


@app.get("/api/chats/search", dependencies=[Depends(require_auth)])
async def api_search_chats(q: str = "", limit: int = 20) -> dict[str, Any]:
    query = (q or "").strip().lower()
    chats = db.list_chats(limit=120)
    if query:
        chats = [
            c for c in chats
            if query in (c.get("title") or "").lower()
            or query in (c.get("last_message") or "").lower()
            or query in (c.get("workspace") or "").lower()
        ]
    return {
        "chats": [
            {
                "id": c["id"],
                "title": c.get("title") or "New Chat",
                "model": c.get("model") or "",
                "workspace": c.get("workspace") or "",
                "message_count": c.get("message_count", 0),
                "updated_at": c.get("updated_at") or "",
                "last_message": (c.get("last_message") or "")[:160],
            }
            for c in chats[: max(1, min(limit, 50))]
        ]
    }


@app.get("/api/chats/{chat_id}/context", dependencies=[Depends(require_auth)])
async def api_chat_context(chat_id: str, limit: int = 20) -> dict[str, Any]:
    chat = db.get_chat(chat_id)
    if not chat:
        raise HTTPException(status_code=404, detail="Chat not found")
    msgs = db.list_messages(chat["bot_id"], limit=max(1, min(limit, 60)), chat_id=chat_id)
    mems = db.list_memories(chat["bot_id"])
    return {
        "chat": {
            "id": chat["id"],
            "title": chat.get("title") or "",
            "model": chat.get("model") or "",
            "effort": chat.get("effort") or "",
            "workspace": chat.get("workspace") or "",
            "swarm": swarm_runner.normalize_swarm_config(chat.get("swarm")),
        },
        "memories": [m["content"] for m in mems[:12]],
        "messages": [
            {
                "id": m["id"],
                "role": m["role"],
                "model_used": m.get("model_used") or "",
                "content": m["content"],
                "created_at": m["created_at"],
            }
            for m in msgs
        ],
    }


@app.post("/api/agent-talk", dependencies=[Depends(require_auth)])
async def api_agent_talk(request: Request, body: AgentTalkRequest) -> dict[str, Any]:
    write_audit(
        "AGENT_TALK",
        _client_ip(request),
        f"src={body.source_chat_id or '-'} tgt={body.target_chat_id or '-'} model={body.target_model or 'auto'} depth={body.depth}",
    )
    res = await swarm_runner.cross_thread_agent_talk(
        source_chat_id=body.source_chat_id,
        target_chat_id=body.target_chat_id,
        target_model=body.target_model,
        target_effort=body.target_effort,
        target_fast=body.target_fast,
        target_role=body.target_role,
        prompt=body.prompt,
        post_to_target=body.post_to_target,
        post_to_source=body.post_to_source,
        depth=body.depth,
        agy_runner_mod=agy_runner,
    )
    if not res.get("ok") and "hop limit" in (res.get("error") or "").lower():
        raise HTTPException(status_code=429, detail=res["error"])
    return res


@app.post("/api/chats", dependencies=[Depends(require_auth)])
async def api_create_chat(body: ChatCreate) -> dict[str, Any]:
    if not db.get_bot(body.bot_id):
        raise HTTPException(status_code=404, detail="Bot not found")

    ws = body.workspace.strip()
    wt_path = ""
    git_branch = ""
    if ws:
        resolved_ws = _validate_workspace_dir(ws)
        ws = str(resolved_ws)
        if body.use_worktree:
            try:
                wt_path, git_branch = await asyncio.to_thread(
                    agy_runner.create_git_worktree,
                    ws,
                    body.title if body.title != "New Chat" else resolved_ws.name,
                )
            except Exception as exc:
                raise HTTPException(status_code=400, detail=f"Could not create git worktree: {exc}") from exc
        else:
            _, git_branch, _ = await asyncio.to_thread(agy_runner._git_info, resolved_ws)

    # Reuse an existing empty chat for this bot+workspace ONLY when model/title match and not creating a fresh worktree
    if not body.use_worktree:
        existing = db.list_chats(bot_id=body.bot_id, limit=30)
        for c in existing:
            if (
                c.get("message_count", 0) == 0
                and not c.get("expires")
                and not c.get("starred")
                and (c.get("workspace") or "") == ws
                and not (c.get("worktree_path") or "")
                and (c.get("model") or "") == (body.model or "")
                and (body.title in ("", "New Chat") or c.get("title") == body.title)
                and not agy_runner.is_chat_running(c["id"])
            ):
                c["is_running"] = False
                c["queued_count"] = 0
                return {"chat": c}

    chat = db.create_chat(
        bot_id=body.bot_id,
        title=body.title,
        model=body.model,
        workspace=ws,
        worktree_path=wt_path,
        git_branch=git_branch,
    )
    chat["is_running"] = False
    chat["queued_count"] = 0
    chat["swarm"] = swarm_runner.normalize_swarm_config(chat.get("swarm"))
    return {"chat": chat}


@app.patch("/api/chats/{chat_id}", dependencies=[Depends(require_auth)])
async def api_update_chat(chat_id: str, body: ChatUpdate) -> dict[str, Any]:
    patch = body.model_dump(exclude_none=True)
    current = db.get_chat(chat_id)
    if not current:
        raise HTTPException(404, "Chat not found")
    if "model" in patch or "effort" in patch or "fast" in patch:
        model = patch.get("model", current["model"])
        if model != current["model"]:
            patch.setdefault("effort", "")
            patch.setdefault("fast", False)
        if patch.get("effort") or patch.get("fast"):
            bot = db.get_bot(current["bot_id"]) or {}
            effective_model = model or bot.get("model") or resolve_default_model()
            env = await asyncio.to_thread(agy_runner._live_desktop_env)
            catalog = await codex_runner.get_metadata("models", env)
            selected = next((m for m in catalog if m["id"] == effective_model), None)
            if not selected or (patch.get("effort") and patch["effort"] not in selected["efforts"]) or (patch.get("fast") and not selected["fast_tier"]):
                raise HTTPException(422, "Unsupported Codex settings. Refresh models.")
    if "title" in patch and patch["title"]:
        patch["title_locked"] = 1
    if "swarm" in patch:
        norm_swarm = swarm_runner.normalize_swarm_config(patch.pop("swarm"))
        patch["swarm_json"] = json.dumps(norm_swarm, ensure_ascii=False)
    if "workspace" in patch:
        old_wt = current.get("worktree_path") or ""
        if patch["workspace"].strip():
            resolved_ws = _validate_workspace_dir(patch["workspace"])
            patch["workspace"] = str(resolved_ws)
            _, branch, _ = await asyncio.to_thread(agy_runner._git_info, resolved_ws)
            patch["git_branch"] = branch
        else:
            patch["workspace"] = ""
            patch["git_branch"] = ""
        if old_wt:
            patch["worktree_path"] = ""
            await asyncio.to_thread(agy_runner.remove_git_worktree, current.get("workspace") or "", old_wt)
        patch["memory_dirty"] = 1
    chat = db.update_chat(chat_id, patch)
    if not chat:
        raise HTTPException(status_code=404, detail="Chat not found")
    chat["is_running"] = agy_runner.is_chat_running(chat_id)
    chat["queued_count"] = len(agy_runner.get_queued_messages(chat_id))
    chat["swarm"] = swarm_runner.normalize_swarm_config(chat.get("swarm"))
    return {"chat": chat}


@app.delete("/api/chats/{chat_id}", dependencies=[Depends(require_auth)])
async def api_delete_chat(chat_id: str) -> dict[str, Any]:
    existing = db.get_chat(chat_id)
    agy_runner.clear_queue(chat_id)
    await agy_runner.cancel_chat(chat_id)
    agy_runner.cleanup_chat_runtime(chat_id)
    if existing and existing.get("worktree_path"):
        await asyncio.to_thread(
            agy_runner.remove_git_worktree, existing.get("workspace") or "", existing["worktree_path"]
        )
    ok = db.delete_chat(chat_id)
    if not ok:
        raise HTTPException(status_code=404, detail="Chat not found")
    return {"deleted": True}


@app.get("/api/chats/{chat_id}/messages", dependencies=[Depends(require_auth)])
async def api_chat_messages(chat_id: str, limit: int = 120) -> dict[str, Any]:
    chat = db.get_chat(chat_id)
    if not chat:
        raise HTTPException(status_code=404, detail="Chat not found")
    return {"messages": db.list_messages(chat["bot_id"], limit=limit, chat_id=chat_id)}


@app.delete("/api/chats/{chat_id}/messages", dependencies=[Depends(require_auth)])
async def api_clear_chat_messages(chat_id: str) -> dict[str, Any]:
    chat = db.get_chat(chat_id)
    if not chat:
        raise HTTPException(status_code=404, detail="Chat not found")
    agy_runner.clear_queue(chat_id)
    await agy_runner.cancel_chat(chat_id)
    db.clear_messages(chat["bot_id"], chat_id=chat_id)
    return {"cleared": True}


@app.patch("/api/messages/{message_id}/reaction", dependencies=[Depends(require_auth)])
async def api_set_message_reaction(message_id: str, body: ReactionUpdate) -> dict[str, Any]:
    updated = db.set_message_reaction(message_id, body.reaction)
    if not updated:
        raise HTTPException(status_code=404, detail="Message not found")
    cid = updated.get("chat_id") or ""
    if body.reaction.strip():
        agy_runner.record_reaction_context(cid, updated, body.reaction.strip())
    agy_runner.publish_global_event({
        "type": "message_reaction",
        "chat_id": cid,
        "message_id": message_id,
        "reaction": updated.get("reaction", ""),
    })
    return {"message": updated}


@app.get("/api/chats/{chat_id}/active", dependencies=[Depends(require_auth)])
async def api_chat_active(chat_id: str) -> dict[str, Any]:
    if not db.get_chat(chat_id):
        raise HTTPException(status_code=404, detail="Chat not found")
    return agy_runner.active_job_snapshot(chat_id)


@app.get("/api/chats/{chat_id}/sync", dependencies=[Depends(require_auth)])
async def api_chat_sync(chat_id: str, after_id: str = "", limit: int = 120) -> dict[str, Any]:
    if not db.get_chat(chat_id):
        raise HTTPException(status_code=404, detail="Chat not found")
    incremental, messages, total_count = db.sync_chat_messages(chat_id, after_id=after_id, limit=limit)
    return {
        "incremental": incremental,
        "messages": messages,
        "total_count": total_count,
        "active": agy_runner.active_job_snapshot(chat_id),
    }


@app.get("/api/events", dependencies=[Depends(require_auth)])
async def api_global_events() -> StreamingResponse:
    async def event_gen():
        yield f"data: {json.dumps({'type': 'connected'})}\n\n"
        async for evt in agy_runner.subscribe_global_events():
            if evt.get("type") == "ping":
                yield ": ping\n\n"
            else:
                yield f"data: {json.dumps(evt, ensure_ascii=False)}\n\n"

    return StreamingResponse(
        event_gen(),
        media_type="text/event-stream",
        headers={"Cache-Control": "no-cache", "Connection": "keep-alive", "X-Accel-Buffering": "no"},
    )


@app.get("/api/chats/{chat_id}/stream", dependencies=[Depends(require_auth)])
async def api_chat_attach_stream(chat_id: str) -> StreamingResponse:
    job = agy_runner.get_active_job(chat_id)
    if not job:
        async def empty_gen():
            yield f"data: {json.dumps({'type': 'idle'})}\n\n"
        return StreamingResponse(empty_gen(), media_type="text/event-stream")

    async def event_gen():
        async for evt in agy_runner.subscribe_job(job, replay_existing=True):
            if evt.get("type") == "ping":
                yield ": ping\n\n"
            else:
                yield f"data: {json.dumps(evt, ensure_ascii=False)}\n\n"

    return StreamingResponse(
        event_gen(),
        media_type="text/event-stream",
        headers={"Cache-Control": "no-cache", "Connection": "keep-alive", "X-Accel-Buffering": "no"},
    )


@app.post("/api/chats/{chat_id}/chat", dependencies=[Depends(require_auth)])
async def api_send_chat(request: Request, chat_id: str, body: ChatRequest) -> StreamingResponse:
    chat = db.get_chat(chat_id)
    if not chat:
        raise HTTPException(status_code=404, detail="Chat not found")
    if agy_runner.is_chat_running(chat_id):
        raise HTTPException(status_code=409, detail="A task is already running in this chat. Queue or steer instead.")

    write_audit("CHAT_PROMPT", _client_ip(request), f"chat={chat_id} model={body.model or 'auto'}")
    original = None
    if body.retry_id is not None:
        original = db.retry_prompt(chat["bot_id"], chat_id, body.retry_id, body.message)
        if original is None:
            raise HTTPException(status_code=409, detail="This conversation has changed. Refresh and try again.")
    job = agy_runner.start_background_chat(chat_id, body.message, model_override=body.model,
                                           retry_prompt=original)

    async def event_gen():
        async for evt in agy_runner.subscribe_job(job, replay_existing=True):
            if evt.get("type") == "ping":
                yield ": ping\n\n"
            else:
                yield f"data: {json.dumps(evt, ensure_ascii=False)}\n\n"

    return StreamingResponse(
        event_gen(),
        media_type="text/event-stream",
        headers={"Cache-Control": "no-cache", "Connection": "keep-alive", "X-Accel-Buffering": "no"},
    )


@app.post("/api/chats/{chat_id}/cancel", dependencies=[Depends(require_auth)])
async def api_cancel_chat(chat_id: str, job_id: str = "") -> dict[str, Any]:
    job = agy_runner.get_active_job(chat_id)
    if job_id and (not job or job.job_id != job_id):
        return {"cancelled": False}
    agy_runner.clear_queue(chat_id)
    return {"cancelled": await agy_runner.cancel_chat(chat_id)}


@app.get("/api/chats/{chat_id}/queue", dependencies=[Depends(require_auth)])
async def api_get_queue(chat_id: str) -> dict[str, Any]:
    return {"queued": agy_runner.get_queued_messages(chat_id)}


@app.post("/api/chats/{chat_id}/queue", dependencies=[Depends(require_auth)])
async def api_enqueue_chat(request: Request, chat_id: str, body: ChatRequest) -> dict[str, Any]:
    if not db.get_chat(chat_id):
        raise HTTPException(status_code=404, detail="Chat not found")
    write_audit("CHAT_QUEUE", _client_ip(request), f"chat={chat_id}")
    if not agy_runner.is_chat_running(chat_id):
        agy_runner.start_background_chat(chat_id, body.message, model_override=body.model)
        return {"started_immediately": True, "queued": agy_runner.get_queued_messages(chat_id)}
    item = agy_runner.enqueue_message(chat_id, body.message, model=body.model)
    return {"started_immediately": False, "item": item, "queued": agy_runner.get_queued_messages(chat_id)}


@app.delete("/api/chats/{chat_id}/queue/{queue_id}", dependencies=[Depends(require_auth)])
async def api_remove_queue_item(chat_id: str, queue_id: str) -> dict[str, Any]:
    removed = agy_runner.remove_queued_message(chat_id, queue_id)
    return {"removed": removed, "queued": agy_runner.get_queued_messages(chat_id)}


@app.post("/api/chats/{chat_id}/steer", dependencies=[Depends(require_auth)])
async def api_steer_chat(request: Request, chat_id: str, body: ChatRequest) -> StreamingResponse:
    if not db.get_chat(chat_id):
        raise HTTPException(status_code=404, detail="Chat not found")
    write_audit("CHAT_STEER", _client_ip(request), f"chat={chat_id}")
    job = await agy_runner.steer_chat(chat_id, body.message, model_override=body.model)

    async def event_gen():
        async for evt in agy_runner.subscribe_job(job, replay_existing=True):
            if evt.get("type") == "ping":
                yield ": ping\n\n"
            else:
                yield f"data: {json.dumps(evt, ensure_ascii=False)}\n\n"

    return StreamingResponse(
        event_gen(),
        media_type="text/event-stream",
        headers={"Cache-Control": "no-cache", "Connection": "keep-alive", "X-Accel-Buffering": "no"},
    )


# --- Desktop Antigravity Conversations (100% Read-Only + Safe Continue Handoff) ---

@app.get("/api/desktop/threads", dependencies=[Depends(require_auth)])
async def api_list_desktop_threads(limit: int = 40) -> dict[str, Any]:
    return {"threads": await asyncio.to_thread(desktop_reader.list_desktop_threads, limit)}


@app.get("/api/desktop/threads/{conv_id}/messages", dependencies=[Depends(require_auth)])
async def api_get_desktop_thread(conv_id: str, limit: int = 80) -> dict[str, Any]:
    meta, messages = await asyncio.to_thread(desktop_reader.get_desktop_thread, conv_id, limit)
    if not meta:
        raise HTTPException(status_code=404, detail="Desktop conversation not found")
    return {"thread": meta, "messages": messages}


@app.post("/api/desktop/threads/{conv_id}/continue", dependencies=[Depends(require_auth)])
async def api_continue_desktop_thread(conv_id: str) -> dict[str, Any]:
    """Creates a fresh rjnish chat seeded with recent messages from the Desktop thread (never modifies Desktop files)."""
    meta, messages = await asyncio.to_thread(desktop_reader.get_desktop_thread, conv_id, 20)
    if not meta:
        raise HTTPException(status_code=404, detail="Desktop conversation not found")
    chat = db.create_chat(bot_id="main", title=meta["title"])
    for m in messages[-14:]:
        db.add_message(
            bot_id="main",
            role=m["role"],
            content=m["content"],
            steps=m.get("steps") or [],
            status="done",
            chat_id=chat["id"],
        )
    # Keep the imported Desktop title intact and locked against overwrite
    chat = db.update_chat(chat["id"], {"title": meta["title"], "title_locked": 1}) or chat
    chat["is_running"] = False
    saved_msgs = db.list_messages("main", limit=120, chat_id=chat["id"])
    return {"chat": chat, "messages": saved_msgs}


# --- Bots ---

@app.get("/api/bots", dependencies=[Depends(require_auth)])
async def api_list_bots() -> dict[str, Any]:
    bots = db.list_bots()
    for b in bots:
        b["is_running"] = agy_runner.is_bot_running(b["id"])
    return {"bots": bots}


@app.post("/api/bots", dependencies=[Depends(require_auth)])
async def api_create_bot(body: BotCreate) -> dict[str, Any]:
    cfg = load_config()
    ws = body.workspace.strip()
    if ws:
        ws = str(_validate_workspace_dir(ws))
    else:
        ws = cfg.get("default_workspace", "")
    bot = db.create_bot(
        name=body.name,
        role=body.role,
        avatar=body.avatar,
        accent_color=body.accent_color,
        system_prompt=body.system_prompt,
        model=body.model,
        workspace=ws,
        skills=body.skills,
    )
    chat = db.create_chat(bot_id=bot["id"], title=bot["name"], model=bot["model"])
    return {"bot": bot, "chat": chat}


@app.patch("/api/bots/{bot_id}", dependencies=[Depends(require_auth)])
async def api_update_bot(bot_id: str, body: BotUpdate) -> dict[str, Any]:
    patch = body.model_dump(exclude_none=True)
    if "workspace" in patch and patch["workspace"].strip():
        patch["workspace"] = str(_validate_workspace_dir(patch["workspace"]))
    bot = db.update_bot(bot_id, patch)
    if not bot:
        raise HTTPException(status_code=404, detail="Bot not found")
    return {"bot": bot}


@app.delete("/api/bots/{bot_id}", dependencies=[Depends(require_auth)])
async def api_delete_bot(bot_id: str) -> dict[str, Any]:
    if bot_id == "main":
        raise HTTPException(status_code=400, detail="Cannot delete main assistant")
    bot_chats = db.list_chats(bot_id=bot_id, limit=500)
    await agy_runner.cancel_bot(bot_id)
    for c in bot_chats:
        agy_runner.clear_queue(c["id"])
        agy_runner.cleanup_chat_runtime(c["id"])
        if c.get("worktree_path"):
            await asyncio.to_thread(
                agy_runner.remove_git_worktree, c.get("workspace") or "", c["worktree_path"]
            )
    ok = db.delete_bot(bot_id)
    if not ok:
        raise HTTPException(status_code=404, detail="Bot not found")
    sched.sync_jobs()
    return {"deleted": True}


# --- Legacy bot-scoped compatibility routes ---

@app.get("/api/bots/{bot_id}/messages", dependencies=[Depends(require_auth)])
async def api_list_messages(bot_id: str, limit: int = 80) -> dict[str, Any]:
    if not db.get_bot(bot_id):
        raise HTTPException(status_code=404, detail="Bot not found")
    chat = db.get_or_create_latest_chat(bot_id)
    return {"messages": db.list_messages(bot_id, limit=limit, chat_id=chat["id"])}


@app.get("/api/bots/{bot_id}/active", dependencies=[Depends(require_auth)])
async def api_active_bot_job(bot_id: str) -> dict[str, Any]:
    if not db.get_bot(bot_id):
        raise HTTPException(status_code=404, detail="Bot not found")
    chat = db.get_or_create_latest_chat(bot_id)
    return agy_runner.active_job_snapshot(chat["id"])


# --- Memories ---

def memory_access(chat_id: str, bot_id: str | None = None, check=True):
    c = db.get_chat(chat_id)
    if not c or bot_id and c["bot_id"] != bot_id:
        raise HTTPException(404, "Chat not found")
    model = c["model"] or (db.get_bot(c["bot_id"]) or {}).get("model") or resolve_default_model()
    allowed = not c["expires"] and model.lower().startswith(("gemini-", "gemini ", "codex/", "cursor/", "local/", "auto/"))
    if check and not allowed:
        raise HTTPException(403, "Memory is read-only. Select Local, Auto, Gemini, Codex, or Cursor in a regular chat.")
    return c, allowed, model


class ControlAction(BaseModel):
    action: str
    memory_id: str = ""
    content: str = Field(default="", max_length=500)


@app.post("/api/chats/{chat_id}/controls", dependencies=[Depends(require_auth)])
async def control_chat(chat_id: str, body: ControlAction):
    action = body.action
    c, allowed, model = memory_access(chat_id, check=action in ("edit", "pin", "unpin", "delete", "add"))
    if action == "temporary":
        fresh = db.create_chat(c["bot_id"], "Temporary · 24h", model)
        return {"new_chat": db.update_chat(fresh["id"], {"expires": int(time.time())+86400,
                "title_locked": 1, "fast": c["fast"], "effort": c["effort"]})}
    if action == "compact":
        if agy_runner.is_chat_running(chat_id):
            raise HTTPException(409, "Wait for the current task to finish")
        c = db.update_chat(chat_id, {"compact_next": 1, "memory_dirty": 1, "agy_conversation_id": ""})
        if not c:
            raise HTTPException(404, "Chat not found")
    elif action == "reset":
        with db.get_conn() as conn:
            conn.execute("UPDATE chats SET counter_start=COALESCE((SELECT MAX(seq) FROM token_samples WHERE chat_id=?),0) WHERE id=?", (chat_id, chat_id))
        c = db.get_chat(chat_id)
        if not c:
            raise HTTPException(404, "Chat not found")
    elif action == "add":
        if not body.content.strip():
            raise HTTPException(400, "Empty memory")
        db.add_memory(c["bot_id"], body.content)
    elif action in ("edit", "pin", "unpin", "delete"):
        with db.get_conn() as conn:
            m = conn.execute("SELECT bot_id FROM memories WHERE id=? AND bot_id IN (?, 'global')", (body.memory_id, c["bot_id"])).fetchone()
            if not m:
                raise HTTPException(404, "Memory not found")
            if action == "edit":
                if not body.content.strip():
                    raise HTTPException(400, "Empty memory")
                conn.execute("UPDATE memories SET content=? WHERE id=?", (body.content.strip(),body.memory_id))
            elif action == "delete":
                conn.execute("DELETE FROM memories WHERE id=?", (body.memory_id,))
            else:
                conn.execute("UPDATE memories SET pinned=? WHERE id=?", (int(action=="pin"),body.memory_id))
            conn.execute("UPDATE chats SET memory_dirty=1 WHERE bot_id=? OR ?='global'",(m[0],m[0]))
    elif action != "read":
        raise HTTPException(400, "Unknown control")
    return {**db.token_stats(c), "model": model, "editable": allowed, "compact": bool(c["compact_next"]),
            "expires": c["expires"], "memories": [] if c["expires"] else db.list_memories(c["bot_id"])}


@app.get("/api/bots/{bot_id}/memories", dependencies=[Depends(require_auth)])
async def api_list_memories(bot_id: str) -> dict[str, Any]:
    return {"memories": db.list_memories(bot_id)}


@app.post("/api/bots/{bot_id}/memories", dependencies=[Depends(require_auth)])
async def api_add_memory(bot_id: str, body: MemoryCreate) -> dict[str, Any]:
    memory_access(body.chat_id, bot_id)
    cleaned = body.content.strip()
    if not cleaned:
        raise HTTPException(status_code=400, detail="Empty memory")
    target = "global" if body.scope == "global" else bot_id
    mem = db.add_memory(target, cleaned)
    return {"memory": mem}


@app.delete("/api/memories/{mem_id}", dependencies=[Depends(require_auth)])
async def api_delete_memory(mem_id: str, chat_id: str) -> dict[str, Any]:
    c, _, _ = memory_access(chat_id)
    if not any(m["id"] == mem_id for m in db.list_memories(c["bot_id"])):
        raise HTTPException(404, "Memory not found")
    ok = db.delete_memory(mem_id)
    if not ok:
        raise HTTPException(status_code=404, detail="Memory not found")
    return {"deleted": True}


# --- Routines & Briefs ---

@app.get("/api/routines", dependencies=[Depends(require_auth)])
async def api_list_routines(bot_id: str | None = None) -> dict[str, Any]:
    return {"routines": db.list_routines(bot_id)}


@app.post("/api/routines", dependencies=[Depends(require_auth)])
async def api_create_routine(body: RoutineCreate) -> dict[str, Any]:
    if not db.get_bot(body.bot_id):
        raise HTTPException(status_code=404, detail="Bot not found")
    from apscheduler.triggers.cron import CronTrigger

    tz = body.timezone or load_config().get("timezone", "UTC")
    try:
        CronTrigger.from_crontab(body.cron, timezone=tz)
    except Exception as exc:
        raise HTTPException(status_code=400, detail=f"Invalid cron expression: {exc}") from exc

    r = db.create_routine(body.bot_id, body.name, body.prompt, body.cron, tz, body.enabled)
    sched.sync_jobs()
    return {"routine": r}


@app.patch("/api/routines/{routine_id}", dependencies=[Depends(require_auth)])
async def api_update_routine(routine_id: str, body: RoutineUpdate) -> dict[str, Any]:
    existing = db.get_routine(routine_id)
    if not existing:
        raise HTTPException(status_code=404, detail="Routine not found")
    patch = body.model_dump(exclude_none=True)
    if "cron" in patch or "timezone" in patch:
        from apscheduler.triggers.cron import CronTrigger

        new_cron = patch.get("cron", existing["cron"])
        new_tz = patch.get("timezone", existing["timezone"]) or "UTC"
        try:
            CronTrigger.from_crontab(new_cron, timezone=new_tz)
        except Exception as exc:
            raise HTTPException(status_code=400, detail=f"Invalid cron expression or timezone: {exc}") from exc
    r = db.update_routine(routine_id, patch)
    if not r:
        raise HTTPException(status_code=404, detail="Routine not found")
    sched.sync_jobs()
    return {"routine": r}


@app.delete("/api/routines/{routine_id}", dependencies=[Depends(require_auth)])
async def api_delete_routine(routine_id: str) -> dict[str, Any]:
    ok = db.delete_routine(routine_id)
    if not ok:
        raise HTTPException(status_code=404, detail="Routine not found")
    sched.sync_jobs()
    return {"deleted": True}


@app.post("/api/routines/{routine_id}/run", dependencies=[Depends(require_auth)])
async def api_run_routine_now(routine_id: str) -> dict[str, Any]:
    res = await sched.execute_routine(routine_id)
    if not res.get("ok"):
        raise HTTPException(status_code=404, detail=res.get("error", "Failed"))
    return res


@app.get("/api/briefs", dependencies=[Depends(require_auth)])
async def api_list_briefs(limit: int = 30) -> dict[str, Any]:
    return {"briefs": db.list_briefs(limit=limit)}


@app.post("/api/briefs/{brief_id}/read", dependencies=[Depends(require_auth)])
async def api_read_brief(brief_id: str) -> dict[str, Any]:
    ok = db.mark_brief_read(brief_id)
    if not ok:
        raise HTTPException(status_code=404, detail="Brief not found")
    return {"read": True}


if __name__ == "__main__":
    raise SystemExit("Start the HTTPS bridge with ./setup.sh")
