import copy
import unittest
from fastapi import HTTPException
from family import RealtimeStore

class FakeReference:
    """Models the RTDB ETag contract and omission of empty objects."""
    def __init__(self, value=None):
        self.value = value
        self.etag = 0
        self.writes = 0
        self.conflict = False

    def get(self, etag=False):
        return copy.deepcopy(self.value), str(self.etag)

    def set_if_unchanged(self, etag, value):
        if self.conflict:
            self.conflict = False
            self.value = {"devices":{"other":{"name":"Other"}}}
            self.etag += 1
        if etag != str(self.etag):
            return False, copy.deepcopy(self.value), str(self.etag)
        self.value = {key: copy.deepcopy(val) for key,val in value.items() if val}
        self.etag += 1
        self.writes += 1
        return True, copy.deepcopy(self.value), str(self.etag)


class RealtimeTests(unittest.TestCase):
    def test_empty_maps_restored(self):
        ref = FakeReference()
        store = RealtimeStore(ref)
        self.assertEqual(store.atomic(lambda s:len(s["devices"])), 0)
        self.assertEqual(ref.writes, 0)
        store.atomic(lambda s:s["devices"].update({"one":{"name":"Father"}}))
        self.assertEqual(store.atomic(lambda s:s["links"]), {})
        self.assertEqual(ref.writes, 1)

    def test_conflict_retries_without_lost_updates(self):
        ref = FakeReference()
        ref.conflict = True
        store = RealtimeStore(ref)
        store.atomic(lambda s:s["devices"].update({"one":{"name":"Father"}}))
        self.assertEqual(set(ref.value["devices"]), {"one", "other"})

    def test_invalid_directory_fails_closed(self):
        store = RealtimeStore(FakeReference({"devices":"invalid"}))
        with self.assertRaises(HTTPException):
            store.atomic(lambda s:s["devices"].clear())

    def test_full_workflow_with_realtime_store(self):
        from fastapi.testclient import TestClient
        from main import create_app
        ref = FakeReference()
        store = RealtimeStore(ref)
        notifications = []
        with TestClient(create_app(family_components=(store, lambda *a:notifications.append(a)))) as c:
            def register(name, role):
                r=c.post("/family/register",json={"name":name,"role":role})
                self.assertEqual(r.status_code,200,r.text)
                return {"Authorization":"Bearer "+r.json()["credential"]}
            parent=register("Father","parent")
            helper=register("Mahesh","helper")
            c.post("/family/push",headers=parent,json={"push":"test-only"})
            code=c.post("/family/invite",headers=parent,json={}).json()["code"]
            self.assertEqual(c.post("/family/claim",headers=helper,json={"code":code}).status_code,200)
            self.assertEqual(c.post("/family/confirm",headers=parent,json={"code":code}).status_code,200)
            link=c.get("/family/state",headers=helper).json()["links"][0]["id"]
            rid=c.post("/family/request",headers=helper,json={"link":link}).json()["id"]
            self.assertEqual(len(notifications),2)
            self.assertEqual(notifications[0][0::2],("test-only","Mahesh"))
            self.assertEqual(notifications[0][3],"pairing")
            self.assertEqual(notifications[1],("test-only",rid,"Mahesh"))
            self.assertNotIn("key",c.get("/family/requests/"+rid,headers=helper).json())
            self.assertEqual(c.post("/family/requests/"+rid+"/allow",headers=helper,json={}).status_code,403)
            self.assertEqual(c.post("/family/requests/"+rid+"/decline",headers=parent,json={}).status_code,200)
        with TestClient(create_app(family_components=(RealtimeStore(ref),lambda *a:None))) as c:
            self.assertEqual(c.get("/family/state",headers=helper).json()["links"][0]["id"],link)

if __name__ == "__main__":
    unittest.main()
