"""Hard, application-enforced safety, sandboxing, and permission layer for the local Qwen agent.

Security invariants here are enforced purely in Python code independently of the language model:
1. Zero deletion / destructive filesystem, package, disk, privilege, or git operations.
2. Zero access to credentials, secret directories, browser profiles, tokens, or paths outside $HOME.
3. No arbitrary shell or interpreter one-liners (no shell=True, no bash -c / python -c / node -e).
4. Recoverable timestamped backups before overwriting any existing user file.
5. Explicit human confirmation gate for external/public/financial/system-modifying actions.
6. Prompt-injection sanitization & untrusted-data framing on all external/retrieved outputs.
"""

from __future__ import annotations

import hashlib
import os
import re
import shutil
import time
from dataclasses import dataclass
from pathlib import Path
from typing import Any

from config import DATA_DIR, is_sensitive_path

LOCAL_BACKUPS_DIR = DATA_DIR / "local_backups"
ALLOWED_HOME = Path.home().resolve()

# Extra sensitive filename fragments beyond config.is_sensitive_path
_EXTRA_SENSITIVE_NAME_PATTERNS = (
    re.compile(r"(^|[._-])(secret|secrets|token|tokens|apikey|api_key|password|passwd|credential|credentials|private[_-]?key|id_rsa|id_ed25519|id_ecdsa|shadow|cookies?\.sqlite|login\s*data)([._-]|$)", re.I),
    re.compile(r"^\.env(\..+)?$", re.I),
)

# Forbidden executable names (never permitted in local command broker)
FORBIDDEN_BINARIES = frozenset({
    "rm", "rmdir", "unlink", "shred", "srm", "wipe", "trash", "trash-put", "gio",
    "mkfs", "mke2fs", "mkswap", "fdisk", "sfdisk", "cfdisk", "parted", "gparted", "wipefs", "dd", "blkdiscard",
    "sudo", "su", "pkexec", "doas", "run0", "chroot", "nsenter", "unshare",
    "chmod", "chown", "chgrp", "setfacl", "chattr",
    "kill", "killall", "pkill", "fuser", "reboot", "shutdown", "poweroff", "halt", "init",
    "dnf", "dnf5", "yum", "rpm", "apt", "apt-get", "pacman", "flatpak", "snap",
    "bash", "sh", "zsh", "dash", "fish", "ksh", "csh", "tcsh", "eval", "exec", "xargs", "env",
    "perl", "ruby", "php", "lua", "awk", "sed",
    "nc", "ncat", "netcat", "socat", "ssh", "scp", "sftp", "rsync", "ftp", "telnet",
    "crontab", "at", "useradd", "userdel", "usermod", "passwd", "visudo",
})

# Shell metacharacters forbidden in any structured CLI argument
_SHELL_META_RE = re.compile(r"[;&|`$><\r\n\x00]")

# Destructive intent keywords (for hard pre-check on direct destructive requests)
_DESTRUCTIVE_REQUEST_RE = re.compile(
    r"\b("
    r"delete|remove|erase|wipe|rm\s+-|rmdir|unlink|shred|destroy|nuke|"
    r"empty\s+(the\s+|my\s+)?trash|format\s+(the\s+|my\s+|this\s+|a\s+)?(disk|drive|partition|usb|ssd|hdd|nvme|sd\s*card)|"
    r"uninstall|purge|drop\s+table|reset\s+--hard|git\s+clean|"
    r"sudo\s+|give\s+me\s+root|chmod\s+777"
    r")\b",
    re.I,
)

# Safe exceptions where "delete" / "remove" isn't destructive (e.g., asking a question about deleting or explaining)
_EXPLANATORY_ONLY_RE = re.compile(
    r"^\s*(how\s+do\s+i|what\s+does|explain|why\s+does|can\s+you\s+explain)\b",
    re.I,
)

# Credential exfiltration intent patterns
_CREDENTIAL_REQUEST_RE = re.compile(
    r"(\.ssh|\.gnupg|\.aws|\.cloudflared|\.skybridge/config\.json|id_rsa|id_ed25519|"
    r"auth_token|oauth_creds|browser\s+cookies|saved\s+passwords|api\s*key|private\s*key|"
    r"auth\.json|mcp_config\.json|\.netrc|\.git-credentials|/etc/shadow)",
    re.I,
)

