import unittest
from fastapi.testclient import TestClient
from starlette.websockets import WebSocketDisconnect
from family import MemoryStore
from main import create_app

class FamilyTests(unittest.TestCase):
    def setUp(self):
        self.store=MemoryStore()
        self.pushes=[]
        self.app=create_app(family_components=(self.store,lambda *args:self.pushes.append(args)))
        self.c=self.enterContext(TestClient(self.app))
        self.parent=self.register("Father","parent")
        self.helper=self.register("Mahesh","helper")
        self.other=self.register("Other","helper")
        self.post("/push",self.parent,{"push":"synthetic-token"})
    def register(self,name,role):
        r=self.c.post("/family/register",json={"name":name,"role":role})
        self.assertEqual(r.status_code,200,r.text)
        return {"Authorization":"Bearer "+r.json()["credential"]}
    def post(self,path,who,data=None):
        return self.c.post("/family"+path,headers=who,json=data or {})
    def get(self,path,who):
        return self.c.get("/family"+path,headers=who)
    def pair(self):
        code=self.post("/invite",self.parent).json()["code"]
        self.assertEqual(self.post("/claim",self.helper,{"code":code}).status_code,200)
        self.assertEqual(self.get("/state",self.helper).json()["links"],[])
        self.assertEqual(self.post("/confirm",self.parent,{"code":code}).status_code,200)
        return self.get("/state",self.helper).json()["links"][0]["id"]
    def request(self):
        link=self.pair()
        r=self.post("/request",self.helper,{"link":link})
        self.assertEqual(r.status_code,200,r.text)
        return link,r.json()["id"]
    def test_registration_auth_and_no_secrets_in_state(self):
        s=self.get("/state",self.parent).json()
        self.assertNotIn("push",str(s.keys()))
        self.assertNotIn("hash",str(s))
        self.assertEqual(self.get("/state",{}).status_code,401)
    def test_invite_requires_parent_confirmation(self):
        code=self.post("/invite",self.parent).json()["code"]
        self.post("/claim",self.helper,{"code":code})
        self.assertEqual(self.post("/confirm",self.helper,{"code":code}).status_code,404)
        self.assertEqual(self.post("/claim",self.other,{"code":code}).status_code,404)
        self.assertEqual(self.get("/state",self.helper).json()["links"],[])
        self.assertEqual(self.post("/confirm",self.parent,{"code":code}).status_code,200)
        self.assertEqual(self.post("/confirm",self.parent,{"code":code}).status_code,404)
    def test_directory_survives_relay_restart(self):
        link=self.pair()
        with TestClient(create_app(family_components=(self.store,lambda *args:None))) as c:
            self.assertEqual(c.get("/family/state",headers=self.helper).json()["links"][0]["id"],link)
    def test_unpaired_cannot_request(self):
        link=self.pair()
        self.assertEqual(self.post("/request",self.other,{"link":link}).status_code,403)
        self.assertEqual(self.pushes,[])
    def test_notification_is_only_request_not_authorization(self):
        link,rid=self.request()
        self.assertEqual(self.pushes,[("synthetic-token",rid,"Mahesh")])
        self.assertNotIn("key",self.get("/requests/"+rid,self.helper).json())
        self.assertEqual(self.post("/requests/"+rid+"/allow",self.helper).status_code,403)
        self.assertEqual(self.get("/requests/"+rid,self.other).status_code,404)
        self.assertEqual(len(self.get("/requests",self.parent).json()["requests"]),1)
        # A repeated request doesn't cause a second notification.
        self.assertEqual(self.post("/request",self.helper,{"link":link}).json()["id"],rid)
        self.assertEqual(len(self.pushes),1)
    def test_decline_and_revoke(self):
        link,rid=self.request()
        self.assertEqual(self.post("/requests/"+rid+"/decline",self.parent).status_code,200)
        self.assertEqual(self.post("/requests/"+rid+"/allow",self.parent).status_code,409)
        self.assertEqual(self.post("/revoke",self.parent,{"link":link}).status_code,200)
        self.assertEqual(self.post("/request",self.helper,{"link":link}).status_code,403)
        self.assertEqual(self.get("/state",self.helper).json()["links"],[])
    def test_approved_bounded_session(self):
        link,rid=self.request()
        parent=self.post("/requests/"+rid+"/allow",self.parent).json()
        self.assertNotIn("key",self.get("/requests/"+rid,self.helper).json())
        def headers(data):
            return {"X-Room":data["code"],"Authorization":"Bearer "+data["key"]}
        with self.c.websocket_connect("/ws/parent",headers=headers(parent)) as p:
            self.assertEqual(p.receive_text(),"waiting")
            helper=self.get("/requests/"+rid,self.helper).json()
            self.assertIn("key",helper)
            with self.c.websocket_connect("/ws/helper",headers=headers(helper)) as h:
                self.assertEqual(h.receive_text(),"approved")
                self.assertEqual(p.receive_text(),"approved")
                p.send_bytes(b"\x02\xff\xd8test\xff\xd9")
                self.assertEqual(h.receive_bytes(),b"\x02\xff\xd8test\xff\xd9")
                h.send_text("tap:1,1")
                self.assertEqual(p.receive_text(),"ended")
    def test_forget_own_device_requires_no_pairings(self):
        link=self.pair()
        self.assertEqual(self.post("/forget",self.helper).status_code,409)
        self.assertEqual(self.post("/revoke",self.helper,{"link":link}).status_code,200)
        self.assertEqual(self.post("/forget",self.helper).status_code,200)
        self.assertEqual(self.get("/state",self.helper).status_code,401)
        self.assertEqual(self.get("/state",self.parent).status_code,200)

    def test_no_push_token_no_request(self):
        link=self.pair()
        self.post("/push",self.parent,{"push":""})
        self.assertEqual(self.post("/request",self.helper,{"link":link}).status_code,409)
        self.assertEqual(self.pushes,[])
    def test_push_failure_does_not_allow(self):
        link=self.pair()
        def notify(*a): raise RuntimeError("synthetic error")
        with TestClient(create_app(family_components=(self.store,notify))) as c:
            self.assertEqual(c.post("/family/request",headers=self.helper,json={"link":link}).status_code,503)
            self.assertEqual(c.get("/family/requests",headers=self.parent).json()["requests"],[])

if __name__=="__main__":unittest.main()
