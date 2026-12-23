"""Android bugreport 스트림에서 HCI 원본만 로컬 captures에 저장한다."""
import io
import os
from pathlib import Path
import subprocess
import time
import zipfile


def extract(stream, directory):
    directory.mkdir(mode=0o700, exist_ok=True)
    count = 0
    with zipfile.ZipFile(stream) as archive:
        for item in archive.infolist():
            if "btsnoop" not in item.filename.lower():
                continue
            with archive.open(item) as src:
                header = src.read(16)
                if header != bytes.fromhex("6274736e6f6f700000000001000003ea"):
                    continue
                data = src.read()
            path = directory / f"hci-{time.time_ns()}.cfa"
            with os.fdopen(os.open(path, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600), "wb") as out:
                out.write(header)
                out.write(data)
            count += 1
            print(path.name, item.file_size, item.date_time)
    return count


if __name__ == "__main__":
    # 전체 진단 ZIP은 디스크에 저장하지 않는다.
    result = subprocess.check_output(
        [os.environ.get("ADB", "adb"), "exec-out", "bugreportz", "-s"], timeout=480
    )
    if not extract(io.BytesIO(result), Path(__file__).parent / "captures"):
        raise SystemExit("HCI H4 로그 없음 · 기기 설정 및 전체 덤프 내보내기 확인")
