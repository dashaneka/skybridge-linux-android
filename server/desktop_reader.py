from __future__ import annotations

import json
import re
import sqlite3
import threading
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

BRAIN_DIR = Path.home() / ".gemini" / "antigravity" / "brain"
_SUMMARY_DBS = (
    Path.home() / ".gemini" / "antigravity" / "conversation_summaries.db",
    Path.home() / ".gemini" / "antigravity-cli" / "conversation_summaries.db",
)
_SAFE_ID_RE = re.compile(r"^[A-Za-z0-9_-]{6,80}$")
_USER_REQ_RE = re.compile(r"<USER_REQUEST>\s*(.*?)\s*</USER_REQUEST>", re.S)


def _lookup_summary_title(conv_id: str) -> str:
    for db_path in _SUMMARY_DBS:
        if not db_path.is_file():
            continue
        try:
            conn = sqlite3.connect(f"file:{db_path}?mode=ro", uri=True, timeout=1.0)
            try:
                row = conn.execute(
                    "SELECT title FROM conversation_summaries WHERE conversation_id = ?",
                    (conv_id,),
                ).fetchone()
                if row and row[0] and not str(row[0]).strip().startswith("<"):
                    return str(row[0]).strip()
                fts = conn.execute(
                    "SELECT title FROM conversations_fts WHERE conversation_id = ? AND chunk_index = -1",
                    (conv_id,),
                ).fetchone()
                if fts and fts[0]:
                    t = str(fts[0]).strip()
                    if t and not t.startswith("<") and not t.startswith("http"):
                        return t
            finally:
                conn.close()
        except Exception:
            continue
    return ""

# Lightweight mtime-based metadata cache so listing 150+ brain dirs stays <5ms
_meta_cache: dict[str, tuple[float, dict[str, Any] | None]] = {}
_meta_lock = threading.Lock()
_META_CACHE_MAX = 300


def _meta_cache_put(key: str, val: tuple[float, dict[str, Any] | None]) -> None:
    with _meta_lock:
        if len(_meta_cache) >= _META_CACHE_MAX and key not in _meta_cache:
            _meta_cache.pop(next(iter(_meta_cache)), None)
        _meta_cache[key] = val


def _clean_title(raw: str) -> str:
    line = raw.strip().splitlines()[0] if raw.strip() else "Desktop Chat"
    line = re.sub(r"https?://\S+", "", line).strip()
    line = re.sub(r"\s+", " ", line).strip(" -:;,.?!")
    if not line:
        line = raw.strip().splitlines()[0][:58] if raw.strip() else "Desktop Chat"
    if len(line) > 58:
        line = line[:55].rstrip() + "…"
    return line[0].upper() + line[1:] if line else "Desktop Chat"


def _extract_user_text(content: str) -> str:
    if not content:
        return ""
    m = _USER_REQ_RE.search(content)
    if m:
        return m.group(1).strip()
    return ""


def _summarize_dir(conv_dir: Path) -> dict[str, Any] | None:
    transcript = conv_dir / ".system_generated" / "logs" / "transcript.jsonl"
    if not transcript.is_file():
        return None
    try:
        mtime = transcript.stat().st_mtime
    except OSError:
        return None

    with _meta_lock:
        cached = _meta_cache.get(conv_dir.name)
    if cached and cached[0] == mtime:
        return cached[1]

    first_prompt = ""
    turn_count = 0
    model = ""
    try:
        with transcript.open("r", encoding="utf-8", errors="replace") as f:
            for line in f:
                if not line.startswith("{"):
                    continue
                try:
                    obj = json.loads(line)
                except json.JSONDecodeError:
                    continue
                tp = obj.get("type")
                if tp == "USER_INPUT" and obj.get("source") == "USER_EXPLICIT":
                    txt = _extract_user_text(obj.get("content") or "")
                    if txt:
                        turn_count += 1
                        if not first_prompt:
                            first_prompt = txt
                elif tp == "PLANNER_RESPONSE" and not model and obj.get("model"):
                    model = str(obj.get("model") or "")
    except OSError:
        return None

    if not first_prompt or turn_count == 0:
        _meta_cache_put(conv_dir.name, (mtime, None))
        return None

    artifact_count = 0
    try:
        for p in conv_dir.iterdir():
            if p.is_file() and not p.name.endswith(".metadata.json") and not p.name.startswith("."):
                artifact_count += 1
    except OSError:
        pass

    agy_smart_title = _lookup_summary_title(conv_dir.name)
    iso_ts = datetime.fromtimestamp(mtime, tz=timezone.utc).isoformat()
    result = {
        "id": conv_dir.name,
        "title": agy_smart_title if agy_smart_title else _clean_title(first_prompt),
        "model": model,
        "turn_count": turn_count,
        "artifact_count": artifact_count,
        "updated_at": iso_ts,
    }
    _meta_cache_put(conv_dir.name, (mtime, result))
    return result


