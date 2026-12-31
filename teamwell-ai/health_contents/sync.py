"""목록의 콘텐츠를 하나씩 받아 바뀐 조각만 임베딩하고 저장한다."""

import asyncio
import logging

import httpx2
from openai import OpenAIError
from pydantic import BaseModel, ConfigDict
from pydantic.alias_generators import to_camel
from pymongo.errors import PyMongoError

import openai_client
from health_contents import kdca_client
from health_contents.chunker import split_content
from health_contents.contents import CONTENT_IDS
from health_contents.errors import ContentError
from health_contents.store import HealthContentStore, create_client
from settings import Settings

# Spring은 5분까지 기다린다. 그 전에 남은 것을 TIMEOUT으로 적고 답한다.
TOTAL_SECONDS = 240.0

log = logging.getLogger(__name__)


class SyncUnavailable(Exception):
    """설정이 없거나 저장소에 연결할 수 없어 시작하지 못했다."""


class CamelModel(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True)


class FailedContent(CamelModel):
    content_id: str
    reason: str


class SyncResult(CamelModel):
    checked: int
    added: int = 0
    deactivated: int = 0
    unchanged: int = 0
    failed: list[FailedContent] = []


def require_settings(settings: Settings, *names: str) -> None:
    """RAG_ENGINE이 atlas이고 필요한 값이 모두 있는지 확인한다."""
    if settings.rag_engine != "atlas":
        raise SyncUnavailable("RAG_ENGINE이 atlas가 아닙니다.")
    missing = [name.upper() for name in names if not getattr(settings, name).get_secret_value()]
    if missing:
        raise SyncUnavailable(f"설정이 없습니다: {', '.join(missing)}")


async def sync_health_contents(settings: Settings) -> SyncResult:
    """콘텐츠 하나가 실패해도 다음 것을 계속하고, 실패한 콘텐츠의 기존 조각은 그대로 둔다.

    Raises:
        SyncUnavailable: 설정이 없거나 저장소에 연결하지 못한 경우.
    """
    require_settings(settings, "mongodb_uri", "openai_api_key", "kdca_api_token")
    result = SyncResult(checked=len(CONTENT_IDS))
    try:
        # 접속 주소가 잘못되면 만들 때 오류가 난다. 오류 내용에 주소가 있을 수 있어 옮기지 않는다.
        client = create_client(settings.mongodb_uri.get_secret_value())
    except (PyMongoError, ValueError) as error:
        raise _store_unavailable(error) from None
    async with client:
        store = HealthContentStore(client)
        try:
            await store.ping()
        except PyMongoError as error:
            raise _store_unavailable(error) from None
        await _sync_all(settings, store, result)
    for failed in result.failed:
        log.warning("건강정보 동기화 실패: contentId=%s reason=%s", failed.content_id, failed.reason)
    return result


def _store_unavailable(error: Exception) -> SyncUnavailable:
    log.warning("건강정보 저장소 오류: %s", type(error).__name__)
    return SyncUnavailable("건강정보 저장소에 연결하지 못했습니다.")


async def _sync_all(settings: Settings, store: HealthContentStore, result: SyncResult) -> None:
    deadline = asyncio.get_running_loop().time() + TOTAL_SECONDS
    async with kdca_client.create_client() as http:
        for content_id in CONTENT_IDS:
            try:
                async with asyncio.timeout_at(deadline):
                    await _sync_one(settings, store, http, content_id, result)
            except TimeoutError:
                result.failed.append(FailedContent(content_id=content_id, reason="TIMEOUT"))
            except ContentError as error:
                result.failed.append(FailedContent(content_id=content_id, reason=error.reason))
    try:
        result.deactivated += await store.deactivate_except(CONTENT_IDS)
    except PyMongoError as error:
        # 앞에서 저장한 결과는 돌려준다. 남은 정리는 다음 실행이 한다.
        log.warning("목록에서 빠진 콘텐츠를 정리하지 못했습니다: %s", type(error).__name__)


async def _sync_one(
    settings: Settings,
    store: HealthContentStore,
    http: httpx2.AsyncClient,
    content_id: str,
    result: SyncResult,
) -> None:
    content = await kdca_client.fetch(http, content_id, settings.kdca_api_token.get_secret_value())
    chunks = split_content(content)
    if not chunks:
        raise ContentError("PARSE_FAILED")
    model = settings.openai_embedding_model
    try:
        stored = await store.stored(content_id)
        new = [c for c in chunks if stored.get(c.id, {}).get("embeddingModel") != model]
        embeddings: dict[str, list[float]] = {}
        if new:
            vectors = await openai_client.embed_documents(
                [f"{c.title}\n{c.section}\n{c.text}" for c in new],
                settings.openai_api_key.get_secret_value(),
                model,
            )
            embeddings = {c.id: vector for c, vector in zip(new, vectors, strict=True)}
        await store.save(content_id, chunks, embeddings, model)
    except OpenAIError as error:
        log.warning("임베딩 실패: contentId=%s %s", content_id, type(error).__name__)
        raise ContentError("EMBEDDING_FAILED") from None
    except PyMongoError as error:
        log.warning("저장 실패: contentId=%s %s", content_id, type(error).__name__)
        raise ContentError("STORE_FAILED") from None

    ids = {c.id for c in chunks}
    for chunk in chunks:
        if chunk.id in embeddings or not stored[chunk.id]["active"]:
            result.added += 1
        else:
            result.unchanged += 1
    result.deactivated += sum(1 for key, doc in stored.items() if doc["active"] and key not in ids)
