"""블루투스 신호 수신 근본원인 진단 (v2).

이름 필터 없음. "신호가 들어오는가"만 본다.
  python bt_probe.py [초]
"""
import asyncio
import ctypes
import ctypes.wintypes as w
import subprocess
import sys
import traceback
import winreg

SECONDS = 10
if len(sys.argv) > 1:
    try:
        SECONDS = max(3, min(40, int(sys.argv[1])))
    except ValueError:
        pass

results = []


def record(path, ok, count, detail=""):
    results.append((path, ok, count, detail))
    print(f"[{'OK ' if ok else 'ERR'}] {path:<30} n={count:<3} {detail}")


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


class BT_ADDR(ctypes.Structure):
    _fields_ = [("ullLong", ctypes.c_ulonglong)]


class BT_DEVICE_INFO(ctypes.Structure):
    _fields_ = [
        ("dwSize", w.DWORD),
        ("Address", BT_ADDR),
        ("ulClassofDevice", ctypes.c_ulong),
        ("fConnected", w.BOOL),
        ("fRemembered", w.BOOL),
        ("fAuthenticated", w.BOOL),
        ("stLastSeen", w.WORD * 8),
        ("stLastUsed", w.WORD * 8),
        ("szName", ctypes.c_wchar * 248),
    ]


class BT_SEARCH_PARAMS(ctypes.Structure):
    _fields_ = [
        ("dwSize", w.DWORD),
        ("fReturnAuthenticated", w.BOOL),
        ("fReturnRemembered", w.BOOL),
        ("fReturnUnknown", w.BOOL),
        ("fReturnConnected", w.BOOL),
        ("fIssueInquiry", w.BOOL),
        ("cTimeoutMultiplier", ctypes.c_ubyte),
        ("hRadio", ctypes.c_void_p),
    ]


def get_radio(bt, attempts=5):
    """라디오 핸들. 1306 이 간헐적이라 재시도한다."""
    bt.BluetoothFindFirstRadio.argtypes = [ctypes.POINTER(RADIO_INFO), ctypes.POINTER(ctypes.c_void_p)]
    bt.BluetoothFindFirstRadio.restype = ctypes.c_void_p
    errs = []
    for i in range(attempts):
        ri = RADIO_INFO()
        ri.dwSize = ctypes.sizeof(RADIO_INFO)
        h = ctypes.c_void_p()
        hfind = bt.BluetoothFindFirstRadio(ctypes.byref(ri), ctypes.byref(h))
        err = ctypes.get_last_error()
        if hfind:
            info = RADIO_INFO()
            info.dwSize = ctypes.sizeof(RADIO_INFO)
            bt.BluetoothGetRadioInfo.argtypes = [ctypes.c_void_p, ctypes.POINTER(RADIO_INFO)]
            bt.BluetoothGetRadioInfo.restype = w.DWORD
            bt.BluetoothGetRadioInfo(h, ctypes.byref(info))
            bt.BluetoothFindRadioClose.argtypes = [ctypes.c_void_p]
            bt.BluetoothFindRadioClose(hfind)
            return h.value, info.szName, errs
        errs.append(err)
        import time

        time.sleep(0.3)
    return None, "", errs


def win32_probe():
    try:
        bt = ctypes.WinDLL("bthprops.cpl", use_last_error=True)
    except OSError as exc:
        record("win32/load", False, 0, str(exc))
        return

    handle, name, errs = get_radio(bt)
    if not handle:
        record("win32/radio", False, 0, f"5회 모두 실패. 오류코드들={errs}")
        print("     1306=ERROR_DEVICE_NOT_CONNECTED (BT 스택이 라디오를 '연결 안 됨'으로 봄)")
        return
    record("win32/radio", True, 1, f"{name} (앞선 실패={errs or '없음'})")

    # 탐색 가능 상태로 강제
    try:
        bt.BluetoothEnableDiscovery.argtypes = [ctypes.c_void_p, w.BOOL]
        bt.BluetoothEnableDiscovery.restype = w.BOOL
        record("win32/EnableDiscovery", True, 1, f"반환={bt.BluetoothEnableDiscovery(handle, True)}")
    except Exception as exc:
        record("win32/EnableDiscovery", False, 0, str(exc))

    bt.BluetoothFindFirstDevice.argtypes = [ctypes.POINTER(BT_SEARCH_PARAMS), ctypes.POINTER(BT_DEVICE_INFO)]
    bt.BluetoothFindFirstDevice.restype = ctypes.c_void_p
    bt.BluetoothFindNextDevice.argtypes = [ctypes.c_void_p, ctypes.POINTER(BT_DEVICE_INFO)]
    bt.BluetoothFindNextDevice.restype = w.BOOL
    bt.BluetoothFindDeviceClose.argtypes = [ctypes.c_void_p]
    bt.BluetoothFindDeviceClose.restype = w.BOOL

    def run(issue, remembered, unknown, label, multiplier=8):
        sp = BT_SEARCH_PARAMS()
        sp.dwSize = ctypes.sizeof(BT_SEARCH_PARAMS)
        sp.fReturnAuthenticated = True
        sp.fReturnRemembered = remembered
        sp.fReturnUnknown = unknown
        sp.fReturnConnected = True
        sp.fIssueInquiry = issue
        sp.cTimeoutMultiplier = multiplier
        sp.hRadio = handle
        dev = BT_DEVICE_INFO()
        dev.dwSize = ctypes.sizeof(BT_DEVICE_INFO)
        names = []
        hdev = bt.BluetoothFindFirstDevice(ctypes.byref(sp), ctypes.byref(dev))
        e = ctypes.get_last_error()
        if not hdev:
            record(f"win32/{label}", True, 0, f"0건 (오류 {e})")
            return
        try:
            while True:
                names.append(dev.szName or f"<{dev.Address.ullLong:012X}>")
                nxt = BT_DEVICE_INFO()
                nxt.dwSize = ctypes.sizeof(BT_DEVICE_INFO)
                if not bt.BluetoothFindNextDevice(hdev, ctypes.byref(nxt)):
                    break
                dev = nxt
        finally:
            bt.BluetoothFindDeviceClose(hdev)
        record(f"win32/{label}", True, len(names), ", ".join(names[:8]))

    run(0, 1, 0, "remembered")
    run(1, 1, 1, "inquiry", multiplier=10)


