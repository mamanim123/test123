"""bt_bridge 순수 로직 테스트. bleak 설치·안경 없이 실행된다.

실행: python bt_bridge_test.py
"""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import bt_bridge as bt


class ClassifyTest(unittest.TestCase):
    def test_no_product_name_or_private_uuid_required(self):
        for name in ("M88", "HeyCyan", "Smart Glasses", "AirPods Pro", "", "Unknown"):
            self.assertEqual(bt.classify(name, ["000056ff-0000-1000-8000-00805f9b34fb"])["kind"], "unknown")

    def test_pnp_preserves_same_name_distinct_addresses(self):
        rows = bt.parse_classic("X|Bluetooth|112233445566\nX|Bluetooth|112233445577")
        self.assertEqual([d["address"] for d in rows], ["11:22:33:44:55:66","11:22:33:44:55:77"])


class RankTest(unittest.TestCase):
    def test_signal_order_independent_of_name(self):
        devs = [
            {"address": "A", "name": "XK-9910", "rssi": -30},
            {"address": "B", "name": "Galaxy Buds2", "rssi": -50},
            {"address": "C", "name": "M88", "rssi": -80},
        ]
        self.assertEqual([d["address"] for d in bt.rank(devs)], ["A", "B", "C"])

    def test_same_kind_sorted_by_rssi_desc(self):
        devs = [
            {"address": "weak", "name": "M88", "rssi": -90},
            {"address": "strong", "name": "M88", "rssi": -40},
        ]
        self.assertEqual([d["address"] for d in bt.rank(devs)], ["strong", "weak"])

    def test_missing_rssi_does_not_crash(self):
        devs = [{"address": "A", "name": "M88"}, {"address": "B", "name": "M88", "rssi": -40}]
        self.assertEqual([d["address"] for d in bt.rank(devs)], ["B", "A"])

    def test_rank_keeps_original_fields(self):
        got = bt.rank([{"address": "A", "name": "M88", "rssi": -40, "service_uuids": ["x"]}])[0]
        self.assertEqual(got["address"], "A")
        self.assertEqual(got["service_uuids"], ["x"])
        self.assertEqual(got["kind"], "unknown")
        self.assertIn("why", got)

    def test_rank_accepts_uuids_key(self):
        got = bt.rank([{"address": "A", "name": "?", "uuids": ["000056ff-0000-1000-8000-00805f9b34fb"]}])[0]
        self.assertEqual(got["kind"], "unknown")


class ParseClassicTest(unittest.TestCase):
    def test_parses_name_pipe_class_lines(self):
        text = "Galaxy Buds2|Audio\nM88|Bluetooth\n"
        names = [d["name"] for d in bt.parse_classic(text)]
        self.assertEqual(names, ["Galaxy Buds2", "M88"])

    def test_skips_enumerators_and_services(self):
        text = (
            "Microsoft Bluetooth 열거자|Bluetooth\n"
            "Bluetooth LE 일반 특성 서비스|Bluetooth\n"
            "Realtek Bluetooth Adapter|Bluetooth\n"
            "Galaxy Buds2|Audio\n"
        )
        self.assertEqual([d["name"] for d in bt.parse_classic("")], [])
        self.assertEqual([d["name"] for d in bt.parse_classic(text)], ["Galaxy Buds2"])

    def test_dedupes_and_ignores_blank_lines(self):
        text = "Galaxy Buds2|Audio\n\n  \nGalaxy Buds2|Audio\n"
        self.assertEqual(len(bt.parse_classic(text)), 1)

    def test_marks_audio_kind(self):
        got = bt.parse_classic("Galaxy Buds2|Audio")[0]
        self.assertEqual(got["kind"], "audio")
        self.assertEqual(got["source"], "windows")

    def test_name_alone_is_not_a_capability(self):
        got = bt.parse_classic("M88|Bluetooth")[0]
        self.assertEqual(got["kind"], "unknown")

    def test_skips_korean_profile_noise(self):
        text = "일반 특성 프로필|Bluetooth\n일반 액세스 프로필|Bluetooth\nK68 BT5.0|Bluetooth\n"
        self.assertEqual([d["name"] for d in bt.parse_classic(text)], ["K68 BT5.0"])

    def test_windows_generic_device_stays_unknown(self):
        win = bt.parse_classic("K68 BT5.0|Bluetooth")
        self.assertEqual(bt.rank(win)[0]["kind"], "unknown")

    def test_rank_keeps_kind_from_windows_source(self):
        devs = [
            {"name": "Galaxy Buds2", "kind": "audio", "source": "windows", "rssi": None},
            {"name": "알수없음", "rssi": -90, "source": "ble"},
        ]
        ranked = bt.rank(devs)
        self.assertEqual(ranked[1]["name"], "Galaxy Buds2")
        self.assertEqual(ranked[1]["kind"], "audio")


