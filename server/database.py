import json
import re
import sqlite3
import uuid
from contextlib import contextmanager
from datetime import datetime, timezone
from typing import Any, Iterator

from config import DB_PATH, DEFAULT_WORKSPACE, ensure_data_dir


def utc_now() -> str:
    return datetime.now(timezone.utc).isoformat()


@contextmanager
def get_conn() -> Iterator[sqlite3.Connection]:
    ensure_data_dir()
    conn = sqlite3.connect(DB_PATH, timeout=15.0, check_same_thread=False)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA foreign_keys = ON;")
    conn.execute("PRAGMA busy_timeout = 10000;")
    conn.execute("PRAGMA synchronous = NORMAL;")
    try:
        yield conn
        conn.commit()
    finally:
        conn.close()


def init_db() -> None:
    with get_conn() as conn:
        conn.execute("PRAGMA journal_mode = WAL;")
        conn.executescript(
            """
            CREATE TABLE IF NOT EXISTS bots (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                role TEXT NOT NULL DEFAULT '',
                avatar TEXT NOT NULL DEFAULT '✦',
                accent_color TEXT NOT NULL DEFAULT '#D6684E',
                system_prompt TEXT NOT NULL DEFAULT '',
                model TEXT NOT NULL DEFAULT '',
                workspace TEXT NOT NULL DEFAULT '',
                skills_json TEXT NOT NULL DEFAULT '[]',
                is_main INTEGER NOT NULL DEFAULT 0,
                agy_conversation_id TEXT,
                memory_dirty INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS chats (
                id TEXT PRIMARY KEY,
                bot_id TEXT NOT NULL,
                title TEXT NOT NULL DEFAULT 'New Chat',
                model TEXT NOT NULL DEFAULT '',
                agy_conversation_id TEXT,
                memory_dirty INTEGER NOT NULL DEFAULT 0,
                starred INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL,
                FOREIGN KEY(bot_id) REFERENCES bots(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS memories (
                id TEXT PRIMARY KEY,
                bot_id TEXT NOT NULL,
                content TEXT NOT NULL,
                created_at TEXT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS messages (
                id TEXT PRIMARY KEY,
                bot_id TEXT NOT NULL,
                chat_id TEXT,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                steps_json TEXT NOT NULL DEFAULT '[]',
                duration_seconds REAL,
                status TEXT NOT NULL DEFAULT 'done',
                created_at TEXT NOT NULL,
                FOREIGN KEY(bot_id) REFERENCES bots(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS routines (
                id TEXT PRIMARY KEY,
                bot_id TEXT NOT NULL,
                name TEXT NOT NULL,
                prompt TEXT NOT NULL,
                cron TEXT NOT NULL,
                timezone TEXT NOT NULL DEFAULT 'UTC',
                enabled INTEGER NOT NULL DEFAULT 1,
                last_run_at TEXT,
                last_summary TEXT,
                created_at TEXT NOT NULL,
                FOREIGN KEY(bot_id) REFERENCES bots(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS briefs (
                id TEXT PRIMARY KEY,
                bot_id TEXT NOT NULL,
                routine_id TEXT,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                is_read INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL,
                FOREIGN KEY(bot_id) REFERENCES bots(id) ON DELETE CASCADE
            );
            """
        )

        # Ensure chat_id column exists on pre-existing messages table
        cols = [r["name"] for r in conn.execute("PRAGMA table_info(messages)").fetchall()]
        if "chat_id" not in cols:
            conn.execute("ALTER TABLE messages ADD COLUMN chat_id TEXT")

        # Ensure project workspace & git worktree columns exist on chats table
        chat_cols = [r["name"] for r in conn.execute("PRAGMA table_info(chats)").fetchall()]
        for key, kind in (("effort", "TEXT DEFAULT ''"), ("fast", "INTEGER DEFAULT 0"),
                          ("expires", "INTEGER DEFAULT 0"), ("compact_next", "INTEGER DEFAULT 0"),
                          ("counter_start", "INTEGER DEFAULT 0")):
            if key not in chat_cols:
                conn.execute(f"ALTER TABLE chats ADD COLUMN {key} {kind}")
        if "pinned" not in {r["name"] for r in conn.execute("PRAGMA table_info(memories)")}:
            conn.execute("ALTER TABLE memories ADD COLUMN pinned INTEGER DEFAULT 0")
        conn.execute("""CREATE TABLE IF NOT EXISTS token_samples(
            seq INTEGER PRIMARY KEY, chat_id TEXT REFERENCES chats(id) ON DELETE CASCADE,
            session TEXT, model TEXT, at INTEGER, consumed INTEGER, cumulative INTEGER,
            context_used INTEGER, capacity INTEGER, fast INTEGER)""")
        conn.execute("CREATE INDEX IF NOT EXISTS token_chat ON token_samples(chat_id,seq)")
        conn.execute("""CREATE TABLE IF NOT EXISTS cursor_usage_log(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            chat_id TEXT NOT NULL DEFAULT '',
            model TEXT NOT NULL DEFAULT '',
            tokens INTEGER NOT NULL DEFAULT 0,
            at INTEGER NOT NULL
        )""")
        conn.execute("CREATE INDEX IF NOT EXISTS idx_cursor_usage_at ON cursor_usage_log(at)")
        if "workspace" not in chat_cols:
            conn.execute("ALTER TABLE chats ADD COLUMN workspace TEXT NOT NULL DEFAULT ''")
        if "worktree_path" not in chat_cols:
            conn.execute("ALTER TABLE chats ADD COLUMN worktree_path TEXT NOT NULL DEFAULT ''")
        if "git_branch" not in chat_cols:
            conn.execute("ALTER TABLE chats ADD COLUMN git_branch TEXT NOT NULL DEFAULT ''")
        if "title_locked" not in chat_cols:
            conn.execute("ALTER TABLE chats ADD COLUMN title_locked INTEGER NOT NULL DEFAULT 0")
        if "swarm_json" not in chat_cols:
            conn.execute("ALTER TABLE chats ADD COLUMN swarm_json TEXT NOT NULL DEFAULT ''")

        msg_cols = {r["name"] for r in conn.execute("PRAGMA table_info(messages)").fetchall()}
        if "reaction" not in msg_cols:
            conn.execute("ALTER TABLE messages ADD COLUMN reaction TEXT NOT NULL DEFAULT ''")
        if "model_used" not in msg_cols:
            conn.execute("ALTER TABLE messages ADD COLUMN model_used TEXT NOT NULL DEFAULT ''")

        conn.executescript(
            """
            CREATE INDEX IF NOT EXISTS idx_messages_bot_time ON messages(bot_id, created_at);
            CREATE INDEX IF NOT EXISTS idx_messages_chat_time ON messages(chat_id, created_at);
            CREATE INDEX IF NOT EXISTS idx_chats_updated ON chats(starred DESC, updated_at DESC);
            CREATE INDEX IF NOT EXISTS idx_memories_bot ON memories(bot_id);
            CREATE INDEX IF NOT EXISTS idx_briefs_time ON briefs(created_at DESC);
            """
        )

        # Seed default Main Assistant (rjnish) if missing
        row = conn.execute("SELECT id FROM bots WHERE id = 'main'").fetchone()
        if not row:
            now = utc_now()
            conn.execute(
                """
                INSERT INTO bots (
                    id, name, role, avatar, accent_color, system_prompt,
                    model, workspace, skills_json, is_main, agy_conversation_id,
                    memory_dirty, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    "main",
                    "rjnish",
                    "Antigravity Assistant",
                    "✦",
                    "#D6684E",
                    "",
                    "",
                    DEFAULT_WORKSPACE,
                    json.dumps([]),
                    1,
                    None,
                    0,
                    now,
                    now,
                ),
            )

        # Migrate orphan messages without chat_id into a per-bot chat
        orphan_bots = conn.execute(
            "SELECT DISTINCT bot_id FROM messages WHERE chat_id IS NULL OR chat_id = ''"
        ).fetchall()
        for ob in orphan_bots:
            bid = ob["bot_id"]
            existing = conn.execute(
                "SELECT id FROM chats WHERE bot_id = ? ORDER BY updated_at DESC LIMIT 1", (bid,)
            ).fetchone()
            if existing:
                cid = existing["id"]
            else:
                first_user = conn.execute(
                    "SELECT content, created_at FROM messages WHERE bot_id = ? AND role = 'user' ORDER BY created_at ASC LIMIT 1",
                    (bid,),
                ).fetchone()
                bot_row = conn.execute("SELECT agy_conversation_id, model FROM bots WHERE id = ?", (bid,)).fetchone()
                cid = f"chat-{uuid.uuid4().hex[:10]}"
                now = utc_now()
                title = _derive_title(first_user["content"]) if first_user else "Recent Chat"
                created = first_user["created_at"] if first_user else now
                conn.execute(
                    """
                    INSERT INTO chats (id, bot_id, title, model, agy_conversation_id, memory_dirty, starred, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, 0, 0, ?, ?)
                    """,
                    (
                        cid,
                        bid,
                        title,
                        (bot_row["model"] if bot_row else "") or "",
                        bot_row["agy_conversation_id"] if bot_row else None,
                        created,
                        now,
                    ),
                )
            conn.execute("UPDATE messages SET chat_id = ? WHERE bot_id = ? AND (chat_id IS NULL OR chat_id = '')", (cid, bid))

        # Repair any legacy chat titles that started with raw "[Attached file..."
        bad_chats = conn.execute(
            "SELECT id FROM chats WHERE title LIKE '[Attached file%'"
        ).fetchall()
        for row in bad_chats:
            first_u = conn.execute(
                "SELECT content FROM messages WHERE chat_id = ? AND role = 'user' ORDER BY created_at ASC LIMIT 1",
                (row["id"],),
            ).fetchone()
            new_t = _derive_title(first_u["content"]) if first_u else "File Discussion"
            conn.execute("UPDATE chats SET title = ? WHERE id = ?", (new_t, row["id"]))

        # Guarantee at least one chat exists for main
        has_chat = conn.execute("SELECT id FROM chats LIMIT 1").fetchone()
        if not has_chat:
            now = utc_now()
            conn.execute(
                """
                INSERT INTO chats (id, bot_id, title, model, agy_conversation_id, memory_dirty, starred, created_at, updated_at)
                VALUES (?, 'main', 'New Chat', '', NULL, 0, 0, ?, ?)
                """,
                (f"chat-{uuid.uuid4().hex[:10]}", now, now),
            )


def _derive_title(text: str) -> str:
    attached = re.findall(r"\[Attached file:\s*([^\]]+)\]", text)
    stripped = re.sub(r"\[Attached file:[^\]]*\]", " ", text)
    clean = " ".join(stripped.strip().splitlines()).strip()
    if not clean and attached:
        if len(attached) == 1:
            fname = attached[0].strip().rsplit("/", 1)[-1]
            fname = re.sub(r"^\d{10,}_", "", fname)
            clean = fname or "File Discussion"
        else:
            clean = f"{len(attached)} attached files"

    lower = clean.lower()
    # Clean human titles for Android Share-to-rjnish quick chips
    if lower.startswith("use rjs to download this media"):
        if "tiktok.com" in lower:
            return "TikTok download"
        if "instagram.com" in lower:
            return "Instagram download"
        if "youtube.com" in lower or "youtu.be" in lower:
            return "YouTube download"
        if "x.com" in lower or "twitter.com" in lower:
            return "X media download"
        if "pin.it" in lower or "pinterest.com" in lower:
            return "Pinterest download"
        return "Media download"
    if lower.startswith("summarize the key insights from this cleanly:"):
        clean = clean.split(":", 1)[-1].strip()
        if "x.com" in clean.lower() or "twitter.com" in clean.lower():
            return "X post summary"
        if "youtube.com" in clean.lower() or "youtu.be" in clean.lower():
            return "YouTube summary"
        return _derive_title(clean) if clean and not clean.startswith("http") else "Link summary"
    if lower.startswith("analyze the hook, format, and takeaways from this:"):
        return "Hook & script breakdown"
    if lower.startswith("add this to my todo list using my todo cli:"):
        rest = clean.split(":", 1)[-1].strip()
        return f"Todo: {rest[:30]}" if rest and not rest.startswith("http") else "New todo item"

    clean = clean.rstrip("?!.,;:")
    if not clean:
        return "New Chat"
    clean = clean[0].upper() + clean[1:]
    if len(clean) <= 40:
        return clean
    return clean[:38].rsplit(" ", 1)[0].rstrip(".,:;!?") + "…"


def prune_duplicate_empty_chats(
    bot_id: str | None = None,
    exclude_ids: set[str] | None = None,
) -> int:
    """Keep at most 1 default-workspace empty 'New Chat' per bot without touching project/worktree/running chats."""
    skip = exclude_ids or set()
    with get_conn() as conn:
        query = """
            SELECT c.id, c.bot_id
            FROM chats c
            WHERE c.starred = 0
              AND c.expires = 0
              AND COALESCE(c.workspace, '') = ''
              AND COALESCE(c.worktree_path, '') = ''
              AND NOT EXISTS (SELECT 1 FROM messages m WHERE m.chat_id = c.id)
            ORDER BY c.updated_at DESC
        """
        rows = conn.execute(query).fetchall()
        seen_bots: set[str] = set()
        to_delete: list[str] = []
        for r in rows:
            cid = r["id"]
            if cid in skip:
                continue
            bid = r["bot_id"]
            if bot_id and bid != bot_id:
                continue
            if bid in seen_bots:
                to_delete.append(cid)
            else:
                seen_bots.add(bid)
        for cid in to_delete:
            conn.execute("DELETE FROM chats WHERE id = ? AND NOT EXISTS (SELECT 1 FROM messages WHERE chat_id=?)", (cid, cid))
        return len(to_delete)


# --- Bots ---

def _row_to_bot(row: sqlite3.Row) -> dict[str, Any]:
    d = dict(row)
    d["skills"] = json.loads(d.pop("skills_json", "[]") or "[]")
    d["is_main"] = bool(d["is_main"])
    d["memory_dirty"] = bool(d["memory_dirty"])
    return d


def list_bots() -> list[dict[str, Any]]:
    with get_conn() as conn:
        rows = conn.execute(
            """
            SELECT b.*,
                   (SELECT content FROM messages m WHERE m.bot_id = b.id AND NOT EXISTS (SELECT 1 FROM chats t WHERE t.id=m.chat_id AND t.expires>0) ORDER BY m.created_at DESC LIMIT 1) AS last_message,
                   (SELECT created_at FROM messages m WHERE m.bot_id = b.id AND NOT EXISTS (SELECT 1 FROM chats t WHERE t.id=m.chat_id AND t.expires>0) ORDER BY m.created_at DESC LIMIT 1) AS last_message_at
            FROM bots b
            ORDER BY b.is_main DESC, COALESCE(last_message_at, b.updated_at) DESC
            """
        ).fetchall()
    return [_row_to_bot(r) for r in rows]


def get_bot(bot_id: str) -> dict[str, Any] | None:
    with get_conn() as conn:
        row = conn.execute("SELECT * FROM bots WHERE id = ?", (bot_id,)).fetchone()
    return _row_to_bot(row) if row else None


def create_bot(
    name: str,
    role: str = "",
    avatar: str = "⚡",
    accent_color: str = "#D6684E",
    system_prompt: str = "",
    model: str = "",
    workspace: str = DEFAULT_WORKSPACE,
    skills: list[str] | None = None,
) -> dict[str, Any]:
    bot_id = f"bot-{uuid.uuid4().hex[:8]}"
    now = utc_now()
    with get_conn() as conn:
        conn.execute(
            """
            INSERT INTO bots (
                id, name, role, avatar, accent_color, system_prompt,
                model, workspace, skills_json, is_main, agy_conversation_id,
                memory_dirty, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, NULL, 1, ?, ?)
            """,
            (
                bot_id,
                name.strip(),
                role.strip(),
                avatar.strip() or "⚡",
                accent_color.strip() or "#D6684E",
                system_prompt.strip(),
                model.strip(),
                workspace.strip() or DEFAULT_WORKSPACE,
                json.dumps(skills or []),
                now,
                now,
            ),
        )
    return get_bot(bot_id)  # type: ignore[return-value]


def update_bot(bot_id: str, patch: dict[str, Any]) -> dict[str, Any] | None:
    bot = get_bot(bot_id)
    if not bot:
        return None
    fields: list[str] = []
    values: list[Any] = []
    mapping = {
        "name": "name",
        "role": "role",
        "avatar": "avatar",
        "accent_color": "accent_color",
        "system_prompt": "system_prompt",
        "model": "model",
        "workspace": "workspace",
        "agy_conversation_id": "agy_conversation_id",
        "memory_dirty": "memory_dirty",
    }
    for key, col in mapping.items():
        if key in patch and patch[key] is not None:
            fields.append(f"{col} = ?")
            val = int(patch[key]) if key == "memory_dirty" else patch[key]
            values.append(val)
    if "skills" in patch and patch["skills"] is not None:
        fields.append("skills_json = ?")
        values.append(json.dumps(patch["skills"]))
    if "system_prompt" in patch or "skills" in patch:
        if "memory_dirty" not in patch:
            fields.append("memory_dirty = 1")
    if not fields:
        return bot
    fields.append("updated_at = ?")
    values.append(utc_now())
    values.append(bot_id)
    with get_conn() as conn:
        conn.execute(f"UPDATE bots SET {', '.join(fields)} WHERE id = ?", values)
        if "system_prompt" in patch or "skills" in patch:
            conn.execute("UPDATE chats SET memory_dirty = 1 WHERE bot_id = ?", (bot_id,))
    return get_bot(bot_id)


def reset_bot_conversation(bot_id: str) -> dict[str, Any] | None:
    with get_conn() as conn:
        conn.execute(
            "UPDATE bots SET agy_conversation_id = NULL, memory_dirty = 1, updated_at = ? WHERE id = ?",
            (utc_now(), bot_id),
        )
    return get_bot(bot_id)


def delete_bot(bot_id: str) -> bool:
    if bot_id == "main":
        return False
    with get_conn() as conn:
        cur = conn.execute("DELETE FROM bots WHERE id = ? AND is_main = 0", (bot_id,))
        conn.execute("DELETE FROM memories WHERE bot_id = ?", (bot_id,))
    return cur.rowcount > 0


# --- Chats ---

def _row_to_chat(row: sqlite3.Row) -> dict[str, Any]:
    d = dict(row)
    d["starred"] = bool(d.get("starred", 0))
    d["memory_dirty"] = bool(d.get("memory_dirty", 0))
    d["fast"] = bool(d.get("fast"))
    d["title_locked"] = bool(d.get("title_locked", 0))
    raw_swarm = d.pop("swarm_json", "") or ""
    try:
        parsed_swarm = json.loads(raw_swarm) if raw_swarm else {}
    except json.JSONDecodeError:
        parsed_swarm = {}
    d["swarm"] = parsed_swarm if isinstance(parsed_swarm, dict) else {}
    return d


def list_chats(bot_id: str | None = None, limit: int = 80, *, preview: bool = False) -> list[dict[str, Any]]:
    last = "substr(content,1,512)" if preview else "content"
    with get_conn() as conn:
        rows = conn.execute(
            f"""
            SELECT c.*, b.name AS bot_name, b.avatar AS bot_avatar, b.accent_color AS bot_color,
                   (SELECT {last} FROM messages m WHERE m.chat_id = c.id ORDER BY m.created_at DESC LIMIT 1) AS last_message,
                   (SELECT COUNT(*) FROM messages m WHERE m.chat_id = c.id) AS message_count
            FROM chats c
            LEFT JOIN bots b ON b.id = c.bot_id
            {"WHERE c.bot_id = ?" if bot_id else ""}
            ORDER BY c.starred DESC, c.updated_at DESC
            LIMIT ?
            """,
            (bot_id, limit) if bot_id else (limit,),
        ).fetchall()
    return [_row_to_chat(r) for r in rows]


def get_chat(chat_id: str) -> dict[str, Any] | None:
    with get_conn() as conn:
        row = conn.execute(
            """
            SELECT c.*, b.name AS bot_name, b.avatar AS bot_avatar, b.accent_color AS bot_color,
                   (SELECT content FROM messages m WHERE m.chat_id = c.id ORDER BY m.created_at DESC LIMIT 1) AS last_message,
                   (SELECT COUNT(*) FROM messages m WHERE m.chat_id = c.id) AS message_count
            FROM chats c
            LEFT JOIN bots b ON b.id = c.bot_id
            WHERE c.id = ?
            """,
            (chat_id,),
        ).fetchone()
    return _row_to_chat(row) if row else None


def get_or_create_latest_chat(bot_id: str = "main") -> dict[str, Any]:
    chats = list_chats(bot_id=bot_id, limit=1)
    if chats:
        return chats[0]
    return create_chat(bot_id=bot_id)


def create_chat(
    bot_id: str = "main",
    title: str = "New Chat",
    model: str = "",
    workspace: str = "",
    worktree_path: str = "",
    git_branch: str = "",
) -> dict[str, Any]:
    cid = f"chat-{uuid.uuid4().hex[:10]}"
    now = utc_now()
    bot = get_bot(bot_id)
    effective_model = model.strip() if model else ((bot.get("model") if bot else "") or "")
    with get_conn() as conn:
        conn.execute(
            """
            INSERT INTO chats (
                id, bot_id, title, model, agy_conversation_id, memory_dirty, starred,
                workspace, worktree_path, git_branch, created_at, updated_at
            )
            VALUES (?, ?, ?, ?, NULL, 1, 0, ?, ?, ?, ?, ?)
            """,
            (
                cid,
                bot_id,
                title.strip() or "New Chat",
                effective_model,
                workspace.strip(),
                worktree_path.strip(),
                git_branch.strip(),
                now,
                now,
            ),
        )
    return get_chat(cid)  # type: ignore[return-value]


def update_chat(chat_id: str, patch: dict[str, Any]) -> dict[str, Any] | None:
    if not get_chat(chat_id):
        return None
    fields: list[str] = []
    values: list[Any] = []
    for key in ("title", "model", "agy_conversation_id", "workspace", "worktree_path", "git_branch", "effort", "fast", "compact_next", "expires", "swarm_json"):
        if key in patch and patch[key] is not None:
            fields.append(f"{key} = ?")
            values.append(patch[key])
    if "starred" in patch and patch["starred"] is not None:
        fields.append("starred = ?")
        values.append(int(bool(patch["starred"])))
    if "memory_dirty" in patch and patch["memory_dirty"] is not None:
        fields.append("memory_dirty = ?")
        values.append(int(bool(patch["memory_dirty"])))
    if "title_locked" in patch and patch["title_locked"] is not None:
        fields.append("title_locked = ?")
        values.append(int(bool(patch["title_locked"])))
    if not fields:
        return get_chat(chat_id)
    fields.append("updated_at = ?")
    values.append(utc_now())
    values.append(chat_id)
    with get_conn() as conn:
        conn.execute(f"UPDATE chats SET {', '.join(fields)} WHERE id = ?", values)
    return get_chat(chat_id)


def delete_chat(chat_id: str) -> bool:
    with get_conn() as conn:
        conn.execute("DELETE FROM messages WHERE chat_id = ?", (chat_id,))
        cur = conn.execute("DELETE FROM chats WHERE id = ?", (chat_id,))
    return cur.rowcount > 0


# --- Messages ---

def add_message(
    bot_id: str,
    role: str,
    content: str,
    steps: list[str] | None = None,
    duration_seconds: float | None = None,
    status: str = "done",
    chat_id: str | None = None,
    model_used: str = "",
) -> dict[str, Any]:
    msg_id = f"msg-{uuid.uuid4().hex[:12]}"
    now = utc_now()
    clean_model = (model_used or "").strip()[:120]
    if not chat_id:
        chat_id = get_or_create_latest_chat(bot_id)["id"]
    with get_conn() as conn:
        conn.execute(
            """
            INSERT INTO messages (id, bot_id, chat_id, role, content, steps_json, duration_seconds, status, model_used, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (msg_id, bot_id, chat_id, role, content, json.dumps(steps or []), duration_seconds, status, clean_model, now),
        )
        conn.execute("UPDATE bots SET updated_at = ? WHERE id = ?", (now, bot_id))
        conn.execute("UPDATE chats SET updated_at = ? WHERE id = ?", (now, chat_id))
        # Auto-title chat on its very first user prompt if still "New Chat"
        if role == "user":
            row = conn.execute("SELECT title FROM chats WHERE id = ?", (chat_id,)).fetchone()
            if row and row["title"] in ("New Chat", ""):
                conn.execute("UPDATE chats SET title = ? WHERE id = ?", (_derive_title(content), chat_id))
    return {
        "id": msg_id,
        "bot_id": bot_id,
        "chat_id": chat_id,
        "role": role,
        "content": content,
        "steps": steps or [],
        "duration_seconds": duration_seconds,
        "status": status,
        "reaction": "",
        "model_used": clean_model,
        "created_at": now,
    }


def set_message_reaction(message_id: str, reaction: str) -> dict[str, Any] | None:
    clean = (reaction or "").strip()[:16]
    with get_conn() as conn:
        row = conn.execute("SELECT * FROM messages WHERE id = ?", (message_id,)).fetchone()
        if not row:
            return None
        conn.execute("UPDATE messages SET reaction = ? WHERE id = ?", (clean, message_id))
        updated = conn.execute("SELECT * FROM messages WHERE id = ?", (message_id,)).fetchone()
    if not updated:
        return None
    d = dict(updated)
    d["steps"] = json.loads(d.pop("steps_json", "[]") or "[]")
    d["reaction"] = d.get("reaction") or ""
    return d


def list_messages(bot_id: str, limit: int = 80, chat_id: str | None = None) -> list[dict[str, Any]]:
    with get_conn() as conn:
        if chat_id:
            rows = conn.execute(
                """
                SELECT * FROM (
                    SELECT * FROM messages WHERE chat_id = ? ORDER BY created_at DESC LIMIT ?
                ) ORDER BY created_at ASC
                """,
                (chat_id, limit),
            ).fetchall()
        else:
            rows = conn.execute(
                """
                SELECT * FROM (
                    SELECT * FROM messages WHERE bot_id = ? ORDER BY created_at DESC LIMIT ?
                ) ORDER BY created_at ASC
                """,
                (bot_id, limit),
            ).fetchall()
    out = []
    for r in rows:
        d = dict(r)
        d["steps"] = json.loads(d.pop("steps_json", "[]") or "[]")
        out.append(d)
    return out


def retry_prompt(bot_id: str, chat_id: str, expected_id: str, content: str) -> dict[str, Any] | None:
    """Only reuse an unanswered prompt or the prompt behind the latest failure."""
    rows = list_messages(bot_id, limit=120, chat_id=chat_id)
    if not rows or rows[-1]["id"] != expected_id:
        return None
    for row in reversed(rows):
        if row["role"] == "user":
            return row if row["content"] == content and row["bot_id"] == bot_id else None
        if row["status"] != "error":
            break
    return None


def sync_chat_messages(chat_id: str, after_id: str = "", limit: int = 120) -> tuple[bool, list[dict[str, Any]], int]:
    """Fast incremental delta fetch: returns only messages strictly newer than after_id when possible."""
    with get_conn() as conn:
        total_row = conn.execute(
            "SELECT COUNT(*) AS cnt FROM messages WHERE chat_id = ?",
            (chat_id,),
        ).fetchone()
        total_count = int(total_row["cnt"]) if total_row else 0

        if after_id:
            anchor = conn.execute(
                "SELECT rowid FROM messages WHERE id = ? AND chat_id = ?",
                (after_id, chat_id),
            ).fetchone()
            if anchor is not None:
                rows = conn.execute(
                    "SELECT * FROM messages WHERE chat_id = ? AND rowid > ? ORDER BY rowid ASC LIMIT ?",
                    (chat_id, anchor["rowid"], limit),
                ).fetchall()
                out = []
                for r in rows:
                    d = dict(r)
                    d["steps"] = json.loads(d.pop("steps_json", "[]") or "[]")
                    out.append(d)
                return True, out, total_count

        rows = conn.execute(
            """
            SELECT * FROM (
                SELECT rowid AS _rid, * FROM messages WHERE chat_id = ? ORDER BY rowid DESC LIMIT ?
            ) ORDER BY _rid ASC
            """,
            (chat_id, limit),
        ).fetchall()
        out = []
        for r in rows:
            d = dict(r)
            d.pop("_rid", None)
            d["steps"] = json.loads(d.pop("steps_json", "[]") or "[]")
            out.append(d)
        return False, out, total_count


def clear_messages(bot_id: str, chat_id: str | None = None) -> None:
    with get_conn() as conn:
        if chat_id:
            conn.execute("DELETE FROM messages WHERE chat_id = ?", (chat_id,))
            conn.execute("DELETE FROM token_samples WHERE chat_id = ?", (chat_id,))
            conn.execute(
                """
                UPDATE chats
                SET agy_conversation_id = NULL,
                    memory_dirty = 1,
                    title = 'New Chat',
                    title_locked = 0,
                    compact_next = 0,
                    counter_start = 0,
                    updated_at = ?
                WHERE id = ?
                """,
                (utc_now(), chat_id),
            )
        else:
            conn.execute("DELETE FROM messages WHERE bot_id = ?", (bot_id,))
            conn.execute(
                "UPDATE bots SET agy_conversation_id = NULL, memory_dirty = 1, updated_at = ? WHERE id = ?",
                (utc_now(), bot_id),
            )


# --- Memories ---

def list_memories(bot_id: str) -> list[dict[str, Any]]:
    with get_conn() as conn:
        rows = conn.execute(
            "SELECT * FROM memories WHERE bot_id IN (?, 'global') ORDER BY pinned DESC, created_at DESC",
            (bot_id,),
        ).fetchall()
    return [dict(r) for r in rows]


def add_memory(bot_id: str, content: str) -> dict[str, Any]:
    mem_id = f"mem-{uuid.uuid4().hex[:10]}"
    now = utc_now()
    with get_conn() as conn:
        conn.execute(
            "INSERT INTO memories (id, bot_id, content, created_at) VALUES (?, ?, ?, ?)",
            (mem_id, bot_id, content.strip(), now),
        )
        if bot_id == "global":
            conn.execute("UPDATE bots SET memory_dirty = 1")
            conn.execute("UPDATE chats SET memory_dirty = 1")
        else:
            conn.execute("UPDATE bots SET memory_dirty = 1 WHERE id = ?", (bot_id,))
            conn.execute("UPDATE chats SET memory_dirty = 1 WHERE bot_id = ?", (bot_id,))
    return {"id": mem_id, "bot_id": bot_id, "content": content.strip(), "created_at": now}


def delete_memory(mem_id: str) -> bool:
    with get_conn() as conn:
        row = conn.execute("SELECT bot_id FROM memories WHERE id = ?", (mem_id,)).fetchone()
        if not row:
            return False
        conn.execute("DELETE FROM memories WHERE id = ?", (mem_id,))
        conn.execute("UPDATE bots SET memory_dirty = 1")
        conn.execute("UPDATE chats SET memory_dirty = 1")
    return True


# --- Routines ---

def list_routines(bot_id: str | None = None) -> list[dict[str, Any]]:
    with get_conn() as conn:
        if bot_id:
            rows = conn.execute(
                "SELECT * FROM routines WHERE bot_id = ? ORDER BY created_at DESC", (bot_id,)
            ).fetchall()
        else:
            rows = conn.execute("SELECT * FROM routines ORDER BY created_at DESC").fetchall()
    out = []
    for r in rows:
        d = dict(r)
        d["enabled"] = bool(d["enabled"])
        out.append(d)
    return out


def get_routine(routine_id: str) -> dict[str, Any] | None:
    with get_conn() as conn:
        row = conn.execute("SELECT * FROM routines WHERE id = ?", (routine_id,)).fetchone()
    if not row:
        return None
    d = dict(row)
    d["enabled"] = bool(d["enabled"])
    return d


def create_routine(
    bot_id: str, name: str, prompt: str, cron: str, tz: str = "UTC", enabled: bool = True
) -> dict[str, Any]:
    rid = f"rtn-{uuid.uuid4().hex[:8]}"
    now = utc_now()
    with get_conn() as conn:
        conn.execute(
            """
            INSERT INTO routines (id, bot_id, name, prompt, cron, timezone, enabled, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (rid, bot_id, name.strip(), prompt.strip(), cron.strip(), tz.strip() or "UTC", int(enabled), now),
        )
    return get_routine(rid)  # type: ignore[return-value]


def update_routine(routine_id: str, patch: dict[str, Any]) -> dict[str, Any] | None:
    if not get_routine(routine_id):
        return None
    fields: list[str] = []
    values: list[Any] = []
    for key in ("name", "prompt", "cron", "timezone", "last_run_at", "last_summary"):
        if key in patch and patch[key] is not None:
            fields.append(f"{key} = ?")
            values.append(patch[key])
    if "enabled" in patch and patch["enabled"] is not None:
        fields.append("enabled = ?")
        values.append(int(bool(patch["enabled"])))
    if not fields:
        return get_routine(routine_id)
    values.append(routine_id)
    with get_conn() as conn:
        conn.execute(f"UPDATE routines SET {', '.join(fields)} WHERE id = ?", values)
    return get_routine(routine_id)


def delete_routine(routine_id: str) -> bool:
    with get_conn() as conn:
        cur = conn.execute("DELETE FROM routines WHERE id = ?", (routine_id,))
    return cur.rowcount > 0


# --- Briefs ---

def add_brief(bot_id: str, title: str, body: str, routine_id: str | None = None) -> dict[str, Any]:
    bid = f"brf-{uuid.uuid4().hex[:10]}"
    now = utc_now()
    with get_conn() as conn:
        conn.execute(
            "INSERT INTO briefs (id, bot_id, routine_id, title, body, is_read, created_at) VALUES (?, ?, ?, ?, ?, 0, ?)",
            (bid, bot_id, routine_id, title.strip(), body.strip(), now),
        )
    return {
        "id": bid,
        "bot_id": bot_id,
        "routine_id": routine_id,
        "title": title.strip(),
        "body": body.strip(),
        "is_read": False,
        "created_at": now,
    }


def list_briefs(limit: int = 30) -> list[dict[str, Any]]:
    with get_conn() as conn:
        rows = conn.execute(
            """
            SELECT br.*, b.name AS bot_name, b.avatar AS bot_avatar, b.accent_color AS bot_color
            FROM briefs br
            LEFT JOIN bots b ON b.id = br.bot_id
            ORDER BY br.created_at DESC
            LIMIT ?
            """,
            (limit,),
        ).fetchall()
    out = []
    for r in rows:
        d = dict(r)
        d["is_read"] = bool(d["is_read"])
        out.append(d)
    return out


def mark_brief_read(brief_id: str) -> bool:
    with get_conn() as conn:
        cur = conn.execute("UPDATE briefs SET is_read = 1 WHERE id = ?", (brief_id,))
    return cur.rowcount > 0


def delete_brief(brief_id: str) -> bool:
    with get_conn() as conn:
        cur = conn.execute("DELETE FROM briefs WHERE id = ?", (brief_id,))
    return cur.rowcount > 0

def record_tokens(chat_id, session, model, usage, fast=False, *, resumed=False):
    cumulative = int((usage.get("total") or {}).get("totalTokens") or 0)
    last = int((usage.get("last") or {}).get("totalTokens") or 0)
    capacity = int(usage.get("modelContextWindow") or 0)
    if not cumulative and not last:
        return
    with get_conn() as conn:
        prev = conn.execute("SELECT cumulative FROM token_samples WHERE chat_id=? AND session=? ORDER BY seq DESC LIMIT 1", (chat_id, session)).fetchone()
        # A resumed thread may already have used tokens before tracking began.
        if prev and cumulative >= prev[0] and cumulative:
            delta = cumulative - prev[0]
        elif not prev and resumed and cumulative:
            delta = last
        else:
            delta = cumulative or last
        conn.execute("INSERT INTO token_samples VALUES(NULL,?,?,?,unixepoch(),?,?,?,?,?)",
                     (chat_id, session, model, delta, cumulative, last, capacity, int(fast)))


def token_stats(chat):
    with get_conn() as conn:
        rows = conn.execute("SELECT * FROM token_samples WHERE chat_id=? AND seq>? ORDER BY seq", (chat["id"], chat["counter_start"])).fetchall()
        latest = conn.execute("SELECT * FROM token_samples WHERE chat_id=? ORDER BY seq DESC LIMIT 1", (chat["id"],)).fetchone()
        history = conn.execute("""SELECT date(at,'unixepoch','localtime') AS day,sum(consumed) AS tokens
            FROM token_samples WHERE at >= unixepoch('now','-7 days') AND chat_id=? GROUP BY day ORDER BY day DESC LIMIT 7""", (chat["id"],)).fetchall()
    valid = latest and not chat["compact_next"] and latest["session"] == chat["agy_conversation_id"]
    return {"tokens": sum(r["consumed"] for r in rows), "reported": bool(latest),
            "context": latest["context_used"] if valid else 0, "capacity": latest["capacity"] if valid else 0,
            "history": [dict(r) for r in history]}


def record_cursor_usage(chat_id: str, model: str, tokens: int = 0) -> None:
    with get_conn() as conn:
        conn.execute(
            "INSERT INTO cursor_usage_log (chat_id, model, tokens, at) VALUES (?, ?, ?, unixepoch())",
            (chat_id or "", model or "", max(0, int(tokens or 0))),
        )


def cursor_usage_since(since_epoch: int) -> dict[str, int]:
    with get_conn() as conn:
        row = conn.execute(
            "SELECT COUNT(*) AS turns, COALESCE(SUM(tokens), 0) AS tokens FROM cursor_usage_log WHERE at >= ?",
            (int(since_epoch),),
        ).fetchone()
    if not row:
        return {"turns": 0, "tokens": 0}
    return {"turns": int(row["turns"] or 0), "tokens": int(row["tokens"] or 0)}


def expire_temporary(active):
    with get_conn() as conn:
        for row in conn.execute("SELECT id FROM chats WHERE expires>0 AND expires<=unixepoch()").fetchall():
            if row["id"] not in active:
                conn.execute("DELETE FROM messages WHERE chat_id=?", (row["id"],))
                conn.execute("DELETE FROM chats WHERE id=?", (row["id"],))
