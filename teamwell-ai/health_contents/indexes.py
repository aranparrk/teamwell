"""검색 인덱스 2개의 정의와 만들기(DB-06)."""

import asyncio

from pymongo import AsyncMongoClient
from pymongo.operations import SearchIndexModel

from health_contents.store import COLLECTION_NAME, DB_NAME

VECTOR_INDEX = "health_contents_vector"
TEXT_INDEX = "health_contents_text"
EMBEDDING_DIMENSIONS = 1536
READY_SECONDS = 300

_KOREAN = {"type": "string", "analyzer": "lucene.nori"}

INDEXES = {
    VECTOR_INDEX: (
        "vectorSearch",
        {
            "fields": [
                {
                    "type": "vector",
                    "path": "embedding",
                    "numDimensions": EMBEDDING_DIMENSIONS,
                    "similarity": "cosine",
                },
                {"type": "filter", "path": "active"},
                {"type": "filter", "path": "contentId"},
            ]
        },
    ),
    TEXT_INDEX: (
        "search",
        {
            "mappings": {
                "dynamic": False,
                "fields": {
                    "title": _KOREAN,
                    "section": _KOREAN,
                    "keywords": _KOREAN,
                    "text": _KOREAN,
                    "active": {"type": "boolean"},
                    "contentId": {"type": "token"},
                },
            }
        },
    ),
}


async def create_indexes(client: AsyncMongoClient) -> list[str]:
    """없는 인덱스만 만들고 쓸 수 있을 때까지 기다린다. 화면에 보여 줄 줄들을 돌려준다.

    이미 있는 인덱스의 정의가 달라도 바꾸지 않고 알리기만 한다.

    Raises:
        pymongo.errors.PyMongoError: 저장소 오류
        TimeoutError: 5분 안에 쓸 수 있는 상태가 되지 않은 경우
    """
    database = client[DB_NAME]
    # 검색 인덱스는 컬렉션이 있어야 만들 수 있다.
    if COLLECTION_NAME not in await database.list_collection_names():
        await database.create_collection(COLLECTION_NAME)
    collection = database[COLLECTION_NAME]

    existing = {index["name"]: index for index in await _list(collection)}
    messages = []
    for name, (index_type, definition) in INDEXES.items():
        if name not in existing:
            await collection.create_search_index(
                SearchIndexModel(definition=definition, name=name, type=index_type)
            )
            messages.append(f"{name}: 만들었습니다.")
        elif _contains(existing[name].get("latestDefinition"), definition):
            messages.append(f"{name}: 이미 있습니다.")
        else:
            messages.append(f"{name}: 정의가 다릅니다. 바꾸지 않았으니 Atlas에서 확인해 주세요.")

    async with asyncio.timeout(READY_SECONDS):
        while not INDEXES.keys() <= {i["name"] for i in await _list(collection) if i.get("queryable")}:
            await asyncio.sleep(5)
    messages.append("두 인덱스를 쓸 수 있습니다.")
    return messages


async def _list(collection) -> list[dict]:
    return await (await collection.list_search_indexes()).to_list()


def _contains(actual: object, expected: object) -> bool:
    """Atlas가 기본값을 덧붙이므로 우리가 정한 값이 그대로 들어 있는지만 본다."""
    if isinstance(expected, dict):
        return isinstance(actual, dict) and all(
            _contains(actual.get(key), value) for key, value in expected.items()
        )
    if isinstance(expected, list):
        return (
            isinstance(actual, list)
            and len(actual) == len(expected)
            and all(map(_contains, actual, expected))
        )
    return actual == expected
