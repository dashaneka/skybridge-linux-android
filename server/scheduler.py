import logging
from apscheduler.schedulers.asyncio import AsyncIOScheduler
from apscheduler.triggers.cron import CronTrigger

import agy_runner
import database as db

logger = logging.getLogger("rjnish.scheduler")
scheduler = AsyncIOScheduler()


async def execute_routine(routine_id: str) -> dict:
    routine = db.get_routine(routine_id)
    if not routine:
        return {"ok": False, "error": "Routine not found"}

    bot = db.get_bot(routine["bot_id"])
    if not bot:
        return {"ok": False, "error": "Bot not found"}

    logger.info("Running routine %s (%s) on bot %s", routine["id"], routine["name"], bot["id"])
    prompt = (
        f"[Scheduled Routine: {routine['name']}]\n"
        f"{routine['prompt']}\n\n"
        "Format your answer cleanly for a mobile brief card (concise headline + key bullets)."
    )

    # Run scheduled routines in a dedicated routine chat so they never hijack an active/worktree/temporary user chat
    routine_chat = None
    for c in db.list_chats(bot_id=bot["id"], limit=60):
        if c.get("title") == "Scheduled Routines" and not c.get("expires") and not c.get("worktree_path"):
            routine_chat = c
            break
    if routine_chat is None:
        routine_chat = db.create_chat(bot_id=bot["id"], title="Scheduled Routines", model=bot.get("model") or "")
        db.update_chat(routine_chat["id"], {"title_locked": 1})

    final_content = ""
    async for evt in agy_runner.stream_chat(
        bot["id"],
        prompt,
        save_user_msg=False,
        assistant_role="routine",
        chat_id=routine_chat["id"],
    ):
        if evt["type"] == "done":
            final_content = evt["message"]["content"]
        elif evt["type"] == "error":
            final_content = f"Routine failed: {evt['message']}"

    summary = final_content[:240].replace("\n", " ").strip()
    db.update_routine(
        routine_id,
        {"last_run_at": db.utc_now(), "last_summary": summary},
    )
    brief = db.add_brief(
        bot_id=bot["id"],
        routine_id=routine_id,
        title=routine["name"],
        body=final_content or "(Empty routine response)",
    )
    return {"ok": True, "brief": brief}


def sync_jobs() -> None:
    scheduler.remove_all_jobs()
    for r in db.list_routines():
        if not r["enabled"]:
            continue
        try:
            trigger = CronTrigger.from_crontab(r["cron"], timezone=r["timezone"] or "UTC")
            scheduler.add_job(
                execute_routine,
                trigger=trigger,
                args=[r["id"]],
                id=r["id"],
                replace_existing=True,
                misfire_grace_time=300,
            )
            logger.info("Scheduled routine %s (%s) cron='%s' tz=%s", r["id"], r["name"], r["cron"], r["timezone"])
        except Exception as exc:
            logger.warning("Skipping invalid routine %s cron='%s': %s", r["id"], r["cron"], exc)


def start_scheduler() -> None:
    if not scheduler.running:
        scheduler.start()
    sync_jobs()


def stop_scheduler() -> None:
    if scheduler.running:
        scheduler.shutdown(wait=False)
