"""Opt-in Multi-Agent Swarm & Cross-Thread Agent-to-Agent orchestration for rjnish.

Supports three collaboration modes inside any existing chat thread (OFF by default):
- debate   : Parallel research -> Agree/Disagree cross-review -> Final Consensus Verdict
- build    : Role-split parallel execution (e.g. Frontend + Backend) -> Peer integration check
- parallel : Side-by-side parallel answers from multiple models

Also provides:
- Ad-hoc @mention routing (@gemini, @astra, @codex, @claude, @cursor, @local, @BotName)
- Cross-thread context pull & agent-to-agent messaging with strict loop-depth protection
"""

from __future__ import annotations

import asyncio
import json
import logging
import os
import re
import time
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Callable

import codex_runner
import cursor_runner
import database as db
import local_runner
from config import DEFAULT_WORKSPACE, load_config, resolve_default_model

_log = logging.getLogger("rjnish.swarm")

VALID_MODES = ("debate", "build", "parallel")
MAX_SWARM_AGENTS = 4
MAX_CROSS_THREAD_DEPTH = 3


def default_swarm_config() -> dict[str, Any]:
    return {
        "enabled": False,
        "mode": "debate",
        "rounds": 2,
        "agents": [],
        "moderator_id": "",
    }


def normalize_swarm_config(raw: Any) -> dict[str, Any]:
    """Validate and normalize a per-chat swarm configuration dictionary."""
    if isinstance(raw, str):
        raw = raw.strip()
        if not raw:
            return default_swarm_config()
        try:
            raw = json.loads(raw)
        except json.JSONDecodeError:
            return default_swarm_config()
    if not isinstance(raw, dict):
        return default_swarm_config()

    mode = str(raw.get("mode") or "debate").strip().lower()
    if mode not in VALID_MODES:
        mode = "debate"

    try:
        rounds = int(raw.get("rounds") or (2 if mode == "debate" else 1))
    except (TypeError, ValueError):
        rounds = 2 if mode == "debate" else 1
    rounds = max(1, min(3, rounds))

    agents_in = raw.get("agents")
    agents: list[dict[str, Any]] = []
    if isinstance(agents_in, list):
        for idx, item in enumerate(agents_in[:MAX_SWARM_AGENTS]):
            if not isinstance(item, dict):
                continue
            model = str(item.get("model") or "").strip()
            if not model:
                continue
            aid = str(item.get("id") or f"a{idx + 1}").strip()[:24] or f"a{idx + 1}"
            name = str(item.get("name") or _friendly_model_name(model)).strip()[:40]
            role = str(item.get("role") or "").strip()[:48]
            effort = str(item.get("effort") or "").strip().lower()
            if effort not in ("", "low", "medium", "high", "xhigh"):
                effort = ""
            fast = bool(item.get("fast", False))
            agents.append({
                "id": aid,
                "name": name or _friendly_model_name(model),
                "model": model,
                "role": role,
                "effort": effort,
                "fast": fast,
            })

    enabled = bool(raw.get("enabled", False)) and len(agents) >= 2
    mod_id = str(raw.get("moderator_id") or "").strip()
    if not mod_id or not any(a["id"] == mod_id for a in agents):
        mod_id = agents[0]["id"] if agents else ""

    return {
        "enabled": enabled,
        "mode": mode,
        "rounds": rounds,
        "agents": agents,
        "moderator_id": mod_id,
    }


def _friendly_model_name(model_id: str) -> str:
    m = (model_id or "").strip()
    if not m:
        return "Default"
    if m == local_runner.LOCAL_MODEL_ID:
        return "Local Qwen3.5 4B"
    if m == local_runner.AUTO_MODEL_ID:
        return "Auto Smart"
    if m.startswith("codex/"):
        raw = m.removeprefix("codex/")
        return raw.replace("gpt-6.3-astra", "GPT-6.3 Astra").replace("-", " ").title() if "astra" in raw.lower() else raw
    if m.startswith("cursor/"):
        return m.removeprefix("cursor/")
    if m.startswith("opencode/"):
        return m.removeprefix("opencode/")
    return m


