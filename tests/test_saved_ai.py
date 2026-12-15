import os
import tempfile
import unittest
from unittest.mock import patch
import bt_bridge as b


class SavedAITest(unittest.TestCase):
    def test_nonanswers_never_save(self):
        with patch.object(b,'_save_credential') as save, patch.object(b,'relay_ai') as api:
            for response in [{'ok':False,'status':401},{'ok':True,'data':{'candidates':[]}}]:
                api.return_value=response
                b.saved_ai_request('gemini','m','dummy',b'{}',True)
            save.assert_not_called()

    @unittest.skipUnless(os.name=='nt','Windows DPAPI')
    def test_windows_store(self):
        with tempfile.TemporaryDirectory() as folder, patch.dict(os.environ,LOCALAPPDATA=folder):
            with patch.object(b,'relay_ai') as api:
                api.return_value={'ok':True,'data':{'candidates':[{'content':{'parts':[{'text':'ok'}]}}]}}
                b.saved_ai_request('gemini','m','test-secret-not-real',b'{}',True)
                self.assertNotIn(b'test-secret-not-real',b._credential_path('gemini').read_bytes())
                self.assertNotIn('test-secret',str(b._saved_models()))
                self.assertEqual(b._saved_models()['gemini']['model'],'m')
                b.saved_ai_request('gemini','m','',b'{}',False)
                api.assert_called_with('gemini','m','test-secret-not-real',b'{}')
                b._credential_path('gemini').unlink()
                self.assertEqual(b._saved_models(),{})
