from fastapi import FastAPI

from extraction.router import router as extraction_router

app = FastAPI()
app.include_router(extraction_router)


@app.get("/health")
def health():
    return {"status": "UP", "watch": "python-ok"}