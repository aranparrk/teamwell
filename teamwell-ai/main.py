from fastapi import FastAPI

from extraction import ocr_engine
from extraction.router import router as extraction_router
from health_contents.router import router as health_contents_router

ocr_engine.check_installed()

app = FastAPI()
app.include_router(extraction_router)
app.include_router(health_contents_router)


@app.get("/health")
def health():
    return {"status": "UP", "watch": "python-ok"}