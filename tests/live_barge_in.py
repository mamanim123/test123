"""Gemini Live 끼어들기(barge-in) 재현 시험.

- 앱 Realtime.java 와 같은 프레임(3200B = 0.1초, 16kHz 모노 PCM16)을 0.1초 간격으로 보낸다.
- 먼저 긴 답변을 요청하고, 답변 오디오가 나오는 중간에 음성 파일을 흘려 끊김(interrupted)을 확인한다.
- 키: 브리지에 저장된 Gemini 키를 그대로 읽는다(파일에 기록하지 않는다).
- 실행: py -3.12 tests/live_barge_in.py [wav경로]
"""
import asyncio
import base64
import json
import sys
import wave

import websockets

sys.path.insert(0, ".")
import bt_bridge as bridge  # noqa: E402

URL = ("wss://generativelanguage.googleapis.com/ws/"
       "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent")
MODEL = "models/gemini-4-live"
DEFAULT_WAV = ("reference/Alternative-HeyCyan-App-and-SDK-main/android/CyanBridge/app/"
               "src/androidTest/assets/audio/translator_fr_en_8s.wav")

SYSTEM = ("한국어로 답하세요. 사용자가 질문하면 아주 길고 자세하게, 최소 열 문장으로 설명하세요. "
          "사용자가 말을 걸어오면 하던 말을 즉시 멈추고 새 말에 답하세요.")
QUESTION = "우주가 어떻게 시작됐는지 아주 길게 설명해줘."


def setup_message(app_vad=False):
    setup = {
        "model": MODEL,
        "generationConfig": {"responseModalities": ["AUDIO"]},
        "inputAudioTranscription": {},
        "outputAudioTranscription": {},
        "systemInstruction": {"parts": [{"text": SYSTEM}]},
    }
    if app_vad:
        # Realtime.java 와 같은 VAD 설정 (setup 비교용)
        setup["realtimeInputConfig"] = {
            "automaticActivityDetection": {
                "disabled": False,
                "startOfSpeechSensitivity": "START_SENSITIVITY_HIGH",
                "endOfSpeechSensitivity": "END_SENSITIVITY_LOW",
                "prefixPaddingMs": 40,
                "silenceDurationMs": 500,
            },
            "activityHandling": "START_OF_ACTIVITY_INTERRUPTS",
            "turnCoverage": "TURN_INCLUDES_AUDIO_ACTIVITY_AND_ALL_VIDEO",
        }
    return {"setup": setup}


async def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    app_vad = "--app-vad" in sys.argv
    path = args[0] if args else DEFAULT_WAV
    key = bridge._read_credential("gemini").get("key")
    assert key, "저장된 Gemini 키가 없습니다"
    with wave.open(path) as w:
        assert w.getnchannels() == 1 and w.getsampwidth() == 2 and w.getframerate() == 16000
        pcm = w.readframes(w.getnframes())
    print(f"끼어들기 음성 {path} · {len(pcm)/32000:.1f}초")

    events = {"voiceActivity": [], "interrupted": 0, "audio": 0, "turnComplete": 0,
              "inputTranscription": []}
    state = {"speaking": False, "injected": False}

    async with websockets.connect(URL + "?key=" + key, max_size=16 * 1024 * 1024) as ws:
        await ws.send(json.dumps(setup_message(app_vad)))
        print("setup 모드:", "앱 VAD 설정 포함" if app_vad else "기본(테스트 원본)")
        raw = await asyncio.wait_for(ws.recv(), 20)
        raw = raw.decode("utf-8", "replace") if isinstance(raw, bytes) else raw
        assert "setupComplete" in raw, raw[:200]
        print("세션 준비 완료")
        await ws.send(json.dumps({"realtimeInput": {"text": QUESTION}}))

        async def reader():
            while True:
                try:
                    msg = await asyncio.wait_for(ws.recv(), 25)
                except asyncio.TimeoutError:
                    return
                text = msg.decode("utf-8", "replace") if isinstance(msg, bytes) else msg
                m = json.loads(text)
                va = m.get("voiceActivity")
                if va:
                    events["voiceActivity"].append(va.get("type"))
                    print("  voiceActivity:", va.get("type"), va.get("audioOffset"))
                c = m.get("serverContent") or {}
                if c.get("interrupted"):
                    events["interrupted"] += 1
                    print("  >>> interrupted 수신")
                t = (c.get("inputTranscription") or {}).get("text")
                if t:
                    events["inputTranscription"].append(t)
                    print("  사용자 전사:", t[:60])
                if c.get("turnComplete"):
                    events["turnComplete"] += 1
                    print("  · 턴 완료")
                for p in (c.get("modelTurn") or {}).get("parts", []):
                    d = (p.get("inlineData") or {}).get("data")
                    if d:
                        events["audio"] += len(base64.b64decode(d))
                        if not state["speaking"]:
                            state["speaking"] = True
                            print("  답변 오디오 시작")
                        state["speaking"] = True

        task = asyncio.create_task(reader())

        # 답변 오디오가 나오기 시작하면 그 중간에 음성을 흘려 끼어든다.
        for _ in range(200):
            if state["speaking"]:
                break
            await asyncio.sleep(0.1)
        assert state["speaking"], "답변 오디오가 시작되지 않았습니다"
        await asyncio.sleep(1.0)
        print("  ↳ 답변 도중 끼어들기 음성 전송 시작")
        for i in range(0, len(pcm), 3200):
            await ws.send(json.dumps({"realtimeInput": {"audio": {
                "mimeType": "audio/pcm;rate=16000",
                "data": base64.b64encode(pcm[i:i + 3200]).decode()}}}))
            await asyncio.sleep(0.1)
        state["injected"] = True
        print("  ↳ 끼어들기 음성 전송 끝 · 결과 대기")
        await asyncio.wait_for(task, 40)

    print("voiceActivity:", events["voiceActivity"] or "없음")
    print("interrupted 수신:", events["interrupted"])
    print("사용자 전사:", "".join(events["inputTranscription"])[:120] or "없음")
    print("답변 오디오 바이트:", events["audio"], "· 턴 완료:", events["turnComplete"])
    assert events["interrupted"] > 0, "끼어들기(interrupted)가 오지 않았습니다"
    print("LIVE_BARGE_IN OK")


asyncio.run(main())
