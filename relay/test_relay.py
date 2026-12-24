import unittest
import time
from fastapi.testclient import TestClient
from starlette.websockets import WebSocketDisconnect
from main import create_app

JPEG=b"\xff\xd8test\xff\xd9"
def headers(data):
    return {"X-Room":data["code"],"Authorization":"Bearer "+data["key"]}

class Tests(unittest.TestCase):
    def setUp(self):
        self.client=self.enterContext(TestClient(create_app(wait=2,duration=3)))
    def create(self):
        return self.client.post("/rooms").json()
    def join(self,host):
        return self.client.post("/rooms/join",json={"code":host["code"]}).json()
    def end(self,socket):
        try:
            self.assertEqual(socket.receive_text(),"ended")
        except WebSocketDisconnect:
            return
    def test_health(self):
        self.assertEqual(self.client.get("/health").json()["service"],"parent-helper")
    def test_missing_parent_or_invalid_code(self):
        host=self.create()
        for code in (host["code"],"INVALID"):
            self.assertEqual(self.client.post("/rooms/join",json={"code":code}).status_code,404)
    def test_single_use_code_and_role(self):
        host=self.create()
        with self.client.websocket_connect("/ws/parent",headers=headers(host)) as p:
            self.assertEqual(p.receive_text(),"waiting")
            helper=self.join(host)
            self.assertEqual(self.client.post("/rooms/join",json={"code":host["code"]}).status_code,404)
            with self.assertRaises(WebSocketDisconnect):
                with self.client.websocket_connect("/ws/helper",headers=headers(host)):
                    pass
            with self.client.websocket_connect("/ws/helper",headers=headers(helper)) as h:
                self.assertEqual(h.receive_text(),"awaiting_approval")
                self.assertEqual(p.receive_text(),"join_request")
    def test_approved_photo_and_screen(self):
        host=self.create()
        with self.client.websocket_connect("/ws/parent",headers=headers(host)) as p:
            p.receive_text()
            with self.client.websocket_connect("/ws/helper",headers=headers(self.join(host))) as h:
                h.receive_text(); p.receive_text()
                p.send_text("approve")
                self.assertEqual(p.receive_text(),"approved")
                self.assertEqual(h.receive_text(),"approved")
                p.send_bytes(b"\x02"+JPEG)
                self.assertEqual(h.receive_bytes(),b"\x02"+JPEG)
                p.send_text("screen_on")
                self.assertEqual(h.receive_text(),"screen_on")
                p.send_bytes(b"\x01"+JPEG)
                self.assertEqual(h.receive_bytes(),b"\x01"+JPEG)
                p.send_text("screen_off")
                self.assertEqual(h.receive_text(),"screen_off")
                p.send_text("stop")
                self.end(h)
    def test_unapproved_photo_rejected(self):
        host=self.create()
        with self.client.websocket_connect("/ws/parent",headers=headers(host)) as p:
            p.receive_text()
            with self.client.websocket_connect("/ws/helper",headers=headers(self.join(host))) as h:
                h.receive_text(); p.receive_text()
                p.send_bytes(b"\x02"+JPEG)
                self.end(h)
    def test_no_remote_commands(self):
        host=self.create()
        with self.client.websocket_connect("/ws/parent",headers=headers(host)) as p:
            p.receive_text()
            with self.client.websocket_connect("/ws/helper",headers=headers(self.join(host))) as h:
                h.receive_text(); p.receive_text()
                p.send_text("approve");p.receive_text();h.receive_text()
                h.send_text("tap:10,10")
                self.end(p)
    def test_screen_requires_local_start_signal(self):
        host=self.create()
        with self.client.websocket_connect("/ws/parent",headers=headers(host)) as p:
            p.receive_text()
            with self.client.websocket_connect("/ws/helper",headers=headers(self.join(host))) as h:
                h.receive_text(); p.receive_text()
                p.send_text("approve");p.receive_text();h.receive_text()
                p.send_bytes(b"\x01"+JPEG)
                self.end(h)
    def test_bad_content(self):
        host=self.create()
        with self.client.websocket_connect("/ws/parent",headers=headers(host)) as p:
            p.receive_text()
            with self.client.websocket_connect("/ws/helper",headers=headers(self.join(host))) as h:
                h.receive_text();p.receive_text()
                p.send_text("approve");p.receive_text();h.receive_text()
                p.send_bytes(b"\x02not jpeg")
                self.end(h)
    def test_session_timeout(self):
        with TestClient(create_app(wait=1,duration=.05)) as c:
            host=c.post("/rooms").json()
            with c.websocket_connect("/ws/parent",headers=headers(host)) as p:
                p.receive_text()
                helper=c.post("/rooms/join",json={"code":host["code"]}).json()
                with c.websocket_connect("/ws/helper",headers=headers(helper)) as h:
                    h.receive_text();p.receive_text()
                    p.send_text("approve");p.receive_text();h.receive_text()
                    self.end(h)
    def test_renewal_is_parent_only_and_extends_deadline(self):
        with TestClient(create_app(wait=3,duration=3)) as c:
            host=c.post("/rooms").json()
            def modern(data):
                return dict(headers(data),**{"X-ParentHelper-Session":"2"})
            with c.websocket_connect("/ws/parent",headers=modern(host)) as p:
                p.receive_text()
                helper=c.post("/rooms/join",json={"code":host["code"]}).json()
                with c.websocket_connect("/ws/helper",headers=modern(helper)) as h:
                    h.receive_text();p.receive_text();p.send_text("approve")
                    self.assertEqual(p.receive_text(),"approved:3")
                    self.assertEqual(h.receive_text(),"approved:3")
                    p.send_text("renew")
                    self.assertEqual(p.receive_text(),"renew_unavailable")
                    time.sleep(1.75)
                    p.send_text("renew")
                    self.assertEqual(p.receive_text(),"renewed:3")
                    self.assertEqual(h.receive_text(),"renewed:3")
                    time.sleep(1.4)
                    p.send_bytes(b"\x02"+JPEG)
                    self.assertEqual(h.receive_bytes(),b"\x02"+JPEG)
                    h.send_text("renew")
                    self.end(p)

    def test_modern_and_legacy_peer_use_legacy_protocol(self):
        host=self.create()
        modern=dict(headers(host),**{"X-ParentHelper-Session":"2"})
        with self.client.websocket_connect("/ws/parent",headers=modern) as p:
            p.receive_text()
            with self.client.websocket_connect("/ws/helper",headers=headers(self.join(host))) as h:
                h.receive_text();p.receive_text();p.send_text("approve")
                self.assertEqual(p.receive_text(),"approved")
                self.assertEqual(h.receive_text(),"approved")
                h.send_text("stop")
                self.end(p)

    def test_disconnect(self):
        host=self.create()
        with self.client.websocket_connect("/ws/parent",headers=headers(host)) as p:
            p.receive_text()
            with self.client.websocket_connect("/ws/helper",headers=headers(self.join(host))) as h:
                h.receive_text(); p.receive_text()
                h.close()
                self.end(p)

if __name__=="__main__":
    unittest.main()
