"""사진 글자 읽기(OCR) 모델을 만드는 곳.

Docker 빌드 때 이 파일만 먼저 복사해 모델을 받는다. 그래서 우리 코드의 다른 파일을 import하지 않는다.
"""

import importlib.util
import os
import threading

# PaddleOCR과 pdfium은 동시에 쓰면 안 된다. 쓰는 쪽이 이 자물쇠를 잡는다.
LOCK = threading.Lock()
_engine = None


def is_enabled() -> bool:
    # Dockerfile도 "true"일 때만 도구를 설치하므로 같은 값만 켠 것으로 본다.
    return os.environ.get("OCR_ENABLED", "") == "true"


def check_installed() -> None:
    """켰는데 도구가 없으면 RuntimeError. 그대로 켜지면 사진 결과지가 모두 읽기에 실패한다."""
    if not is_enabled():
        return
    if any(importlib.util.find_spec(n) is None for n in ("paddleocr", "onnxruntime")):
        raise RuntimeError(
            "OCR_ENABLED=true인데 사진 읽기 도구가 없습니다. "
            "docker compose up -d --build 로 다시 만들어 주세요."
        )


def get_engine():
    """모델을 처음 부를 때 한 번만 만든다. LOCK을 잡은 상태에서 부른다."""
    global _engine
    if _engine is None:
        # 도구를 설치하지 않은 CI와 배포 서버에서도 서버가 켜지도록 여기서 import한다.
        from paddleocr import PaddleOCR

        _engine = PaddleOCR(
            doc_orientation_classify_model_name="PP-LCNet_x1_0_doc_ori",
            text_detection_model_name="PP-OCRv5_mobile_det",
            # PP-OCRv6은 한국어를 지원하지 않는다.
            text_recognition_model_name="korean_PP-OCRv5_mobile_rec",
            use_doc_orientation_classify=True,
            use_doc_unwarping=False,
            use_textline_orientation=False,
            # 기본값은 큰 사진에서 메모리를 매우 많이 쓴다.
            text_det_limit_type="max",
            text_det_limit_side_len=1600,
            # 단위 글자(cm 등)만 이 점수부터 받는다. 그 밖의 글자는 photo_reader가 0.8로 다시 거른다.
            text_rec_score_thresh=0.5,
            device="cpu",
            engine="onnxruntime",
        )
    return _engine


if __name__ == "__main__":
    get_engine()
