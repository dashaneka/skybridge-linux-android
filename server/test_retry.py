import tempfile
from pathlib import Path
import unittest
from unittest.mock import patch, AsyncMock
import agy_runner
import database as db


class RetryTests(unittest.IsolatedAsyncioTestCase):
    async def test_retry_reuses_only_latest_failed_prompt(self):
        directory = self.enterContext(tempfile.TemporaryDirectory())
        self.enterContext(patch.object(db, "DB_PATH", Path(directory) / "test.db"))
        self.enterContext(patch.object(agy_runner, "_active_jobs", {}))
        self.enterContext(patch.object(agy_runner, "_execute_job", new_callable=AsyncMock))
        self.enterContext(patch.object(agy_runner, "publish_global_event"))
        db.init_db()
        cid = db.create_chat()["id"]
        text = "[Attached file: original.jpg]\nHello"
        prompt = db.add_message("main", "user", text, chat_id=cid)
        for i in range(3):
            error = db.add_message("main", "assistant", "Error: unavailable", status="error", chat_id=cid)
            self.assertIsNone(db.retry_prompt("main", cid, prompt["id"], text))
            self.assertIsNone(db.retry_prompt("main", cid, error["id"], "changed"))
            retry = db.retry_prompt("main", cid, error["id"], text)
            job = agy_runner.start_background_chat(cid, text, retry_prompt=retry)
            await job.task
            self.assertEqual(job.user_message["id"], prompt["id"])
        self.assertEqual(1, sum(m["role"]=="user" for m in db.list_messages("main",chat_id=cid)))
        done = db.add_message("main","assistant","OK",chat_id=cid)
        self.assertIsNone(db.retry_prompt("main",cid,done["id"],text))

    async def test_api_rejects_stale_and_concurrent_retries(self):
        import main
        from types import SimpleNamespace
        directory = self.enterContext(tempfile.TemporaryDirectory())
        self.enterContext(patch.object(db, "DB_PATH", Path(directory) / "test.db"))
        self.enterContext(patch.object(agy_runner, "_active_jobs", {}))
        execute = self.enterContext(patch.object(agy_runner, "_execute_job", new_callable=AsyncMock))
        self.enterContext(patch.object(agy_runner, "publish_global_event"))
        self.enterContext(patch.object(main, "write_audit"))
        db.init_db()
        cid = db.create_chat()["id"]
        request = SimpleNamespace(client=None)
        original = db.add_message("main", "user", "Review", chat_id=cid)
        err = db.add_message("main", "assistant", "Error: model unavailable", status="error", chat_id=cid)
        body = main.ChatRequest(message="Review", model="replacement", retry_id=original["id"])
        with self.assertRaises(main.HTTPException) as stale:
            await main.api_send_chat(request, cid, body)
        self.assertEqual(stale.exception.status_code, 409)
        body.retry_id = err["id"]
        response = await main.api_send_chat(request, cid, body)
        self.assertEqual(response.status_code, 200)
        with self.assertRaises(main.HTTPException) as busy:
            await main.api_send_chat(request, cid, body)
        self.assertEqual(busy.exception.status_code, 409)
        await agy_runner._active_jobs[cid].task
        self.assertEqual(execute.await_args.kwargs["model_override"], "replacement")
        self.assertFalse(execute.await_args.kwargs["save_user_msg"])
        self.assertEqual(2, len(db.list_messages("main",chat_id=cid)))
