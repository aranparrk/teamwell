FROM python:3.13.18-slim

# 사진 글자 읽기(OCR)를 켠 PC만 true. 배포 서버와 CI는 설치하지 않는다.
ARG INSTALL_OCR=false
# 빌드 때 받은 모델을 이미지 안에 둔다.
ENV PADDLE_PDX_CACHE_HOME=/opt/paddlex

WORKDIR /app
COPY requirements.txt requirements-ocr.txt ./
RUN if [ "$INSTALL_OCR" = "true" ]; then \
        apt-get update \
        && apt-get install -y --no-install-recommends libgl1 libglib2.0-0 \
        && rm -rf /var/lib/apt/lists/* \
        && python -m pip install --no-cache-dir -r requirements.txt -r requirements-ocr.txt; \
    else \
        python -m pip install --no-cache-dir -r requirements.txt; \
    fi
# 코드를 고칠 때마다 모델을 다시 받지 않게 모델 만드는 파일만 먼저 복사한다.
COPY extraction/__init__.py extraction/ocr_engine.py ./extraction/
RUN if [ "$INSTALL_OCR" = "true" ]; then python -m extraction.ocr_engine; fi
# 실행 중에는 모델 사이트에 연결하지 않는다.
ENV PADDLE_PDX_DISABLE_MODEL_SOURCE_CHECK=True HF_HUB_OFFLINE=1
COPY main.py settings.py security.py openai_client.py ./
COPY health_contents ./health_contents
COPY extraction ./extraction

CMD ["python", "-m", "uvicorn", "main:app", "--host", "0.0.0.0", "--port", "8000"]
