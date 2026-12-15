"""같은 음성을 문법 제한 인식기로도 돌려, 호출어·중지어가 실제로 잡히는지 비교한다."""
import json
import wave

from vosk import KaldiRecognizer, Model, SetLogLevel

SetLogLevel(-1)
MODEL_DIR = r"F:\test\swmodel\vosk-model-small-ko-0.22"
TMP = r"F:\test\myai\newchat\data\tmp"

GRAMMARS = {
    "wake": '["마마", "마마야", "마마아", "엄마야"]',
    "stop": '["중지", "중지해", "중지해줘", "라이브 중지", "라이브중지", "정지", "멈춰", "멈춰줘", "라이브 멈춰", "라이브멈춰", "그만", "그만해", "취소", "중단", "스톱"]',
}


def run(model, path, grammar=None):
    with wave.open(path, "rb") as src:
        rec = KaldiRecognizer(model, src.getframerate(), grammar) if grammar else KaldiRecognizer(model, src.getframerate())
        while True:
            chunk = src.readframes(4000)
            if not chunk:
                break
            rec.AcceptWaveform(chunk)
        return json.loads(rec.FinalResult()).get("text", "").strip()


def main():
    model = Model(MODEL_DIR)
    for name in ("mama.wav", "stop.wav", "youtube.wav", "time.wav"):
        path = rf"{TMP}\{name}"
        free = run(model, path)
        wake = run(model, path, GRAMMARS["wake"])
        stop = run(model, path, GRAMMARS["stop"])
        print(f"{name}\n  자유문법={free!r}\n  호출문법={wake!r}\n  중지문법={stop!r}")


if __name__ == "__main__":
    main()
