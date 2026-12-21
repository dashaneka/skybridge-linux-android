"""Single-phone pairing. Never store the phone's bearer value on Linux."""
import hashlib
import hmac
import secrets
import time

from fastapi import APIRouter, HTTPException, Request
from fastapi.responses import JSONResponse
from config import DATA_DIR

router = APIRouter()
verifier = DATA_DIR / "paired.sha256"
_code = None
_deadline = 0.0
_remaining = 0


def begin():
    global _code, _deadline, _remaining
    _code = f"{secrets.randbelow(100_000_000):08d}"
    _deadline = time.monotonic() + 300
    _remaining = 5
    return _code


def digest(value):
    return hashlib.sha256(value.encode()).hexdigest()


def authorized(value):
    if not value or len(value) > 128:
        return False
    try:
        return hmac.compare_digest(verifier.read_text().strip(), digest(value))
    except OSError:
        return False


@router.post("/pair")
async def pair(request: Request):
    global _code, _remaining
    if request.url.scheme != "https":
        raise HTTPException(403, "HTTPS required")
    if not request.headers.get("content-length", "").isdigit() or int(request.headers["content-length"]) > 128:
        raise HTTPException(400, "Invalid request")
    try:
        body = await request.json()
        supplied = str(body.get("code",""))
    except (ValueError, AttributeError):
        raise HTTPException(400, "Invalid request")
    # No await between checking and consuming the code.
    if not _code or time.monotonic() >= _deadline or _remaining <= 0:
        raise HTTPException(403, "Pairing closed")
    _remaining -= 1
    if not hmac.compare_digest(supplied.encode(), _code.encode()):
        raise HTTPException(403, "Pairing declined")
    _code = None
    value = secrets.token_urlsafe(32)
    tmp = verifier.with_suffix(".tmp")
    tmp.write_text(digest(value))
    tmp.chmod(0o600)
    tmp.replace(verifier)
    return JSONResponse({"token": value},headers={"Cache-Control":"no-store"})
