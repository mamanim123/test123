"""중지어 후보를 실제 음성으로 문법 인식시켜, 앱에 넣을 문법을 확정한다."""
import json
import os
import wave

from vosk import KaldiRecognizer, Model, SetLogLevel

SetLogLevel(-1)
MODEL_DIR = r"F:\test\swmodel\vosk-model-small-ko-0.22"
TMP = r"F:\test\myai\newchat\data\tmp"

GRAMMARS = {
    "A_현재": '["중지", "중지해", "중지해줘", "라이브 중지", "라이브중지", "정지", "멈춰", "멈춰줘", "라이브 멈춰", "라이브멈춰", "그만", "그만해", "취소", "중단", "스톱"]',
    "B_단어만": '["중지", "정지", "멈춰", "그만", "취소", "중단", "스톱"]',
    "C_라이브포함": '["라이브 중지", "라이브 정지", "라이브 그만", "라이브 취소", "라이브 종료", "중지", "정지", "멈춰", "그만", "취소"]',
    "D_넓게": '["중지", "정지", "멈춰", "그만", "취소", "중단", "스톱", "라이브", "종료", "끝", "꺼"]',
}


def run(model, path, grammar):
    with wave.open(path, "rb") as src:
        rec = KaldiRecognizer(model, src.getframerate(), grammar)
        while True:
            chunk = src.readframes(4000)
            if not chunk:
                break
            rec.AcceptWaveform(chunk)
        return json.loads(rec.FinalResult()).get("text", "").strip()


def main():
    model = Model(MODEL_DIR)
    for name in ("stop.wav", "mama.wav", "time.wav"):
        path = os.path.join(TMP, name)
        print(f"--- {name} ---")
        for label, grammar in GRAMMARS.items():
            print(f"  {label}: {run(model, path, grammar)!r}")


if __name__ == "__main__":
    main()
