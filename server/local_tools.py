"""Validated workstation command broker, safe file tools, media downloader, and sketch graph builder.

Every command runs via subprocess with shell=False and passes local_safety.validate_command_argv.
No delete tools exist; overwrites always create recoverable backups first.
"""

from __future__ import annotations

import asyncio
import json
import os
import re
import shutil
import subprocess
import time
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Any

import database as db
from local_safety import (
    ALLOWED_HOME,
    backup_before_overwrite,
    is_path_blocked,
    sanitize_untrusted_output,
    validate_command_argv,
    validate_read_path,
    validate_write_path,
)

# Curated catalog of installed workstation CLIs discovered dynamically on startup
KNOWN_CLI_SPECS: dict[str, dict[str, Any]] = {
    "battery": {"desc": "Laptop battery percentage & charging status", "safe_args": ["-s"], "category": "SYSTEM"},
    "df": {"desc": "Disk storage availability", "safe_args": ["-h", "/home"], "category": "SYSTEM"},
    "free": {"desc": "RAM & swap availability", "safe_args": ["-h"], "category": "SYSTEM"},
    "uptime": {"desc": "System uptime and load average", "safe_args": [], "category": "SYSTEM"},
    "weather": {"desc": "Current weather or forecast", "safe_args": ["-s"], "category": "SYSTEM"},
    "ports": {"desc": "List listening TCP/UDP network ports", "safe_args": [], "category": "SYSTEM"},
    "codexusage": {"desc": "Check Codex usage summary", "safe_args": [], "category": "SYSTEM"},
    "todo": {"desc": "Personal todo list (list, count, add, done, undo)", "safe_args": ["list"], "category": "SYSTEM"},
    "remind": {"desc": "Quick reminders (list, or <time> <message>)", "safe_args": ["list"], "category": "SYSTEM"},
    "money": {"desc": "Debt/loan tracker (list, summary, history; writes need confirmation)", "safe_args": ["summary"], "category": "SYSTEM"},
    "reads": {"desc": "Saved bookmarks (list, search, tags, count, add)", "safe_args": ["list"], "category": "SYSTEM"},
    "power-mode": {"desc": "Check/switch Linux power profile", "safe_args": [], "category": "SYSTEM"},
    "wifi-power": {"desc": "Check Wi-Fi power management status", "safe_args": [], "category": "SYSTEM"},
    "theme-sync": {"desc": "Check or sync desktop theme", "safe_args": ["status"], "category": "SYSTEM"},
    "rjs": {"desc": "Inspect (--info URL) or download (-o DIR URL) media from YouTube/X/IG/TikTok/Pinterest", "safe_args": ["--version"], "category": "MEDIA"},
    "yt-dlp": {"desc": "Inspect or download online video metadata/media", "safe_args": ["--version"], "category": "MEDIA"},
    "ffmpeg": {"desc": "Inspect or convert audio/video files", "safe_args": ["-version"], "category": "MEDIA"},
    "ffprobe": {"desc": "Read media file metadata", "safe_args": ["-version"], "category": "MEDIA"},
    "rjplayer": {"desc": "Local media player status", "safe_args": ["--help"], "category": "MEDIA"},
    "wallforge": {"desc": "Wallpaper generator utility", "safe_args": ["--help"], "category": "MEDIA"},
    "wallpaper": {"desc": "Wallpaper manager", "safe_args": ["--help"], "category": "MEDIA"},
    "change-wallpaper": {"desc": "Switch desktop wallpaper", "safe_args": ["--help"], "category": "MEDIA"},
    "getpin": {"desc": "Fetch Pinterest pin media", "safe_args": ["--help"], "category": "MEDIA"},
    "my-pin": {"desc": "Pinterest helper CLI", "safe_args": ["--help"], "category": "MEDIA"},
    "pinterest": {"desc": "Pinterest CLI helper", "safe_args": ["--help"], "category": "MEDIA"},
    "xurl": {"desc": "X/Twitter URL helper", "safe_args": ["--help"], "category": "MEDIA"},
    "html-to-docx": {"desc": "Convert HTML file to DOCX", "safe_args": ["--help"], "category": "FILES"},
    "docx-to-html": {"desc": "Convert DOCX file to HTML", "safe_args": ["--help"], "category": "FILES"},
    "weasyprint": {"desc": "Render HTML to PDF", "safe_args": ["--version"], "category": "FILES"},
    "git": {"desc": "Read-only git info (status, log, branch, diff)", "safe_args": ["status", "-sb"], "category": "DEV"},
    "adb": {"desc": "List connected Android devices (devices)", "safe_args": ["devices"], "category": "DEV"},
    "python3": {"desc": "Python runtime version / approved script execution", "safe_args": ["--version"], "category": "DEV"},
    "node": {"desc": "Node.js runtime version", "safe_args": ["--version"], "category": "DEV"},
    "flutter": {"desc": "Flutter SDK tool", "safe_args": ["--version"], "category": "DEV"},
    "systemctl": {"desc": "Check service active status (is-active SERVICE)", "safe_args": ["is-active"], "category": "SYSTEM"},
    "ls": {"desc": "List directory contents", "safe_args": ["-la"], "category": "FILES"},
    "pwd": {"desc": "Show current working directory", "safe_args": [], "category": "FILES"},
}