class HandlerTest(unittest.TestCase):
    def test_scan_payload_shape(self):
        body = bt.scan_payload([{"address": "A", "name": "M88", "rssi": -40}])
        self.assertTrue(body["ok"])
        self.assertEqual(body["count"], 1)
        self.assertEqual(body["devices"][0]["kind"], "unknown")

    def test_scan_payload_carries_error_instead_of_raising(self):
        body = bt.scan_payload(None, error="bleak 없음")
        self.assertFalse(body["ok"])
        self.assertEqual(body["devices"], [])
        self.assertEqual(body["error"], "bleak 없음")

    def test_merge_puts_windows_devices_after_ble(self):
        ble = [{"address": "A", "name": "M88", "rssi": -40}]
        win = [{"name": "Galaxy Buds2", "kind": "audio", "source": "windows"}]
        merged = bt.merge(ble, win)
        self.assertEqual([d["name"] for d in merged], ["M88", "Galaxy Buds2"])

    def test_merge_keeps_both_transports(self):
        ble = [{"address": "A", "name": "Galaxy Buds2", "rssi": -40}]
        win = [{"name": "Galaxy Buds2", "kind": "audio", "source": "windows"}]
        self.assertEqual(len(bt.merge(ble, win)), 2)


class SessionScanTest(unittest.TestCase):
    """세션 0 서비스에서 돌아도 '왜 0건인지'를 사용자에게 설명할 수 있어야 한다."""

    def test_windows_session_id_reads_env(self):
        old = os.environ.get("SESSIONNAME")
        try:
            os.environ["SESSIONNAME"] = "Services"
            self.assertEqual(bt.windows_session_id(), 0)
            os.environ["SESSIONNAME"] = "Console"
            self.assertIsNone(bt.windows_session_id())
        finally:
            if old is None:
                os.environ.pop("SESSIONNAME", None)
            else:
                os.environ["SESSIONNAME"] = old

    def test_windows_session_id_parses_numeric(self):
        old = os.environ.get("SESSIONNAME")
        try:
            os.environ["SESSIONNAME"] = "RDP-Tcp#3"
            self.assertIsNone(bt.windows_session_id())
            os.environ["SESSIONNAME"] = "1"
            self.assertEqual(bt.windows_session_id(), 1)
        finally:
            if old is None:
                os.environ.pop("SESSIONNAME", None)
            else:
                os.environ["SESSIONNAME"] = old

    def test_scan_hint_is_none_when_devices_found(self):
        self.assertIsNone(bt.scan_hint([{"name": "K68 BT5.0"}], session=1, ble_ok=True))

    def test_scan_hint_explains_session_zero(self):
        hint = bt.scan_hint([], session=0, ble_ok=True)
        self.assertIn("세션", hint)
        self.assertIn("DevicePairingWizard", hint)

    def test_scan_hint_mentions_wizard_when_zero_but_session_ok(self):
        hint = bt.scan_hint([], session=1, ble_ok=True)
        self.assertIn("DevicePairingWizard", hint)

    def test_scan_payload_carries_hint(self):
        body = bt.scan_payload([], error=None, hint="힌트")
        self.assertEqual(body["hint"], "힌트")

    def test_pairing_command_targets_system32(self):
        cmd = bt.pairing_command()
        self.assertTrue(cmd.lower().endswith("devicepairingwizard.exe"))


