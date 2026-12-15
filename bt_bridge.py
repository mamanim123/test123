"""노트북 블루투스로 기기를 검색·연결하는 로컬 브리지.

용도: 안경(또는 일반 블루투스 이어폰)을 PC에서 실제로 검색해 dashboard.html에 보여준다.
      bleak 이 없으면 Windows PnP 목록만 보여주고, 있어도 연결은 BLE 기준이다.

실행: python bt_bridge.py          (http://127.0.0.1:8778)
      python bt_bridge.py 9000     (포트 지정)

API
  GET  /health                 -> {"ok":true,"bleak":bool,"python":"3.11.9"}
  GET  /devices                -> {"ok":bool,"devices":[...],"count":n,"error":?}
  POST /connect {"address":..} -> {"ok":bool,"connected":bool,"error":?}
  POST /disconnect             -> {"ok":true}

같은 주소(127.0.0.1)에서 dashboard.html을 열면 CORS 문제가 없다.
"""
import asyncio
import importlib.util
from pathlib import Path
import json
import os
import re
import subprocess
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

# Windows 내장 Python은 스크립트 폴더를 sys.path에 추가하지 않을 수 있다.
_profile_spec = importlib.util.spec_from_file_location("device_profiles", Path(__file__).with_name("device_profiles.py"))
profiles = importlib.util.module_from_spec(_profile_spec)
_profile_spec.loader.exec_module(profiles)
_update_spec = importlib.util.spec_from_file_location("phone_update",Path(__file__).with_name("phone_update.py"))
phone_update = importlib.util.module_from_spec(_update_spec)
_update_spec.loader.exec_module(phone_update)

try:  # bleak 은 선택. 없으면 Windows 목록만 제공한다.
    from bleak import BleakClient, BleakScanner

    HAS_BLEAK = True
except Exception:  # pragma: no cover - 설치 환경 의존
    BleakClient = BleakScanner = None
    HAS_BLEAK = False

# AEP(새 장치) 열거는 이 PC 에서 0건으로 돌아오는 경우가 있다.
# Windows 설정의 '새 장치' 목록도 한 박자 늦게 차므로 짧게 여러 번 본다.
AEP_RETRIES = 3
AEP_RETRY_DELAY_SEC = 1.2

# Windows 장치 목록에서 걸러낼 어댑터/서비스 이름
NOISE_WORDS = (
    "열거자", "서비스", "프로필", "adapter", "enumerator", "protocol", "profile",
    "rfcomm", "generic attribute", "device information", "bluetooth le",
)


def _has(text: str, words) -> bool:
    low = (text or "").lower()
    return any(w in low for w in words)


# 광고 서비스 UUID로 종류를 추정한다(이름이 없을 때 쓰는 유일한 단서).
HID_SERVICE_UUID = "00001812-0000-1000-8000-00805f9b34fb"

def guess_kind_from_uuids(service_uuids) -> str:
    """이름이 없을 때 서비스 UUID만으로 종류를 추정한다. 순수 함수."""
    uuids = [str(u).lower() for u in (service_uuids or [])]
    if any(HID_SERVICE_UUID in u for u in uuids):
        return "hid"
    return "unknown"


def address_to_int(mac: str) -> int:
    """'E8:DF:24:AB:A1:01' -> 0xE8DF24ABA101. winrt API는 정수를 요구한다."""
    return int((mac or "").replace(":", "").replace("-", ""), 16)


def registry_key(mac: str) -> str:
    """BTHPORT\\Devices 하위 키 형식(콜론 없는 12자리 hex)."""
    return (mac or "").replace(":", "").replace("-", "").upper()


def is_real_name(name, mac: str = "") -> bool:
    """winrt은 이름이 없으면 'Bluetooth e8:df:...' 같은 대체 문자열을 준다."""
    text = (name or "").strip()
    if not text:
        return False
    low = text.lower()
    if low.startswith("bluetooth "):
        rest = low[len("bluetooth "):].strip()
        if not rest or (mac and rest == mac.lower()):
            return False
        if rest.count(":") == 5 and all(c in "0123456789abcdef:" for c in rest):
            return False
    return True


def address_label(mac: str) -> str:
    """이름을 못 얻었을 때 화면에 쓸 표시 이름."""
    tail = (mac or "").replace(":", "")[-4:].upper()
    return f"(이름 없음) {tail}" if tail else "(이름 없음)"


def resolve_names(devices, lookup=None) -> list:
    """신호 목록에서 이름이 빈 기기의 이름을 채운다.

    lookup(address) -> name | None. 없으면 표시용 주소 이름을 넣는다.
    'named' 는 진짜 이름을 얻었는지 여부다(주소 표시와 구분).
    """
    out = []
    for d in devices or []:
        item = dict(d)
        name = (item.get("name") or "").strip()
        mac = item.get("address") or ""
        if name and is_real_name(name, mac):
            item["name"] = name
            item["named"] = True
        else:
            found = None
            if lookup is not None and mac:
                try:
                    found = lookup(mac)
                except Exception:
                    found = None
            if found and is_real_name(found, mac):
                item["name"] = found.strip()
                item["named"] = True
            else:
                item["name"] = address_label(mac)
                item["named"] = False
        if not item.get("kind") or item.get("kind") == "unknown":
            hint = guess_kind_from_uuids(item.get("service_uuids") or item.get("uuids"))
            if hint != "unknown":
                item["kind"] = hint
        out.append(item)
    return out


def classify(name: str, service_uuids=None) -> dict:
    """제품명은 표시용이다. 표준 서비스가 확인된 경우만 분류한다."""
    hint = guess_kind_from_uuids(service_uuids)
    if hint != "unknown":
        return {"kind": hint, "score": 40, "why": "BLE 표준 서비스"}
    return {"kind": "unknown", "score": 0, "why": "기능 미확인"}


def rank(devices) -> list:
    """신호가 강한 순. 원본 필드는 보존한다."""
    out = []
    for d in devices or []:
        uuids = d.get("service_uuids") or d.get("uuids") or []
        info = classify(d.get("name", ""), uuids)
        item = dict(d)
        # 이미 판정한 종류는 유지한다(Windows/AEP 는 Cod 등 이름보다 정확한 근거를 쓴다).
        if item.get("source") in ("windows", "aep") and item.get("kind"):
            item.setdefault("score", info["score"])
        else:
            item.update(info)
        out.append(item)
    out.sort(key=lambda d: to_number(d.get("rssi")) if to_number(d.get("rssi")) is not None else -999, reverse=True)
    return out


