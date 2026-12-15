"""중지어 오탐을 줄이는 최종 후보를 비교한다.

핵심 아이디어: 문법에 '중지어 + 실제 자주 쓰는 명령어'를 함께 넣는다.
그러면 "몇 시야"가 '취소'로, "마마야"가 '그만'으로 튀는 현상이 줄어든다.
"""
import json
import os
import wave

from vosk import KaldiRecognizer, Model, SetLogLevel

SetLogLevel(-1)
MODEL_DIR = r"F:\test\swmodel\vosk-model-small-ko-0.22"
TMP = r"F:\test\myai\newchat\data\tmp"

STOP_ONLY = '["중지", "정지", "멈춰", "그만", "취소", "중단", "스톱", "라이브 중지", "라이브 정지", "라이브 취소", "라이브 그만"]'

STOP_PLUS_CMDS = (
    '["중지", "정지", "멈춰", "그만", "취소", "중단", "스톱",'
    ' "라이브 중지", "라이브 정지", "라이브 취소", "라이브 그만",'
    ' "유튜브", "유튜브 열어", "열어", "켜", "켜줘", "실행해",'
    ' "몇 시", "몇 시야", "시간", "날짜", "요일", "마마야"]'
)

FILES = ("stop.wav", "mama.wav", "time.wav", "youtube.wav")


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
    for label, grammar in (("중지어만", STOP_ONLY), ("중지어+명령어", STOP_PLUS_CMDS)):
        print(f"--- {label} ---")
        for name in FILES:
            print(f"  {name}: {run(model, os.path.join(TMP, name), grammar)!r}")


if __name__ == "__main__":
    main()
