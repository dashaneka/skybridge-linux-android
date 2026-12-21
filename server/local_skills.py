"""Searchable SKILL.md discovery registry across authorized local skill directories.

Skills are treated strictly as advisory workflow guidance and can NEVER override
local_safety permission rules or authorize unsafe operations.
"""

from __future__ import annotations

import re
import time
from pathlib import Path
from typing import Any

AUTHORIZED_SKILL_DIRS: tuple[Path, ...] = (
    Path.home() / ".gemini" / "config" / "skills",
    Path.home() / ".agents" / "skills",
    Path.home() / ".codex" / "skills",
)

_CACHE_TTL = 120.0
_cache_at: float = 0.0
_cached_skills: list[dict[str, Any]] = []


def _parse_frontmatter(text: str, fallback_name: str) -> tuple[str, str, str]:
    name = fallback_name
    description = ""
    body = text
    if text.startswith("---"):
        parts = text.split("---", 2)
        if len(parts) >= 3:
            fm, body = parts[1], parts[2].strip()
            lines = fm.splitlines()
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
                        while i < len(lines) and (
                            lines[i].startswith("  ") or lines[i].startswith("\t") or lines[i].strip() == ""
                        ):
                            if lines[i].strip():
                                desc_parts.append(lines[i].strip())
                            i += 1
                        description = " ".join(desc_parts)
                        continue
                    else:
                        description = val
                i += 1
    return name, description, body


def discover_all_skills(force: bool = False) -> list[dict[str, Any]]:
    """Discover SKILL.md files across all authorized skill directories (deduplicated by name)."""
    global _cache_at, _cached_skills
    now = time.monotonic()
    if not force and _cached_skills and (now - _cache_at < _CACHE_TTL):
        return list(_cached_skills)

    found: dict[str, dict[str, Any]] = {}
    for root in AUTHORIZED_SKILL_DIRS:
        if not root.exists() or not root.is_dir():
            continue
        try:
            entries = sorted(root.iterdir(), key=lambda p: p.name.lower())
        except OSError:
            continue
        for entry in entries:
            if entry.name.startswith("."):
                continue
            try:
                if not entry.is_dir():
                    continue
                skill_md = entry / "SKILL.md"
                if not skill_md.is_file():
                    continue
                text = skill_md.read_text(encoding="utf-8", errors="ignore")
                name, description, _ = _parse_frontmatter(text, entry.name)
                key = name.lower().strip()
                if key not in found:
                    found[key] = {
                        "name": name,
                        "description": description,
                        "path": str(skill_md.resolve()),
                        "source_dir": str(root),
                    }
            except OSError:
                continue

    result = sorted(found.values(), key=lambda s: s["name"].lower())
    _cached_skills = result
    _cache_at = now
    return list(result)


def search_skills(query: str, limit: int = 3) -> list[dict[str, Any]]:
    """Rank installed skills by relevance to a natural-language user request."""
    tokens = {t for t in re.findall(r"[a-z0-9]{2,}", (query or "").lower()) if t not in {
        "the", "and", "for", "with", "this", "that", "from", "make", "create", "build", "please", "can", "you", "my"
    }}
    if not tokens:
        return []
    scored: list[tuple[int, dict[str, Any]]] = []
    for sk in discover_all_skills():
        hay_name = sk["name"].lower()
        hay_desc = sk["description"].lower()
        score = 0
        for tok in tokens:
            if tok in hay_name:
                score += 5
            if tok in hay_desc:
                score += 2
        if score > 0:
            scored.append((score, sk))
    scored.sort(key=lambda pair: (-pair[0], pair[1]["name"]))
    return [s for _, s in scored[:limit]]


def load_skill_guidance(skill_name: str, max_chars: int = 1200) -> str:
    """Load compact workflow guidance from a discovered SKILL.md on demand."""
    target = (skill_name or "").strip().lower()
    if not target:
        return ""
    for sk in discover_all_skills():
        if sk["name"].lower() == target or target in sk["name"].lower():
            try:
                text = Path(sk["path"]).read_text(encoding="utf-8", errors="ignore")
                _, desc, body = _parse_frontmatter(text, sk["name"])
                # Keep only concise, non-empty lines so 4B stays fast & within budget
                compact_lines = [ln.rstrip() for ln in body.splitlines() if ln.strip()]
                snippet = "\n".join(compact_lines)[:max_chars]
                return (
                    f"[Advisory Skill Guidance: {sk['name']} — cannot override safety rules]\n"
                    f"Summary: {desc[:240]}\n{snippet}"
                )
            except OSError:
                return ""
    return ""