class NameResolveTest(unittest.TestCase):
    """신호는 잡혔는데 광고에 이름이 없을 때의 이름 해석 규칙."""

    def test_address_to_int(self):
        self.assertEqual(bt.address_to_int("E8:DF:24:AB:A1:01"), 0xE8DF24ABA101)
        self.assertEqual(bt.address_to_int("e8-df-24-ab-a1-01"), 0xE8DF24ABA101)

    def test_registry_key_is_address_without_colons(self):
        self.assertEqual(bt.registry_key("E8:DF:24:AB:A1:01"), "E8DF24ABA101")

    def test_placeholder_name_is_not_a_real_name(self):
        # winrt 은 이름이 없으면 'Bluetooth <mac>' 을 돌려준다.
        self.assertFalse(bt.is_real_name("Bluetooth e8:df:24:ab:a1:01", "E8:DF:24:AB:A1:01"))
        self.assertFalse(bt.is_real_name("", "E8:DF:24:AB:A1:01"))
        self.assertFalse(bt.is_real_name(None, "E8:DF:24:AB:A1:01"))
        self.assertTrue(bt.is_real_name("K68 BT5.0", "E8:DF:24:AB:A1:01"))
        self.assertTrue(bt.is_real_name("YYK-Q16", ""))

    def test_guess_kind_from_service_uuids_when_name_missing(self):
        # 0x1812 = HID, 0x180F = Battery
        kind = bt.guess_kind_from_uuids(["00001812-0000-1000-8000-00805f9b34fb"])
        self.assertEqual(kind, "hid")
        self.assertEqual(bt.guess_kind_from_uuids(["0000180f-0000-1000-8000-00805f9b34fb"]), "unknown")
        self.assertEqual(bt.guess_kind_from_uuids(["0000180a-0000-1000-8000-00805f9b34fb"]), "unknown")
        self.assertEqual(
            bt.guess_kind_from_uuids([
                "00001812-0000-1000-8000-00805f9b34fb",
                "0000180f-0000-1000-8000-00805f9b34fb",
            ]),
            "hid",
        )

    def test_classify_uses_uuid_hint_when_name_is_missing(self):
        c = bt.classify("", ["00001812-0000-1000-8000-00805f9b34fb"])
        self.assertEqual(c["kind"], "hid")
        self.assertEqual(c["score"], 40)

    def test_unnamed_device_is_kept_with_address_label(self):
        out = bt.resolve_names([
            {"address": "E8:DF:24:AB:A1:01", "name": "", "rssi": -62,
             "service_uuids": ["00001812-0000-1000-8000-00805f9b34fb"], "source": "ble"},
        ], lookup=lambda addr: None)
        self.assertEqual(len(out), 1)
        self.assertEqual(out[0]["address"], "E8:DF:24:AB:A1:01")
        self.assertTrue(out[0]["name"])          # 표시용 이름이 채워져야 한다
        self.assertIn("A101", out[0]["name"])
        self.assertFalse(out[0]["named"])

    def test_resolve_names_fills_name_from_lookup(self):
        out = bt.resolve_names(
            [{"address": "E8:DF:24:AB:A1:01", "name": "", "source": "ble"}],
            lookup=lambda addr: "YYK-Q16",
        )
        self.assertEqual(out[0]["name"], "YYK-Q16")
        self.assertTrue(out[0]["named"])

    def test_resolve_names_ignores_placeholder_from_lookup(self):
        out = bt.resolve_names(
            [{"address": "E8:DF:24:AB:A1:01", "name": "", "source": "ble"}],
            lookup=lambda addr: "Bluetooth e8:df:24:ab:a1:01",
        )
        self.assertFalse(out[0]["named"])

    def test_resolve_names_does_not_touch_named_devices(self):
        out = bt.resolve_names(
            [{"address": "AA:BB:CC:DD:EE:FF", "name": "K68 BT5.0", "source": "ble"}],
            lookup=lambda addr: "바뀌면 안 됨",
        )
        self.assertEqual(out[0]["name"], "K68 BT5.0")
        self.assertTrue(out[0]["named"])


