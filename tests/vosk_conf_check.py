"""중지어 오탐을 줄이는 두 가지 방법을 실제 음성으로 비교한다.

1) 문법 제한 + 짧은 발화(단어 수) 조건
2) 문법 제한 없이 신뢰도(conf) 조건
"""
import json
import os
import wave

from vosk import KaldiRecognizer, Model, SetLogLevel

SetLogLevel(-1)
MODEL_DIR = r"F:\test\swmodel\vosk-model-small-ko-0.22"
TMP = r"F:\test\myai\newchat\data\tmp"

STOP = '["중지", "정지", "멈춰", "그만", "취소", "중단", "스톱", "라이브 중지", "라이브 정지", "라이브 취소", "라이브 그만"]'


def run(model, path, grammar):
    with wave.open(path, "rb") as src:
        rec = KaldiRecognizer(model, src.getframerate(), grammar)
        rec.SetWords(True)
        while True:
            chunk = src.readframes(4000)
            if not chunk:
                break
            rec.AcceptWaveform(chunk)
        return json.loads(rec.FinalResult())


def main():
    model = Model(MODEL_DIR)
    for name in ("stop.wav", "mama.wav", "time.wav", "youtube.wav"):
        path = os.path.join(TMP, name)
        r = run(model, path, STOP)
        words = r.get("result", [])
        conf = min((w.get("conf", 0) for w in words), default=0)
        avg = sum(w.get("conf", 0) for w in words) / len(words) if words else 0
        print(f"{name}: text={r.get('text','')!r} 단어수={len(words)} 최소conf={conf:.2f} 평균conf={avg:.2f}")


if __name__ == "__main__":
    main()
