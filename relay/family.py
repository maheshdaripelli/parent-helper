"""Trusted-device directory and opt-in assistance requests.

Persistence contains only device identities, hashed credentials, push tokens,
and mutually approved links. A link authorizes sending a help request only.
No media, remote commands or automatic screen capture.
"""
import asyncio
import hashlib
import re
import secrets
import threading
import time
from dataclasses import dataclass
from typing import Callable

from fastapi import APIRouter, Header, HTTPException
from pydantic import BaseModel, Field

ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
TTL = 300
MAX_DEVICES = 64
MAX_LINKS = 8
FIREBASE_TIMEOUT = 15  # seconds; the library default is two minutes


def token(n=24):
    return secrets.token_hex(n)


def digest(s):
    return hashlib.sha256(s.encode()).hexdigest()


def fail(status, message):
    raise HTTPException(status, message)


def empty():
    return {"devices": {}, "links": {}, "invites": {}}


class MemoryStore:
    """For automated tests only, never a production persistence fallback."""
    def __init__(self):
        self.state = empty()
        self.lock = threading.Lock()

    def atomic(self, operation):
        import copy
        with self.lock:
            state = copy.deepcopy(self.state)
            result = operation(state)
            self.state = state
            return result


class FirestoreStore:
    """Small, bounded POC directory. Server credentials only; no client access."""
    def __init__(self, db):
        from google.cloud import firestore
        self.db = db
        self.ref = db.collection("parenthelper_private").document("family_v2")
        self.firestore = firestore

    def atomic(self, operation):
        @self.firestore.transactional
        def txn(transaction):
            snapshot = self.ref.get(transaction=transaction)
            import copy
            state = snapshot.to_dict() if snapshot.exists else empty()
            before = copy.deepcopy(state)
            result = operation(state)
            if state != before:
                transaction.set(self.ref, state)
            return result
        return txn(self.db.transaction())


class RealtimeStore:
    """Bounded directory under one private Realtime Database path.

    Use ETags for conditional updates so concurrent pairing operations do not
    overwrite each other. Empty maps are omitted by RTDB and restored locally.
    """
    def __init__(self, ref):
        self.ref = ref

    @staticmethod
    def normalize(value):
        import copy
        if value is None:
            return empty()
        if not isinstance(value, dict):
            fail(503, "Family directory is not available.")
        state = copy.deepcopy(value)
        for field in ("devices", "links", "invites"):
            state.setdefault(field, {})
            if not isinstance(state[field], dict):
                fail(503, "Family directory is not available.")
        return state

    def atomic(self, operation):
        import copy
        value, etag = self.ref.get(etag=True)
        for _ in range(10):
            state = self.normalize(value)
            before = copy.deepcopy(state)
            result = operation(state)
            if state == before:
                return result
            ok, value, etag = self.ref.set_if_unchanged(etag, state)
            if ok:
                return result
        fail(503, "Family directory busy. Please try again.")