def registry_probe():
    """OS가 기억하는(페어링된) 주소→이름. 신호 없이도 이름을 얻는 경로."""
    base = r"SYSTEM\CurrentControlSet\Services\BTHPORT\Parameters\Devices"
    try:
        key = winreg.OpenKey(winreg.HKEY_LOCAL_MACHINE, base)
    except OSError as exc:
        record("registry/paired", False, 0, str(exc))
        return
    names = []
    try:
        i = 0
        while True:
            try:
                sub = winreg.EnumKey(key, i)
            except OSError:
                break
            i += 1
            label = ""
            try:
                sk = winreg.OpenKey(key, sub)
                for val in ("Name", "NameFriendly"):
                    try:
                        data, _ = winreg.QueryValueEx(sk, val)
                        if isinstance(data, bytes):
                            label = data.decode("utf-8", "replace").strip("\x00")
                        else:
                            label = str(data)
                        if label:
                            break
                    except OSError:
                        continue
                winreg.CloseKey(sk)
            except OSError:
                pass
            names.append(f"{sub}:{label or '?'}")
    finally:
        winreg.CloseKey(key)
    record("registry/paired", True, len(names), ", ".join(names[:8]) or "0건")


def settings_probe():
    """Windows 설정 창이 떠 있으면 OS inquiry를 점유할 수 있다."""
    try:
        out = subprocess.run(
            ["powershell", "-NoProfile", "-Command", "(Get-Process SystemSettings -ErrorAction SilentlyContinue | Measure-Object).Count"],
            capture_output=True, text=True, timeout=15,
        ).stdout.strip()
        n = int(out or "0")
        record("settings/open", True, n, "SystemSettings.exe 실행중 → inquiry 점유 가능" if n else "닫혀 있음")
    except Exception as exc:
        record("settings/open", False, 0, str(exc))


def bleak_probe():
    try:
        import bleak
        from bleak import BleakScanner
    except Exception:
        record("bleak/import", False, 0, traceback.format_exc(limit=2).replace("\n", " ")[:220])
        return
    try:
        found = asyncio.run(BleakScanner.discover(timeout=SECONDS, return_adv=True))
    except Exception as exc:
        record("bleak/discover", False, 0, f"{type(exc).__name__}: {exc}")
        print("     " + traceback.format_exc(limit=4).replace("\n", "\n     ")[-800:])
        return
    rows = [f"{d.name or d.address}({getattr(a, 'rssi', '?')})" for d, a in found.values()]
    record("bleak/discover", True, len(found), f"v{bleak.__version__} | " + (", ".join(rows[:8]) or "0건"))


