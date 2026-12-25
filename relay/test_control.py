import unittest
from fastapi.testclient import TestClient
from starlette.websockets import WebSocketDisconnect
from main import create_app, INPUT_BURST

JPEG=b"\xff\xd8test\xff\xd9"

class ControlTests(unittest.TestCase):
    def setUp(self):
        self.client=self.enterContext(TestClient(create_app(wait=5,duration=5)))
    def headers(self,data,version):
        return {"X-Room":data["code"],"Authorization":"Bearer "+data["key"],"X-ParentHelper-Session":version}
    def session(self,parent="3",helper="3"):
        host=self.client.post("/rooms").json()
        p=self.enterContext(self.client.websocket_connect("/ws/parent",headers=self.headers(host,parent)))
        self.assertEqual(p.receive_text(),"waiting")
        joined=self.client.post("/rooms/join",json={"code":host["code"]}).json()
        h=self.enterContext(self.client.websocket_connect("/ws/helper",headers=self.headers(joined,helper)))
        self.assertEqual(h.receive_text(),"awaiting_approval")
        self.assertEqual(p.receive_text(),"join_request")
        return p,h
    def approved(self):
        p,h=self.session()
        p.send_text("approve")
        for s in (p,h):
            self.assertEqual(s.receive_text(),"approved:5")
            self.assertEqual(s.receive_text(),"control_supported")
        return p,h
    def controlled(self):
        p,h=self.approved()
        p.send_text("screen_on");self.assertEqual(h.receive_text(),"screen_on")
        p.send_text("control_on");self.assertEqual(h.receive_text(),"control_on")
        return p,h
    def ended(self,socket):
        try:
            self.assertEqual(socket.receive_text(),"ended")
        except WebSocketDisconnect:
            return
    def test_every_input_kind_reaches_parent_after_local_opt_in(self):
        p,h=self.controlled()
        for command in ("input:tap:432:960:10:20","input:hold:432:960:10:20",
                        "input:swipe:432:960:200:800:200:100:300","input:back","input:home",
                        "input:open:whatsapp","input:open:youtube","input:open:gallery","input:open:camera",
                        "input:open:settings","input:recents","input:notifications","input:enter","input:delete",
                        "input:type:Hello: 123","input:type:నమస్కారం 🙏"):
            h.send_text(command)
            self.assertEqual(p.receive_text(),command)
    def test_input_before_opt_in_is_dropped(self):
        p,h=self.approved()
        h.send_text("input:home")
        p.send_text("screen_on");self.assertEqual(h.receive_text(),"screen_on")
        h.send_text("input:back")
        h.send_text("ack")
        # Only the acknowledgement arrives; neither input was delivered.
        self.assertEqual(p.receive_text(),"ack")
    def test_control_needs_shared_screen(self):
        p,h=self.approved()
        p.send_text("control_on")
        p.send_text("screen_on")
        self.assertEqual(h.receive_text(),"screen_on")
        p.send_text("screen_off")
        self.assertEqual(h.receive_text(),"screen_off")
    def test_stopping_screen_or_control_stops_input(self):
        for off in ("control_off","screen_off"):
            p,h=self.controlled()
            p.send_text(off);self.assertEqual(h.receive_text(),off)
            h.send_text("input:home")
            if off=="screen_off":
                p.send_text("screen_on");self.assertEqual(h.receive_text(),"screen_on")
            h.send_text("ack")
            self.assertEqual(p.receive_text(),"ack")
    def test_helper_cannot_switch_control_on_approve_or_renew(self):
        for command in ("control_on","approve","renew","screen_on","guard:open"):
            p,h=self.approved()
            h.send_text(command)
            self.ended(p)
    def test_malformed_input_ends_session(self):
        for command in ("input:tap:1:2:3","input:tap:-1:2:3:4","input:open:com.whatsapp","input:open:","input:open:phonepe","input:type:",
                        "input:type:a\nb","input:type:"+"a"*501,"input:tap:٤:2:3:4","input:back:1"):
            p,h=self.controlled()
            h.send_text(command)
            self.ended(p)
    def test_unapproved_helper_input_ends_session(self):
        p,h=self.session()
        h.send_text("input:home")
        self.ended(p)
    def test_older_peer_never_gets_control(self):
        for versions in (("3","2"),("2","3")):
            p,h=self.session(*versions)
            p.send_text("approve")
            self.assertEqual(p.receive_text(),"approved:5")
            self.assertEqual(h.receive_text(),"approved:5")
            h.send_text("input:home")
            self.ended(p)
    def test_input_flood_is_limited(self):
        p,h=self.controlled()
        for _ in range(INPUT_BURST*3):
            h.send_text("input:home")
        h.send_text("ack")
        count=0
        while p.receive_text()!="ack":
            count+=1
        self.assertGreaterEqual(count,INPUT_BURST)
        self.assertLess(count,INPUT_BURST*3)
    def test_guard_status_reaches_helper(self):
        p,h=self.controlled()
        for state in ("guard:hidden","guard:look","guard:open"):
            p.send_text(state);self.assertEqual(h.receive_text(),state)

if __name__=="__main__":
    unittest.main()