def firebase_components():
    """Explicit opt-in. Missing credentials leave the existing V1 relay unchanged."""
    import os
    import json
    raw = os.environ.get("PARENTHELPER_FIREBASE_SERVICE_ACCOUNT")
    if not raw:
        return None
    import firebase_admin
    from firebase_admin import credentials, messaging
    account = credentials.Certificate(json.loads(raw))
    database_url = os.environ.get("PARENTHELPER_FIREBASE_DATABASE_URL", "").strip().rstrip("/")
    if database_url:
        from urllib.parse import urlsplit
        from firebase_admin import db
        parsed = urlsplit(database_url)
        hostname = parsed.hostname or ""
        if (parsed.scheme != "https" or parsed.username or parsed.password or parsed.port
                or parsed.path or parsed.query or parsed.fragment
                or not (hostname.endswith(".firebasedatabase.app") or hostname.endswith(".firebaseio.com"))):
            raise ValueError("Invalid Firebase Realtime Database URL.")
        # The database client acts only as this restricted rules UID, not as
        # an unrestricted database administrator. FCM uses the Admin SDK.
        admin = firebase_admin.initialize_app(account, {
            "databaseURL": database_url,
            "databaseAuthVariableOverride": {"uid": "parenthelper-relay"},
            "httpTimeout": FIREBASE_TIMEOUT,
        })
        store = RealtimeStore(db.reference("/parenthelper_private/family_v2", app=admin))
    else:
        from firebase_admin import firestore
        admin = firebase_admin.initialize_app(account, {"httpTimeout": FIREBASE_TIMEOUT})
        store = FirestoreStore(firestore.client(app=admin))

    # FCM validation only: no notification is sent, no device is targeted.
    # A failed check is reported without printing credentials or tokens.
    # It runs in the background: a slow reply must never delay server startup.
    def validate():
        try:
            messaging.send(messaging.Message(
                topic="parenthelper-config-validation",
                data={"validation": "dry_run"},
            ), dry_run=True, app=admin)
            print("ParentHelper FCM dry-run: passed", flush=True)
        except Exception as e:
            print("ParentHelper FCM dry-run: failed ("+type(e).__name__+")", flush=True)
    threading.Thread(target=validate, name="fcm-validation", daemon=True).start()

    def notify(push, request_id, helper_name, kind="help"):
        # FCM token is never shared with another installation. Payload is just a
        # user-visible invitation; no session keys or media are sent in a push.
        pairing = kind == "pairing"
        messaging.send(messaging.Message(
            token=push,
            notification=messaging.Notification(
                title="ParentHelper • Pair device / ఫోన్ జత చేయండి" if pairing else "ParentHelper help request",
                body=f"{helper_name} wants to pair. Tap to review. / జత చేయడానికి నొక్కండి." if pairing else f"{helper_name} wants to help. Tap to review."
            ),
            data={"pairing_request" if pairing else "help_request": request_id},
            android=messaging.AndroidConfig(
                priority="high",
                ttl=__import__("datetime").timedelta(seconds=TTL),
                notification=messaging.AndroidNotification(
                    channel_id="family_requests", visibility="private", tag=request_id
                )
            )
        ), app=admin)
    return store, notify


class Registration(BaseModel):
    name: str = Field(min_length=1, max_length=32)
    role: str = Field(pattern="^(parent|helper)$")


class Push(BaseModel):
    push: str = Field(min_length=0, max_length=4096)


class Claim(BaseModel):
    code: str = Field(min_length=12, max_length=16)


class Code(BaseModel):
    code: str = Field(min_length=12, max_length=12)


class Link(BaseModel):
    link: str = Field(min_length=48, max_length=48)


@dataclass
class HelpRequest:
    id: str
    link: str
    parent: str
    helper: str
    helper_name: str
    parent_name: str
    expires: float
    status: str = "pending"
    room: object = None