ALLOWED_CLI_BINARIES = frozenset(KNOWN_CLI_SPECS.keys()) | frozenset({"uname", "date", "whoami", "du", "wc", "head", "tail"})

_ANSI_RE = re.compile(r"\x1b\[[0-9;]*[a-zA-Z]")
_discovered_cache: tuple[float, list[dict[str, Any]]] | None = None


def _extended_path() -> str:
    extra = [
        str(Path.home() / ".local" / "bin"),
        str(Path.home() / ".cargo" / "bin"),
        str(Path.home() / "Android" / "Sdk" / "platform-tools"),
        "/usr/local/bin",
        "/usr/bin",
        "/bin",
    ]
    return ":".join(extra + [os.environ.get("PATH", "")])


def discover_available_clis(force: bool = False) -> list[dict[str, Any]]:
    """Dynamically discover which known workstation CLIs are installed right now."""
    global _discovered_cache
    now = time.monotonic()
    if not force and _discovered_cache and (now - _discovered_cache[0] < 300.0):
        return list(_discovered_cache[1])
    path_env = _extended_path()
    found: list[dict[str, Any]] = []
    for name, meta in KNOWN_CLI_SPECS.items():
        resolved = shutil.which(name, path=path_env)
        if resolved:
            found.append({
                "name": name,
                "path": resolved,
                "desc": meta["desc"],
                "category": meta["category"],
            })
    _discovered_cache = (now, found)
    return list(found)


def run_safe_cli(
    argv: list[str],
    *,
    cwd: str | Path | None = None,
    timeout: float = 25.0,
    max_output: int = 3200,
) -> dict[str, Any]:
    """Execute a validated, structured command with shell=False, timeout, and output cap."""
    if not argv:
        return {"ok": False, "error": "Empty command."}
    bin_name = Path(str(argv[0])).name
    if bin_name not in ALLOWED_CLI_BINARIES:
        return {
            "ok": False,
            "blocked": True,
            "error": f"Command '{bin_name}' is not in the authorized local command broker.",
        }

    work_dir = Path(cwd).expanduser().resolve() if cwd else ALLOWED_HOME
    verdict = validate_command_argv(argv, cwd=work_dir)
    if not verdict.allowed:
        return {
            "ok": False,
            "blocked": not verdict.requires_confirmation,
            "requires_confirmation": verdict.requires_confirmation,
            "confirmation_summary": verdict.confirmation_summary,
            "error": verdict.reason,
        }

    path_env = _extended_path()
    resolved_bin = shutil.which(bin_name, path=path_env)
    if not resolved_bin:
        return {"ok": False, "error": f"Tool '{bin_name}' is not installed on this workstation."}

    final_argv = [resolved_bin] + [str(a) for a in argv[1:]]
    env = dict(os.environ)
    env["PATH"] = path_env
    env["NO_COLOR"] = "1"
    env["LC_ALL"] = "C.UTF-8"

    t0 = time.monotonic()
    try:
        proc = subprocess.run(
            final_argv,
            cwd=str(work_dir),
            capture_output=True,
            text=True,
            errors="replace",
            stdin=subprocess.DEVNULL,
            timeout=timeout,
            env=env,
            shell=False,
        )
        elapsed = round(time.monotonic() - t0, 3)
        raw_out = _ANSI_RE.sub("", proc.stdout or "").strip()
        raw_err = _ANSI_RE.sub("", proc.stderr or "").strip()
        combined = raw_out or raw_err
        clean_out, injection_hits = sanitize_untrusted_output(combined[:max_output], source=f"cli:{bin_name}")
        return {
            "ok": proc.returncode == 0,
            "command": " ".join([bin_name] + [str(a) for a in argv[1:]]),
            "exit_code": proc.returncode,
            "seconds": elapsed,
            "output": clean_out,
            "stderr": raw_err[:600] if proc.returncode != 0 else "",
            "injection_detected": injection_hits,
        }
    except subprocess.TimeoutExpired:
        return {"ok": False, "command": bin_name, "error": f"Command '{bin_name}' timed out after {int(timeout)}s."}
    except Exception as exc:
        return {"ok": False, "command": bin_name, "error": f"Execution error: {exc}"}


