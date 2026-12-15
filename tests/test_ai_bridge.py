import json
import unittest
from unittest.mock import patch
import bt_bridge as bridge


class TestRelay(unittest.TestCase):
    @patch("http.client.HTTPSConnection")
    def test_fixed_providers(self, https):
        for provider, host, path in [
            ("gemini","generativelanguage.googleapis.com","/v1beta/models/model:generateContent"),
            ("gpt","api.openai.com","/v1/responses"),
            ("muse","api.meta.ai","/v1/chat/completions")
        ]:
            response = https.return_value.getresponse.return_value
            response.status = 200
            response.read.return_value = b'{"answer":"ok"}'
            body = json.dumps({"model":"model"}).encode()
            self.assertTrue(bridge.relay_ai(provider,"model","test-token",body)["ok"])
            https.assert_called_with(host,timeout=40)
            request = https.return_value.request.call_args
            self.assertEqual(request.args,("POST",path))
            auth = request.kwargs["headers"]
            if provider=="gemini":
                self.assertEqual(auth["x-goog-api-key"],"test-token")
            else:
                self.assertEqual(auth["Authorization"],"Bearer test-token")
            response.status = 401
            self.assertEqual(bridge.relay_ai(provider,"model","bad",body),{"ok":False,"status":401})

    @patch("http.client.HTTPSConnection")
    def test_reject_invalid_destination(self, https):
        for provider,model in [("other","model"),("gpt","../model"),("muse","different")]:
            with self.assertRaises(ValueError):
                bridge.relay_ai(provider,model,"test",b'{"model":"model"}')
        https.assert_not_called()