def router(store, notify: Callable, new_room: Callable, close_room: Callable):
    api = APIRouter(prefix="/family")
    requests: dict[str, HelpRequest] = {}

    def auth(state, authorization):
        match = re.fullmatch(r"Bearer ([0-9a-f]{48})\.([0-9a-f]{64})", authorization or "")
        if not match:
            fail(401, "Invalid device credentials.")
        device_id, private = match.groups()
        device = state["devices"].get(device_id)
        if not device or not secrets.compare_digest(device["hash"], digest(private)):
            fail(401, "Invalid device credentials.")
        return device_id, device

    def clean(state):
        now = time.time()
        for code, invite in list(state["invites"].items()):
            if invite["expires"] <= now:
                del state["invites"][code]

    async def atom(fn):
        return await asyncio.to_thread(store.atomic, fn)

    def prune():
        now = time.monotonic()
        for rid, req in list(requests.items()):
            if req.room and req.room.deadline <= now and req.room.parent is None and req.room.helper is None:
                req.room.closed = True
            if req.room and req.room.closed:
                req.status = "ended"
            if req.expires <= now and (not req.room or req.room.closed):
                requests.pop(rid, None)

    def valid_link(state, req):
        link = state["links"].get(req.link)
        return link and link["parent"] == req.parent and link["helper"] == req.helper

    def view(req):
        status = req.status
        if req.room and req.room.closed:
            status = "ended"
        elif req.expires <= time.monotonic() and status in ("pending", "accepted"):
            status = "expired"
        return {"id": req.id, "status": status, "helper_name": req.helper_name,
                "parent_name": req.parent_name, "remaining": max(0, int(req.expires-time.monotonic()))}

    @api.post("/register")
    async def register(body: Registration):
        name = body.name.strip()
        if not name or any(not c.isprintable() for c in name):
            fail(400, "Enter a valid display name.")
        device_id, private = token(), token(32)
        def operation(state):
            if len(state["devices"]) >= MAX_DEVICES:
                fail(429, "POC device limit reached.")
            state["devices"][device_id] = {"name":name, "role":body.role, "hash":digest(private), "push":""}
            return {"credential":device_id+"."+private, "name":name, "role":body.role}
        return await atom(operation)

    @api.post("/forget")
    async def forget(authorization: str = Header(default="")):
        # A device can remove its own registration once all pairings are
        # revoked. This never deletes another installation or shared media.
        def operation(state):
            uid, _ = auth(state, authorization)
            if any(uid in (link["parent"], link["helper"]) for link in state["links"].values()):
                fail(409, "Remove your paired links before forgetting this device.")
            for code, invite in list(state["invites"].items()):
                if uid in (invite["parent"], invite.get("helper")):
                    del state["invites"][code]
            del state["devices"][uid]
            return {"ok":True}
        return await atom(operation)

    @api.post("/push")
    async def push(body: Push, authorization: str = Header(default="")):
        def operation(state):
            _, device = auth(state, authorization)
            if device["role"] != "parent":
                fail(403, "Only family devices receive requests.")
            device["push"] = body.push
            return {"ok":True}
        return await atom(operation)

    @api.get("/state")
    async def state_view(authorization: str = Header(default="")):
        def operation(state):
            uid, device = auth(state, authorization)
            clean(state)
            links = []
            for lid, link in state["links"].items():
                if uid in (link["parent"], link["helper"]):
                    other = link["helper"] if uid == link["parent"] else link["parent"]
                    links.append({"id":lid, "name":state["devices"][other]["name"]})
            invite = next(({"code":code,"candidate":state["devices"][i["helper"]]["name"] if i.get("helper") else ""}
                           for code,i in state["invites"].items() if i["parent"] == uid), None)
            return {"name":device["name"],"role":device["role"],"links":links,"invite":invite,
                    "notifications_registered":bool(device["push"])}
        return await atom(operation)

    @api.post("/invite")
    async def invite(authorization: str = Header(default="")):
        def operation(state):
            uid, device = auth(state, authorization)
            if device["role"] != "parent":
                fail(403, "Create the invite on the family member's phone.")
            clean(state)
            for code,i in list(state["invites"].items()):
                if i["parent"] == uid:
                    del state["invites"][code]
            code = "".join(secrets.choice(ALPHABET) for _ in range(12))
            state["invites"][code] = {"parent":uid, "helper":"", "expires":time.time()+TTL}
            return {"code":code}
        return await atom(operation)

    @api.post("/claim")
    async def claim(body: Claim, authorization: str = Header(default="")):
        code = body.code.replace(" ", "").replace("-", "").upper()
        def operation(state):
            uid, device = auth(state, authorization)
            if device["role"] != "helper":
                fail(403, "Only a helper can enter an invite.")
            clean(state)
            invite = state["invites"].get(code)
            if not invite or invite.get("helper"):
                fail(404, "Invite expired or already used.")
            invite["helper"] = uid
            parent = state["devices"][invite["parent"]]
            return parent["name"], parent.get("push", ""), device["name"]
        name, push, helper_name = await atom(operation)
        # This is only a visible review notification. Never send the invite code,
        # device credential or approval in a notification. If FCM fails, the
        # parent can still review the pending invite in the app.
        sent = False
        if push:
            try:
                await asyncio.to_thread(notify, push, token(), helper_name, "pairing")
                sent = True
            except Exception:
                pass
        return {"ok":True, "name":name, "pairing_notification_sent":sent}

    @api.post("/pairing/decline")
    async def decline_pairing(body: Code, authorization: str = Header(default="")):
        def operation(state):
            uid, _ = auth(state, authorization)
            clean(state)
            i = state["invites"].get(body.code)
            if not i or i["parent"] != uid or not i.get("helper"):
                fail(404, "No pairing awaiting your approval.")
            del state["invites"][body.code]
            return {"ok":True}
        return await atom(operation)

    @api.post("/confirm")
    async def confirm(body: Code, authorization: str = Header(default="")):
        def operation(state):
            uid, device = auth(state, authorization)
            clean(state)
            i = state["invites"].get(body.code)
            if not i or i["parent"] != uid or not i["helper"]:
                fail(404, "No pairing awaiting your approval.")
            helper = i["helper"]
            for link in state["links"].values():
                if link["parent"] == uid and link["helper"] == helper:
                    del state["invites"][body.code]
                    return {"ok":True}
            for d in (uid, helper):
                if sum(d in (x["parent"],x["helper"]) for x in state["links"].values()) >= MAX_LINKS:
                    fail(429, "Family link limit reached.")
            state["links"][token()] = {"parent":uid,"helper":helper}
            del state["invites"][body.code]
            return {"ok":True}
        return await atom(operation)

    @api.post("/revoke")
    async def revoke(body: Link, authorization: str = Header(default="")):
        def operation(state):
            uid, _ = auth(state, authorization)
            link = state["links"].get(body.link)
            if not link or uid not in (link["parent"],link["helper"]):
                fail(404, "Device link not found.")
            del state["links"][body.link]
            return {"ok":True}
        result = await atom(operation)
        for req in list(requests.values()):
            if req.link == body.link:
                req.status = "ended"
                if req.room:
                    await close_room(req.room)
        return result

    @api.post("/request")
    async def request(body: Link, authorization: str = Header(default="")):
        def operation(state):
            uid, device = auth(state, authorization)
            link = state["links"].get(body.link)
            if not link or link["helper"] != uid:
                fail(403, "This family member has not paired with you.")
            parent = state["devices"][link["parent"]]
            if not parent["push"]:
                fail(409, "Family member has not enabled notifications.")
            return uid, device["name"], link["parent"], parent["name"], parent["push"]
        uid, name, parent, pname, push = await atom(operation)
        prune()
        # At most one outstanding request per pair, and one per minute per parent.
        now = time.monotonic()
        for r in requests.values():
            if r.room and not r.room.closed and (r.parent == parent or r.helper == uid):
                fail(429, "An approved help session is still active.")
            if r.parent == parent and r.expires > now:
                if r.link == body.link and r.status == "pending":
                    return view(r)
                if r.status in ("pending","accepted") or r.expires-now > TTL-60:
                    fail(429, "A recent request is still active. Please wait.")
        if len(requests) >= 64:
            fail(429, "Too many help requests.")
        req = HelpRequest(token(),body.link,parent,uid,name,pname,now+TTL)
        requests[req.id] = req
        try:
            await asyncio.to_thread(notify, push, req.id, name)
        except Exception:
            requests.pop(req.id,None)
            fail(503, "Notification could not be sent. Ask the family member to reopen ParentHelper.")
        return view(req)

    async def authorize_request(rid, authorization):
        prune()
        req = requests.get(rid)
        def operation(state):
            uid, _ = auth(state, authorization)
            if not req or uid not in (req.parent, req.helper) or not valid_link(state, req):
                fail(404, "Help request not available.")
            return uid
        uid = await atom(operation)
        return uid, req

    @api.get("/requests")
    async def incoming(authorization: str = Header(default="")):
        prune()
        def operation(state):
            uid, _ = auth(state, authorization)
            return [view(r) for r in requests.values()
                    if r.parent == uid and r.status == "pending" and r.expires > time.monotonic() and valid_link(state,r)]
        return {"requests":await atom(operation)}

    @api.get("/requests/{rid}")
    async def get_request(rid: str, authorization: str = Header(default="")):
        uid, req = await authorize_request(rid, authorization)
        data = view(req)
        # Helper credentials exist only after local parent approval, and are
        # usable only after the parent has connected to the bounded session.
        if uid == req.helper and req.status == "accepted" and req.room and not req.room.closed and req.room.parent is not None:
            data.update(code=req.room.code, key=req.room.helper_key)
        return data

    @api.post("/requests/{rid}/allow")
    async def allow(rid: str, authorization: str = Header(default="")):
        uid, req = await authorize_request(rid, authorization)
        if uid != req.parent:
            fail(403, "Only the invited family member can allow help.")
        if req.status != "pending" or req.expires <= time.monotonic():
            fail(409, "Request expired or already answered.")
        req.room = new_room()
        req.status = "accepted"
        return {"code":req.room.code, "key":req.room.parent_key}

    @api.post("/requests/{rid}/decline")
    async def decline(rid: str, authorization: str = Header(default="")):
        _, req = await authorize_request(rid, authorization)
        # Either participant may cancel; only the family member may approve.
        req.status = "declined"
        if req.room:
            await close_room(req.room)
        return {"ok":True}

    return api
