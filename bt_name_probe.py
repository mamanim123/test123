"""블루투스 신호는 잡혔는데 이름이 없을 때, 이름을 얻는 방법을 실제로 시험한다.

전략(신호 우선, 이름은 나중):
  1) BLE 스캔으로 신호를 모두 모은다 (이름 필터 없음)
  2) 이름 없는 신호에 대해 이름을 얻는 경로를 차례로 시도
     a. GATT 0x2A00 (Device Name) 읽기
     b. winrt BluetoothLEDevice.name
     c. winrt DeviceInformation(AEP) 열거에서 주소 대조
     d. Windows PnP/레지스트리에서 주소 대조

실행: python bt_name_probe.py [초]
"""
import asyncio
import sys
import traceback
import winreg

SECONDS = 10
if len(sys.argv) > 1:
    try:
        SECONDS = max(5, min(30, int(sys.argv[1])))
    except ValueError:
        pass

DEVICE_NAME_UUID = "00002a00-0000-1000-8000-00805f9b34fb"


def fmt(addr):
    return format(addr, "012X")


def addr_to_int(mac):
    return int(mac.replace(":", "").replace("-", ""), 16)


# ------------------------------------------------------------ 1) 신호 수집
def collect_signals():
    import bleak

    found = asyncio.run(bleak.BleakScanner.discover(timeout=SECONDS, return_adv=True))
    rows = []
    for dev, adv in found.values():
        rows.append(
            {
                "address": dev.address,
                "name": dev.name,
                "local_name": adv.local_name,
                "rssi": adv.rssi,
                "uuids": list(adv.service_uuids or []),
                "manuf": {hex(k): bytes(v).hex() for k, v in (adv.manufacturer_data or {}).items()},
                "svcdata": {k: bytes(v).hex() for k, v in (adv.service_data or {}).items()},
            }
        )
    rows.sort(key=lambda r: -(r["rssi"] or -999))
    return rows


# ------------------------------------------- 2a) GATT 0x2A00 (Device Name)
def name_by_gatt(mac):
    import bleak

    async def run():
        async with bleak.BleakClient(mac, timeout=15.0) as client:
            raw = await client.read_gatt_char(DEVICE_NAME_UUID)
            return bytes(raw).decode("utf-8", "replace").strip("\x00").strip()

    try:
        return asyncio.run(run()), "GATT 0x2A00"
    except Exception as exc:
        return None, f"GATT 실패 {type(exc).__name__}: {exc}"


# ------------------------------------------ 2b) winrt BluetoothLEDevice.name
def name_by_winrt_device(mac):
    try:
        from winrt.windows.devices.bluetooth import BluetoothLEDevice
    except Exception as exc:
        return None, f"import 실패 {exc}"

    async def run():
        dev = await BluetoothLEDevice.from_bluetooth_address_async(addr_to_int(mac))
        if dev is None:
            return None
        try:
            return dev.name
        finally:
            dev.close()

    try:
        return asyncio.run(run()), "BluetoothLEDevice.name"
    except Exception as exc:
        return None, f"실패 {type(exc).__name__}: {exc}"


# ------------------------------------- 2c) winrt DeviceInformation (AEP)
def name_by_winrt_enum():
    """AEP 열거. winrt 4.x 는 (aqs, properties, kind) 3인자를 요구한다."""
    try:
        from winrt.windows.devices.enumeration import (
            DeviceInformation,
            DeviceInformationKind,
        )
    except Exception as exc:
        return {}, f"import 실패 {exc}"

    aqs = 'System.Devices.Aep.ProtocolId:="{e0cbf06c-cd8b-4647-bb8a-263b43f0f974}"'
    props = ["System.Devices.Aep.DeviceAddress", "System.Devices.Aep.Bluetooth.Cod.Major"]

    async def run(kind):
        return await DeviceInformation.find_all_async(aqs, props, kind)

    for kind in (DeviceInformationKind.ASSOCIATION_ENDPOINT, DeviceInformationKind.DEVICE):
        try:
            infos = asyncio.run(run(kind))
        except Exception as exc:
            print(f"     enum({kind}) 실패: {type(exc).__name__}: {exc}")
            continue
        table = {}
        for info in infos:
            addr = ""
            try:
                addr = info.properties.get("System.Devices.Aep.DeviceAddress") or ""
            except Exception:
                pass
            table[addr.upper()] = info.name
        print(f"     enum({kind}) {len(infos)}건")
        if table:
            return table, f"DeviceInformation({kind})"
    return {}, "enum 0건"


# -------------------------------- 2d) 레지스트리(OS가 기억하는 주소→이름)
def name_by_registry():
    base = r"SYSTEM\CurrentControlSet\Services\BTHPORT\Parameters\Devices"
    table = {}
    try:
        key = winreg.OpenKey(winreg.HKEY_LOCAL_MACHINE, base)
    except OSError as exc:
        return table, f"열기 실패 {exc}"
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
            # 레지스트리 하위키는 12자리 hex (주소 역순 아님)
            table[sub.upper()] = label
    finally:
        winreg.CloseKey(key)
    return table, "BTHPORT\\Devices"


def mac_to_reg_key(mac):
    return mac.replace(":", "").upper()


def main():
    print(f"=== 이름 해석 진단 (scan {SECONDS}s) ===\n")
    print("[1] 신호 수집 (이름 필터 없음)")
    try:
        signals = collect_signals()
    except Exception:
        traceback.print_exc()
        return 1
    if not signals:
        print("  신호 0건 — 스캔 자체가 안 됨")
        return 1
    for s in signals:
        print(
            f"  {s['address']}  rssi={s['rssi']}  name={s['name']!r}  local={s['local_name']!r}"
            f"  uuids={s['uuids']}  manuf={s['manuf']}  svcdata={s['svcdata']}"
        )

    print("\n[2] 이름 없는 신호에 대해 이름 얻기 시도")
    enum_table, enum_how = name_by_winrt_enum()
    print(f"  열거 방식: {enum_how} ({len(enum_table)}건)")
    reg_table, reg_how = name_by_registry()
    print(f"  레지스트리: {reg_how} ({len(reg_table)}건)")

    resolved = 0
    for s in signals:
        if s["name"] or s["local_name"]:
            print(f"  {s['address']} : 광고에 이미 이름 있음")
            resolved += 1
            continue
        print(f"  {s['address']} : 이름 없음 → 경로 시도")
        for label, fn in (
            ("GATT", lambda m: name_by_gatt(m)),
            ("winrt-device", lambda m: name_by_winrt_device(m)),
        ):
            name, how = fn(s["address"])
            print(f"      {label:<13} → {name!r}  ({how})")
            if name:
                s["name"] = name
                resolved += 1
                break
        else:
            key = mac_to_reg_key(s["address"])
            if reg_table.get(key):
                print(f"      registry      → {reg_table[key]!r}  (BTHPORT)")
                s["name"] = reg_table[key]
                resolved += 1
            elif enum_table.get(s["address"].upper()):
                print(f"      enum          → {enum_table[s['address'].upper()]!r}")
                s["name"] = enum_table[s["address"].upper()]
                resolved += 1
            else:
                print("      → 이름 못 얻음 (주소로만 표시)")

    print(f"\n=== 결과: 신호 {len(signals)}건 중 이름 확보 {resolved}건 ===")
    return 0


if __name__ == "__main__":
    sys.exit(main())