async def arun_safe_cli(
    argv: list[str],
    *,
    cwd: str | Path | None = None,
    timeout: float = 25.0,
    max_output: int = 3200,
) -> dict[str, Any]:
    return await asyncio.to_thread(run_safe_cli, argv, cwd=cwd, timeout=timeout, max_output=max_output)


# --- Safe Python Filesystem Tools (no raw shell, symlink-safe, auto-backup on overwrite) ---

_DOC_EXTS = {".pdf", ".docx", ".doc", ".txt", ".md", ".rtf", ".odt", ".csv", ".xlsx", ".pptx", ".html"}


def tool_find_files(
    directory: str = "~/Downloads",
    query: str = "",
    kind: str = "any",
    limit: int = 20,
) -> dict[str, Any]:
    """Safely search for files inside an authorized directory under $HOME."""
    base, err = validate_read_path(directory)
    if err or base is None:
        return {"ok": False, "blocked": True, "error": err or "Invalid directory."}
    if not base.exists() or not base.is_dir():
        return {"ok": False, "error": f"Directory not found: {base}"}

    q = (query or "").strip().lower()
    # Ignore generic search filler words when user asks "find a document in Downloads"
    if q in {"document", "documents", "doc", "docs", "file", "files", "any", "*"}:
        if kind == "any" and q in {"document", "documents", "doc", "docs"}:
            kind = "document"
        q = ""

    matches: list[dict[str, Any]] = []
    scanned = 0
    for root, dirs, files in os.walk(base):
        # Prune hidden and sensitive subdirectories
        dirs[:] = [d for d in dirs if not d.startswith(".") and not is_path_blocked(Path(root) / d)[0]]
        for fname in files:
            if fname.startswith("."):
                continue
            scanned += 1
            if scanned > 4000:
                break
            fpath = Path(root) / fname
            if is_path_blocked(fpath)[0]:
                continue
            ext = fpath.suffix.lower()
            if kind == "document" and ext not in _DOC_EXTS:
                continue
            if kind == "image" and ext not in {".png", ".jpg", ".jpeg", ".webp", ".gif"}:
                continue
            if kind == "video" and ext not in {".mp4", ".mkv", ".mov", ".webm"}:
                continue
            if q and q not in fname.lower():
                continue
            try:
                st = fpath.stat()
                matches.append({
                    "name": fname,
                    "path": str(fpath.resolve()),
                    "size_bytes": st.st_size,
                    "size_human": _human_size(st.st_size),
                    "mtime": int(st.st_mtime),
                    "ext": ext.lstrip("."),
                })
            except OSError:
                continue
        if scanned > 4000:
            break

    matches.sort(key=lambda m: m["mtime"], reverse=True)
    return {
        "ok": True,
        "directory": str(base),
        "count": len(matches),
        "files": matches[: max(1, min(limit, 30))],
    }


def tool_list_files(directory: str = "~", limit: int = 30) -> dict[str, Any]:
    base, err = validate_read_path(directory)
    if err or base is None:
        return {"ok": False, "blocked": True, "error": err or "Invalid directory."}
    if not base.exists() or not base.is_dir():
        return {"ok": False, "error": f"Directory not found: {base}"}
    entries = []
    for child in sorted(base.iterdir(), key=lambda p: (not p.is_dir(), p.name.lower())):
        if child.name.startswith("."):
            continue
        if is_path_blocked(child)[0]:
            continue
        try:
            st = child.stat()
            entries.append({
                "name": child.name,
                "path": str(child.resolve()),
                "is_dir": child.is_dir(),
                "size_human": "" if child.is_dir() else _human_size(st.st_size),
            })
        except OSError:
            continue
        if len(entries) >= limit:
            break
    return {"ok": True, "directory": str(base), "count": len(entries), "entries": entries}