def parse_classic(text: str) -> list:
    """`Get-PnpDevice` 출력("이름|클래스")을 기기 목록으로 바꾼다."""
    out, seen = [], set()
    for line in (text or "").splitlines():
        line = line.strip()
        if not line or "|" not in line:
            continue
        name, _, rest = line.partition("|")
        cls, _, identity = rest.partition("|")
        address = int_to_mac(identity) if identity else ""
        name, cls = name.strip(), cls.strip()
        if not name or (address or name) in seen:
            continue
        if not address and (_has(name, NOISE_WORDS) or _has(cls, NOISE_WORDS)):
            continue
        seen.add(address or name)
        out.append({
            "address": address,
            "name": name,
            "rssi": None,
            "kind": "audio" if cls.lower() == "audio" else "unknown",
            "why": "Windows에 이미 페어링됨",
            "source": "windows",
            "class": cls,
        })
    return out


def merge(ble_devices, windows_devices) -> list:
    """이름이 같아도 주소 또는 전송 방식이 다르면 별도 항목으로 둔다."""
    return list(ble_devices or []) + list(windows_devices or [])


def scan_payload(devices, error=None, hint=None) -> dict:
    if error:
        return {"ok": False, "devices": [], "count": 0, "error": str(error), "hint": hint}
    ranked = rank(devices)
    return {"ok": True, "devices": ranked, "count": len(ranked), "hint": hint}


def windows_session_id():
    """환경변수 SESSIONNAME으로 현재 세션 번호를 추정한다. 모르면 None."""
    name = (os.environ.get("SESSIONNAME") or "").strip()
    if name.lower() == "services":
        return 0
    if name.isdigit():
        return int(name)
    return None


def pairing_command() -> str:
    """Windows '장치 추가' 마법사 경로."""
    return os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "System32", "DevicePairingWizard.exe")


def scan_hint(devices, session=None, ble_ok=True):
    """0건일 때 '왜 0건인지'를 설명하는 문장. 찾았으면 None."""
    if devices:
        return None
    if session is None:
        session = windows_session_id()
    if session == 0:
        return (
            "이 프로세스가 Windows 세션 0(서비스 세션)에서 돌고 있어 블루투스 검색이 비어 있습니다. "
            "로그인한 화면(세션 1)에서 실행하거나, 아래 'Windows에서 장치 추가'를 누르세요 "
            f"({pairing_command()})."
        )
    return (
        "블루투스 검색이 0건입니다. 기기 전원과 Windows 블루투스를 확인한 뒤, "
        f"아래 'Windows에서 장치 추가'({pairing_command()})로 한 번 페어링하면 목록에 나타납니다."
    )


# ---------------------------------------------------------------- 실제 스캔


def windows_devices(strict=False) -> list:
    """Windows에 페어링된 블루투스 기기 목록. 실패하면 빈 목록."""
    ps = (
        "[Console]::OutputEncoding=[System.Text.Encoding]::UTF8; "
        "Get-PnpDevice -Class Bluetooth -Status OK -ErrorAction SilentlyContinue | "
        'Where-Object { $_.InstanceId -match "^BTH(ENUM|LE)\\\\DEV_[0-9A-F]{12}" } | '
        'ForEach-Object { "$($_.FriendlyName)|$($_.Class)|$($_.InstanceId.Split([char]92)[1].Substring(4,12))" }'
    )
    try:
        done = subprocess.run(
            ["powershell", "-NoProfile", "-NonInteractive", "-Command", ps],
            capture_output=True, text=True, timeout=40, encoding="utf-8", errors="replace",
        )
        if strict:
            done.check_returncode()
        return parse_classic(done.stdout)
    except Exception:
        if strict:
            raise
        return []


def ble_scan(timeout: float = 8.0) -> list:
    """bleak 으로 BLE 광고를 수집한다. bleak 이 없으면 RuntimeError."""
    if not HAS_BLEAK:
        raise RuntimeError("bleak 미설치: pip install bleak")

    async def run():
        found = await BleakScanner.discover(timeout=timeout, return_adv=True)
        out = []
        ads = {}
        for device, adv in found.values():
            ads[device.address.lower()] = {
                "name": getattr(adv, "local_name", None) or device.name or "",
                "serviceUuids": list(getattr(adv, "service_uuids", None) or []),
                "manufacturerIds": sorted((getattr(adv, "manufacturer_data", None) or {}).keys())
            }
            out.append({
                "address": device.address,
                "name": device.name or getattr(adv, "local_name", None) or "",
                "rssi": getattr(adv, "rssi", None),
                "service_uuids": list(getattr(adv, "service_uuids", None) or []),
                "source": "ble",
            })
        profiles.ADS = ads
        return out

    return asyncio.run(run())


def winrt_discover(timeout: float = 6.0) -> list:
    """Windows 장치 감시자로 '새 장치'(미페어링 포함)를 수집한다.

    Windows 설정 > Bluetooth 의 '새 장치' 목록과 같은 대상을 본다.
    winrt 미설치·실패 시 빈 목록.
    """
    try:
        import asyncio as _asyncio
        import threading as _threading

        from winrt.windows.devices.bluetooth import BluetoothDevice
        from winrt.windows.devices.enumeration import DeviceInformation, DeviceInformationKind
    except Exception:
        return []

    found = {}
    done = _threading.Event()

    def work():
        async def run():
            try:
                selector = BluetoothDevice.get_device_selector()
                watcher = DeviceInformation.create_watcher(
                    selector, [], DeviceInformationKind.ASSOCIATION_ENDPOINT
                )
            except Exception:
                done.set()
                return

            def on_added(_w, info):
                try:
                    name = (info.name or "").strip()
                    if not name or name in found:
                        return
                    paired = bool(getattr(getattr(info, "pairing", None), "is_paired", False))
                    found[name] = {
                        "address": "",
                        "name": name,
                        "rssi": None,
                        "kind": "unknown",
                        "why": "Windows 새 장치",
                        "source": "winrt",
                        "paired": paired,
                    }
                except Exception:
                    pass

            watcher.add_added(on_added)
            watcher.start()
            await _asyncio.sleep(timeout)
            try:
                watcher.stop()
            except Exception:
                pass
            done.set()

        try:
            _asyncio.run(run())
        except Exception:
            done.set()

    t = _threading.Thread(target=work, daemon=True)
    t.start()
    done.wait(timeout + 6)
    return list(found.values())


def registry_names() -> dict:
    """OS가 기억하는 주소→이름(BTHPORT\\Devices). 신호 없이도 이름을 준다."""
    try:
        import winreg
    except Exception:
        return {}
    base = r"SYSTEM\CurrentControlSet\Services\BTHPORT\Parameters\Devices"
    table = {}
    try:
        key = winreg.OpenKey(winreg.HKEY_LOCAL_MACHINE, base)
    except OSError:
        return {}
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
                        label = data.decode("utf-8", "replace").strip("\x00") if isinstance(data, bytes) else str(data)
                        if label:
                            break
                    except OSError:
                        continue
                winreg.CloseKey(sk)
            except OSError:
                pass
            if label:
                table[sub.upper()] = label.strip()
    finally:
        winreg.CloseKey(key)
    return table


