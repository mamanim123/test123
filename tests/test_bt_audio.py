import unittest
from unittest.mock import patch
from contextlib import nullcontext
import bt_audio as audio


class AudioTest(unittest.TestCase):
    def test_bad_input(self):
        for address in (None, 12, '', 'not a mac'):
            self.assertFalse(audio.disconnect_audio(address)['ok'])

    @patch.object(audio,'_api')
    @patch.object(audio,'_radios',return_value=nullcontext([1,2]))
    @patch.object(audio,'_devices')
    @patch.object(audio,'_drop')
    @patch.object(audio,'audio_devices',return_value=[])
    def test_only_connected_target(self,devices,drop,rows,radios,api):
        target='aa:bb:cc:dd:ee:ff'
        rows.side_effect=lambda bt,radio:[dict(address=target,connected=radio==2)]
        self.assertFalse(audio.disconnect_audio('11:22:33:44:55:66')['ok'])
        drop.assert_not_called()
        self.assertTrue(audio.disconnect_audio(target.upper())['ok'])
        drop.assert_called_once_with(2,target)