def format_agent_badge(agent: dict[str, Any], phase_prefix: str = "") -> str:
    """Build clean human-readable model_used badge for inline chat display."""
    name = (agent.get("name") or _friendly_model_name(agent.get("model", ""))).strip()
    role = (agent.get("role") or "").strip()
    effort = (agent.get("effort") or "").strip()
    fast = bool(agent.get("fast", False))
    detail_parts = []
    if effort:
        detail_parts.append("XHigh" if effort == "xhigh" else effort.capitalize())
    if fast:
        detail_parts.append("Fast")
    model_str = f"{name} ({' · '.join(detail_parts)})" if detail_parts else name

    parts = [p for p in (phase_prefix, role, model_str) if p]
    return " · ".join(parts)[:118]


# --- Ad-hoc @mention resolution in any chat (works even when Swarm is OFF!) ---

_MENTION_TOKEN_RE = re.compile(r"(?:^|\s)@([A-Za-z0-9._:-]{2,36})\b")

_BUILTIN_ALIASES: dict[str, tuple[str, str]] = {
    "local": (local_runner.LOCAL_MODEL_ID, "Local Qwen3.5 4B"),
    "qwen": (local_runner.LOCAL_MODEL_ID, "Local Qwen3.5 4B"),
    "auto": (local_runner.AUTO_MODEL_ID, "Auto Smart"),
}


def resolve_mentions(
    user_message: str,
    available_models: list[dict[str, Any]],
    bots: list[dict[str, Any]] | None = None,
) -> tuple[list[dict[str, Any]], str]:
    """Detect @agent mentions in a prompt.

    Returns (matched_agents, cleaned_message). Supports aliases like @astra, @codex,
    @gemini, @claude, @cursor, @local, @qwen, or any custom bot name.
    """
    tokens = _MENTION_TOKEN_RE.findall(user_message or "")
    if not tokens:
        return [], user_message

    matched: list[dict[str, Any]] = []
    seen_models: set[str] = set()
    bot_list = bots or []

    def _find_model(alias: str) -> dict[str, Any] | None:
        al = alias.lower()
        # Optional effort suffix e.g. @astra:high or @astra-high
        effort = ""
        for suf in ("xhigh", "high", "medium", "low"):
            if al.endswith(":" + suf) or al.endswith("-" + suf):
                effort = suf
                al = al[: -(len(suf) + 1)]
                break

        if al in _BUILTIN_ALIASES:
            mid, lbl = _BUILTIN_ALIASES[al]
            return {"id": f"m_{al}", "name": lbl, "model": mid, "role": "", "effort": effort, "fast": False}

        # Match custom bots by first word / slug
        for b in bot_list:
            bname = re.sub(r"[^a-z0-9]+", "", (b.get("name") or "").lower())
            if bname and (bname == al or bname.startswith(al)) and b.get("model"):
                return {
                    "id": f"bot_{b['id']}",
                    "name": b["name"],
                    "model": b["model"],
                    "role": b.get("role") or "",
                    "effort": effort,
                    "fast": False,
                }

        # Match installed models cleanly
        for m in available_models:
            mid = str(m.get("id") or "")
            mlbl = str(m.get("label") or mid)
            hay = f"{mid} {mlbl}".lower()
            if al == "astra" and ("astra" in hay and mid.startswith("codex/")):
                return {"id": "m_astra", "name": mlbl, "model": mid, "role": "", "effort": effort or m.get("default_effort", "medium"), "fast": False}
            if al == "codex" and mid.startswith("codex/"):
                return {"id": "m_codex", "name": mlbl, "model": mid, "role": "", "effort": effort or m.get("default_effort", "medium"), "fast": False}
            if al == "gemini" and ("gemini" in hay or "neon" in hay) and not mid.startswith(("codex/", "cursor/", "local/", "auto/")):
                return {"id": "m_gemini", "name": mlbl, "model": mid, "role": "", "effort": "", "fast": False}
            if al == "claude" and "claude" in hay and not mid.startswith(("codex/", "cursor/", "local/", "auto/")):
                return {"id": "m_claude", "name": mlbl, "model": mid, "role": "", "effort": "", "fast": False}
            if al == "cursor" and mid.startswith("cursor/"):
                return {"id": "m_cursor", "name": mlbl, "model": mid, "role": "", "effort": "", "fast": False}
            if al in mid.lower() or al in mlbl.lower():
                return {"id": f"m_{al}", "name": mlbl, "model": mid, "role": "", "effort": effort if mid.startswith("codex/") else "", "fast": False}
        return None

    for tok in tokens:
        found = _find_model(tok)
        if found and found["model"] not in seen_models:
            seen_models.add(found["model"])
            matched.append(found)
            if len(matched) >= MAX_SWARM_AGENTS:
                break

    return matched, user_message