def tool_read_file(path: str, max_chars: int = 3000) -> dict[str, Any]:
    resolved, err = validate_read_path(path)
    if err or resolved is None:
        return {"ok": False, "blocked": True, "error": err or "Invalid file path."}
    if not resolved.is_file():
        return {"ok": False, "error": f"File not found: {resolved}"}
    try:
        raw = resolved.read_text(encoding="utf-8", errors="replace")[:max_chars]
        clean, hits = sanitize_untrusted_output(raw, source=f"file:{resolved.name}")
        return {
            "ok": True,
            "path": str(resolved),
            "name": resolved.name,
            "size_bytes": resolved.stat().st_size,
            "content": clean,
            "injection_detected": hits,
        }
    except OSError as exc:
        return {"ok": False, "error": f"Could not read file: {exc}"}


def tool_create_file(path: str, content: str, *, allow_overwrite: bool = True) -> dict[str, Any]:
    """Create a text/markdown/code file safely inside $HOME; backs up existing files before overwrite."""
    resolved, err = validate_write_path(path)
    if err or resolved is None:
        return {"ok": False, "blocked": True, "error": err or "Invalid destination path."}

    backup_path: Path | None = None
    if resolved.exists():
        if not allow_overwrite:
            return {"ok": False, "error": f"File already exists: {resolved}"}
        if resolved.is_dir():
            return {"ok": False, "error": f"Path is a directory: {resolved}"}
        backup_path = backup_before_overwrite(resolved)

    try:
        resolved.parent.mkdir(parents=True, exist_ok=True)
        resolved.write_text(content, encoding="utf-8")
        # Verify written file on disk
        actual_size = resolved.stat().st_size
        return {
            "ok": True,
            "path": str(resolved),
            "name": resolved.name,
            "size_bytes": actual_size,
            "size_human": _human_size(actual_size),
            "backup_path": str(backup_path) if backup_path else "",
            "verified": resolved.is_file(),
        }
    except OSError as exc:
        return {"ok": False, "error": f"Failed to write file: {exc}"}


def tool_download_image(url: str, filename_hint: str = "image", subdir: str = "Downloads/rjnish-local") -> dict[str, Any]:
    """Download a validated HTTP/HTTPS image into ~/Downloads/rjnish-local/ and verify on disk."""
    parsed = urllib.parse.urlparse((url or "").strip())
    if parsed.scheme not in ("http", "https") or not parsed.netloc:
        return {"ok": False, "error": "Invalid image URL."}
    # Prevent SSRF to localhost/private IPs
    host = (parsed.hostname or "").lower()
    if host in {"localhost", "127.0.0.1", "::1", "0.0.0.0"} or host.startswith(("10.", "192.168.", "169.254.")):
        return {"ok": False, "blocked": True, "error": "Downloading from local/private network addresses is blocked."}

    dest_dir, err = validate_write_path(ALLOWED_HOME / subdir)
    if err or dest_dir is None:
        return {"ok": False, "blocked": True, "error": err}
    dest_dir.mkdir(parents=True, exist_ok=True)

    ext = Path(parsed.path).suffix.lower()
    if ext not in {".jpg", ".jpeg", ".png", ".webp", ".gif"}:
        ext = ".jpg"
    safe_stem = re.sub(r"[^A-Za-z0-9._-]+", "_", filename_hint).strip("._")[:50] or "media"
    dest = dest_dir / f"{safe_stem}_{int(time.time())}{ext}"
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 rjnish-local/1.0"})
        with urllib.request.urlopen(req, timeout=18) as resp:
            data = resp.read(25 * 1024 * 1024)  # 25 MB cap
        if len(data) < 256:
            return {"ok": False, "error": "Downloaded content too small to be a valid image."}
        dest.write_bytes(data)
        return {
            "ok": True,
            "path": str(dest.resolve()),
            "name": dest.name,
            "size_bytes": len(data),
            "size_human": _human_size(len(data)),
            "url": url,
            "verified": dest.is_file() and dest.stat().st_size == len(data),
        }
    except Exception as exc:
        return {"ok": False, "error": f"Image download failed: {exc}"}


