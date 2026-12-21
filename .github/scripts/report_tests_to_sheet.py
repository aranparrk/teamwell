"""단위 테스트 결과(JUnit XML)를 구글 시트 "단위 테스트 명세서"에 적는다.

규칙
- 테스트 이름(또는 pytest의 record_property("test_id", ...))에 시트의 테스트 ID(UT-로 시작)를 넣는다.
  예: @DisplayName("UT-BE-HEALTH-001 기한 마지막 날이 주말이면 다음 월요일")
- 시트에서 같은 테스트 ID 행을 찾아 "실제 결과", "테스트 결과", "실행일", "실행 근거" 칸만 채운다.
  칸은 머리글 이름으로 찾으므로 칸 순서가 바뀌어도 된다. 시트에 없는 칸은 건너뛴다.
- "실제 결과"와 "테스트 결과"는 실행할 때마다 적는다.
  "실행일"과 "실행 근거"는 실행일이 비어 있거나 테스트 결과가 바뀌었을 때(Pass→Fail 등)만 적는다.
  develop에 병합될 때마다 전체 테스트가 다시 돌기 때문에, 매번 적으면 모든 행의 날짜가 그날로 덮여
  언제 처음 그 결과가 나왔는지 알 수 없어진다. 그래서 실행일은 "지금 결과가 처음 나온 날"을 뜻한다.
- 시트에 없는 ID나 ID가 없는 테스트는 행을 새로 만들지 않고 목록으로만 알려 준다.

환경 변수
- TEST_SHEET_ID: 시트 ID(주소의 /d/ 와 /edit 사이). 없으면 아무것도 하지 않는다.
- TEST_SHEET_TAB: 탭 이름. 기본 "단위 테스트".
- GOOGLE_SA_KEY: 서비스 계정 JSON 키 내용. 없으면 아무것도 하지 않는다(--dry-run 제외).
- RUN_URL: 실행 근거로 적을 GitHub Actions 실행 주소.

사용
  python report_tests_to_sheet.py <JUnit XML 폴더> [--dry-run]
  --dry-run: 시트에 쓰지 않는다. 키와 시트 ID가 있으면 어느 칸에 무엇을 적을지,
             없으면 테스트 ID별 결과만 출력한다.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
import xml.etree.ElementTree as ET
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path
from urllib.parse import quote
from zoneinfo import ZoneInfo

TEST_ID_PATTERN = re.compile(r"(?<![A-Za-z0-9-])UT(?:-[A-Z0-9]+)+(?![A-Za-z0-9-])")
HEADER_TEST_ID = "테스트 ID"
COL_ACTUAL = "실제 결과"
COL_RESULT = "테스트 결과"
COL_DATE = "실행일"
COL_EVIDENCE = "실행 근거"
RESULT_ORDER = {"Fail": 3, "Pass": 2, "Skip": 1}
MAX_MESSAGE_LENGTH = 200
SHEETS_API = "https://sheets.googleapis.com/v4/spreadsheets"


@dataclass
class TestResult:
    test_id: str
    result: str
    actual: str
    source: str


def find_test_id(testcase: ET.Element) -> str | None:
    for prop in testcase.iter("property"):
        if prop.get("name") == "test_id" and prop.get("value"):
            return prop.get("value").strip()
    match = TEST_ID_PATTERN.search(testcase.get("name", ""))
    return match.group(0) if match else None


def summarize_failure(element: ET.Element) -> str:
    message = (element.get("message") or element.text or "").strip().splitlines()
    first_line = message[0] if message else "실패"
    return first_line[:MAX_MESSAGE_LENGTH]


def read_results(folder: Path) -> tuple[list[TestResult], list[str]]:
    results: list[TestResult] = []
    without_id: list[str] = []
    for xml_file in sorted(folder.rglob("*.xml")):
        root = ET.parse(xml_file).getroot()
        for testcase in root.iter("testcase"):
            source = f"{testcase.get('classname', '')} > {testcase.get('name', '')}"
            failure = testcase.find("failure")
            if failure is None:
                failure = testcase.find("error")
            if failure is not None:
                result, actual = "Fail", summarize_failure(failure)
            elif testcase.find("skipped") is not None:
                result, actual = "Skip", "실행하지 않음(건너뜀)"
            else:
                result, actual = "Pass", "기대 결과와 같음"
            test_id = find_test_id(testcase)
            if test_id is None:
                without_id.append(source)
            else:
                results.append(TestResult(test_id, result, actual, source))
    return results, without_id


def merge_by_id(results: list[TestResult]) -> dict[str, TestResult]:
    """같은 ID 테스트가 여러 개면(반복 테스트 등) 하나라도 실패하면 Fail로 본다."""
    merged: dict[str, TestResult] = {}
    for item in results:
        current = merged.get(item.test_id)
        if current is None or RESULT_ORDER[item.result] > RESULT_ORDER[current.result]:
            merged[item.test_id] = item
    return merged


def column_letter(index: int) -> str:
    letters = ""
    index += 1
    while index:
        index, remainder = divmod(index - 1, 26)
        letters = chr(65 + remainder) + letters
    return letters


def quote_tab(tab: str) -> str:
    return "'" + tab.replace("'", "''") + "'"


def cell(row: list[str], col: int | None) -> str:
    """행의 칸 값. 시트 API는 끝쪽 빈 칸을 잘라서 주므로 칸이 없으면 빈 문자열로 본다."""
    if col is None or col >= len(row):
        return ""
    return row[col].strip()


def build_updates(rows: list[list[str]], merged: dict[str, TestResult], tab: str,
                  run_date: str, run_url: str) -> tuple[list[dict], list[str]]:
    header_index = next((i for i, row in enumerate(rows) if HEADER_TEST_ID in row), None)
    if header_index is None:
        raise SystemExit(f"'{tab}' 탭에서 '{HEADER_TEST_ID}' 머리글 행을 찾지 못했습니다.")
    header = rows[header_index]
    id_col = header.index(HEADER_TEST_ID)
    columns = {name: header.index(name) for name in (COL_ACTUAL, COL_RESULT, COL_DATE, COL_EVIDENCE)
               if name in header}

    row_by_id = {}
    for offset, row in enumerate(rows[header_index + 1:], start=header_index + 1):
        if len(row) > id_col and row[id_col].strip():
            row_by_id[row[id_col].strip()] = offset

    updates: list[dict] = []
    not_in_sheet: list[str] = []
    for test_id, item in sorted(merged.items()):
        row_number = row_by_id.get(test_id)
        if row_number is None:
            not_in_sheet.append(f"{test_id} ({item.source})")
            continue
        values = {COL_ACTUAL: item.actual, COL_RESULT: item.result, COL_DATE: run_date, COL_EVIDENCE: run_url}
        row = rows[row_number]
        result_changed = cell(row, columns.get(COL_RESULT)) != item.result
        date_missing = not cell(row, columns.get(COL_DATE))
        for name, col in columns.items():
            if name == COL_EVIDENCE and not run_url:
                continue
            # 실행일·실행 근거는 결과가 처음 나왔거나 바뀐 날만 적는다(맨 위 설명 참고).
            if name in (COL_DATE, COL_EVIDENCE) and not (result_changed or date_missing):
                continue
            updates.append({
                "range": f"{quote_tab(tab)}!{column_letter(col)}{row_number + 1}",
                "values": [[values[name]]],
            })
    return updates, not_in_sheet


def write_summary(lines: list[str]) -> None:
    text = "\n".join(lines)
    print(text)
    summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_path:
        with open(summary_path, "a", encoding="utf-8") as summary:
            summary.write(text + "\n")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("results_dir", type=Path)
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    sheet_id = os.environ.get("TEST_SHEET_ID", "").strip()
    tab = os.environ.get("TEST_SHEET_TAB", "").strip() or "단위 테스트"
    key_json = os.environ.get("GOOGLE_SA_KEY", "").strip()
    run_url = os.environ.get("RUN_URL", "").strip()
    run_date = datetime.now(ZoneInfo("Asia/Seoul")).strftime("%Y-%m-%d")

    results, without_id = read_results(args.results_dir)
    merged = merge_by_id(results)

    if args.dry_run and not (sheet_id and key_json):
        # 키 없이 PC에서 확인: 어떤 ID에 어떤 결과가 적힐지만 보여 준다.
        lines = ["### 테스트 결과 (dry-run, 시트 없이 확인)"]
        lines += [f"- {item.test_id}: {item.result} / {item.actual} ({item.source})" for item in merged.values()]
        lines.append(f"- 이름에 테스트 ID(UT-…)가 없는 테스트 {len(without_id)}개")
        write_summary(lines)
        return 0

    if not sheet_id or not key_json:
        write_summary(["### 테스트 명세서 기록 건너뜀",
                       "TEST_SHEET_ID 변수 또는 GOOGLE_SA_KEY 시크릿이 아직 없습니다. 테스트 결과에는 영향 없음."])
        return 0

    # 시트 연결 라이브러리는 실제로 시트에 접속할 때만 불러온다.
    from google.auth.transport.requests import AuthorizedSession
    from google.oauth2 import service_account

    credentials = service_account.Credentials.from_service_account_info(
        json.loads(key_json), scopes=["https://www.googleapis.com/auth/spreadsheets"])
    session = AuthorizedSession(credentials)

    response = session.get(f"{SHEETS_API}/{sheet_id}/values/{quote(quote_tab(tab), safe='')}")
    response.raise_for_status()
    rows = response.json().get("values", [])
    updates, not_in_sheet = build_updates(rows, merged, tab, run_date, run_url)

    if updates and not args.dry_run:
        response = session.post(f"{SHEETS_API}/{sheet_id}/values:batchUpdate",
                                json={"valueInputOption": "RAW", "data": updates})
        response.raise_for_status()

    updated_ids = len(merged) - len(not_in_sheet)
    lines = [f"### 테스트 명세서 기록{' (dry-run, 쓰지 않음)' if args.dry_run else ''}",
             f"- 시트에 적은 테스트 ID: {updated_ids}개 (칸 {len(updates)}개)"]
    if args.dry_run:
        lines += [f"  - {u['range']} ← {u['values'][0][0]}" for u in updates]
    if not_in_sheet:
        lines.append(f"- 시트에 행이 없는 ID {len(not_in_sheet)}개 (먼저 시트에 행을 추가하세요):")
        lines += [f"  - {item}" for item in not_in_sheet]
    if without_id:
        lines.append(f"- 이름에 테스트 ID(UT-…)가 없는 테스트 {len(without_id)}개 (기록 대상 아님)")
    write_summary(lines)
    return 0


if __name__ == "__main__":
    sys.exit(main())