def list_desktop_threads(limit: int = 40) -> list[dict[str, Any]]:
    if not BRAIN_DIR.is_dir():
        return []
    candidates: list[tuple[float, Path]] = []
    for d in BRAIN_DIR.iterdir():
        if not d.is_dir() or not _SAFE_ID_RE.match(d.name):
            continue
        t = d / ".system_generated" / "logs" / "transcript.jsonl"
        try:
            if t.is_file():
                candidates.append((t.stat().st_mtime, d))
        except OSError:
            continue

    candidates.sort(key=lambda x: x[0], reverse=True)
    threads: list[dict[str, Any]] = []
    for _, d in candidates:
        meta = _summarize_dir(d)
        if meta:
            threads.append(meta)
            if len(threads) >= limit:
                break
    return threads


def _read_full_lines_by_index(full_path: Path, needed_indices: set[int]) -> dict[int, str]:
    """Read only the exact line indices needed from transcript_full.jsonl (read-only)."""
    out: dict[int, str] = {}
    if not needed_indices or not full_path.is_file():
        return out
    max_needed = max(needed_indices)
    try:
        with full_path.open("r", encoding="utf-8", errors="replace") as f:
            for idx, line in enumerate(f):
                if idx > max_needed:
                    break
                if idx in needed_indices:
                    try:
                        obj = json.loads(line)
                        c = obj.get("content")
                        if isinstance(c, str):
                            out[idx] = c
                    except json.JSONDecodeError:
                        pass
    except OSError:
        pass
    return out


def get_desktop_thread(conv_id: str, limit: int = 80) -> tuple[dict[str, Any] | None, list[dict[str, Any]]]:
    if not _SAFE_ID_RE.match(conv_id):
        return None, []
    conv_dir = (BRAIN_DIR / conv_id).resolve()
    try:
        conv_dir.relative_to(BRAIN_DIR.resolve())
    except ValueError:
        return None, []

    meta = _summarize_dir(conv_dir)
    if not meta:
        return None, []

    compact_path = conv_dir / ".system_generated" / "logs" / "transcript.jsonl"
    full_path = conv_dir / ".system_generated" / "logs" / "transcript_full.jsonl"

    raw_events: list[tuple[int, dict[str, Any]]] = []
    truncated_content_lines: set[int] = set()

    try:
        with compact_path.open("r", encoding="utf-8", errors="replace") as f:
            for idx, line in enumerate(f):
                if not line.startswith("{"):
                    continue
                try:
                    obj = json.loads(line)
                except json.JSONDecodeError:
                    continue
                tp = obj.get("type")
                if tp in ("USER_INPUT", "PLANNER_RESPONSE"):
                    raw_events.append((idx, obj))
                    trunc = obj.get("truncated_fields") or []
                    if isinstance(trunc, list) and "content" in trunc:
                        truncated_content_lines.add(idx)
    except OSError:
        return None, []

    full_contents = _read_full_lines_by_index(full_path, truncated_content_lines)

    messages: list[dict[str, Any]] = []
    pending_steps: list[str] = []

    for line_idx, obj in raw_events:
        tp = obj.get("type")
        created_at = str(obj.get("created_at") or meta["updated_at"])
        step_idx = obj.get("step_index", line_idx)

        if tp == "USER_INPUT":
            if obj.get("source") != "USER_EXPLICIT":
                continue
            raw_content = full_contents.get(line_idx, obj.get("content") or "")
            txt = _extract_user_text(raw_content)
            if not txt:
                continue
            pending_steps = []
            messages.append({
                "id": f"dt_u_{step_idx}_{line_idx}",
                "bot_id": "main",
                "chat_id": conv_id,
                "role": "user",
                "content": txt,
                "steps": [],
                "status": "done",
                "created_at": created_at,
            })
        elif tp == "PLANNER_RESPONSE":
            for tc in obj.get("tool_calls") or []:
                name = str(tc.get("name") or "").strip()
                if name and name not in ("update_focus", "update_steps"):
                    label = f"Tool: {name}"
                    if not pending_steps or pending_steps[-1] != label:
                        pending_steps.append(label)

            raw_content = full_contents.get(line_idx, obj.get("content") or "")
            visible = raw_content.strip() if isinstance(raw_content, str) else ""
            if visible:
                messages.append({
                    "id": f"dt_a_{step_idx}_{line_idx}",
                    "bot_id": "main",
                    "chat_id": conv_id,
                    "role": "assistant",
                    "content": visible,
                    "steps": pending_steps[-16:],
                    "status": "done",
                    "created_at": created_at,
                })
                pending_steps = []

    if len(messages) > limit:
        messages = messages[-limit:]
    return meta, messages
