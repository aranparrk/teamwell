from fastapi import FastAPI

from extraction import ocr_engine
from extraction.router import router as extraction_router

ocr_engine.check_installed()

app = FastAPI()
app.include_router(extraction_router)


@app.get("/health")
def health():
    return {"status": "UP", "watch": "python-ok"}