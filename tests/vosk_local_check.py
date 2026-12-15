"""앱과 같은 한국어 모델로 시험 음성을 인식해, 로컬 판정이 실제로 되는지 확인한다."""
import json
import sys
import wave

from vosk import KaldiRecognizer, Model, SetLogLevel

SetLogLevel(-1)

MODEL_DIR = r"F:\test\swmodel\vosk-model-small-ko-0.22"
STOP_WORDS = ("중지", "정지", "멈춰", "멈춤", "취소", "중단", "스톱", "stop")


def stop_match(text: str) -> bool:
    t = "".join(ch for ch in text.lower() if not ch.isspace() and ch not in ",.!?~'\"")
    if not t:
        return False
    if any(word in t for word in STOP_WORDS):
        return True
    return t.endswith("그만") or t.endswith("그만해") or t.endswith("그만해줘") or (
        t.startswith("그만") and (len(t) <= 4 or t == "그만좀해")
    )


def transcribe(model: Model, path: str) -> str:
    with wave.open(path, "rb") as src:
        assert src.getnchannels() == 1, "mono only"
        rec = KaldiRecognizer(model, src.getframerate())
        rec.SetWords(False)
        while True:
            chunk = src.readframes(4000)
            if not chunk:
                break
            rec.AcceptWaveform(chunk)
        return json.loads(rec.FinalResult()).get("text", "").strip()


def main() -> int:
    model = Model(MODEL_DIR)
    cases = [
        ("mama.wav", "마마야"),
        ("youtube.wav", "유튜브 열어"),
        ("time.wav", "몇 시야"),
        ("stop.wav", "라이브 중지"),
    ]
    failed = 0
    for name, expected in cases:
        text = transcribe(model, rf"F:\test\myai\newchat\data\tmp\{name}")
        expect_stop = "중지" in expected or "멈춰" in expected
        got_stop = stop_match(text)
        ok = got_stop == expect_stop
        failed += 0 if ok else 1
        print(f"{'OK ' if ok else 'FAIL'} {name}: 들림={text!r} 기대={expected!r} 중지판정={got_stop}")
    print("실패", failed)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
