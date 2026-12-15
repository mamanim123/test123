"""AEP 열거가 주는 실제 값(주소·프로토콜·Class of Device)을 그대로 찍는다.

목적: '이름 없이 신호만 잡았을 때' 그 기기가 오디오인지 아닌지를
이름 문자열 추측이 아니라 OS가 주는 값으로 판별할 근거를 찾는다.
진단용. 읽기만 한다.
"""
import asyncio

AQS_A2DP = 'System.Devices.Aep.ProtocolId:="{e0cbf06c-cd8b-4647-bb8a-263b43f0f974}"'
AQS_AUDIO_SINK = 'System.Devices.Aep.ProtocolId:="{0000110b-0000-1000-8000-00805f9b34fb}"'
AQS_HFP = 'System.Devices.Aep.ProtocolId:="{0000111e-0000-1000-8000-00805f9b34fb}"'

PROPS = [
    "System.Devices.Aep.DeviceAddress",
    "System.Devices.Aep.IsPresent",
    "System.Devices.Aep.SignalStrength",
    "System.Devices.Aep.ProtocolId",
    "System.Devices.Aep.Category",
    "System.Devices.Aep.Bluetooth.Cod.Major",
    "System.Devices.Aep.Bluetooth.Cod.Minor",
    "System.Devices.Aep.Bluetooth.Cod.Services.Audio",
]


def show(label, aqs, kind):
    from winrt.windows.devices.enumeration import DeviceInformation, DeviceInformationKind

    async def run():
        return await DeviceInformation.find_all_async(aqs, PROPS, kind)

    try:
        infos = asyncio.run(run())
    except Exception as exc:
        print(f"[{label}] 열거 실패: {type(exc).__name__}: {exc}")
        return

    print(f"\n[{label}] {len(infos)}건")
    for info in infos:
        props = dict(info.properties or {})
        print(f"  name={info.name!r}")
        for key in PROPS:
            if key in props:
                val = props[key]
                print(f"    {key.split('.')[-1]:<20} = {val!r}  <{type(val).__name__}>")
        if info.pairing:
            print(f"    is_paired            = {bool(info.pairing.is_paired)}")


def radios():
    from winrt.windows.devices.radios import Radio

    async def run():
        return await Radio.get_radios_async()

    try:
        found = asyncio.run(run())
    except Exception as exc:
        print(f"[radio] 실패: {type(exc).__name__}: {exc}")
        return
    print(f"\n[radio] {len(found)}건")
    for r in found:
        print(f"  kind={getattr(r, 'kind', None)!r} state={getattr(r, 'state', None)!r} "
              f"name={getattr(r, 'name', None)!r}")


def mac_try(value):
    """현재 int_to_mac 이 이 값을 어떻게 처리하는지 본다."""
    try:
        n = int(value)
    except (TypeError, ValueError) as exc:
        return f"int() 실패: {type(exc).__name__}: {exc}"
    if n <= 0:
        return f"n={n} -> ''"
    hexed = f"{n:012X}"
    return ":".join(hexed[i:i + 2] for i in range(0, 12, 2))


def main():
    from winrt.windows.devices.enumeration import DeviceInformationKind

    print("=== AEP 원본 값 ===")
    show("A2DP", AQS_A2DP, DeviceInformationKind.ASSOCIATION_ENDPOINT)
    show("AUDIO_SINK", AQS_AUDIO_SINK, DeviceInformationKind.ASSOCIATION_ENDPOINT)
    show("HFP", AQS_HFP, DeviceInformationKind.ASSOCIATION_ENDPOINT)
    radios()

    print("\n=== int_to_mac 변환 시험 ===")
    for raw in ["System.Devices.Aep.DeviceAddress"]:
        print(f"  (값은 위 A2DP 블록 참고: {raw})")


if __name__ == "__main__":
    main()
