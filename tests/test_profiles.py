import unittest
from tempfile import TemporaryDirectory
from pathlib import Path
from unittest.mock import patch, Mock
import json
import bt_bridge as bridge
p=bridge.profiles


def profile(key, service=None, mid=None, pattern=""):
    return dict(id=key, label=key, adapter="standard", note="", evidence={},
                match=dict(serviceUuids=[service] if service else [], manufacturerId=mid, namePattern=pattern),
                features=dict.fromkeys(p.FEATURES,"unknown"))


class Profiles(unittest.TestCase):
    def setUp(self):
        tmp=TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        root=patch.object(p,"ROOT",Path(tmp.name))
        root.start()
        self.addCleanup(root.stop)

    def test_load(self):
        (p.ROOT/"base.json").write_text(json.dumps(profile("base")))
        (p.ROOT/"bad.json").write_text("[")
        p.save(profile("user-1"))
        self.assertEqual([x["id"] for x in p.load()],["base","user-1"])

    def test_priority(self):
        rows=[profile("weak",pattern="abc"),profile("medium",mid=0),profile("strong","1234")]
        ad=dict(serviceUuids=[p.uuid_key("1234")],manufacturerIds=[0],name="ABC")
        for key in ("serviceUuids","manufacturerIds","name"):
            self.assertEqual(p.identify(ad,rows)["id"],rows.pop()["id"])
            ad.pop(key)

    def test_id(self):
        for key in ("","../a","A","한글","x.json","x\n","a_b",None):
            with self.assertRaises(ValueError):p.save(profile(key))
        self.assertFalse((p.ROOT/"user").exists())

    def test_unknown(self):
        self.assertIsNone(p.identify({},p.load())["id"])
        self.assertEqual(p.identify({},[])["adapter"],"standard")

    def test_evidence(self):
        row=profile("p")
        for value in ("yes","confirmed"):
            row["features"]["audio"]=value
            self.assertFalse(p.valid(row))
        row["evidence"]["audio"]="실기 시험 기록"
        self.assertTrue(p.valid(row))

    def test_host_origin(self):
        h=Mock()
        h.server.server_port=8778
        h.path="/profiles"
        h.headers={"Host":"bad"}
        bridge.Handler.do_GET(h)
        self.assertEqual(h._send.call_args.args[1],403)
        h.headers={"Host":"localhost:8778","Origin":"http://bad"}
        h.path="/profiles/save"
        h._send.reset_mock()
        bridge.Handler.do_POST(h)
        self.assertEqual(h._send.call_args.args[1],403)

    def test_services(self):
        h=Mock()
        h.server.server_port=8778
        h.headers={"Host":"localhost:8778"}
        h.path="/services"
        with patch.object(bridge.LINK,"status",return_value=dict(connected=False)):
            bridge.Handler.do_GET(h)
        self.assertEqual(h._send.call_args.args[0]["services"],[])

    def test_save_http(self):
        from email.message import Message
        from io import BytesIO
        h=Mock()
        h.path="/profiles/save"
        h.server.server_port=8778
        h.headers=Message()
        h.headers["Host"]="localhost:8778"
        h.headers["Origin"]="http://localhost:8778"
        h.headers["Content-Type"]="application/json"
        raw=json.dumps(profile("one")).encode()
        h.headers["Content-Length"]=str(len(raw))
        for expected in (200,409):
            h.rfile=BytesIO(raw)
            bridge.Handler.do_POST(h)
            self.assertEqual(next(iter(h._send.call_args.args[1:]),200),expected)
        h.path="/profiles"
        bridge.Handler.do_GET(h)
        self.assertEqual(h._send.call_args.args[0]["profiles"],[profile("one")])
