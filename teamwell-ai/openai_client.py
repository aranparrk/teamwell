"""OpenAI를 부르는 유일한 곳(PY-10)."""

from openai import AsyncOpenAI

TIMEOUT_SECONDS = 30.0
MAX_RETRIES = 1


async def embed_documents(texts: list[str], api_key: str, model: str) -> list[list[float]]:
    """질병관리청 원문 전용이다. 사용자 질문처럼 개인정보가 섞일 수 있는 글은 넣지 않는다(PY-11).

    Raises:
        openai.OpenAIError: 호출에 실패한 경우.
    """
    async with AsyncOpenAI(
        api_key=api_key, timeout=TIMEOUT_SECONDS, max_retries=MAX_RETRIES
    ) as client:
        response = await client.embeddings.create(model=model, input=texts)
    return [item.embedding for item in response.data]