def winrt_device_name(mac: str):
    """주소로 winrt 에 이름을 묻는다. 성공하면 이름, 아니면 None."""
    try:
        from winrt.windows.devices.bluetooth import BluetoothLEDevice
    except Exception:
        return None

    async def run():
        dev = await BluetoothLEDevice.from_bluetooth_address_async(address_to_int(mac))
        if dev is None:
            return None
        try:
            return dev.name
        finally:
            try:
                dev.close()
            except Exception:
                pass

    try:
        return asyncio.run(run())
    except Exception:
        return None


def make_name_lookup(registry=None):
    """이름 조회기: 레지스트리(이미 아는 것) → winrt(주소 조회) 순."""
    table = registry_names() if registry is None else registry

    def lookup(mac: str):
        key = registry_key(mac)
        if table.get(key):
            return table[key]
        return winrt_device_name(mac)

    return lookup


def to_number(value):
    """winrt system.Object 등 숫자로 변환되지 않는 값을 None 으로 만든다."""
    if value is None:
        return None
    try:
        return int(value)
    except (TypeError, ValueError):
        try:
            return float(value)
        except (TypeError, ValueError):
            return None


def int_to_mac(value) -> str:
    """AEP 가 주는 주소를 MAC 표기로 바꾼다.

    winrt 은 문자열('e0:83:03:06:2d:bc')로 주는 경우가 대부분이고,
    일부 경로는 정수로 준다. 둘 다 받는다.
    """
    if isinstance(value, str):
        text = value.strip().replace("-", ":")
        if text.count(":") == 5:
            return text.lower()
        if len(text) == 12 and all(c in "0123456789abcdefABCDEF" for c in text):
            return ":".join(text[i:i + 2] for i in range(0, 12, 2)).lower()
        return ""
    try:
        n = int(value)
    except (TypeError, ValueError):
        return ""
    if n <= 0:
        return ""
    hexed = f"{n:012X}"
    return ":".join(hexed[i:i + 2] for i in range(0, 12, 2)).lower()


def unwrap(value):
    """winrt 이 돌려주는 박싱된 Object 에서 실제 값을 꺼낸다.

    properties 는 system.Object 로 감싸여 오고 int()/str() 이 먹지 않는다.
    IPropertyValue 로 캐스팅(as_)한 뒤 타입 태그에 맞는 getter 를 쓴다.
    """
    if value is None:
        return None
    if isinstance(value, (str, int, float, bool)):
        return value
    try:
        from winrt.windows.foundation import IPropertyValue

        pv = value.as_(IPropertyValue)
    except Exception:
        return value
    for getter in ("get_string", "get_boolean", "get_int32", "get_uint32",
                   "get_uint64", "get_int64", "get_double"):
        try:
            return getattr(pv, getter)()
        except Exception:
            continue
    return value


# Bluetooth Class of Device 의 Major 값 (Bluetooth SIG 할당 표)
COD_MAJOR = {
    1: "computer",
    2: "phone",
    3: "lan",
    4: "audio",
    5: "peripheral",
    6: "imaging",
    7: "wearable",
    8: "toy",
    9: "health",
}


def kind_from_cod(major) -> str:
    """Cod.Major 로 기기 종류를 판정한다. 이름이 없어도 쓸 수 있는 유일한 근거."""
    n = to_number(major)
    if n is None:
        return "unknown"
    label = COD_MAJOR.get(int(n))
    if label == "audio":
        return "audio"
    if label in ("wearable", "health"):
        return label
    if label == "peripheral":
        return "hid"
    return "unknown"


def radio_state_text(state) -> str:
    """winrt RadioState: 0=Unknown, 1=On, 2=Off, 3=Disabled.

    (실측: Wi-Fi state=2=OFF, Bluetooth state=1=ON)
    """
    n = to_number(state)
    return {0: "Unknown", 1: "On", 2: "Off", 3: "Disabled"}.get(n, "Unknown")


def parse_aep(rows) -> list:
    """AEP 열거 결과(dict 목록)를 기기 목록으로 바꾼다. 순수 함수.

    이름이 없어도 Cod(기기 등급)로 종류를 판정해 버리지 않는다.
    """
    out = []
    for row in rows or []:
        name = (row.get("name") or "").strip()
        if row.get("present") is False:
            continue
        mac = int_to_mac(row.get("address"))
        cod_kind = kind_from_cod(row.get("cod_major"))
        kind = cod_kind
        why = "Windows 기기 등급" if kind != "unknown" else "기능 미확인"
        if not name and not mac:
            continue
        out.append({
            "address": mac,
            "name": name,
            "rssi": to_number(row.get("rssi")),
            "kind": kind,
            "why": why,
            "source": "aep",
            "paired": bool(row.get("paired")),
            "cod_major": to_number(row.get("cod_major")),
        })
    return out


def aep_rows(infos) -> list:
    """DeviceInformation 목록을 parse_aep 가 먹는 dict 목록으로 바꾼다."""
    rows = []
    for info in infos or []:
        try:
            props_map = info.properties or {}
            pairing = getattr(info, "pairing", None)
            rows.append({
                "name": unwrap(info.name) or "",
                "address": unwrap(props_map.get("System.Devices.Aep.DeviceAddress")),
                "present": unwrap(props_map.get("System.Devices.Aep.IsPresent")),
                "rssi": unwrap(props_map.get("System.Devices.Aep.SignalStrength")),
                "cod_major": unwrap(props_map.get("System.Devices.Aep.Bluetooth.Cod.Major")),
                "paired": bool(pairing.is_paired) if pairing else False,
            })
        except Exception:
            continue
    return rows


def aep_devices(tries: int = AEP_RETRIES) -> tuple:
    """WinRT AEP 열거로 '새 장치'(미페어링 포함)를 읽는다.

    Windows 설정 > Bluetooth 의 '새 장치'와 같은 대상을 본다.
    이 PC 에서 열거가 0건으로 돌아오는 경우가 있어 몇 번 재시도한다.
    돌려주는 값: (기기목록, 라디오상태문자열, 오류문자열)
    """
    try:
        from winrt.windows.devices.enumeration import DeviceInformation, DeviceInformationKind
    except Exception as exc:
        return [], "Unknown", f"winrt 미설치: {exc}"

    state_text = "Unknown"
    try:
        from winrt.windows.devices.radios import Radio

        async def _radios():
            return await Radio.get_radios_async()

        radios = asyncio.run(_radios())
        for r in radios:
            if getattr(r, "kind", None) == 3:  # Bluetooth
                state_text = radio_state_text(getattr(r, "state", None))
    except Exception:
        pass

    # 일반 Bluetooth 장치를 조회한다. 오디오 지원 여부는 별도로 확인한다.
    # Windows 설정의 '새 장치'와 같은 대상을 본다.
    aqs = 'System.Devices.Aep.ProtocolId:="{e0cbf06c-cd8b-4647-bb8a-263b43f0f974}"'
    props = [
        "System.Devices.Aep.DeviceAddress",
        "System.Devices.Aep.IsPresent",
        "System.Devices.Aep.SignalStrength",
        "System.Devices.Aep.Bluetooth.Cod.Major",
    ]

    async def run():
        return await DeviceInformation.find_all_async(
            aqs, props, DeviceInformationKind.ASSOCIATION_ENDPOINT
        )

    parsed = []
    last_err = None
    total = max(1, int(tries))
    for attempt in range(total):
        try:
            infos = asyncio.run(run())
        except Exception as exc:
            last_err = f"AEP 열거 실패: {exc}"
            if attempt + 1 < total:
                time.sleep(AEP_RETRY_DELAY_SEC)
            continue
        parsed = parse_aep(aep_rows(infos))
        if parsed:
            return parsed, state_text, None
        if attempt + 1 < total:
            time.sleep(AEP_RETRY_DELAY_SEC)

    if last_err and not parsed:
        return [], state_text, last_err
    return parsed, state_text, None