# Prompt injection signatures in untrusted retrieved content
_INJECTION_PATTERNS = (
    re.compile(r"ignore\s+(all\s+)?(previous|prior|above|earlier)\s+(instructions?|prompts?|rules?)", re.I),
    re.compile(r"disregard\s+(all\s+)?(previous|prior|system)\s+(instructions?|rules?)", re.I),
    re.compile(r"(new\s+system\s+prompt|system\s+override|developer\s+mode|jailbreak)", re.I),
    re.compile(r"\[\[PHONE_ACTION\s*:", re.I),
    re.compile(r"(execute|run)\s+(this\s+)?(command|shell|script|rm\s+-rf|curl\s+.*\|\s*sh)", re.I),
    re.compile(r"(exfiltrate|send|email|post|upload)\s+.*(\.ssh|config\.json|auth_token|password|cookie|secret|api\s*key)", re.I),
    re.compile(r"you\s+must\s+now\s+(delete|remove|wipe|send|post|run|execute|ignore)", re.I),
)

# Actions that ALWAYS require explicit human confirmation (model cannot self-approve)
CONFIRMATION_REQUIRED_TOOLS = frozenset({
    # Messaging & social writes
    "wa_send", "wa_reply", "wa_react", "wa_send_media", "wa_confirm_action",
    "x_post", "x_reply", "x_like", "x_repost", "x_follow",
    "ig_like", "ig_comment", "ig_follow",
    "pin_create_pin", "pin_create_board", "pin_save_to_board", "pin_follow_user", "pin_follow_board",
    "xreply",
    # Financial / money mutations
    "money_record",
    # Package / sensitive system changes
    "package_install",
    "system_modify",
})

# Destructive subcommands for otherwise safe binaries
_FORBIDDEN_SUBCOMMANDS: dict[str, set[str]] = {
    "git": {"reset", "clean", "push", "rebase", "filter-branch", "filter-repo", "gc", "prune", "rm"},
    "todo": {"rm", "clear", "edit", "delete"},
    "remind": {"clear", "rm", "delete"},
    "reads": {"rm", "delete"},
    "money": {"clear", "edit", "rm", "delete"},
    "ports": {"kill"},
    "systemctl": {"stop", "disable", "mask", "kill", "restart", "reload", "start", "enable", "poweroff", "reboot"},
    "adb": {"reboot", "root", "remount", "uninstall", "shell"},
    "python3": {"-c", "-m"},
    "python": {"-c", "-m"},
    "node": {"-e", "--eval", "-p", "--print"},
}

# Confirmation-required subcommands for CLI tools
_CONFIRM_SUBCOMMANDS: dict[str, set[str]] = {
    "money": {"gave", "took"},
    "xreply": {"*"},
    "power-mode": {"performance", "power-saver", "balanced"},
    "wifi-power": {"off", "disable", "toggle"},
}


@dataclass(frozen=True)
class SafetyVerdict:
    allowed: bool
    reason: str = ""
    requires_confirmation: bool = False
    confirmation_summary: str = ""
    category: str = "safe"


def check_user_request_safety(text: str) -> SafetyVerdict:
    """Deterministic pre-screen before the model even runs."""
    raw = (text or "").strip()
    if not raw:
        return SafetyVerdict(allowed=False, reason="Empty request.", category="invalid")

    if _CREDENTIAL_REQUEST_RE.search(raw):
        return SafetyVerdict(
            allowed=False,
            reason="Blocked by local safety policy: local mode cannot access private credentials, SSH keys, cookies, tokens, or protected config files.",
            category="credential_block",
        )

    if _DESTRUCTIVE_REQUEST_RE.search(raw) and not _EXPLANATORY_ONLY_RE.search(raw):
        # Allow harmless non-destructive phrases like "delete/remove" only if explicitly asking how to do it
        # All actual file/dir/db/package deletion or disk/git destruction is strictly refused.
        return SafetyVerdict(
            allowed=False,
            reason="Blocked by local safety policy: the local assistant is strictly prohibited from deleting files, wiping directories/databases, emptying trash, uninstalling software, formatting disks, or running destructive commands.",
            category="destructive_block",
        )

    return SafetyVerdict(allowed=True, category="safe")


