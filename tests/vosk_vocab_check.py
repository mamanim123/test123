"""모델 어휘에 실제로 있는지 확인해, 문법에 넣을 단어만 골라낸다."""
import json
import sys

from vosk import Model, SetLogLevel

SetLogLevel(-1)
MODEL_DIR = r"F:\test\swmodel\vosk-model-small-ko-0.22"

CANDIDATES = [
    "마마", "마마야", "마마아", "엄마야", "마마님",
    "중지", "중지해", "정지", "멈춰", "멈춰요", "그만", "그만해", "취소", "중단", "스톱",
    "라이브", "라이브 중지", "라이브 정지", "라이브 그만", "라이브 취소", "라이브 종료",
    "종료", "종료해", "끝", "끝내", "꺼", "꺼줘", "멈춰라", "그쳐",
    "유튜브", "열어", "켜", "켜줘", "실행해", "몇", "시", "야", "시간", "날짜", "요일",
]


def main() -> int:
    model = Model(MODEL_DIR)
    words = set()
    path = model._model.get_word_list() if hasattr(model, "_model") else None
    print("has_word_list:", path is not None)
    present, missing = [], []
    for word in CANDIDATES:
        if path is not None and word in path:
            present.append(word)
        else:
            missing.append(word)
    print("있음:", ", ".join(present))
    print("없음:", ", ".join(missing))
    return 0


if __name__ == "__main__":
    sys.exit(main())
