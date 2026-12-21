"""Local progress channel for the assistant's rjs command. Never accepts PIDs or commands."""
import asyncio
import os
import socket
import struct
import uuid

ADDRESS = "\0skybridge-downloads-" + str(os.getuid())
active = {}


def same_user(sock):
    _, uid, _ = struct.unpack("3i", sock.getsockopt(socket.SOL_SOCKET, socket.SO_PEERCRED, 12))
    return uid == os.getuid()


async def monitor(reader, writer):
    key = uuid.uuid4().hex
    try:
        if not same_user(writer.get_extra_info("socket")):
            return
        active[key] = (writer, -1)
        while line := await reader.readline():
            percent = int(line)
            if -1 <= percent <= 100:
                active[key] = (writer, percent)
    except (ValueError, ConnectionError):
        pass
    finally:
        active.pop(key, None)
        writer.close()


def snapshot():
    return [{"id": key, "percent": pct} for key, (_, pct) in active.items()]


async def cancel(key):
    entry = active.get(key)
    if not entry:
        return False
    writer, _ = entry
    try:
        writer.write(b"stop\n")
        await writer.drain()
        return True
    except ConnectionError:
        return False
