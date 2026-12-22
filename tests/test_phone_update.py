import unittest
from unittest.mock import patch, Mock
import bt_bridge as b

u=b.phone_update


class Updates(unittest.TestCase):
    def test_requires_single_authorized_device(self):
        for devices in ("", "a\tunauthorized", "a\tdevice\nb\tdevice"):
            with patch.object(u,"run",return_value=devices),self.assertRaises(RuntimeError):
                u.select_device()
        with patch.object(u,"run",return_value="List of devices attached\nA\tdevice"):
            self.assertEqual(u.select_device(),"A")

    def test_live_target(self):
        self.assertEqual(u.APP, "app.glasses.voice.fieldtest")
        self.assertEqual(u.APK.name, "app-fieldTest.apk")

    def test_requires_origin(self):
        handler=Mock()
        handler.path="/phone/start"
        handler.server.server_port=8778
        handler.headers={"Host":"localhost:8778"}
        with patch.object(u.SESSION,"control") as control:
            b.Handler.do_POST(handler)
            control.assert_not_called()
        self.assertEqual(handler._send.call_args.args[1],403)

    def simulate(self,token,error=None):
        session=u.Session()
        session.cancel=Mock()
        session.cancel.is_set.return_value=False
        session.cancel.wait.side_effect=[False,True]
        def adb(*args,**kw):
            self.assertEqual(args[1:3],("-s","chosen"))
            if "cat" in args:return token
            if "install" in args:return "Success"
            return ""
        with patch.object(u,"select_device",return_value="chosen"),patch.object(u,"run",side_effect=adb) as run,patch.object(u,"build",side_effect=error) as build:
            session.watch()
        return run,build

    def test_only_valid_request_installs(self):
        run,build=self.simulate("a"*32)
        build.assert_called_once()
        calls=[c.args for c in run.call_args_list if "install" in c.args]
        self.assertEqual(len(calls),1)
        self.assertEqual(calls[0][-4:],("install","-r","-g",str(u.APK)))
        self.assertTrue(any(u.APP+"/app.glasses.voice.Main" in c.args for c in run.call_args_list))

    def test_failed_build_and_invalid_requests_never_install(self):
        for token,error in (("a"*32,RuntimeError("failed")),("idle",None),("abc",None)):
            run,build=self.simulate(token,error)
            self.assertFalse(any("install" in c.args for c in run.call_args_list))
            if not error:build.assert_not_called()
