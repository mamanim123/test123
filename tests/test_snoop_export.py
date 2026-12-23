import io
from pathlib import Path
import tempfile
import unittest
import zipfile

from snoop.export_hci import extract


class ExportHciTest(unittest.TestCase):
    def test_only_h4_snoop_logs_are_written(self):
        raw = bytes.fromhex("6274736e6f6f700000000001000003ea")
        stream = io.BytesIO()
        with zipfile.ZipFile(stream, "w") as archive:
            archive.writestr("FS/log/bluetooth/btsnoop_hci.log", raw)
            archive.writestr("report.txt", b"unrelated")
            archive.writestr("btsnoop_hci.log.last", b"wrong header")
        with tempfile.TemporaryDirectory() as folder:
            self.assertEqual(extract(stream, Path(folder)), 1)
            files = list(Path(folder).iterdir())
            self.assertEqual(len(files), 1)
            self.assertEqual(files[0].suffix, ".cfa")
            self.assertEqual(files[0].read_bytes(), raw)
