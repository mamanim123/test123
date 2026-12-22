"""개발용 APK 전용. 사용자가 선택한 PC 세션과 앱의 요청이 모두 있을 때만 설치한다."""
import os
from pathlib import Path
import re
import subprocess
import threading

APP = "app.glasses.voice.fieldtest"
ROOT = Path(__file__).resolve().parent / "glasses-android"
APK = ROOT / "app/build/outputs/apk/fieldTest/app-fieldTest.apk"


def adb_path():
    sdk = os.environ.get("ANDROID_HOME") or Path(os.environ.get("LOCALAPPDATA", "")) / "Android/Sdk"
    return str(Path(sdk) / "platform-tools/adb.exe")


def run(*args, data=None, timeout=12):
    result = subprocess.run(args, cwd=ROOT, input=data, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                            timeout=timeout, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    if result.returncode:
        raise RuntimeError("PC의 ADB 연결과 디버그 앱 설치 상태를 확인하세요.")
    return result.stdout.decode("utf-8", "replace").strip()


def select_device():
    serials = [row.split()[0] for row in run(adb_path(), "devices").splitlines()
               if len(row.split()) == 2 and row.split()[1] == "device"]
    if len(serials) != 1:
        raise RuntimeError("USB 또는 무선 디버깅을 허용한 휴대폰 한 대만 연결하세요.")
    return serials[0]


def build():
    log = ROOT / "build/phone-update.log"
    log.parent.mkdir(exist_ok=True)
    with log.open("wb") as out:
        result = subprocess.run(["cmd.exe","/d","/c","build-pc.cmd","live"],cwd=ROOT,stdout=out,
                                stderr=subprocess.STDOUT,timeout=600,
                                creationflags=getattr(subprocess,"CREATE_NO_WINDOW",0))
    if result.returncode or not APK.is_file():
        raise RuntimeError("빌드 또는 서명 확인 실패 · glasses-android/build/phone-update.log 확인")


class Session:
    def __init__(self):
        self.lock = threading.Lock()
        self.cancel = threading.Event()
        self.worker = None
        self.message = "PC 대기 꺼짐"
        self.busy = False

    def control(self, action):
        with self.lock:
            active = bool(self.worker and self.worker.is_alive())
            if action == "start" and not active:
                self.cancel.clear()
                self.message = "휴대폰 연결 확인 중…"
                self.worker = threading.Thread(target=self.watch,daemon=True)
                self.worker.start()
                active = True
            elif action == "stop" and active and not self.busy:
                self.cancel.set()
                self.message = "대기 종료 중…"
            return dict(ok=True,active=active,busy=self.busy,message=self.message)

    def watch(self):
        try:
            serial = select_device()
            def adb(*args, **kw):
                return run(adb_path(), "-s", serial, *args, **kw)
            def put(name, value):
                adb("shell", "-T", "run-as", APP, "tee", "files/"+name, data=value.encode("ascii"))
            def get():
                return adb("shell", "-T", "run-as", APP, "cat", "files/pc-request")
            # 새 연결은 이전 세션의 요청을 재사용하지 않는다.
            adb("shell","run-as",APP,"mkdir","-p","files")
            put("pc-request", "idle")
            self.message = "연결됨 · 휴대폰 설정에서 ‘PC에서 업데이트’를 누르세요."
            while not self.cancel.wait(1.5):
                token = get()
                if not re.fullmatch("[0-9a-f]{32}",token):
                    continue
                with self.lock:
                    if self.cancel.is_set():
                        break
                    self.busy = True
                put("pc-request","idle")
                try:
                    put("pc-status",token+" building")
                    self.message = "소스 빌드와 서명 확인 중…"
                    build()
                    self.message = "휴대폰 업데이트 설치 중…"
                    put("pc-status",token+" installing")
                    result=adb("install","-r","-g",str(APK),timeout=180)
                    if "Success" not in result:
                        raise RuntimeError("설치 실패 · 기존 앱의 서명과 저장 공간을 확인하세요.")
                    self.message = "업데이트 완료 · 다음 요청 대기 중"
                    adb("shell","am","start","-n",APP+"/app.glasses.voice.Main")
                except (OSError,RuntimeError,subprocess.TimeoutExpired) as error:
                    self.message = str(error) if isinstance(error,RuntimeError) else "업데이트 실패 · 연결을 확인하세요."
                    put("pc-status",token+" failed")
                finally:
                    self.busy=False
            self.message = "PC 대기 꺼짐"
        except (OSError,RuntimeError,subprocess.TimeoutExpired) as error:
            self.busy=False
            self.message = str(error) if isinstance(error,RuntimeError) else "Android SDK의 ADB 경로와 연결을 확인하세요."


SESSION=Session()