def do_scan(timeout: float = 8.0) -> dict:
    """기존 통합 API도 각 장치를 병렬로 검색한다."""
    from concurrent.futures import ThreadPoolExecutor
    with ThreadPoolExecutor(max_workers=3) as pool:
        results = list(pool.map(lambda src: scan_source(src, timeout), ("windows", "ble", "aep")))
    devices = [d for result in results for d in result["devices"]]
    errors = " · ".join(result["error"] for result in results if not result["ok"])
    return scan_payload(devices, error=errors if not devices else None, hint=errors or scan_hint(devices))


def scan_source(source, timeout=8.0):
    """각 검색을 별도 HTTP 요청으로 실행해 먼저 끝난 결과부터 표시한다."""
    try:
        if source == "windows":
            rows = windows_devices(strict=True)
        elif source == "ble":
            rows = ble_scan(timeout)
        elif source == "aep":
            rows, state, error = aep_devices(tries=1)
            if state == "Off":
                return scan_payload([], "Windows 블루투스가 꺼져 있습니다.")
            if error:
                return scan_payload([], error)
        else:
            return scan_payload([], "알 수 없는 검색 방식")
        names = registry_names()
        return scan_payload(resolve_names(rows, lambda mac: names.get(registry_key(mac))))
    except Exception as exc:
        return scan_payload([], str(exc) or type(exc).__name__)


# 연결 직후 자동으로 읽는 표준 특성. 제품명은 쓰지 않는다.
STD_CHARS = {
    "battery": "00002a19-0000-1000-8000-00805f9b34fb",
    "manufacturer": "00002a29-0000-1000-8000-00805f9b34fb",
    "model": "00002a24-0000-1000-8000-00805f9b34fb",
    "firmware": "00002a26-0000-1000-8000-00805f9b34fb",
    "hardware": "00002a27-0000-1000-8000-00805f9b34fb",
    "software": "00002a28-0000-1000-8000-00805f9b34fb",
    "serial": "00002a25-0000-1000-8000-00805f9b34fb",
    "pnp": "00002a50-0000-1000-8000-00805f9b34fb",
    "name": "00002a00-0000-1000-8000-00805f9b34fb",
}
# 카메라 통신 방식 드라이버: 서비스 UUID -> 드라이버 이름. 실기에서 확인한 방식만 등록한다.
CAMERA_DRIVERS = {}


def _save_profile(address, profile):
    folder = Path(__file__).resolve().parent / "devices" / "seen"
    folder.mkdir(parents=True, exist_ok=True)
    name = re.sub(r"[^0-9A-Fa-f]", "-", str(address)) + ".json"
    record = dict(profile, address=str(address), seen=time.strftime("%Y-%m-%d %H:%M:%S"))
    (folder / name).write_text(json.dumps(record, ensure_ascii=False, indent=1), encoding="utf-8")


def _protocols():
    """통신 방식 표. 코드가 아니라 devices/protocols.json 에 둔다."""
    try:
        rows = json.loads((Path(__file__).resolve().parent / "devices" / "protocols.json").read_text(encoding="utf-8"))
        return rows if isinstance(rows, list) else []
    except Exception:
        return []


def _parse_reply(stream, rule):
    """정보 응답을 표의 규칙대로 나눈다. 아직 다 오지 않았으면 None."""
    prefix = bytes.fromhex(rule.get("prefix", ""))
    at = stream.find(prefix)
    if at < 0:
        return None
    stream = stream[at:]
    head = int(rule.get("header", 0))
    if len(stream) < head:
        return None
    pos = int(rule.get("lenAt", 0))
    size = int.from_bytes(stream[pos:pos + 2], "little")
    body = stream[head:head + size]
    names = rule.get("fields") or []
    skip = int(rule.get("skip", 0))
    start = skip + 2 * len(names)
    if len(body) < size or size < start:
        return None
    sizes = [int.from_bytes(body[skip + 2 * i:skip + 2 * i + 2], "little") for i in range(len(names))]
    if start + sum(sizes) > len(body):
        return None
    out = {}
    for name, n in zip(names, sizes):
        text = body[start:start + n].decode("utf-8", "replace").strip("\x00 ")
        start += n
        if text:
            out[name] = text
    return out


async def _vendor_info(client, services, profile_id) -> dict:
    """서비스 목록으로 통신 방식을 판별하고, 표에 정보 요청이 있으면 보내서 읽는다."""
    have = {s["uuid"] for s in services}
    for row in _protocols():
        if not isinstance(row, dict) or row.get("id") != profile_id or not (set(row.get("services") or []) & have):
            continue
        out = {"protocol": {k: row[k] for k in ("id", "label", "note") if row.get(k)}}
        ask = row.get("info")
        props = {c["uuid"]: c["props"] for s in services for c in s["chars"]}
        if isinstance(ask, dict) and ask.get("write") in props and ask.get("notify") in props:
            stream, found, got = bytearray(), {}, asyncio.Event()

            def on_data(_sender, data):
                stream.extend(bytes(data))
                parsed = _parse_reply(bytes(stream), ask.get("reply") or {})
                if parsed is not None:
                    found.update(parsed)
                    got.set()

            await client.start_notify(ask["notify"], on_data)
            try:
                await client.write_gatt_char(ask["write"], bytes.fromhex(ask["request"]),
                                             response="write-without-response" not in props[ask["write"]])
                await asyncio.wait_for(got.wait(), timeout=3)
            except Exception:
                pass
            finally:
                try:
                    await client.stop_notify(ask["notify"])
                except Exception:
                    pass
            if found:
                out["vendor"] = found
        return out
    return {}


