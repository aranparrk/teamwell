"""직접 실행하는 명령. teamwell-ai 폴더(Docker는 /app)에서 돌린다.

python -m health_contents.cli create-indexes   # 처음 한 번
python -m health_contents.cli sync             # 모으기·갱신
"""

import argparse
import asyncio
import logging
import sys
from pathlib import Path

from pymongo.errors import PyMongoError

from health_contents.indexes import create_indexes
from health_contents.store import create_client
from health_contents.sync import SyncUnavailable, require_settings, sync_health_contents
from settings import Settings

# Docker에서는 compose가 환경변수를 넣고, 내 PC에서 바로 돌릴 때는 저장소 최상위 .env를 읽는다.
ENV_FILE = Path(__file__).resolve().parents[2] / ".env"


async def run(command: str) -> int:
    settings = Settings(_env_file=ENV_FILE, _env_file_encoding="utf-8")
    try:
        if command == "sync":
            result = await sync_health_contents(settings)
            print(result.model_dump_json(by_alias=True, indent=2))
            return 1 if result.failed else 0
        require_settings(settings, "mongodb_uri")
        async with create_client(settings.mongodb_uri.get_secret_value()) as client:
            print("\n".join(await create_indexes(client)))
        return 0
    except SyncUnavailable as error:
        print(error, file=sys.stderr)
    except (PyMongoError, ValueError, TimeoutError) as error:
        # 오류 내용에는 접속 주소가 있을 수 있어 종류만 보여 준다.
        print(f"저장소 작업에 실패했습니다: {type(error).__name__}", file=sys.stderr)
    return 1


if __name__ == "__main__":
    logging.basicConfig(level=logging.WARNING, format="%(levelname)s %(message)s")
    parser = argparse.ArgumentParser()
    parser.add_argument("command", choices=("create-indexes", "sync"))
    sys.exit(asyncio.run(run(parser.parse_args().command)))
