"""기기 식별 근거와 기능의 실기 근거는 별도로 관리한다."""
import json
import re
from pathlib import Path
from uuid import UUID

ROOT = Path(__file__).resolve().parent / "devices"
FEATURES = ("audio", "battery", "photo", "button", "video")
ADS = {}


def uuid_key(value):
    s = str(value).lower()
    if len(s) in (4, 8):
        s = s.zfill(8) + "-0000-1000-8000-00805f9b34fb"
    return str(UUID(s))


def valid(p):
    if not isinstance(p, dict) or not isinstance(p.get("id"), str) or not re.fullmatch("[a-z0-9-]{1,64}", p["id"]):
        return False
    m, f, e = (p.get(k) for k in ("match", "features", "evidence"))
    if not all(isinstance(x, dict) for x in (m, f, e)) or set(f) != set(FEATURES):
        return False
    if not isinstance(p.get("label"), str) or not p["label"].strip() or not isinstance(p.get("note"), str):
        return False
    if p.get("adapter") not in ("standard", "mock") or set(m) != {"serviceUuids","manufacturerId","namePattern"}:
        return False
    mid = m["manufacturerId"]
    if mid is not None and (type(mid) is not int or not 0 <= mid <= 65535):
        return False
    if not isinstance(m["serviceUuids"], list) or not isinstance(m["namePattern"], str):
        return False
    try:
        for u in m["serviceUuids"]:
            if not isinstance(u, str) or not uuid_key(u):
                return False
        re.compile(m["namePattern"])
    except (ValueError, re.error, OverflowError):
        return False
    return all(v in ("unknown", "unsupported", "confirmed") and
               (v != "confirmed" or isinstance(e.get(k), str) and e[k].strip()) for k, v in f.items())


def load():
    rows = {}
    for folder in (ROOT, ROOT / "user"):
        if folder.is_symlink():
            continue
        for path in sorted(folder.glob("*.json")):
            if path.is_symlink():
                continue
            try:
                p = json.loads(path.read_text(encoding="utf-8"))
                if valid(p) and path.stem == p["id"]:
                    rows[p["id"]] = p
            except (OSError, ValueError):
                continue
    return list(rows.values())


def save(p):
    if not valid(p) or p["adapter"] != "standard" or set(p) != {"id","label","adapter","match","features","evidence","note"}:
        raise ValueError("잘못된 프로필")
    if p["match"]["namePattern"] or any(v != "unknown" for v in p["features"].values()):
        raise ValueError("초안은 기능 미확인 상태로 저장하세요.")
    folder = ROOT / "user"
    if ROOT.is_symlink() or folder.is_symlink() or folder.resolve() != ROOT.resolve() / "user":
        raise ValueError("저장 경로 오류")
    folder.mkdir(exist_ok=True)
    if (ROOT / (p["id"] + ".json")).exists():
        raise FileExistsError()
    with (folder / (p["id"] + ".json")).open("x", encoding="utf-8") as out:
        json.dump(p, out, ensure_ascii=False, indent=2)


def identify(ad, rows):
    uuids = {uuid_key(u) for u in ad.get("serviceUuids", [])}
    for key, test in (
        ("serviceUuids", lambda m: any(uuid_key(u) in uuids for u in m["serviceUuids"])),
        ("manufacturerId", lambda m: m["manufacturerId"] in ad.get("manufacturerIds", [])),
        ("namePattern", lambda m: m["namePattern"] and re.search(m["namePattern"], ad.get("name",""), re.I))
    ):
        for p in rows:
            if p["adapter"] == "standard" and test(p["match"]):
                return {"id": p["id"], "label": p["label"], "basis": key, "adapter":"standard"}
    return {"id": None, "label":"미등록 기기", "basis": None, "adapter":"standard"}