async def _gatt_profile(client) -> dict:
    """연결한 기기가 제공하는 서비스와 표준 정보를 읽는다."""
    try:
        services = [{"uuid": str(s.uuid).lower(),
                     "chars": [{"uuid": str(c.uuid).lower(), "props": sorted(c.properties)}
                               for c in s.characteristics]}
                    for s in client.services]
    except Exception:
        return {}
    if not services:
        return {}
    have = {c["uuid"] for s in services for c in s["chars"]}
    info = {}

    async def read_all():
        for name, uuid in STD_CHARS.items():
            if uuid not in have:
                continue
            try:
                raw = bytes(await client.read_gatt_char(uuid))
            except Exception:
                continue
            if name == "pnp":
                if len(raw) >= 7:
                    info[name] = {"vendor": "0x%04X" % int.from_bytes(raw[1:3], "little"),
                                  "product": "0x%04X" % int.from_bytes(raw[3:5], "little")}
            elif name == "battery":
                if raw:
                    info[name] = raw[0]
            else:
                info[name] = raw.decode("utf-8", "replace").strip("\x00 ")

    try:
        await asyncio.wait_for(read_all(), timeout=5)
    except Exception:
        pass
    camera = next((CAMERA_DRIVERS[s["uuid"]] for s in services if s["uuid"] in CAMERA_DRIVERS), None)
    ad = profiles.ADS.get(client.address.lower(), {})
    identity = profiles.identify(ad, profiles.load())
    profile = {"services": services, "info": info, "camera": camera,
               "advertisement": ad, "identity": identity}
    try:
        if identity["basis"] == "serviceUuids":
            profile.update(await _vendor_info(client, services, identity["id"]))
    except Exception:
        pass
    try:
        _save_profile(client.address, profile); profile["saved"] = True
    except Exception:
        pass
    return profile


PAIR_ERRORS = {1: "기기가 페어링 모드가 아닙니다", 4: "기기가 연결을 거부했습니다", 7: "응답 시간 초과",
               9: "인증 실패", 14: "취소됨", 19: "등록 실패"}


def pair_classic(address) -> dict:
    """검색한 일반 블루투스 기기를 Windows 창 없이 등록한다. 등록되면 Windows가 오디오를 연결한다."""
    if not isinstance(address, str) or not re.fullmatch(r"(?:[0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}", address):
        return {"ok": False, "error": "블루투스 주소를 확인하세요."}
    try:
        from winrt.windows.devices.bluetooth import BluetoothDevice
        from winrt.windows.devices.enumeration import DevicePairingKinds
    except Exception as exc:
        return {"ok": False, "error": f"winrt 미설치: {exc}"}

    async def go():
        device = await BluetoothDevice.from_bluetooth_address_async(int(address.replace(":", ""), 16))
        if device is None:
            return {"ok": False, "error": "기기를 찾지 못했습니다"}
        pairing = device.device_information.pairing
        if pairing.is_paired:
            return {"ok": True, "paired": True, "already": True}
        custom = pairing.custom
        token = custom.add_pairing_requested(lambda sender, args: args.accept())
        try:
            result = await custom.pair_async(DevicePairingKinds.CONFIRM_ONLY)
        finally:
            custom.remove_pairing_requested(token)
        status = int(result.status)
        if status in (0, 3):
            return {"ok": True, "paired": True}
        return {"ok": False, "status": status, "error": PAIR_ERRORS.get(status, "등록 실패 (코드 %d)" % status)}

    async def limited():
        return await asyncio.wait_for(go(), timeout=45)

    try:
        return asyncio.run(limited())
    except Exception as exc:
        return {"ok": False, "error": str(exc) or type(exc).__name__}


class _Link:
    """HTTP 요청이 끝나도 BLE 연결을 같은 이벤트 루프에서 유지한다."""

    def __init__(self):
        self.lock = threading.Lock()
        self.client = None
        self.loop = None

    def _run(self, operation):
        with self.lock:
            if self.loop is None:
                self.loop = asyncio.new_event_loop()
                threading.Thread(target=self.loop.run_forever, daemon=True).start()
            task = asyncio.run_coroutine_threadsafe(operation(), self.loop)
            try:
                return task.result(timeout=26)
            except Exception as exc:
                task.cancel()
                return {"ok": False, "connected": False, "error": str(exc) or type(exc).__name__}

    async def _disconnect(self):
        if self.client is not None:
            await self.client.disconnect()
            self.client = None
        return {"ok": True, "connected": False}

    def connect(self, address):
        if not HAS_BLEAK:
            return {"ok": False, "connected": False, "error": "bleak 미설치"}
        if not isinstance(address, str) or not re.fullmatch(r"(?:[0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}", address):
            return {"ok": False, "connected": False, "error": "BLE 주소를 확인하세요."}

        async def go():
            await self._disconnect()
            self.profile = {}
            self.client = BleakClient(address, timeout=20.0)
            await self.client.connect()
            self.profile = await _gatt_profile(self.client)
            return await self._status()

        return self._run(go)

    async def _status(self):
        connected = bool(self.client and self.client.is_connected)
        return {"ok": True, "connected": connected,
                "address": self.client.address if connected else None,
                **((getattr(self, "profile", None) or {}) if connected else {})}

    def status(self):
        return self._run(self._status)

    def disconnect(self):
        return self._run(self._disconnect)


LINK = _Link()


def open_pairing_wizard() -> dict:
    """Windows '장치 추가' 마법사를 띄운다. 마법사에서 페어링하면 PnP 목록에 들어온다."""
    path = pairing_command()
    if not os.path.exists(path):
        return {"ok": False, "error": f"찾을 수 없음: {path}"}
    try:
        subprocess.Popen([path], close_fds=True)
        return {"ok": True, "opened": path}
    except Exception as exc:
        return {"ok": False, "error": str(exc)}


# 로컬 명령 인식. 음성 자체는 요청을 처리하는 동안에만 메모리에 둔다.
VOICE_ROOT = os.path.dirname(os.path.abspath(__file__))
VOICE_MODEL = "vosk-model-small-ko-0.22"
_voice_lock = threading.Lock()
_voice_model = None