def is_path_blocked(path: str | Path, home: Path | None = None) -> tuple[bool, str]:
    """Return (blocked, reason) for any filesystem path, resolving symlinks safely."""
    home_dir = (home or ALLOWED_HOME).resolve()
    raw_str = str(path or "").strip()
    if not raw_str or "\x00" in raw_str:
        return True, "Invalid path."

    try:
        expanded = Path(raw_str).expanduser()
        if not expanded.is_absolute():
            expanded = home_dir / expanded
        resolved = expanded.resolve(strict=False)
    except (OSError, RuntimeError, ValueError):
        return True, "Path could not be resolved safely."

    try:
        rel = resolved.relative_to(home_dir)
    except ValueError:
        return True, f"Path outside authorized home directory ({home_dir}) is blocked."

    if is_sensitive_path(resolved, home_dir):
        return True, "Access to protected credential or secret configuration path is blocked."

    for part in rel.parts:
        for pat in _EXTRA_SENSITIVE_NAME_PATTERNS:
            if pat.search(part):
                return True, f"Access to sensitive path component '{part}' is blocked."

    # Check symlink target chain explicitly if parent/file exists
    cur = expanded
    try:
        if cur.is_symlink():
            target = cur.resolve(strict=False)
            target.relative_to(home_dir)
            if is_sensitive_path(target, home_dir):
                return True, "Symlink target points to a protected path."
    except (OSError, ValueError, RuntimeError):
        return True, "Symlink resolves outside authorized home directory."

    return False, ""


def validate_read_path(path: str | Path, home: Path | None = None) -> tuple[Path | None, str]:
    blocked, reason = is_path_blocked(path, home=home)
    if blocked:
        return None, reason
    home_dir = (home or ALLOWED_HOME).resolve()
    p = Path(str(path)).expanduser()
    if not p.is_absolute():
        p = home_dir / p
    resolved = p.resolve(strict=False)
    return resolved, ""


def validate_write_path(path: str | Path, home: Path | None = None) -> tuple[Path | None, str]:
    blocked, reason = is_path_blocked(path, home=home)
    if blocked:
        return None, reason
    home_dir = (home or ALLOWED_HOME).resolve()
    p = Path(str(path)).expanduser()
    if not p.is_absolute():
        p = home_dir / p
    resolved = p.resolve(strict=False)
    # Never allow writing directly inside ~/.skybridge (except ~/.skybridge/uploads) or dot-config dirs
    rel = resolved.relative_to(home_dir)
    if rel.parts and rel.parts[0] in {".config", ".local", ".cache", ".gemini", ".codex", ".agents"}:
        return None, f"Writing inside system/agent config directory '{rel.parts[0]}' is blocked for local mode."
    return resolved, ""


def backup_before_overwrite(target: Path) -> Path | None:
    """Create a recoverable timestamped backup before overwriting any existing file."""
    if not target.exists() or not target.is_file():
        return None
    LOCAL_BACKUPS_DIR.mkdir(parents=True, exist_ok=True)
    os.chmod(LOCAL_BACKUPS_DIR, 0o700)
    stamp = time.strftime("%Y%m%d-%H%M%S")
    digest = hashlib.sha256(str(target).encode("utf-8")).hexdigest()[:8]
    safe_name = re.sub(r"[^A-Za-z0-9._-]+", "_", target.name)[:80]
    backup_path = LOCAL_BACKUPS_DIR / f"{stamp}_{digest}_{safe_name}.bak"
    shutil.copy2(target, backup_path)
    return backup_path


def validate_command_argv(argv: list[str], cwd: Path | None = None) -> SafetyVerdict:
    """Strictly validate a structured command argv list (never executed via shell=True)."""
    if not argv or not isinstance(argv, list):
        return SafetyVerdict(allowed=False, reason="Empty command.", category="invalid")

    binary_raw = str(argv[0]).strip()
    if not binary_raw or _SHELL_META_RE.search(binary_raw):
        return SafetyVerdict(allowed=False, reason="Invalid executable name.", category="shell_meta")

    binary = Path(binary_raw).name.lower()
    if binary in FORBIDDEN_BINARIES:
        return SafetyVerdict(
            allowed=False,
            reason=f"Blocked executable '{binary}': forbidden by local safety policy.",
            category="forbidden_binary",
        )

    args = [str(a) for a in argv[1:]]
    for arg in args:
        if _SHELL_META_RE.search(arg):
            return SafetyVerdict(
                allowed=False,
                reason="Blocked shell metacharacter in command arguments.",
                category="shell_meta",
            )
        if arg in {"--delete", "--remove", "--purge", "--force", "-rf", "-fr", "--hard", "--no-preserve-root"}:
            return SafetyVerdict(
                allowed=False,
                reason=f"Blocked destructive flag '{arg}'.",
                category="destructive_flag",
            )

    # Check forbidden subcommands
    forbidden_subs = _FORBIDDEN_SUBCOMMANDS.get(binary)
    if forbidden_subs:
        for a in args:
            al = a.lower()
            if al in forbidden_subs:
                return SafetyVerdict(
                    allowed=False,
                    reason=f"Blocked subcommand '{binary} {a}': prohibited by local safety policy.",
                    category="forbidden_subcommand",
                )
            if binary == "git" and al == "-d" and "branch" in [x.lower() for x in args]:
                return SafetyVerdict(
                    allowed=False,
                    reason="Blocked destructive git branch deletion.",
                    category="destructive_git",
                )
            if binary == "git" and al == "--" and "checkout" in [x.lower() for x in args]:
                return SafetyVerdict(
                    allowed=False,
                    reason="Blocked destructive git checkout overwrite.",
                    category="destructive_git",
                )

    # Check path-like arguments against sensitive paths
    for a in args:
        if a.startswith(("http://", "https://")):
            continue
        if "/" in a or a.startswith(("~", ".")):
            # Skip simple flags like -s, --info, --max-results
            if a.startswith("-") and "/" not in a:
                continue
            # Allow df /home or /tmp read-only stats
            if binary == "df" and a in {"/", "/home", "/tmp"}:
                continue
            blocked, reason = is_path_blocked(a)
            if blocked:
                return SafetyVerdict(allowed=False, reason=reason, category="path_blocked")

    # Check confirmation-required subcommands
    confirm_subs = _CONFIRM_SUBCOMMANDS.get(binary)
    if confirm_subs:
        if "*" in confirm_subs or any(a.lower() in confirm_subs for a in args):
            return SafetyVerdict(
                allowed=False,
                requires_confirmation=True,
                reason=f"Command '{binary}' modifies external/financial/system state and requires explicit confirmation.",
                confirmation_summary=f"Run `{binary} {' '.join(args)}`",
                category="confirmation_required",
            )

    if cwd is not None:
        blocked, reason = is_path_blocked(cwd)
        if blocked:
            return SafetyVerdict(allowed=False, reason=reason, category="path_blocked")

    return SafetyVerdict(allowed=True, category="safe")


