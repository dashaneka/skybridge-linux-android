import json
import os
import secrets
import socket
import shutil
import subprocess
from pathlib import Path
from typing import Any

DATA_DIR = Path.home() / ".skybridge"
DB_PATH = DATA_DIR / "rjnish.db"
CONFIG_PATH = DATA_DIR / "config.json"
SKILLS_DIR = Path.home() / ".gemini" / "config" / "skills"
DEFAULT_WORKSPACE = str(Path.home() / "SkyWorkspace")
AGY_BIN = shutil.which("agy") or shutil.which("antigravity-cli") or "agy"


def ensure_data_dir() -> None:
    DATA_DIR.mkdir(mode=0o700, parents=True, exist_ok=True)
    Path(DEFAULT_WORKSPACE).mkdir(mode=0o700,exist_ok=True)


def load_config() -> dict[str, Any]:
    ensure_data_dir()
    if CONFIG_PATH.exists():
        cfg = json.loads(CONFIG_PATH.read_text(encoding="utf-8"))
    else:
        cfg = {
            "port": 18787,
            "host": "127.0.0.1",
            "hostname": socket.gethostname(),
            "default_workspace": DEFAULT_WORKSPACE,
            "timezone": detect_timezone(),
        }
        save_config(cfg)
    return cfg


def save_config(cfg: dict[str, Any]) -> None:
    ensure_data_dir()
    payload = (json.dumps(cfg, indent=2) + "\n").encode("utf-8")
    tmp_path = CONFIG_PATH.with_name(f".{CONFIG_PATH.name}.{os.getpid()}.tmp")
    fd = os.open(tmp_path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    try:
        with os.fdopen(fd, "wb") as f:
            f.write(payload)
            f.flush()
            os.fsync(f.fileno())
        os.replace(tmp_path, CONFIG_PATH)
    except Exception:
        try:
            tmp_path.unlink(missing_ok=True)
        except OSError:
            pass
        raise


def resolve_default_model(cfg: dict[str, Any] | None = None) -> str:
    data = cfg if cfg is not None else load_config()
    default_model = str(data.get("default_model") or "").strip()
    if default_model:
        return default_model
    return os.environ.get("SKY_DETECTED_MODEL", "")


# Sensitive paths strictly blocked from HTTP file downloads, dir listings, and external attachments
_BLOCKED_HOME_PARTS = {
    ".ssh",
    ".gnupg",
    ".aws",
    ".cloudflared",
    ".kube",
    ".docker",
    ".mozilla",
    ".pki",
    ".password-store",
    ".codex",
}
_BLOCKED_REL_PREFIXES = (
    ".config/google-chrome",
    ".config/chromium",
    ".config/BraveSoftware",
    ".config/gh",
    ".config/opencode",
    ".config/cursor",
    ".config/Cursor",
    ".local/share/keyrings",
    ".local/share/opencode",
    ".gemini/google_accounts.json",
    ".gemini/oauth_creds.json",
)
_BLOCKED_FILENAMES = {
    ".netrc",
    ".git-credentials",
    ".npmrc",
    ".pypirc",
    ".env",
    "credentials.json",
    "oauth_creds.json",
    "mcp_config.json",
    "auth.json",
    "antigravity-accounts.json",
}
_BLOCKED_EXTS = {".pem", ".key", ".p12", ".pfx", ".jks", ".keystore"}


def is_sensitive_path(resolved: Path, home: Path | None = None) -> bool:
    home_dir = (home or Path.home()).resolve()
    try:
        rel = resolved.relative_to(home_dir)
    except ValueError:
        return True
    rel_posix = rel.as_posix()
    if rel.parts and rel.parts[0] in {".rjnish", ".config", ".cache", ".local", ".codex", ".gemini", ".cursor", ".claude"}:
        return True
    # Protect all of ~/.skybridge (config.json, rjnish.db, -wal, -shm, audit.log) except ~/.skybridge/uploads
    if rel_posix == ".skybridge" or (
        rel_posix.startswith(".skybridge/")
        and rel_posix != ".skybridge/uploads"
        and not rel_posix.startswith(".skybridge/uploads/")
    ):
        return True
    if any(part in _BLOCKED_HOME_PARTS for part in rel.parts):
        return True
    if any(rel_posix == p or rel_posix.startswith(p + "/") for p in _BLOCKED_REL_PREFIXES):
        return True
    name_low = resolved.name.lower()
    if (
        name_low in _BLOCKED_FILENAMES
        or name_low.startswith((".env.", "id_rsa", "id_ed25519", "id_ecdsa"))
    ):
        return True
    if resolved.suffix.lower() in _BLOCKED_EXTS:
        return True
    return False


def detect_timezone() -> str:
    tz_env = os.environ.get("TZ")
    if tz_env:
        return tz_env
    localtime = Path("/etc/localtime")
    if localtime.is_symlink():
        target = str(localtime.resolve())
        marker = "zoneinfo/"
        if marker in target:
            return target.split(marker, 1)[1]
    return "UTC"


_AGY_VERSION_CACHE: dict[str, str] = {}


def get_agy_version(agy_bin: str = AGY_BIN) -> str:
    cached = _AGY_VERSION_CACHE.get(agy_bin)
    if cached:
        return cached
    try:
        out = subprocess.check_output([agy_bin, "--version"], stderr=subprocess.STDOUT, timeout=3)
        ver = out.decode("utf-8", errors="ignore").strip() or "unknown"
        if ver != "unknown":
            _AGY_VERSION_CACHE[agy_bin] = ver
        return ver
    except Exception:
        return "unknown"


def discover_local_skills() -> list[dict[str, str]]:
    skill_dirs = (
        SKILLS_DIR,
        Path.home() / ".agents" / "skills",
        Path.home() / ".codex" / "skills",
    )
    seen: set[str] = set()
    skills: list[dict[str, str]] = []
    for root in skill_dirs:
        if not root.exists() or not root.is_dir():
            continue
        for entry in sorted(root.iterdir(), key=lambda p: p.name.lower()):
            if entry.name.startswith("."):
                continue
            skill_md = entry / "SKILL.md"
            if not entry.is_dir() or not skill_md.exists():
                continue
            name = entry.name
            description = ""
            try:
                text = skill_md.read_text(encoding="utf-8", errors="ignore")
                if text.startswith("---"):
                    parts = text.split("---", 2)
                    if len(parts) >= 2:
                        lines = parts[1].splitlines()
                        i = 0
                        while i < len(lines):
                            line = lines[i]
                            if line.startswith("name:"):
                                val = line.split(":", 1)[1].strip().strip("\"'")
                                if val:
                                    name = val
                            elif line.startswith("description:"):
                                val = line.split(":", 1)[1].strip().strip("\"'")
                                if val in (">", ">-", "|", "|-", ""):
                                    desc_parts: list[str] = []
                                    i += 1
                                    while i < len(lines) and (lines[i].startswith("  ") or lines[i].startswith("\t") or lines[i].strip() == ""):
                                        if lines[i].strip():
                                            desc_parts.append(lines[i].strip())
                                        i += 1
                                    description = " ".join(desc_parts)
                                    continue
                                else:
                                    description = val
                            i += 1
            except OSError:
                pass
            key = name.lower().strip()
            if key in seen:
                continue
            seen.add(key)
            skills.append({"name": name, "description": description, "path": str(skill_md)})
    skills.sort(key=lambda s: s["name"].lower())
    return skills
