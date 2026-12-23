import { useCallback, useEffect, useState } from "react";
import { getErrorMessage } from "../../../api/errorMessage";
import { getFollowUpCase, getFollowUpCases } from "../../../api/followUpApi";
import ErrorState from "../../../components/feedback/ErrorState";
import Spinner from "../../../components/feedback/Spinner";
import Pagination from "../../../components/navigation/Pagination";
import SearchField from "../../components/SearchField";
import SelectField from "../../components/SelectField";
import SummaryCards from "../../components/SummaryCards";
import { Card, Muted, Row, Stack } from "../../components/ui";
import {
  COUNTED_FOLLOW_UP_STATUSES,
  FOLLOW_UP_STATUSES,
  JUDGMENTS,
} from "../../rules";
import { PAGE_SIZE } from "../examResults/examResultLabels";
import FollowUpCasePanel from "./FollowUpCasePanel";
import FollowUpCaseTable from "./FollowUpCaseTable";

const STATUS_OPTIONS = [
  { value: "", label: "취소 제외 전체" },
  ...Object.entries(FOLLOW_UP_STATUSES).map(([value, { label }]) => ({
    value,
    label,
  })),
];

const JUDGMENT_OPTIONS = [
  { value: "", label: "전체 판정" },
  ...Object.entries(JUDGMENTS).map(([value, { label }]) => ({ value, label })),
];

const COUNT_KEYS = {
  PENDING: "pending",
  IN_PROGRESS: "inProgress",
  COMPLETED: "completed",
};

/**
 * 사후관리 대상자 목록과 상세 창, 관리 완료·지정 취소(API-HEALTH-008, 009, 010).
 * 목록은 열람 기록을 남기지 않고, 상세는 서버가 남긴다. reloadCount가 바뀌면 목록을 다시 받아요.
 */
export default function FollowUpCaseList({ examYear, reloadCount }) {
  const [filters, setFilters] = useState({ status: "", judgment: "" });
  const [keyword, setKeyword] = useState("");
  const [appliedKeyword, setAppliedKeyword] = useState("");
  const [page, setPage] = useState(0);
  const [list, setList] = useState({ status: "loading" });
  const [retryCount, setRetryCount] = useState(0);
  const [detail, setDetail] = useState(null);

  // 글자를 칠 때마다 서버를 부르지 않도록 잠깐 멈추면 검색해요.
  useEffect(() => {
    const timer = setTimeout(() => {
      setAppliedKeyword(keyword.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(timer);
  }, [keyword]);

  useEffect(() => {
    let ignore = false;
    getFollowUpCases({
      ...filters,
      examYear: Number(examYear),
      keyword: appliedKeyword,
      page,
      size: PAGE_SIZE,
    })
      .then((data) => {
        if (!ignore) setList({ status: "ready", data });
      })
      .catch((error) => {
        if (!ignore) setList({ status: "error", error });
      });
    return () => {
      ignore = true;
    };
  }, [filters, examYear, appliedKeyword, page, reloadCount, retryCount]);

  const changeFilter = (name) => (value) => {
    setFilters((current) => ({ ...current, [name]: value }));
    setPage(0);
    setList({ status: "loading" });
  };

  // 상세는 서버가 열람 기록을 남기니 effect가 아니라 클릭할 때 한 번만 불러요.
  const openDetail = useCallback(async (caseId) => {
    setDetail({ id: caseId, status: "loading" });
    try {
      const data = await getFollowUpCase(caseId);
      setDetail((current) =>
        current?.id === caseId
          ? { id: caseId, status: "ready", data }
          : current,
      );
    } catch (error) {
      setDetail((current) =>
        current?.id === caseId
          ? { id: caseId, status: "error", error }
          : current,
      );
    }
  }, []);

  // 완료·취소가 끝나면 열려 있는 상세 창에 바뀐 값을 바로 넣고 목록·건수를 다시 받아요.
  // 상세를 다시 부르지 않는 건, 부를 때마다 서버가 열람 기록을 남기기 때문이에요.
  const handleClosed = (result, note) => {
    setDetail((current) =>
      current?.status === "ready" && current.data.caseId === result.caseId
        ? {
            ...current,
            data: {
              ...current.data,
              status: result.status,
              closureReason: result.closureReason,
              closureNote: note,
              completedAt: result.completedAt,
              canceledAt: result.canceledAt,
            },
          }
        : current,
    );
    setRetryCount((count) => count + 1);
  };

  // 다른 사람이 먼저 처리해서 창의 내용이 낡았으면 창을 닫고 목록을 새로 받아요.
  const handleStale = () => {
    setDetail(null);
    setRetryCount((count) => count + 1);
  };

  const counts = list.status === "ready" ? list.data.counts : null;

  return (
    <Stack>
      {counts && (
        <SummaryCards
          items={[
            {
              label: "전체 대상자",
              value: COUNTED_FOLLOW_UP_STATUSES.reduce(
                (sum, status) => sum + counts[COUNT_KEYS[status]],
                0,
              ),
              unit: "명",
            },
            ...COUNTED_FOLLOW_UP_STATUSES.map((status) => ({
              label: FOLLOW_UP_STATUSES[status].label,
              value: counts[COUNT_KEYS[status]],
              unit: "명",
            })),
          ]}
        />
      )}

      <Card>
        <Stack>
          <Row>
            <SearchField value={keyword} onChange={setKeyword} />
            <SelectField
              label="진행 상태"
              value={filters.status}
              onChange={changeFilter("status")}
              options={STATUS_OPTIONS}
            />
            <SelectField
              label="판정"
              value={filters.judgment}
              onChange={changeFilter("judgment")}
              options={JUDGMENT_OPTIONS}
            />
          </Row>

          {list.status === "loading" && (
            <Spinner label="사후관리 대상자를 불러오고 있어요." />
          )}
          {list.status === "error" && (
            <ErrorState
              title="사후관리 대상자를 불러오지 못했어요."
              description={getErrorMessage(list.error)}
              onRetry={() => {
                setList({ status: "loading" });
                setRetryCount((count) => count + 1);
              }}
            />
          )}
          {list.status === "ready" && (
            <>
              <Muted>조건에 맞는 대상자 {list.data.totalCount}명</Muted>
              <FollowUpCaseTable rows={list.data.items} onSelect={openDetail} />
              <Pagination
                page={list.data.page + 1}
                totalPages={list.data.totalPages}
                onPageChange={(next) => {
                  setPage(next - 1);
                  setList({ status: "loading" });
                }}
              />
              <Muted>
                결과지 기한은 병원 검사 결과지를 내는 날짜예요. 안내를 보내면
                정해지고, 유질환자는 이미 치료 중이라 기한이 없어요.
              </Muted>
            </>
          )}
        </Stack>
      </Card>

      {detail && (
        <FollowUpCasePanel
          key={detail.id}
          state={detail}
          onRetry={() => openDetail(detail.id)}
          onClose={() => setDetail(null)}
          onClosed={handleClosed}
          onStale={handleStale}
        />
      )}
    </Stack>
  );
}
