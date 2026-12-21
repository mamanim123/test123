"""루트에서 실행한다. 테스트용 WAV만 로컬에서 처리하고 외부로 전송하지 않는다."""
import json
import os
import subprocess
import sys
import wave
from pathlib import Path

sys.path.insert(0, "build/voice")
import vosk

samples = Path(sys.argv[1] if len(sys.argv) > 1 else "build/wake-samples")
out = Path("build/wake-classes")
out.mkdir(parents=True, exist_ok=True)
bin_dir = Path(os.environ["JAVA_HOME"]) / "bin" if "JAVA_HOME" in os.environ else Path()
subprocess.run([str(bin_dir / "javac"), "-encoding", "UTF-8", "-d", str(out),
                "glasses-android/app/src/main/java/app/glasses/voice/StopWord.java",
                "tests/WakeReplay.java"], check=True)
java = [str(bin_dir / "java"), "-Dfile.encoding=UTF-8", "-cp", str(out), "app.glasses.voice.WakeReplay"]
grammar = subprocess.check_output(java).decode("utf-8")
vosk.SetLogLevel(-1)
model = vosk.Model("vosk-model-small-ko-0.22")
rows = []
for phrase in range(18):
    for rate in (-2, 0, 2, 4):
        with wave.open(str(samples / f"{rate}.{phrase}.wav")) as wav:
            assert (wav.getframerate(), wav.getsampwidth(), wav.getnchannels()) == (16000, 2, 1)
            audio = bytes(6400) + wav.readframes(wav.getnframes()) + bytes(40000)
        rec = vosk.KaldiRecognizer(model, 16000, grammar)
        rec.SetWords(True)
        words = []
        for offset in range(0, len(audio), 1280):
            if rec.AcceptWaveform(audio[offset:offset + 1280]):
                words = json.loads(rec.Result()).get("result", [])
                if words:
                    break
        raw = " ".join(word["word"] for word in words)
        if raw.startswith("아니 마마 야"):
            words = words[1:]
        scores = []
        prefix = ""
        for word in words:
            prefix += word["word"]
            scores.append(word["conf"])
            if len(prefix) >= 2:
                break
        if not prefix.startswith(("마마", "비서")):
            scores = [0]
        rows.append(f"{phrase}\t{raw}\t{sum(scores)/len(scores)}\t{max(scores)}")
subprocess.run(java + ["score"], input=("\n".join(rows) + "\n").encode(), check=True)