class AepRetryTest(unittest.TestCase):
    """AEP 가 0건일 때 재시도하고, aep_rows 가 속성 박싱을 풀어 주는지."""

    def test_retry_constants_are_sane(self):
        self.assertGreaterEqual(bt.AEP_RETRIES, 2)
        self.assertGreater(bt.AEP_RETRY_DELAY_SEC, 0)
        self.assertLessEqual(bt.AEP_RETRY_DELAY_SEC, 3)

    def test_aep_rows_unwraps_properties(self):
        class FakeInfo:
            name = "HTC NE35"
            pairing = None

            def __init__(self):
                self.properties = {
                    "System.Devices.Aep.DeviceAddress": "e0:83:03:06:2d:bc",
                    "System.Devices.Aep.SignalStrength": -46,
                    "System.Devices.Aep.Bluetooth.Cod.Major": 4,
                    "System.Devices.Aep.IsPresent": True,
                }

        rows = bt.aep_rows([FakeInfo()])
        self.assertEqual(len(rows), 1)
        self.assertEqual(rows[0]["address"], "e0:83:03:06:2d:bc")
        self.assertEqual(rows[0]["cod_major"], 4)
        self.assertEqual(rows[0]["rssi"], -46)

    def test_aep_rows_skips_broken_entries(self):
        class Broken:
            @property
            def name(self):
                raise RuntimeError("boom")

        self.assertEqual(bt.aep_rows([Broken()]), [])
        self.assertEqual(bt.aep_rows(None), [])

    def test_aep_rows_cod_audio_becomes_audio_kind(self):
        out = bt.parse_aep([
            {"name": "HTC NE35", "address": "e0:83:03:06:2d:bc", "present": True, "cod_major": 4},
        ])
        self.assertEqual(out[0]["kind"], "audio")


