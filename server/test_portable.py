import asyncio
import os
from pathlib import Path
import ssl
import subprocess
import sys
import tempfile
import unittest


class PortableTest(unittest.TestCase):
    def test_isolated_bridge(self):
        with tempfile.TemporaryDirectory() as root:
            subprocess.run([sys.executable, __file__], check=True, timeout=50,
                           env={"HOME":root,"PATH":"/usr/bin:/bin","SKY_FIXTURE":"1"})


async def exercise():
    import bridge, httpx, uvicorn
    folder = Path.home()/".local/bin"
    folder.mkdir(parents=True)
    codex = folder/"codex"
    codex.write_text("""#!/usr/bin/python3
import sys,json
for line in sys.stdin:
    msg=json.loads(line)
    if 'id' in msg:
        print(json.dumps(dict(id=msg['id'],result={'data':[{'model':'fixture'}]})),flush=True)
""")
    codex.chmod(0o700)
    assert bridge.discover()["Codex"] == "codex"
    import config, pairing, main
    config.ensure_data_dir()
    cert,key=bridge.certificate(config.DATA_DIR,"127.0.0.1")
    assert bridge.certificate(config.DATA_DIR,"127.0.0.1") == (cert,key)
    server=uvicorn.Server(uvicorn.Config(main.app,host="127.0.0.1",port=0,
        ssl_certfile=str(cert),ssl_keyfile=str(key),log_level="error",access_log=False))
    task=asyncio.create_task(server.serve())
    try:
        while not server.started:
            if task.done():
                await task
                raise RuntimeError("startup failed")
            await asyncio.sleep(.03)
        port=server.servers[0].sockets[0].getsockname()[1]
        async with httpx.AsyncClient(base_url=f"https://127.0.0.1:{port}",trust_env=False,
                verify=ssl.create_default_context(cafile=cert),timeout=20) as client:
            assert (await client.get("/api/models")).status_code in (401,403)
            code=pairing.begin()
            for _ in range(5):
                assert (await client.post("/pair",json={"code":"wrong"})).status_code==403
            assert (await client.post("/pair",json={"code":code})).status_code==403
            code=pairing.begin()
            result=await client.post("/pair",json={"code":code})
            assert result.status_code==200
            assert (await client.post("/pair",json={"code":code})).status_code==403
            client.headers["Authorization"]="Bearer "+result.json()["token"]
            data=(await client.get("/api/models")).json()
            assert data["default_model"]=="codex/fixture", data.get("models")
            agy=folder/"agy"
            agy.write_text("#!/bin/sh\nprintf 'sample\\tSample\\n'\n")
            agy.chmod(0o700)
            assert bridge.discover()["Antigravity"]=="agy"
            data=(await client.get("/api/models?refresh=true")).json()
            assert "sample" in [m["id"] for m in data["models"]]
            pairing.verifier.unlink()
            assert (await client.get("/api/models")).status_code in (401,403)
    finally:
        server.should_exit=True
        await task


if __name__=="__main__":
    if os.getenv("SKY_FIXTURE")=="1":
        asyncio.run(exercise())
    else:
        unittest.main()
