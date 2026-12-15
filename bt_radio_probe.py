"""라디오 상태와 AEP 열거를 확정한다.

문제: 클래식 inquiry 는 라디오 핸들 1306(ERROR_DEVICE_NOT_CONNECTED)으로 실패.
      BLE 는 간헐적으로만 잡힘.
확인: (1) BT 스택에 라디오가 등록돼 있는가
      (2) WinRT Radio API 가 보는 전원 상태
      (3) AEP 열거(Windows 설정 '새 장치'와 같은 대상)가 되는가

실행: python bt_radio_probe.py
"""
import asyncio
import ctypes
import ctypes.wintypes as w
import subprocess
import sys
import traceback
import winreg


def head(text):
    print(f"\n=== {text} ===")


# ------------------------------------------------------------------ 1) 레지스트리
def radios_registry():
    base = r"SYSTEM\CurrentControlSet\Services\BTHPORT\Parameters\Radios"
    try:
        key = winreg.OpenKey(winreg.HKEY_LOCAL_MACHINE, base)
    except OSError as exc:
        print(f"  키 없음/열기 실패: {exc}")
        return
    try:
        i = 0
        while True:
            try:
                sub = winreg.EnumKey(key, i)
            except OSError:
                break
            i += 1
            print(f"  라디오 키: {sub}")
    finally:
        winreg.CloseKey(key)
    if i == 0:
        print("  하위 키 0개 → BT 스택에 등록된 라디오가 없다")


# ------------------------------------------------------- 2) Win32 라디오 핸들
class RADIO_INFO(ctypes.Structure):
    _fields_ = [
        ("dwSize", w.DWORD),
        ("hRadio", ctypes.c_void_p),
        ("fConnected", w.BOOL),
        ("fRemembered", w.BOOL),
        ("fAuthenticated", w.BOOL),
        ("stLastSeen", w.WORD * 8),
        ("stLastUsed", w.WORD * 8),
        ("szName", ctypes.c_wchar * 248),
    ]


def win32_radio():
    bt = ctypes.WinDLL("bthprops.cpl", use_last_error=True)
    bt.BluetoothFindFirstRadio.argtypes = [ctypes.POINTER(RADIO_INFO), ctypes.POINTER(ctypes.c_void_p)]
    bt.BluetoothFindFirstRadio.restype = ctypes.c_void_p
    for attempt in range(3):
        ri = RADIO_INFO()
        ri.dwSize = ctypes.sizeof(RADIO_INFO)
        h = ctypes.c_void_p()
        hfind = bt.BluetoothFindFirstRadio(ctypes.byref(ri), ctypes.byref(h))
        err = ctypes.get_last_error()
        print(f"  시도{attempt + 1}: handle={bool(hfind)} err={err} (sizeof RADIO_INFO={ctypes.sizeof(RADIO_INFO)})")
        if hfind:
            bt.BluetoothFindRadioClose.argtypes = [ctypes.c_void_p]
            bt.BluetoothFindRadioClose(hfind)
            return True
    print("  1306 = ERROR_DEVICE_NOT_CONNECTED → 스택이 라디오를 '연결 안 됨'으로 판단")
    return False


# ------------------------------------------------------------ 3) WinRT Radio
def winrt_radio():
    try:
        from winrt.windows.devices.radios import Radio, RadioAccessStatus
    except Exception:
        print("  import 실패: " + traceback.format_exc(limit=2).replace("\n", " ")[:200])
        return

    async def run():
        return await Radio.get_radios_async()

    try:
        radios = asyncio.run(run())
    except Exception:
        print("  호출 실패: " + traceback.format_exc(limit=3).replace("\n", " ")[:300])
        return
    print(f"  라디오 {len(radios)}개")
    for r in radios:
        try:
            print(f"    kind={r.kind} name={r.name!r} state={r.state}")
        except Exception as exc:
            print(f"    읽기 실패 {exc}")


# ------------------------------------------------- 4) AEP 열거 (새 장치 목록)
def winrt_aep():
    try:
        from winrt.windows.devices.enumeration import DeviceInformation, DeviceInformationKind
    except Exception:
        print("  import 실패: " + traceback.format_exc(limit=2).replace("\n", " ")[:200])
        return

    # 블루투스 AEP 프로토콜
    aqs = 'System.Devices.Aep.ProtocolId:="{e0cbf06c-cd8b-4647-bb8a-263b43f0f974}"'
    props = ["System.Devices.Aep.DeviceAddress", "System.Devices.Aep.IsPresent", "System.Devices.Aep.SignalStrength"]

    async def run(kind):
        return await DeviceInformation.find_all_async(aqs, props, kind)

    for name, kind in (
        ("AssociationEndpoint", DeviceInformationKind.ASSOCIATION_ENDPOINT),
        ("Device", DeviceInformationKind.DEVICE),
        ("DeviceContainer", DeviceInformationKind.DEVICE_CONTAINER),
    ):
        try:
            infos = asyncio.run(run(kind))
        except Exception as exc:
            print(f"  {name}: 실패 {type(exc).__name__}: {exc}")
            continue
        print(f"  {name}: {len(infos)}건")
        for info in infos[:12]:
            addr = ""
            present = ""
            try:
                addr = info.properties.get("System.Devices.Aep.DeviceAddress") or ""
                present = info.properties.get("System.Devices.Aep.IsPresent")
            except Exception:
                pass
            print(f"    - {info.name!r} addr={addr} present={present} paired={info.pairing.is_paired if info.pairing else None}")


# ------------------------------------------------------- 5) 서비스/드라이버 상태
def services():
    ps = (
        "Get-Service bthserv,BthAvctpSvc,BTAGService -ErrorAction SilentlyContinue | "
        "ForEach-Object { \"$($_.Name)=$($_.Status)\" }"
    )
    try:
        out = subprocess.run(["powershell", "-NoProfile", "-Command", ps], capture_output=True, text=True, timeout=30)
        print("  " + (out.stdout.strip().replace("\n", " | ") or "(없음)"))
    except Exception as exc:
        print(f"  실패 {exc}")


def main():
    head("1) BTHPORT 라디오 등록")
    radios_registry()
    head("2) Win32 라디오 핸들")
    ok = win32_radio()
    head("3) WinRT Radio API")
    winrt_radio()
    head("4) AEP 열거 (Windows 설정 '새 장치' 대상)")
    winrt_aep()
    head("5) 서비스")
    services()
    head("판정")
    print("  라디오 핸들 없음 + AEP 0건  → OS가 라디오를 연결 안 됨으로 봄(토글/드라이버)")
    print("  라디오 핸들 없음 + AEP 있음  → AEP 경로로 목록을 만들면 된다")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