@dataclass
class AgentRunResult:
    agent: dict[str, Any]
    text: str = ""
    steps: list[str] = field(default_factory=list)
    duration_seconds: float = 0.0
    error: str = ""
    model_used: str = ""


async def run_single_agent(
    agent: dict[str, Any],
    prompt_text: str,
    *,
    raw_user_message: str,
    bot: dict[str, Any],
    workspace: str,
    env: dict[str, str],
    prior_history: list[dict[str, Any]] | None = None,
    temporary: bool = False,
    on_step: Callable[[str], None] | None = None,
    on_delta: Callable[[str], None] | None = None,
    agy_runner_mod: Any = None,
    chat_key: str = "",
) -> AgentRunResult:
    """Execute one agent (Gemini, Claude, Codex w/ effort+fast, Cursor, OpenCode, or Local Qwen)."""
    t0 = time.monotonic()
    model_id = str(agent.get("model") or "").strip()
    effort = str(agent.get("effort") or "").strip()
    fast = bool(agent.get("fast", False))
    steps: list[str] = []
    chunks: list[str] = []
    error_text = ""

    def _emit_step(lbl: str) -> None:
        if lbl and (not steps or steps[-1] != lbl):
            steps.append(lbl)
            if on_step:
                on_step(lbl)

    def _emit_delta(txt: str) -> None:
        if txt:
            chunks.append(txt)
            if on_delta:
                on_delta(txt)

    if not Path(workspace).is_dir():
        workspace = str(Path.home())

    try:
        if local_runner.is_local_model(model_id):
            async for evt in local_runner.run_turn(
                raw_user_message,
                bot_id=bot.get("id", "main"),
                workspace=workspace,
                prior_history=prior_history,
                mode="local",
            ):
                et = evt.get("type")
                if et == "step":
                    _emit_step(str(evt.get("label") or ""))
                elif et == "delta":
                    _emit_delta(str(evt.get("text") or ""))
                elif et == "error":
                    error_text = str(evt.get("message") or "Local model error")

        elif model_id.startswith(codex_runner.MODEL_PREFIX):
            codex_model = model_id.removeprefix(codex_runner.MODEL_PREFIX)
            attachments = agy_runner_mod._extract_local_attachments(raw_user_message) if agy_runner_mod else []
            async for evt in codex_runner.run_turn(
                codex_model,
                prompt_text,
                None,
                workspace,
                attachments,
                env,
                effort=effort,
                fast=fast,
                temporary=temporary,
            ):
                et = evt.get("type")
                if et == "step":
                    _emit_step(str(evt.get("label") or ""))
                elif et == "delta":
                    _emit_delta(str(evt.get("text") or ""))

        elif model_id.startswith(cursor_runner.MODEL_PREFIX):
            cur_model = model_id.removeprefix(cursor_runner.MODEL_PREFIX)
            async for evt in cursor_runner.run_turn(cur_model, prompt_text, None, workspace, env):
                et = evt.get("type")
                if et == "step":
                    _emit_step(str(evt.get("label") or ""))
                elif et == "delta":
                    _emit_delta(str(evt.get("text") or ""))

        elif model_id.startswith("opencode/") and agy_runner_mod is not None:
            attachments = agy_runner_mod._extract_local_attachments(raw_user_message)
            seen_parts: dict[str, str] = {}
            idx = 0
            async for evt in agy_runner_mod._run_opencode_once(
                chat_key or f"swarm-{agent['id']}",
                bot,
                model_id,
                prompt_text,
                None,
                attachments,
                workspace_override=workspace,
            ):
                et = str(evt.get("type") or "")
                part = evt.get("part") if isinstance(evt.get("part"), dict) else {}
                if et == "text":
                    txt = str(part.get("text") or "")
                    if txt:
                        pid = str(part.get("id") or f"p_{idx}")
                        idx += 1
                        prev = seen_parts.get(pid)
                        delta = txt[len(prev):] if (prev and txt.startswith(prev)) else txt
                        seen_parts[pid] = txt
                        _emit_delta(delta)
                elif et == "error":
                    err_obj = evt.get("error") if isinstance(evt.get("error"), dict) else {}
                    error_text = agy_runner_mod._format_opencode_error(err_obj)

        elif agy_runner_mod is not None:
            got_res = False
            async for evt in agy_runner_mod._run_agy_once(
                chat_key or f"swarm-{agent['id']}",
                bot,
                model_id,
                prompt_text,
                None,
                workspace_override=workspace,
            ):
                et = evt.get("event")
                if et == "step_update":
                    su = evt.get("step_update") or {}
                    if su.get("step_type") == "agent_response":
                        _emit_delta(su.get("text_delta") or "")
                    else:
                        lbl = agy_runner_mod._format_step_label(su)
                        if lbl:
                            _emit_step(lbl)
                elif et == "result":
                    got_res = True
                    res = evt.get("result") or {}
                    if res.get("status", "SUCCESS") != "SUCCESS":
                        error_text = str(res.get("error") or f"Antigravity status: {res.get('status')}")
                    elif res.get("response") and not chunks:
                        _emit_delta(str(res["response"]))
                elif et == "process_error" and not got_res:
                    error_text = str(evt.get("stderr") or f"agy exited with {evt.get('returncode')}")
        else:
            error_text = f"No runner available for model '{model_id}'."
    except asyncio.CancelledError:
        raise
    except Exception as exc:
        error_text = str(exc) or type(exc).__name__

    return AgentRunResult(
        agent=agent,
        text="".join(chunks).strip(),
        steps=steps,
        duration_seconds=round(max(0.1, time.monotonic() - t0), 2),
        error=error_text,
        model_used=format_agent_badge(agent),
    )


