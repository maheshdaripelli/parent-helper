"""Consent-based family assistance. Session-only relay; no stored media or remote commands."""
import asyncio
import re
import secrets
import time
from contextlib import suppress
from dataclasses import dataclass, field

from fastapi import FastAPI, WebSocket, WebSocketDisconnect, HTTPException
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
CODE_RE = re.compile(r"[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}")
WAIT = 300
DURATION = 60 * 60
LEGACY_DURATION = 20 * 60
RENEW_WINDOW = 10 * 60
MAX_ROOMS = 32
MAX_IMAGE = 2_000_000
SCREEN = 1
PHOTO = 2

class JoinRequest(BaseModel):
    code: str = Field(max_length=24)

@dataclass
class Room:
    code: str
    parent_key: str
    deadline: float
    helper_key: str = ""
    parent: WebSocket | None = None
    helper: WebSocket | None = None
    approved: bool = False
    screen: bool = False
    preapproved: bool = False
    closed: bool = False
    parent_v2: bool = False
    helper_v2: bool = False
    session_duration: float = 0
    parent_lock: asyncio.Lock = field(default_factory=asyncio.Lock)
    helper_lock: asyncio.Lock = field(default_factory=asyncio.Lock)


def create_app(wait=WAIT, duration=DURATION, family_components=None):
    app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)
    rooms: dict[str, Room] = {}

    def reply(data, status=200):
        return JSONResponse(data, status_code=status, headers={"Cache-Control": "no-store"})

    def prune():
        now = time.monotonic()
        for code, room in list(rooms.items()):
            if room.deadline <= now and room.parent is None and room.helper is None:
                room.closed = True
                rooms.pop(code, None)

    @app.get("/health")
    async def health():
        return {"status":"ok", "service":"parent-helper", "family_requests":family_components is not None, "session_protocol":2}

    def make_room(preapproved=False):
        prune()
        if len(rooms) >= MAX_ROOMS:
            raise HTTPException(429, "Too many sessions; try again.")
        while True:
            code = "".join(secrets.choice(ALPHABET) for _ in range(12))
            if code not in rooms:
                break
        key = secrets.token_urlsafe(32)
        room = Room(code, key, time.monotonic()+wait, preapproved=preapproved)
        if preapproved:
            room.helper_key = secrets.token_urlsafe(32)
        rooms[code] = room
        return room

    @app.post("/rooms")
    async def create_room():
        room = make_room()
        return reply({"code":room.code,"key":room.parent_key,"expires_in":int(wait)})

    @app.post("/rooms/join")
    async def join_room(body: JoinRequest):
        prune()
        code = body.code.replace(" ","").replace("-","").upper()
        room = rooms.get(code) if CODE_RE.fullmatch(code) else None
        if (not room or room.closed or not room.parent or room.helper_key
                or room.deadline <= time.monotonic()):
            return reply({"error":"Code is invalid, expired or already used."}, 404)
        room.helper_key = secrets.token_urlsafe(32)
        return reply({"code":code,"key":room.helper_key})

    async def text_to(room, role, message):
        ws, lock = (room.parent, room.parent_lock) if role=="parent" else (room.helper, room.helper_lock)
        if ws:
            async with lock:
                await asyncio.wait_for(ws.send_text(message), timeout=3)

    async def approve_room(room):
        room.approved = True
        modern = room.parent_v2 and room.helper_v2
        room.session_duration = duration if modern else min(duration, LEGACY_DURATION)
        room.deadline = time.monotonic() + room.session_duration
        message = "approved:"+str(int(room.session_duration)) if modern else "approved"
        await text_to(room,"parent",message)
        await text_to(room,"helper",message)

    async def binary_to_helper(room, frame):
        if room.helper is None:
            raise RuntimeError("Missing helper")
        async with room.helper_lock:
            await asyncio.wait_for(room.helper.send_bytes(frame), timeout=4)

    async def close(room):
        if room.closed:
            return
        room.closed = True
        room.approved = False
        room.screen = False
        rooms.pop(room.code, None)
        # Notify both devices before waiting for either WebSocket close handshake.
        # An intermediary may delay the first peer's transport close.
        peers = [(role, ws) for role, ws in (("parent",room.parent), ("helper",room.helper)) if ws]
        await asyncio.gather(*(text_to(room, role, "ended") for role, _ in peers),
                             return_exceptions=True)
        await asyncio.gather(*(asyncio.wait_for(ws.close(code=1000), timeout=2) for _, ws in peers),
                             return_exceptions=True)

    @app.websocket("/ws/{role}")
    async def stream(ws: WebSocket, role: str):
        code = ws.headers.get("x-room", "")
        supplied = ws.headers.get("authorization", "")
        room = rooms.get(code)
        if role not in ("parent","helper") or not room or room.closed or room.deadline <= time.monotonic():
            await ws.close(code=1008)
            return
        expected = room.parent_key if role=="parent" else room.helper_key
        occupied = room.parent if role=="parent" else room.helper
        if not expected or occupied is not None or not secrets.compare_digest(supplied.encode(), ("Bearer "+expected).encode()):
            await ws.close(code=1008)
            return
        if role == "helper" and room.parent is None:
            await ws.close(code=1008)
            return
        modern = ws.headers.get("x-parenthelper-session") == "2"
        if role=="parent":
            room.parent = ws
            room.parent_v2 = modern
        else:
            room.helper = ws
            room.helper_v2 = modern
        try:
            await ws.accept()
            if role=="parent":
                await text_to(room,"parent","waiting")
            elif room.preapproved:
                # Only a locally approved family request can create this room.
                await approve_room(room)
            else:
                await text_to(room,"helper","awaiting_approval")
                await text_to(room,"parent","join_request")
            while not room.closed:
                remaining = room.deadline-time.monotonic()
                if remaining <= 0:
                    break
                try:
                    message = await asyncio.wait_for(ws.receive(), timeout=min(remaining,1))
                except asyncio.TimeoutError:
                    continue
                if message.get("type")=="websocket.disconnect":
                    break
                if room.closed or room.deadline <= time.monotonic():
                    break
                command = message.get("text")
                frame = message.get("bytes")
                if command == "stop":
                    break
                if role=="helper":
                    # The helper cannot issue device commands, touch events or file requests.
                    break
                if command == "approve" and room.helper is not None and not room.approved:
                    await approve_room(room)
                elif command == "renew" and room.approved and room.parent_v2 and room.helper_v2:
                    # Only a new explicit action on the parent's authenticated socket
                    # can renew; a helper-supplied command still closes the session.
                    remaining = room.deadline - time.monotonic()
                    if remaining <= 0:
                        break
                    if remaining > min(RENEW_WINDOW, room.session_duration / 2):
                        await text_to(room,"parent","renew_unavailable")
                        continue
                    room.deadline = time.monotonic() + room.session_duration
                    message = "renewed:"+str(int(room.session_duration))
                    await text_to(room,"parent",message)
                    await text_to(room,"helper",message)
                elif command == "screen_on" and room.approved and not room.screen:
                    room.screen=True
                    await text_to(room,"helper","screen_on")
                elif command == "screen_off" and room.approved:
                    room.screen=False
                    await text_to(room,"helper","screen_off")
                elif frame is not None and room.approved and 5 <= len(frame) <= MAX_IMAGE+1:
                    kind=frame[0]
                    # JPEG only; no generic file transfer or remotely requested content.
                    if (kind not in (PHOTO,SCREEN) or (kind==SCREEN and not room.screen)
                            or frame[1:3] != b"\xff\xd8" or frame[-2:] != b"\xff\xd9"):
                        break
                    await binary_to_helper(room,frame)
                else:
                    break
        except (WebSocketDisconnect, RuntimeError, OSError, asyncio.TimeoutError):
            pass
        finally:
            await close(room)
    if family_components is not None:
        from family import router
        store, notify = family_components
        app.include_router(router(store, notify, lambda: make_room(preapproved=True), close))
    return app

from family import firebase_components
app=create_app(family_components=firebase_components())