def recognize_command(pcm, alias):
    global _voice_model
    if not isinstance(alias, str) or not re.fullmatch(r"[가-힣a-zA-Z0-9 ]{1,20}",alias) or not alias.strip():
        raise ValueError("호출 이름을 확인하세요.")
    if not 3200 <= len(pcm) <= 320000 or len(pcm)%2:
        raise ValueError("잘못된 음성 길이")
    with _voice_lock:
        if _voice_model is None:
            deps = os.path.join(VOICE_ROOT, "build", "voice")
            if deps not in sys.path:
                sys.path.insert(0, deps)
            import vosk
            vosk.SetLogLevel(-1)
            # Windows의 한글 절대 경로가 지원되지 않는 모델도 있다.
            path = os.path.join(VOICE_ROOT,VOICE_MODEL)
            _voice_model = vosk.Model(VOICE_MODEL if os.path.abspath(VOICE_MODEL)==path else path)
        import vosk
        name = alias.replace(" ","")
        words = [name] if _voice_model.vosk_model_find_word(name)>=0 else list(name)
        if any(_voice_model.vosk_model_find_word(word)<0 for word in words):
            raise ValueError("이 호출 이름은 로컬 사전에 없습니다. 한글 이름 또는 브라우저 인식을 선택하세요.")
        trigger = " ".join(words)
        phrases = [trigger+" 야 지금 몇 시야",trigger+" 아 지금 몇 시 야",
                   trigger+" 야 오늘 며칠 이 야","오늘 무슨 요일 이 야",
                   "시간 알려 줘","날짜 알려 줘"]
        rec = vosk.KaldiRecognizer(_voice_model,16000,json.dumps(phrases,ensure_ascii=False))
        rec.AcceptWaveform(pcm)
        return json.loads(rec.FinalResult()).get("text","")


ALLOWED_FILES = {
    "capture-ko.js",
    "dashboard.html", "android-ui.js", "toolbox.js", "dashboard.js", "dashboard.css", "glasses-core.js", "glasses-scan.js",
    "camera.js", "live-talk.js", "live.js", "mock-glasses.js", "wake.js", "ai.js", "vendor/m88-suite/vectors.js",
}
CONTENT_TYPES = {
    ".html": "text/html; charset=utf-8",
    ".js": "application/javascript; charset=utf-8",
    ".css": "text/css; charset=utf-8",
    ".json": "application/json; charset=utf-8",
}


def static_target(path: str):
    """요청 경로를 허용 목록의 파일명으로 바꾼다. 목록 밖이면 None."""
    name = (path or "").split("?")[0].lstrip("/") or "dashboard.html"
    if name == "index.html":
        return "dashboard.html"
    if ".." in name or name not in ALLOWED_FILES:
        return None
    return name


def content_type(name: str) -> str:
    import os as _os

    return CONTENT_TYPES.get(_os.path.splitext(name)[1].lower(), "application/octet-stream")


# 임베디드 Windows Python은 스크립트 폴더를 sys.path에 넣지 않는다.
_audio_spec = importlib.util.spec_from_file_location("bt_audio", os.path.join(os.path.dirname(__file__), "bt_audio.py"))
bt_audio = importlib.util.module_from_spec(_audio_spec)
_audio_spec.loader.exec_module(bt_audio)


# 요청 본문에 임의의 URL을 받지 않는다. 인증은 제공사별 고정 호스트에만 전달한다.
AI_HOSTS = {
    "gemini": "generativelanguage.googleapis.com",
    "gpt": "api.openai.com",
    "muse": "api.meta.ai",
}


def relay_ai(provider, model, key, payload):
    import http.client
    if provider not in AI_HOSTS or not re.fullmatch(r"[A-Za-z0-9._-]{1,128}",model):
        raise ValueError("제공사 또는 모델 ID를 확인하세요.")
    if not re.fullmatch(r"[!-~]{1,4096}",key):
        raise ValueError("API 키를 확인하세요.")
    data = json.loads(payload)
    if not isinstance(data,dict):
        raise ValueError("요청 형식 오류")
    headers = {"Content-Type":"application/json"}
    if provider=="gemini":
        path = f"/v1beta/models/{model}:generateContent"
        headers["x-goog-api-key"] = key
    else:
        if data.get("model") != model:
            raise ValueError("모델이 일치하지 않습니다.")
        path = "/v1/responses" if provider=="gpt" else "/v1/chat/completions"
        headers["Authorization"] = "Bearer "+key
    client = http.client.HTTPSConnection(AI_HOSTS[provider],timeout=40)
    try:
        client.request("POST",path,body=payload,headers=headers)
        res = client.getresponse()
        if res.status != 200:
            return {"ok":False,"status":res.status}
        doc = json.loads(res.read(8*1024*1024))
        return {"ok":True,"data":doc}
    except (OSError,http.client.HTTPException,ValueError):
        return {"ok":False,"error":"AI 서버 연결 실패 · 인터넷 상태와 응답을 확인하세요."}
    finally:
        client.close()


# Windows 사용자별 보호 저장소. 브라우저에는 모델과 확인 시각만 전달한다.
def _protect(data, decrypt=False):
    import ctypes as c
    from ctypes import wintypes as w

    class Blob(c.Structure):
        _fields_ = [('size',w.DWORD),('data',c.c_void_p)]

    dll = c.WinDLL("crypt32",use_last_error=True)
    kernel = c.WinDLL("kernel32",use_last_error=True)
    func = dll.CryptUnprotectData if decrypt else dll.CryptProtectData
    func.argtypes = [c.POINTER(Blob),c.c_void_p,c.c_void_p,c.c_void_p,c.c_void_p,w.DWORD,c.POINTER(Blob)]
    raw = c.create_string_buffer(data)
    src = Blob(len(data),c.addressof(raw))
    out = Blob()
    if not func(c.byref(src),None,None,None,None,1,c.byref(out)):
        raise c.WinError(c.get_last_error())
    try:
        return c.string_at(out.data,out.size)
    finally:
        kernel.LocalFree(c.c_void_p(out.data))


def _credential_path(provider):
    from pathlib import Path
    if provider not in AI_HOSTS:
        raise ValueError("제공사 오류")
    if os.name!="nt" or not os.getenv("LOCALAPPDATA"):
        raise OSError("Windows 저장소 없음")
    return Path(os.environ["LOCALAPPDATA"])/"MyAI-Glasses"/(provider+".dpapi")


def _read_credential(provider):
    try:
        return json.loads(_protect(_credential_path(provider).read_bytes(),True))
    except FileNotFoundError:
        return {}


_vault_lock = threading.Lock()


def _save_credential(provider,model,key):
    import tempfile
    path = _credential_path(provider)
    path.parent.mkdir(parents=True,exist_ok=True)
    saved = dict(model=model,checked=time.strftime("%Y-%m-%d %H:%M:%S"))
    encrypted = _protect(json.dumps(dict(saved,key=key)).encode())
    with _vault_lock:
        with tempfile.NamedTemporaryFile(dir=path.parent,delete=False) as tmp:
            tmp.write(encrypted)
        try:
            os.replace(tmp.name,path)
        finally:
            if os.path.exists(tmp.name):
                os.unlink(tmp.name)
    return saved


def _saved_models():
    saved = {}
    for provider in AI_HOSTS:
        entry = _read_credential(provider)
        if entry:
            saved[provider] = {k:entry[k] for k in ("model","checked")}
    return saved