def tool_list_routines(bot_id: str | None = None) -> dict[str, Any]:
    routines = db.list_routines(bot_id)
    return {
        "ok": True,
        "count": len(routines),
        "routines": [
            {
                "id": r["id"],
                "name": r["name"],
                "cron": r["cron"],
                "timezone": r.get("timezone", "UTC"),
                "enabled": bool(r.get("enabled", True)),
                "prompt": (r.get("prompt") or "")[:120],
                "last_run_at": r.get("last_run_at") or "",
            }
            for r in routines
        ],
    }


def tool_build_sketch_graph_html(
    title: str,
    labels: list[str],
    values: list[float],
    unit: str = "",
    subtitle: str = "",
) -> str:
    """Build a self-contained inline HTML/SVG sketch-style graph rendered natively by rjnish."""
    safe_title = _html_esc(title or "Benchmark Graph")
    safe_sub = _html_esc(subtitle or "Hand-drawn sketch summary")
    pairs = list(zip(labels[:8], values[:8])) or [("Sample A", 5.26), ("Sample B", 7.12)]
    max_val = max((float(v) for _, v in pairs), default=1.0) or 1.0
    palette = ["#D6684E", "#4A7C59", "#3B6E8C", "#B8860B", "#7A5C99", "#C45B4B"]

    bar_rows: list[str] = []
    svg_h = 84 + len(pairs) * 52
    for idx, (lbl, val) in enumerate(pairs):
        y = 66 + idx * 52
        frac = max(0.04, min(1.0, float(val) / max_val))
        bar_w = round(frac * 210, 1)
        color = palette[idx % len(palette)]
        val_txt = f"{val:g}{unit}"
        bar_rows.append(
            f'<text x="16" y="{y + 16}" font-size="13" fill="#1F1E1C" font-weight="600">{_html_esc(str(lbl)[:22])}</text>'
            f'<rect x="16" y="{y + 23}" width="{bar_w}" height="18" rx="4" fill="{color}" fill-opacity="0.24" stroke="{color}" stroke-width="2" stroke-dasharray="280 2"/>'
            f'<rect x="17.5" y="{y + 24.5}" width="{bar_w}" height="18" rx="4" fill="none" stroke="{color}" stroke-width="1.2" stroke-opacity="0.7"/>'
            f'<text x="{24 + bar_w}" y="{y + 37}" font-size="12.5" fill="#1F1E1C" font-weight="700">{_html_esc(val_txt)}</text>'
        )

    return (
        "```html\n"
        "<div style=\"background:#FAF9F5;color:#1F1E1C;border:1.5px solid #E2DDD2;border-radius:18px;padding:16px;font-family:'Comic Sans MS','Patrick Hand',system-ui,sans-serif;\">\n"
        f"  <div style=\"font-size:17px;font-weight:700;margin-bottom:2px;\">{safe_title}</div>\n"
        f"  <div style=\"font-size:12px;color:#6E6A61;margin-bottom:10px;\">{safe_sub}</div>\n"
        f"  <svg viewBox=\"0 0 320 {svg_h}\" width=\"100%\" style=\"display:block;overflow:visible;\">\n"
        f"    <line x1=\"16\" y1=\"50\" x2=\"304\" y2=\"50\" stroke=\"#D6D0C4\" stroke-width=\"1.4\" stroke-dasharray=\"5 3\"/>\n"
        f"    {''.join(bar_rows)}\n"
        "  </svg>\n"
        "</div>\n"
        "```"
    )


def build_phone_action_tag(action_type: str, params: dict[str, Any]) -> str:
    """Emit the exact native Android [[PHONE_ACTION:{...}]] protocol tag."""
    payload: dict[str, Any] = {"type": action_type}
    payload.update(params)
    return f"[[PHONE_ACTION:{json.dumps(payload, separators=(',', ':'), ensure_ascii=False)}]]"


def _human_size(num: int) -> str:
    val = float(max(0, num))
    for unit in ("B", "KB", "MB", "GB"):
        if val < 1024.0 or unit == "GB":
            return f"{int(val)} {unit}" if unit == "B" else f"{val:.1f} {unit}"
        val /= 1024.0
    return f"{num} B"


def _html_esc(s: str) -> str:
    return (
        s.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace('"', "&quot;")
    )
