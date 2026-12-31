"""MongoDB Atlas의 health_contents 컬렉션. 문서 1개가 조각 1개다.

조각은 지우지 않고 active=false로 둔다. 이미 보낸 안내문의 출처를 찾을 수 있어야 해서다.
"""

from dataclasses import asdict
from datetime import datetime, timezone

from pymongo import AsyncMongoClient, UpdateMany, UpdateOne

from health_contents.chunker import Chunk

DB_NAME = "teamwell"
COLLECTION_NAME = "health_contents"


def create_client(uri: str) -> AsyncMongoClient:
    return AsyncMongoClient(uri, serverSelectionTimeoutMS=10_000, timeoutMS=30_000)


class HealthContentStore:
    """모든 메서드는 실패하면 pymongo.errors.PyMongoError를 낸다."""

    def __init__(self, client: AsyncMongoClient) -> None:
        self._collection = client[DB_NAME][COLLECTION_NAME]

    async def ping(self) -> None:
        await self._collection.database.command("ping")

    async def stored(self, content_id: str) -> dict[str, dict]:
        """저장된 조각의 _id별 active와 embeddingModel."""
        cursor = self._collection.find(
            {"contentId": content_id}, {"active": 1, "embeddingModel": 1}
        )
        return {document["_id"]: document async for document in cursor}

    async def save(
        self,
        content_id: str,
        chunks: list[Chunk],
        embeddings: dict[str, list[float]],
        model: str,
    ) -> None:
        """새 조각을 먼저 넣고 옛 조각을 마지막에 끈다. 그래서 검색 결과가 비는 순간이 없다."""
        now = datetime.now(timezone.utc)
        inserts, updates = [], []
        for chunk in chunks:
            seen = {"active": True, "keywords": chunk.keywords, "syncedAt": now}
            if chunk.id not in embeddings:
                updates.append(UpdateOne({"_id": chunk.id}, {"$set": seen}))
                continue
            fields = {_camel(name): value for name, value in asdict(chunk).items() if name != "id"}
            inserts.append(
                UpdateOne(
                    {"_id": chunk.id},
                    {"$set": fields | seen | {"embeddingModel": model, "embedding": embeddings[chunk.id]}},
                    upsert=True,
                )
            )
        deactivate = UpdateMany(
            {"contentId": content_id, "_id": {"$nin": [chunk.id for chunk in chunks]}, "active": True},
            {"$set": {"active": False}},
        )
        await self._collection.bulk_write(inserts + updates + [deactivate])

    async def deactivate_except(self, content_ids: tuple[str, ...]) -> int:
        """목록에서 빠진 콘텐츠의 조각을 끈다. 끈 개수를 돌려준다."""
        result = await self._collection.update_many(
            {"contentId": {"$nin": list(content_ids)}, "active": True},
            {"$set": {"active": False}},
        )
        return result.modified_count


def _camel(name: str) -> str:
    head, *rest = name.split("_")
    return head + "".join(word.capitalize() for word in rest)