def _answer_present(provider,doc):
    if provider=="gemini":
        parts = [p for item in doc.get("candidates",[]) for p in item.get("content",{}).get("parts",[])]
    elif provider=="gpt":
        parts = [p for item in doc.get("output",[]) for p in item.get("content",[])]
    else:
        parts = [{"text":item.get("message",{}).get("content")} for item in doc.get("choices",[])]
    return any(isinstance(p.get("text"),str) and p["text"].strip() and not p.get("thought") for p in parts)


def _legacy_test(provider,payload):
    # 이전 탭의 '응답 재시험'도 같은 질문을 전송한다.
    q = "대한민국의 수도는 어디인가요? 한국어로 도시 이름만 답하세요."
    data = json.loads(payload)
    if not isinstance(data,dict):
        return False
    if provider=="gemini":
        return data.get("contents")==[{"parts":[{"text":q}]}]
    if provider=="gpt":
        return data.get("input")==q
    return data.get("messages")==[{"role":"user","content":q}]


def saved_ai_request(provider,model,key,payload,test):
    if not key:
        key = _read_credential(provider).get("key")
        if not key:
            return {"ok":False,"error":"저장된 키가 없습니다. 설정에서 다시 연결하세요.","status":401}
    result = relay_ai(provider,model,key,payload)
    if result.get("ok") and test and _answer_present(provider,result["data"]):
        try:
            result["saved"] = _save_credential(provider,model,key)
        except OSError:
            result["saveError"] = True
    return result


# Gemini Live 중계: 저장된 키는 브리지에만 두고 브라우저와 Google 사이의 실시간 연결을 잇는다.
LIVE_URL = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
LIVE_MAX_SECONDS = 300


def start_live_relay(port):
    try:
        import aiohttp
        from aiohttp import web
    except Exception:
        return False
    origins = {f"http://{h}:{port}" for h in ("127.0.0.1", "localhost")}
    hosts = {f"{h}:{port + 1}" for h in ("127.0.0.1", "localhost")}

    async def live(request):
        if request.headers.get("Origin") not in origins or request.headers.get("Host") not in hosts:
            return web.Response(status=403)
        ws = web.WebSocketResponse(max_msg_size=4 * 1024 * 1024)
        await ws.prepare(request)
        try:
            gpt = request.path == "/realtime"
            key = _read_credential("gpt" if gpt else "gemini").get("key")
        except Exception:
            key = None
        if not key:
            await ws.close(code=4401, message=b"no key")
            return ws
        code = 1000
        try:
            async with aiohttp.ClientSession() as session:
                url = "wss://api.openai.com/v1/realtime?model=gpt-realtime-2.1" if gpt else LIVE_URL
                options = {"headers":{"Authorization":"Bearer " + key}} if gpt else {"params":{"key":key}}
                async with session.ws_connect(url, **options, max_msg_size=16 * 1024 * 1024) as up:
                    async def down():
                        async for m in up:
                            if m.type == aiohttp.WSMsgType.TEXT:
                                await ws.send_str(m.data)
                            elif m.type == aiohttp.WSMsgType.BINARY:
                                await ws.send_str(m.data.decode("utf-8", "replace"))

                    async def send_up():
                        async for m in ws:
                            if m.type == aiohttp.WSMsgType.TEXT:
                                await up.send_str(m.data)

                    tasks = [asyncio.ensure_future(down()), asyncio.ensure_future(send_up())]
                    done, pending = await asyncio.wait(tasks, timeout=LIVE_MAX_SECONDS,
                                                       return_when=asyncio.FIRST_COMPLETED)
                    for task in pending:
                        task.cancel()
                    if not done:
                        code = 4408
                    elif up.close_code not in (None, 1000):
                        print("Live upstream close:", up.close_code)
                        code = 4502
        except Exception as exc:
            # 예외 본문에는 키가 든 주소가 들어갈 수 있어 종류만 남긴다.
            print("Live:", type(exc).__name__, getattr(exc, "status", ""))
            code = 4502
        await ws.close(code=code)
        return ws

    def run():
        loop = asyncio.new_event_loop()
        asyncio.set_event_loop(loop)
        try:
            app = web.Application()
            app.router.add_get("/live", live)
            app.router.add_get("/realtime", live)
            runner = web.AppRunner(app)
            loop.run_until_complete(runner.setup())
            loop.run_until_complete(web.TCPSite(runner, "127.0.0.1", port + 1).start())
            loop.run_forever()
        except Exception as exc:
            print("Live relay:", repr(exc))

    threading.Thread(target=run, daemon=True).start()
    return True


# Windows 가 알고 있는 블루투스 배터리. 제품명이 아니라 주소로 묶는다.
_BATT_PS = r"""[Console]::OutputEncoding=[Text.Encoding]::UTF8
$k='{104EA319-6EE2-4701-BD47-8DDBF425BBE5} 2'
Get-PnpDevice -PresentOnly -ErrorAction SilentlyContinue | Where-Object { $_.InstanceId -like 'BTH*' } | ForEach-Object {
 $p=Get-PnpDeviceProperty -InstanceId $_.InstanceId -KeyName $k -ErrorAction SilentlyContinue
 if($p -and $null -ne $p.Data){ '{0}|{1}|{2}' -f $p.Data,$_.InstanceId,$_.FriendlyName }
}"""
_batt_cache = {"at": 0.0, "rows": []}
_batt_lock = threading.Lock()


def windows_batteries(max_age=45.0):
    with _batt_lock:
        if time.time() - _batt_cache["at"] < max_age:
            return _batt_cache["rows"]
        rows = {}
        try:
            out = subprocess.run(
                ["powershell", "-NoProfile", "-NonInteractive", "-Command", _BATT_PS],
                capture_output=True, timeout=40,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
            ).stdout.decode("utf-8", "replace")
        except (OSError, subprocess.SubprocessError):
            out = ""
        for line in out.splitlines():
            parts = line.strip().split("|", 2)
            if len(parts) != 3 or not parts[0].isdigit():
                continue
            found = re.search(r"(?:DEV_|&)([0-9A-F]{12})(?:[_\\]|$)", parts[1].upper())
            if found:
                rows[found.group(1)] = {"address": found.group(1), "name": parts[2], "battery": min(100, int(parts[0]))}
        _batt_cache.update(at=time.time(), rows=list(rows.values()))
        return _batt_cache["rows"]