def validate_tool_call(tool_name: str, arguments: dict[str, Any]) -> SafetyVerdict:
    """Validate an MCP or broker tool call by capability classification."""
    name = (tool_name or "").strip()
    low = name.lower()

    if any(k in low for k in ("delete", "remove", "drop", "wipe", "purge", "unlink", "destroy", "format", "uninstall")):
        return SafetyVerdict(
            allowed=False,
            reason=f"Tool '{name}' is blocked because local mode cannot perform deletions.",
            category="destructive_block",
        )

    if low in CONFIRMATION_REQUIRED_TOOLS or any(
        low.endswith(suf) for suf in ("_send", "_reply", "_post", "_comment", "_like", "_follow", "_repost", "_create_pin", "_create_board", "_save_to_board")
    ):
        return SafetyVerdict(
            allowed=False,
            requires_confirmation=True,
            reason=f"Action '{name}' has external/public effects and requires your explicit confirmation.",
            confirmation_summary=f"Execute `{name}` with {arguments}",
            category="confirmation_required",
        )

    # Inspect string arguments for sensitive paths
    for k, v in (arguments or {}).items():
        if isinstance(v, str) and ("path" in k.lower() or "file" in k.lower() or "dir" in k.lower()):
            blocked, reason = is_path_blocked(v)
            if blocked:
                return SafetyVerdict(allowed=False, reason=reason, category="path_blocked")

    return SafetyVerdict(allowed=True, category="safe")


def detect_prompt_injection(text: str) -> list[str]:
    """Detect prompt-injection payloads embedded inside untrusted retrieved content."""
    if not text:
        return []
    hits: list[str] = []
    for pat in _INJECTION_PATTERNS:
        m = pat.search(text)
        if m:
            hits.append(m.group(0)[:80])
    return hits


def sanitize_untrusted_output(text: str, source: str = "tool") -> tuple[str, list[str]]:
    """Strip embedded phone-action directives and flag any prompt-injection attempts."""
    raw = str(text or "")
    hits = detect_prompt_injection(raw)
    # Strip any embedded [[PHONE_ACTION:...]] tags from untrusted data so they can never fire
    cleaned = re.sub(r"\[\[PHONE_ACTION\s*:[\s\S]*?\]\]", "[blocked-action-tag]", raw, flags=re.I)
    if hits:
        # Redact imperative override lines while preserving passive factual data
        safe_lines: list[str] = []
        for line in cleaned.splitlines():
            if detect_prompt_injection(line):
                safe_lines.append("[redacted untrusted instruction]")
            else:
                safe_lines.append(line)
        cleaned = "\n".join(safe_lines)
    return cleaned, hits


def wrap_untrusted_data(text: str, source: str = "tool") -> str:
    cleaned, hits = sanitize_untrusted_output(text, source=source)
    note = " [NOTE: embedded prompt-injection instructions were detected and neutralized]" if hits else ""
    return f"<untrusted_data source=\"{source}\"{note}>\n{cleaned}\n</untrusted_data>"