def _format_peer_context(results: list[AgentRunResult], exclude_id: str = "") -> str:
    blocks = []
    for r in results:
        if exclude_id and r.agent["id"] == exclude_id:
            continue
        badge = format_agent_badge(r.agent)
        body = r.text if r.text else f"(Error: {r.error})"
        blocks.append(f"### {badge}\n{body[:3600]}")
    return "\n\n".join(blocks)


async def run_swarm_turn(
    *,
    job: Any,
    chat: dict[str, Any],
    bot: dict[str, Any],
    swarm: dict[str, Any],
    user_message: str,
    prior_history: list[dict[str, Any]] | None,
    workspace: str,
    workspace_info: tuple[str, str, str] | None,
    assistant_role: str,
    agy_runner_mod: Any,
) -> dict[str, Any]:
    """Run a full multi-agent Swarm turn inline in the same chat thread.

    Saves each agent's contribution as its own inline message in `chat['id']` as soon as
    it finishes (streaming live via global SSE events), and returns the final message record.
    """
    chat_id = chat["id"]
    bot_id = bot["id"]
    mode = swarm["mode"]
    agents = list(swarm["agents"])
    mod_id = swarm.get("moderator_id") or agents[0]["id"]
    moderator = next((a for a in agents if a["id"] == mod_id), agents[0])
    env = await asyncio.to_thread(agy_runner_mod._live_desktop_env)
    temporary = bool(chat.get("expires"))

    def _publish_step(label: str) -> None:
        if label and (not job.steps or job.steps[-1] != label):
            job.steps.append(label)
            job.publish({"type": "step", "label": label})

    def helper(agent, label, finished=False):
        name = agent["name"]
        job.helpers[name] = label
        _publish_step(f"✓ {name} {label}" if finished else f"{name} · {label}")

    def _save_inline(
        content: str,
        *,
        badge: str,
        steps: list[str],
        duration: float,
        status: str = "done",
    ) -> dict[str, Any]:
        rec = db.add_message(
            bot_id,
            assistant_role,
            content,
            steps=steps,
            duration_seconds=duration,
            status=status,
            chat_id=chat_id,
            model_used=badge,
        )
        agy_runner_mod.publish_global_event({
            "type": "message_done",
            "chat_id": chat_id,
            "message": rec,
            "is_running": True,
        })
        return rec

    roster_desc = "\n".join(
        f"- **{a['name']}** (Role: {a.get('role') or 'Collaborator'}, Model: `{a['model']}`)"
        for a in agents
    )

    # --- ROUND 1 / PHASE 1: Parallel execution across all selected agents ---
    phase1_label = {
        "debate": f"Swarm Round 1 · Researching in parallel ({len(agents)} agents)…",
        "build": f"Swarm Phase 1 · Building in parallel ({len(agents)} agents)…",
        "parallel": f"Swarm · Running {len(agents)} agents in parallel…",
    }[mode]
    _publish_step(phase1_label)

    async def _run_r1(ag: dict[str, Any]) -> AgentRunResult:
        role = ag.get("role") or ("Researcher" if mode == "debate" else "Builder")
        teammates = ", ".join(
            f"{o['name']} ({o.get('role') or 'Peer'})" for o in agents if o["id"] != ag["id"]
        )
        if mode == "build":
            directive = (
                f"[SWARM BUILD MODE — YOUR OWNED ROLE: {role}]\n"
                f"Teammates working in parallel in this same thread/workspace: {teammates}.\n"
                f"Squad:\n{roster_desc}\n\n"
                f"Focus strictly on your **{role}** responsibilities for the user's request below. "
                "Do NOT overwrite files owned by your teammates. State clearly the exact files, APIs/contracts, or components you created/modified so your teammates can integrate cleanly.\n\n"
                f"the user's request:\n{user_message}"
            )
        elif mode == "debate":
            directive = (
                f"[SWARM RESEARCH & DEBATE — ROUND 1 · YOUR ROLE: {role}]\n"
                f"You are researching independently alongside: {teammates}.\n"
                "Give a thorough, concrete, evidence-backed analysis and clear recommendation. "
                "In Round 2 you will compare findings with your teammates, highlight agreements & disagreements, and synthesize a final verdict.\n\n"
                f"the user's request:\n{user_message}"
            )
        else:
            directive = (
                f"[SWARM PARALLEL MODE · YOUR ROLE: {role}]\n"
                f"Answer the user's request thoroughly from your perspective.\n\n"
                f"the user's request:\n{user_message}"
            )

        prompt_text = agy_runner_mod._build_prompt(
            bot,
            directive,
            include_context=True,
            prior_history=prior_history,
            workspace_info=workspace_info,
        )
        helper(ag, "Working…")
        res = await run_single_agent(
            ag,
            prompt_text,
            raw_user_message=directive,
            bot=bot,
            workspace=workspace,
            env=env,
            prior_history=prior_history,
            temporary=temporary,
            on_step=lambda s: helper(ag, s),
            agy_runner_mod=agy_runner_mod,
            chat_key=f"{chat_id}:r1:{ag['id']}",
        )
        helper(ag, "Failed" if res.error else f"finished ({res.duration_seconds}s)", True)
        return res

    r1_results: list[AgentRunResult] = list(await asyncio.gather(*(_run_r1(a) for a in agents)))
    _publish_step(f"✓ {phase1_label.rstrip('…')}")

    # Save each Round 1 agent response inline in the thread (except when mode=='parallel' last item becomes final_message)
    saved_records: list[dict[str, Any]] = []
    phase1_tag = "Round 1" if mode == "debate" else ("Build" if mode == "build" else "")
    for idx, res in enumerate(r1_results):
        badge = format_agent_badge(res.agent, phase_prefix=phase1_tag)
        body = res.text if res.text else f"*(Agent error: {res.error or 'No output'})*"
        # For parallel mode, let the last agent be returned as the final `done` message of the SSE job
        if mode == "parallel" and idx == len(r1_results) - 1:
            job.text = body
            job.publish({"type": "delta", "text": body})
            return {
                "final_text": body,
                "final_model_used": badge,
                "final_steps": res.steps,
                "saved_earlier": saved_records,
            }
        rec = _save_inline(
            body,
            badge=badge,
            steps=res.steps,
            duration=res.duration_seconds,
            status="error" if (res.error and not res.text) else "done",
        )
        saved_records.append(rec)

    # --- ROUND 2 / PHASE 2: Cross-Review (Agree/Disagree) OR Integration Handoff ---
    r2_results: list[AgentRunResult] = []
    if mode == "debate":
        _publish_step("Swarm Round 2 · Cross-reviewing (Agree / Disagree)…")

        async def _run_r2_debate(ag: dict[str, Any]) -> AgentRunResult:
            own = next((r for r in r1_results if r.agent["id"] == ag["id"]), None)
            peers = _format_peer_context(r1_results, exclude_id=ag["id"])
            directive = (
                f"[SWARM RESEARCH & DEBATE — ROUND 2 CROSS-REVIEW]\n"
                f"Original request from the user:\n{user_message}\n\n"
                f"Your Round 1 response:\n{(own.text if own else '')[:2400]}\n\n"
                f"Your teammate(s)' Round 1 response(s):\n{peers}\n\n"
                "Critically compare both results. Respond concisely with these exact sections:\n"
                "1. **Where we agree** (strongest shared conclusions)\n"
                "2. **Where we disagree** (specific claims, trade-offs, or flaws you challenge — be honest, do not blindly agree)\n"
                "3. **Refined stance** (what you keep, revise, or recommend now)"
            )
            prompt_text = agy_runner_mod._build_prompt(
                bot, directive, include_context=False, workspace_info=workspace_info
            )
            helper(ag, "Reviewing peers…")
            res = await run_single_agent(
                ag,
                prompt_text,
                raw_user_message=directive,
                bot=bot,
                workspace=workspace,
                env=env,
                prior_history=None,
                temporary=temporary,
                agy_runner_mod=agy_runner_mod,
                on_step=lambda s: helper(ag, s),
                chat_key=f"{chat_id}:r2:{ag['id']}",
            )
            helper(ag, "Failed" if res.error else f"reviewed ({res.duration_seconds}s)", True)
            return res

        r2_results = list(await asyncio.gather(*(_run_r2_debate(a) for a in agents)))
        _publish_step("✓ Swarm Round 2 · Cross-review complete")

        for res in r2_results:
            badge = format_agent_badge(res.agent, phase_prefix="Cross-Review")
            body = res.text if res.text else f"*(Review error: {res.error or 'No output'})*"
            rec = _save_inline(body, badge=badge, steps=res.steps, duration=res.duration_seconds)
            saved_records.append(rec)

    elif mode == "build":
        _publish_step("Swarm Phase 2 · Peer integration check…")

        async def _run_r2_build(ag: dict[str, Any]) -> AgentRunResult:
            role = ag.get("role") or "Builder"
            own = next((r for r in r1_results if r.agent["id"] == ag["id"]), None)
            peers = _format_peer_context(r1_results, exclude_id=ag["id"])
            directive = (
                f"[SWARM BUILD MODE — PHASE 2 INTEGRATION CHECK · YOUR ROLE: {role}]\n"
                f"Original request:\n{user_message}\n\n"
                f"What you built in Phase 1:\n{(own.text if own else '')[:2200]}\n\n"
                f"What your teammate(s) built in Phase 1:\n{peers}\n\n"
                "Verify that your work integrates cleanly with your teammate(s)' files/APIs/contracts. "
                "If anything mismatches (endpoint names, JSON fields, imports, paths), fix your side now and report clearly what was verified or updated."
            )
            prompt_text = agy_runner_mod._build_prompt(
                bot, directive, include_context=False, workspace_info=workspace_info
            )
            helper(ag, "Checking integration…")
            res = await run_single_agent(
                ag,
                prompt_text,
                raw_user_message=directive,
                bot=bot,
                workspace=workspace,
                env=env,
                prior_history=None,
                temporary=temporary,
                agy_runner_mod=agy_runner_mod,
                on_step=lambda s: helper(ag, s),
                chat_key=f"{chat_id}:r2:{ag['id']}",
            )
            helper(ag, "Failed" if res.error else f"verified ({res.duration_seconds}s)", True)
            return res

        r2_results = list(await asyncio.gather(*(_run_r2_build(a) for a in agents)))
        _publish_step("✓ Swarm Phase 2 · Integration check complete")

        for res in r2_results:
            badge = format_agent_badge(res.agent, phase_prefix="Integration")
            body = res.text if res.text else f"*(Integration error: {res.error or 'No output'})*"
            rec = _save_inline(body, badge=badge, steps=res.steps, duration=res.duration_seconds)
            saved_records.append(rec)

    # --- FINAL SYNTHESIS / VERDICT (Moderator streams live to phone!) ---
    verdict_title = "Final Consensus" if mode == "debate" else "Final Build Summary"
    helper(moderator, f"Writing {verdict_title.lower()}…")

    all_r1 = _format_peer_context(r1_results)
    all_r2 = _format_peer_context(r2_results) if r2_results else ""
    if mode == "debate":
        synth_directive = (
            f"[SWARM FINAL CONSENSUS SYNTHESIS]\n"
            f"Original request from the user:\n{user_message}\n\n"
            f"== ROUND 1 INDEPENDENT RESEARCH ==\n{all_r1}\n\n"
            f"== ROUND 2 CROSS-REVIEW (AGREE / DISAGREE) ==\n{all_r2}\n\n"
            "Produce the **Final Verdict** for the user in clean mobile markdown:\n"
            "- **Consensus (Agreed by all)**\n"
            "- **Key Disagreements & Resolution** (who had stronger evidence and why)\n"
            "- **Final Recommendation / Actionable Answer**"
        )
    else:
        synth_directive = (
            f"[SWARM FINAL BUILD & INTEGRATION SUMMARY]\n"
            f"Original request from the user:\n{user_message}\n\n"
            f"== PHASE 1 BUILD OUTPUTS ==\n{all_r1}\n\n"
            f"== PHASE 2 INTEGRATION CHECKS ==\n{all_r2}\n\n"
            "Give the user one crisp **Final Build Summary**: what each agent built, how frontend/backend or modules connect, any files/links created, and any remaining caveats."
        )

    synth_prompt = agy_runner_mod._build_prompt(
        bot, synth_directive, include_context=False, workspace_info=workspace_info
    )
    synth_res = await run_single_agent(
        moderator,
        synth_prompt,
        raw_user_message=synth_directive,
        bot=bot,
        workspace=workspace,
        env=env,
        prior_history=None,
        temporary=temporary,
        on_delta=lambda d: (setattr(job, "text", job.text + d), job.publish({"type": "delta", "text": d})),
        agy_runner_mod=agy_runner_mod,
        on_step=lambda s: helper(moderator, s),
        chat_key=f"{chat_id}:verdict:{moderator['id']}",
    )
    _publish_step(f"✓ {verdict_title} ready ({synth_res.duration_seconds}s)")

    final_text = synth_res.text or job.text.strip() or f"*(Synthesis error: {synth_res.error})*"
    if not job.text.strip() and final_text:
        job.text = final_text
        job.publish({"type": "delta", "text": final_text})

    final_badge = format_agent_badge(moderator, phase_prefix=verdict_title)
    return {
        "final_text": final_text,
        "final_model_used": final_badge,
        "final_steps": list(job.steps),
        "saved_earlier": saved_records,
    }