def watcher_probe():
    try:
        from winrt.windows.devices.bluetooth.advertisement import (
            BluetoothLEAdvertisementWatcher,
            BluetoothLEScanningMode,
            BluetoothLEAdvertisementWatcherStatus,
        )
    except Exception:
        record("winrt/watcher", False, 0, traceback.format_exc(limit=2).replace("\n", " ")[:220])
        return

    seen = {}
    state = {}

    async def run():
        watcher = BluetoothLEAdvertisementWatcher()
        try:
            watcher.scanning_mode = BluetoothLEScanningMode.ACTIVE
        except Exception:
            pass

        def on_received(sender, args):
            # winrt 4.x snake_case. rssi 는 raw_signal_strength_in_dbm 이다.
            adv = args.advertisement
            rssi = getattr(args, "raw_signal_strength_in_dbm", None)
            if rssi is None:
                rssi = getattr(args, "rssi", None)
            addr = getattr(args, "bluetooth_address", 0)
            if not state.get("fields"):
                state["fields"] = [a for a in dir(args) if not a.startswith("_")][:14]
                state["adv_fields"] = [a for a in dir(adv) if not a.startswith("_")][:14]
            seen[addr] = (getattr(adv, "local_name", "") or "", rssi)

        def on_stopped(sender, args):
            state["error"] = getattr(args, "error", None)

        watcher.add_received(on_received)
        watcher.add_stopped(on_stopped)
        watcher.start()
        state["start_status"] = str(watcher.status)
        await asyncio.sleep(SECONDS)
        watcher.stop()
        await asyncio.sleep(0.5)
        state["stop_status"] = str(watcher.status)

    try:
        asyncio.run(run())
    except Exception:
        record("winrt/watcher", False, 0, traceback.format_exc(limit=3).replace("\n", " ")[:300])
        return
    rows = [f"{n or format(a, '012X')}({r})" for a, (n, r) in list(seen.items())[:8]]
    detail = f"시작={state.get('start_status')} 종료={state.get('stop_status')} err={state.get('error')} | "
    record("winrt/watcher", True, len(seen), detail + (", ".join(rows) or "0건"))
    if state.get("fields"):
        print(f"     args 필드: {state['fields']}")
        print(f"     adv  필드: {state.get('adv_fields')}")


def enum_probe():
    try:
        from winrt.windows.devices.enumeration import DeviceInformation
    except Exception:
        record("winrt/enum", False, 0, traceback.format_exc(limit=2).replace("\n", " ")[:220])
        return

    # 블루투스 AEP 프로토콜 (classic + LE)
    aqs = 'System.Devices.Aep.ProtocolId:="{e0cbf06c-cd8b-4647-bb8a-263b43f0f974}"'

    async def run():
        return await DeviceInformation.find_all_async(aqs)

    try:
        infos = asyncio.run(run())
    except Exception as exc:
        record("winrt/enum", False, 0, f"{type(exc).__name__}: {exc}")
        return
    record("winrt/enum", True, len(infos), ", ".join(i.name for i in infos[:8]) or "0건")


def name_from_address_probe():
    """신호는 잡혔는데 이름이 없을 때: 주소로 이름을 묻는 경로가 되는지."""
    try:
        from winrt.windows.devices.bluetooth import BluetoothLEDevice
    except Exception:
        record("name/byAddress", False, 0, "import 실패")
        return
    try:
        from winrt.windows.storage.streams import DataReader
        from winrt.windows.devices.bluetooth.genericattributeprofile import (
            GattDeviceService,
            GattCharacteristicProperties,
        )
    except Exception:
        DataReader = None

    async def run(addr):
        dev = await BluetoothLEDevice.from_bluetooth_address_async(addr)
        if dev is None:
            return None, None
        name = dev.name
        if name:
            return name, "BluetoothLEDevice.name"
        if DataReader is None:
            return None, None
        try:
            services = await dev.get_gatt_services_async()
            for svc in services:
                chars = await svc.get_characteristics_async()
                for ch in chars:
                    if ch.uuid == "00002a00-0000-1000-8000-00805f9b34fb":
                        buf = await ch.read_value_async()
                        if buf is not None:
                            reader = DataReader.from_buffer(buf)
                            txt = reader.read_string(buf.length)
                            return txt, "GATT 0x2A00"
        except Exception as exc:
            return None, f"gatt 실패 {type(exc).__name__}"
        return None, None

    for addr in (0x004C00000000,):
        try:
            name, how = asyncio.run(run(addr))
            record("name/byAddress", True, 1 if name else 0, f"{format(addr,'012X')} → {name} ({how})")
        except Exception as exc:
            record("name/byAddress", False, 0, f"{type(exc).__name__}: {exc}")


def main():
    print(f"=== Bluetooth 신호 수신 진단 (scan {SECONDS}s) ===")
    print(f"python {sys.version.split()[0]} / {sys.maxsize > 2**32 and '64bit' or '32bit'}\n")
    for fn in (settings_probe, win32_probe, registry_probe, bleak_probe, watcher_probe, enum_probe):
        try:
            fn()
        except Exception:
            record(fn.__name__, False, 0, traceback.format_exc(limit=2).replace("\n", " ")[:200])
        print()

    total = sum(c for _, ok, c, _ in results if ok and "settings" not in _)
    print("=== 요약 ===")
    print(f"수신 기기 총합(설정창 제외): {total}")
    if total == 0:
        print("- 라디오 실패(1306)면 : OS가 라디오를 '연결 안 됨'으로 판단")
        print("- 라디오 OK인데 0건이면: 다른 프로세스가 inquiry 점유 / 드라이버 / 전원관리")
    return 0 if total else 1


if __name__ == "__main__":
    sys.exit(main())
