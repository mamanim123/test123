"""앱에 넣은 문법 그대로 시험 음성을 인식해, 기대한 결과가 나오는지 검증한다."""
import json
import os
import sys
import wave

from vosk import KaldiRecognizer, Model, SetLogLevel

SetLogLevel(-1)
MODEL_DIR = r"F:\test\swmodel\vosk-model-small-ko-0.22"
TMP = r"F:\test\myai\newchat\data\tmp"


def grammar(name="마마"):
    words = [name, f"{name}야", f"{name}아", "중지", "정지", "멈춰", "그만", "취소", "중단", "스톱",
             "라이브 중지", "라이브 정지", "라이브 취소", "라이브 그만",
             "유튜브", "유튜브 열어", "열어", "켜", "켜줘", "실행해",
             "몇 시", "몇 시야", "시간", "날짜", "요일"]
    return json.dumps(words, ensure_ascii=False)


STOP = ("중지", "정지", "멈춰", "멈춤", "취소", "중단", "스톱")


def stop_match(text):
    t = "".join(ch for ch in text.lower() if not ch.isspace() and ch not in ",.!?~'\"")
    if not t:
        return False
    if any(w in t for w in STOP):
        return True
    return t.endswith("그만") or t.endswith("그만해") or t.endswith("그만해줘")


def run(model, path):
    with wave.open(path, "rb") as src:
        rec = KaldiRecognizer(model, src.getframerate(), grammar())
        while True:
            chunk = src.readframes(4000)
            if not chunk:
                break
            rec.AcceptWaveform(chunk)
        return json.loads(rec.FinalResult()).get("text", "").strip()


def main():
    model = Model(MODEL_DIR)
    cases = [
        ("mama.wav", "마마야", False),
        ("youtube.wav", "유튜브 열어", False),
        ("time.wav", "몇 시야", False),
        ("stop.wav", "라이브 중지", True),
    ]
    failed = 0
    for name, expected, expect_stop in cases:
        text = run(model, os.path.join(TMP, name))
        got_stop = stop_match(text)
        ok = got_stop == expect_stop and (expected in text or text in expected)
        failed += 0 if ok else 1
        print(f"{'OK  ' if ok else 'FAIL'} {name}: 들림={text!r} 기대={expected!r} 중지={got_stop}")
    print("실패", failed)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