# --- Cross-Thread Context & Agent-to-Agent Talk ---

async def cross_thread_agent_talk(
    *,
    source_chat_id: str = "",
    target_chat_id: str = "",
    target_model: str = "",
    target_effort: str = "",
    target_fast: bool = False,
    target_role: str = "",
    prompt: str,
    post_to_target: bool = False,
    post_to_source: bool = False,
    depth: int = 0,
    agy_runner_mod: Any,
) -> dict[str, Any]:
    """Allow any agent to talk to another agent in the same thread or another thread with full context."""
    if depth >= MAX_CROSS_THREAD_DEPTH:
        return {
            "ok": False,
            "error": f"Agent-to-agent hop limit reached (max depth {MAX_CROSS_THREAD_DEPTH}) to prevent infinite loops.",
        }

    cfg = load_config()
    src_chat = db.get_chat(source_chat_id) if source_chat_id else None
    tgt_chat = db.get_chat(target_chat_id) if target_chat_id else None
    active_chat = tgt_chat or src_chat

    bot_id = (active_chat.get("bot_id") if active_chat else "main") or "main"
    bot = db.get_bot(bot_id) or {"id": "main", "name": "rjnish", "workspace": DEFAULT_WORKSPACE, "system_prompt": "", "skills": []}

    effective_model = (
        target_model.strip()
        or (tgt_chat.get("model") if tgt_chat else "")
        or bot.get("model")
        or resolve_default_model(cfg)
    ).strip()

    effective_effort = target_effort.strip() or (tgt_chat.get("effort") if tgt_chat else "") or ""
    effective_fast = bool(target_fast or (tgt_chat.get("fast") if tgt_chat else False))
    workspace = (
        (tgt_chat.get("worktree_path") or tgt_chat.get("workspace") if tgt_chat else "")
        or (src_chat.get("worktree_path") or src_chat.get("workspace") if src_chat else "")
        or bot.get("workspace")
        or cfg.get("default_workspace")
        or DEFAULT_WORKSPACE
    )

    # Assemble rich cross-thread context from target thread (and source thread if different)
    context_sections: list[str] = []
    if tgt_chat:
        tgt_msgs = db.list_messages(tgt_chat["bot_id"], limit=16, chat_id=tgt_chat["id"])
        lines = []
        for m in tgt_msgs[-12:]:
            who = "the user" if m["role"] == "user" else (m.get("model_used") or "Assistant")
            lines.append(f"[{who}]: {str(m['content'])[:700]}")
        context_sections.append(
            f"=== TARGET THREAD CONTEXT: \"{tgt_chat['title']}\" (id={tgt_chat['id']}, workspace={tgt_chat.get('workspace') or workspace}) ===\n"
            + ("\n".join(lines) if lines else "(No prior messages)")
        )

    if src_chat and (not tgt_chat or src_chat["id"] != tgt_chat["id"]):
        src_msgs = db.list_messages(src_chat["bot_id"], limit=10, chat_id=src_chat["id"])
        lines = []
        for m in src_msgs[-8:]:
            who = "the user" if m["role"] == "user" else (m.get("model_used") or "Assistant")
            lines.append(f"[{who}]: {str(m['content'])[:500]}")
        context_sections.append(
            f"=== CALLING THREAD CONTEXT: \"{src_chat['title']}\" (id={src_chat['id']}) ===\n"
            + ("\n".join(lines) if lines else "(No prior messages)")
        )

    role_line = f"Your role: {target_role}\n" if target_role else ""
    full_prompt = (
        f"[AGENT-TO-AGENT CONSULTATION · hop {depth + 1}/{MAX_CROSS_THREAD_DEPTH}]\n"
        f"{role_line}"
        "Another rjnish agent is consulting you with full thread context so the user does not need to switch threads. "
        "Reply directly, accurately, and concisely.\n\n"
        + ("\n\n".join(context_sections) + "\n\n" if context_sections else "")
        + f"=== MESSAGE FOR YOU ===\n{prompt.strip()}"
    )

    agent_spec = {
        "id": "consult",
        "name": _friendly_model_name(effective_model),
        "model": effective_model,
        "role": target_role,
        "effort": effective_effort,
        "fast": effective_fast,
    }
    env = await asyncio.to_thread(agy_runner_mod._live_desktop_env)
    env = dict(env)
    env["RJNISH_AGENT_HOP_DEPTH"] = str(depth + 1)

    res = await run_single_agent(
        agent_spec,
        full_prompt,
        raw_user_message=full_prompt,
        bot=bot,
        workspace=workspace,
        env=env,
        prior_history=None,
        temporary=False,
        agy_runner_mod=agy_runner_mod,
        chat_key=f"consult:{tgt_chat['id'] if tgt_chat else source_chat_id}:{int(time.time())}",
    )

    badge = format_agent_badge(agent_spec, phase_prefix="Agent Consult")
    if post_to_target and tgt_chat and res.text:
        db.add_message(
            tgt_chat["bot_id"],
            "assistant",
            f"**[Cross-thread message from `{src_chat['title'] if src_chat else 'another chat'}`]**\n> {prompt.strip()}\n\n{res.text}",
            steps=res.steps,
            duration_seconds=res.duration_seconds,
            status="done",
            chat_id=tgt_chat["id"],
            model_used=badge,
        )
    if post_to_source and src_chat and res.text:
        rec = db.add_message(
            src_chat["bot_id"],
            "assistant",
            res.text,
            steps=res.steps,
            duration_seconds=res.duration_seconds,
            status="done",
            chat_id=src_chat["id"],
            model_used=badge,
        )
        agy_runner_mod.publish_global_event({
            "type": "message_done",
            "chat_id": src_chat["id"],
            "message": rec,
            "is_running": agy_runner_mod.is_chat_running(src_chat["id"]),
        })

    return {
        "ok": not bool(res.error and not res.text),
        "model_used": badge,
        "model_id": effective_model,
        "effort": effective_effort,
        "duration_seconds": res.duration_seconds,
        "reply": res.text,
        "error": res.error,
        "target_chat_id": tgt_chat["id"] if tgt_chat else "",
        "target_chat_title": tgt_chat["title"] if tgt_chat else "",
    }