class AepScanTest(unittest.TestCase):
    """WinRT AEP 열거 결과를 기기 목록으로 바꾸는 규칙."""

    def test_parse_aep_keeps_unnamed_with_address(self):
        # winrt 는 속성을 system.Object 로 준다. 주소를 문자열로 바꿔야 한다.
        out = bt.parse_aep([
            {"name": "HTC NE35", "address": 0xEC64D379A225, "present": True, "paired": False},
        ])
        self.assertEqual(len(out), 1)
        self.assertEqual(out[0]["name"], "HTC NE35")
        self.assertEqual(out[0]["address"], "ec:64:d3:79:a2:25")
        self.assertEqual(out[0]["source"], "aep")
        self.assertFalse(out[0]["paired"])

    def test_parse_aep_keeps_named_devices(self):
        out = bt.parse_aep([
            {"name": "Microsoft Bluetooth 열거자", "address": 1, "present": True},
            {"name": "HTC NE35", "address": 2, "present": True},
        ])
        self.assertEqual([d["name"] for d in out], ["Microsoft Bluetooth 열거자", "HTC NE35"])

    def test_parse_aep_skips_absent(self):
        out = bt.parse_aep([{"name": "HTC NE35", "address": 3, "present": False}])
        self.assertEqual(out, [])

    def test_parse_aep_marks_paired(self):
        out = bt.parse_aep([{"name": "K68 BT5.0", "address": 4, "present": True, "paired": True}])
        self.assertTrue(out[0]["paired"])

    def test_parse_aep_keeps_unnamed_when_address_known(self):
        # 이름이 없어도 주소가 있으면 버리지 않는다(신호를 먼저 모으는 원칙).
        out = bt.parse_aep([{"name": "", "address": "e0:83:03:06:2d:bc", "present": True}])
        self.assertEqual(len(out), 1)
        self.assertEqual(out[0]["address"], "e0:83:03:06:2d:bc")

    def test_parse_aep_uses_cod_major_for_audio(self):
        # 실측: HTC NE35 는 Cod.Major=4(Audio/Video)로 온다.
        out = bt.parse_aep([
            {"name": "HTC NE35", "address": "e0:83:03:06:2d:bc", "present": True,
             "cod_major": 4, "rssi": -46},
        ])
        self.assertEqual(out[0]["kind"], "audio")
        self.assertEqual(out[0]["rssi"], -46)

    def test_int_to_mac(self):
        self.assertEqual(bt.int_to_mac(0xEC64D379A225), "ec:64:d3:79:a2:25")
        self.assertEqual(bt.int_to_mac("E0:83:03:06:2D:BC"), "e0:83:03:06:2d:bc")
        self.assertEqual(bt.int_to_mac("e0830306 2dbc".replace(" ", "")), "e0:83:03:06:2d:bc")
        self.assertEqual(bt.int_to_mac(0), "")
        self.assertEqual(bt.int_to_mac(None), "")

    def test_kind_from_cod(self):
        self.assertEqual(bt.kind_from_cod(4), "audio")
        self.assertEqual(bt.kind_from_cod(7), "wearable")
        self.assertEqual(bt.kind_from_cod(5), "hid")
        self.assertEqual(bt.kind_from_cod(1), "unknown")
        self.assertEqual(bt.kind_from_cod(None), "unknown")

    def test_unwrap_passes_plain_values(self):
        self.assertEqual(bt.unwrap("abc"), "abc")
        self.assertEqual(bt.unwrap(7), 7)
        self.assertIsNone(bt.unwrap(None))

    def test_rank_keeps_aep_cod_kind(self):
        # AEP 는 Cod 로 audio 라고 판정했다. rank 가 이름만 보고 unknown 으로 덮으면 안 된다.
        out = bt.rank([
            {"name": "HTC NE35", "kind": "audio", "source": "aep", "cod_major": 4, "rssi": -32},
        ])
        self.assertEqual(out[0]["kind"], "audio")

    def test_radio_state_text(self):
        # 실측 확인: Wi-Fi state=2=Off, Bluetooth state=1=On
        self.assertEqual(bt.radio_state_text(1), "On")
        self.assertEqual(bt.radio_state_text(2), "Off")
        self.assertEqual(bt.radio_state_text(3), "Disabled")
        self.assertEqual(bt.radio_state_text(0), "Unknown")
        self.assertEqual(bt.radio_state_text(None), "Unknown")

    def test_rank_tolerates_non_numeric_rssi(self):
        # winrt 은 속성을 system.Object 로 준다. 숫자로 못 바꾸면 None 으로 본다.
        class Obj:
            def __int__(self):
                raise TypeError("no")

        out = bt.rank([
            {"name": "A", "rssi": Obj(), "kind": "unknown"},
            {"name": "B", "rssi": -40, "kind": "unknown"},
        ])
        self.assertEqual([d["name"] for d in out], ["B", "A"])

    def test_to_number(self):
        self.assertEqual(bt.to_number(-40), -40)
        self.assertEqual(bt.to_number("-40"), -40)
        self.assertIsNone(bt.to_number(None))
        self.assertIsNone(bt.to_number("abc"))


class StaticServeTest(unittest.TestCase):
    def test_serves_only_allowlisted_files(self):
        self.assertEqual(bt.static_target("/dashboard.html"), "dashboard.html")
        self.assertEqual(bt.static_target("/"), "dashboard.html")
        self.assertIsNone(bt.static_target("/bt_bridge.py"))
        self.assertIsNone(bt.static_target("/../secret.txt"))

    def test_content_type_map(self):
        self.assertIn("text/html", bt.content_type("dashboard.html"))
        self.assertIn("javascript", bt.content_type("dashboard.js"))
        self.assertIn("css", bt.content_type("dashboard.css"))

    def test_glasses_scan_js_is_served(self):
        self.assertEqual(bt.static_target("/glasses-scan.js"), "glasses-scan.js")

    def test_bt_probe_is_not_served(self):
        # 진단 스크립트는 정적 서빙 대상이 아니다
        self.assertIsNone(bt.static_target("/bt_probe.py"))


if __name__ == "__main__":
    unittest.main(verbosity=2)