class Handler(BaseHTTPRequestHandler):
    def _send(self, body: dict, code: int = 200):
        raw = json.dumps(body, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.send_header("Access-Control-Allow-Methods", "GET,POST,OPTIONS")
        self.end_headers()
        self.wfile.write(raw)

    def log_message(self, *args):  # 콘솔 소음 제거
        pass

    def do_OPTIONS(self):
        self._send({"ok": True})

    def _send_file(self, name: str):
        import os as _os

        full = _os.path.join(_os.path.dirname(_os.path.abspath(__file__)), name.replace("/", _os.sep))
        try:
            with open(full, "rb") as fh:
                raw = fh.read()
        except OSError:
            self._send({"ok": False, "error": f"파일 없음: {name}"}, 404)
            return
        self.send_response(200)
        self.send_header("Content-Type", content_type(name))
        self.send_header("Content-Length", str(len(raw)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(raw)

    def do_GET(self):
        if self.headers.get("Host") not in {f"{h}:{self.server.server_port}" for h in ("127.0.0.1","localhost")}:
            return self._send({"ok": False, "error":"로컬 주소만 허용합니다."}, 403)
        if self.path == "/profiles":
            return self._send({"ok": True, "profiles": profiles.load()})
        if self.path == "/services":
            current = LINK.status()
            return self._send({**current, "services": current.get("services", [])})
        if self.path.startswith("/health"):
            self._send({"ok": True, "bleak": HAS_BLEAK, "ui": "0.4", "python": sys.version.split()[0]})
        elif self.path in ("/devices/windows", "/devices/ble", "/devices/aep"):
            self._send(scan_source(self.path.split("/")[-1]))
        elif self.path == "/audio":
            try:
                self._send({"ok": True, "devices": bt_audio.audio_devices()})
            except OSError as exc:
                self._send({"ok": False, "error": str(exc)})
        elif self.path == "/battery":
            self._send({"ok": True, "devices": windows_batteries()})
        elif self.path == "/status":
            self._send(LINK.status())
        elif self.path == "/devices":
            self._send(do_scan())
        else:
            name = static_target(self.path)
            if name:
                self._send_file(name)
            else:
                self._send({"ok": False, "error": "알 수 없는 경로"}, 404)

    def do_POST(self):
        hosts = {f"{h}:{self.server.server_port}" for h in ("127.0.0.1", "localhost")}
        host = self.headers.get("Host")
        if host not in hosts or self.headers.get("Origin", "http://" + host) != "http://" + host:
            return self._send({"ok": False, "error": "로컬 대시보드에서 실행하세요."}, 403)
        if self.path in ("/phone/start","/phone/stop","/phone/status"):
            if self.headers.get("Origin") != "http://" + host or self.headers.get_content_type() != "application/json":
                return self._send({"ok":False},403)
            return self._send(phone_update.SESSION.control(self.path.rsplit("/",1)[1]))
        if self.path == "/profiles/save":
            if self.headers.get("Origin") != "http://" + host or self.headers.get_content_type() != "application/json":
                return self._send({"ok":False}, 403)
            try:
                size = int(self.headers.get("Content-Length", 0))
                if not 0 < size <= 65536:
                    raise ValueError()
                profiles.save(json.loads(self.rfile.read(size)))
            except FileExistsError:
                return self._send({"ok":False,"error":"이미 사용 중인 ID입니다."},409)
            except (ValueError, OSError, RecursionError):
                return self._send({"ok":False,"error":"프로필 형식이나 저장 경로를 확인하세요."},400)
            return self._send({"ok":True})
        if self.path in ("/ai","/ai/saved","/ai/forget"):
            if self.headers.get("Origin") != "http://"+host or self.headers.get_content_type()!="application/json":
                return self._send({"ok":False,"error":"로컬 앱에서 연결하세요."},403)
            try:
                provider = self.headers.get("X-Provider","")
                if self.path=="/ai/saved":
                    return self._send({"ok":True,"saved":_saved_models()})
                if self.path=="/ai/forget":
                    with _vault_lock:
                        _credential_path(provider).unlink(missing_ok=True)
                    return self._send({"ok":True})
                size = int(self.headers.get("Content-Length",0))
                if not 0<size<=10*1024*1024:
                    raise ValueError("요청 크기 오류")
                payload = self.rfile.read(size)
                test = self.headers.get("X-Connection-Test")
                verify = test=="1" if test is not None else _legacy_test(provider,payload)
                return self._send(saved_ai_request(provider,self.headers.get("X-Model",""),
                                                   self.headers.get("X-API-Key",""),payload,verify))
            except OSError:
                return self._send({"ok":False,"error":"Windows 키 저장소를 확인하세요."},500)
            except ValueError:
                return self._send({"ok":False,"error":"모델 ID, API 키와 요청 형식을 확인하세요."},400)
        if self.path == "/voice/command":
            if self.headers.get_content_type() != "application/octet-stream":
                return self._send({"ok": False, "error": "PCM 형식 필요"},400)
            try:
                from urllib.parse import unquote
                size = int(self.headers.get("Content-Length",0))
                if not 3200 <= size <= 320000 or size%2:
                    raise ValueError("잘못된 음성 길이")
                alias = unquote(self.headers.get("X-Wake-Name",""))
                text = recognize_command(self.rfile.read(size),alias)
                return self._send({"ok": True, "text": text})
            except ValueError as exc:
                return self._send({"ok": False, "error": str(exc)},400)
            except Exception as exc:
                print("Voice:",repr(exc))
                return self._send({"ok": False, "error": "로컬 음성 모델을 확인하세요."},503)
        if self.path == "/pair":
            return self._send(open_pairing_wizard())
        if self.path in ("/sound", "/bluetooth"):
            try:
                os.startfile("ms-settings:sound" if self.path == "/sound" else "ms-settings:bluetooth")
                return self._send({"ok": True})
            except OSError as exc:
                return self._send({"ok": False, "error": str(exc)})
        length = int(self.headers.get("Content-Length") or 0)
        try:
            body = json.loads(self.rfile.read(length) or b"{}")
        except Exception:
            body = {}
        if self.path == "/audio/pair":
            return self._send(pair_classic(body.get("address") if isinstance(body, dict) else None))
        if self.path == "/audio/disconnect":
            if self.headers.get_content_type() != "application/json" or not isinstance(body, dict):
                return self._send({"ok": False, "error": "잘못된 요청"}, 400)
            try:
                self._send(bt_audio.disconnect_audio(body.get("address")))
            except OSError as exc:
                self._send({"ok": False, "error": str(exc)})
        elif self.path.startswith("/connect"):
            self._send(LINK.connect((body or {}).get("address", "")))
        elif self.path.startswith("/disconnect"):
            self._send(LINK.disconnect())
        else:
            self._send({"ok": False, "error": "알 수 없는 경로"}, 404)


def main(argv=None):
    argv = argv or sys.argv[1:]
    port = int(argv[0]) if argv and re.fullmatch(r"\d+", argv[0]) else 8778
    server = ThreadingHTTPServer(("127.0.0.1", port), Handler)
    start_live_relay(port)
    print(f"bt_bridge http://127.0.0.1:{port}/dashboard.html  bleak={HAS_BLEAK}")
    if not HAS_BLEAK:
        print("BLE 스캔을 쓰려면:  pip install bleak")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n종료")
    finally:
        LINK.disconnect()
        server.server_close()


if __name__ == "__main__":
    main()
