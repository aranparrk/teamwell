import { useCallback, useEffect, useState } from "react";
import { getErrorMessage } from "../../../api/errorMessage";
import {
  getExamSubmission,
  getExamSubmissions,
} from "../../../api/examSubmissionApi";
import ErrorState from "../../../components/feedback/ErrorState";
import Spinner from "../../../components/feedback/Spinner";
import PageHeader from "../../../components/layout/PageHeader";
import Pagination from "../../../components/navigation/Pagination";
import Alert from "../../../components/feedback/Alert";
import SearchField from "../../components/SearchField";
import SelectField from "../../components/SelectField";
import { Card, Muted, Row, Stack } from "../../components/ui";
import { EXAM_TYPES } from "../../rules";
import ExamResultPanel from "./ExamResultPanel";
import ExamResultTable from "./ExamResultTable";
import {
  PAGE_SIZE,
  REVIEW_STATUSES,
  SORT_OPTIONS,
  getYearOptions,
} from "./examResultLabels";

const toOptions = (allLabel, labels, getLabel) => [
  { value: "", label: allLabel },
  ...Object.entries(labels).map(([value, item]) => ({
    value,
    label: getLabel(item),
  })),
];

const NEEDS_CHECK_OPTIONS = [
  { value: "", label: "추출 확인 전체" },
  { value: "true", label: "확인 필요만" },
];

export default function ExamResultsPage() {
  const thisYear = new Date().getFullYear();
  const [filters, setFilters] = useState({
    examYear: String(thisYear),
    examType: "",
    reviewStatus: "",
    needsCheck: "",
    sort: SORT_OPTIONS[0].value,
  });
  const [keyword, setKeyword] = useState("");
  const [appliedKeyword, setAppliedKeyword] = useState("");
  const [page, setPage] = useState(0);
  const [list, setList] = useState({ status: "loading" });
  const [reloadCount, setReloadCount] = useState(0);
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
    getExamSubmissions({
      ...filters,
      examYear: Number(filters.examYear),
      needsCheck: filters.needsCheck || undefined,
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
  }, [filters, appliedKeyword, page, reloadCount]);

  const changeFilter = (name) => (value) => {
    setFilters((current) => ({ ...current, [name]: value }));
    setPage(0);
    setList({ status: "loading" });
  };

  // 상세는 서버가 열람 기록을 남기니 effect가 아니라 클릭할 때 한 번만 불러요.
  // notice는 처리 직후 다시 불러올 때 상세 창 위에 보여 줄 결과 안내예요.
  const openDetail = useCallback(async (submissionId, notice) => {
    setDetail({ id: submissionId, status: "loading", notice });
    try {
      const data = await getExamSubmission(submissionId);
      setDetail((current) =>
        current?.id === submissionId
          ? { id: submissionId, status: "ready", data, notice }
          : current,
      );
    } catch (error) {
      setDetail((current) =>
        current?.id === submissionId
          ? { id: submissionId, status: "error", error }
          : current,
      );
    }
  }, []);

  // 처리한 뒤에는 상태가 바뀌었으니 상세와 목록을 서버에서 다시 받아요.
  const handleReviewed = (message) => {
    openDetail(detail.id, message);
    setReloadCount((count) => count + 1);
  };

  return (
    <Stack>
      <PageHeader title="건강검진 결과 관리" />

      <Alert>
        <strong>
          조회 범위: {filters.examYear}년 검진 · 같은 기업 재직 직원
        </strong>
        <br />
        개별 건강정보를 열어 보면 기록이 남습니다. 목록만 볼 때는 기록이 남지
        않아요.
      </Alert>

      <Card>
        <Stack>
          <Row>
            <SearchField value={keyword} onChange={setKeyword} />
            <SelectField
              label="검진 연도"
              value={filters.examYear}
              onChange={changeFilter("examYear")}
              options={getYearOptions(thisYear).map((year) => ({
                value: String(year),
                label: `${year}년`,
              }))}
            />
            <SelectField
              label="결과지 종류"
              value={filters.examType}
              onChange={changeFilter("examType")}
              options={toOptions("전체 종류", EXAM_TYPES, (label) => label)}
            />
            <SelectField
              label="결과지 확인 상태"
              value={filters.reviewStatus}
              onChange={changeFilter("reviewStatus")}
              options={toOptions(
                "전체 확인 상태",
                REVIEW_STATUSES,
                ({ label }) => label,
              )}
            />
            <SelectField
              label="추출 확인"
              value={filters.needsCheck}
              onChange={changeFilter("needsCheck")}
              options={NEEDS_CHECK_OPTIONS}
            />
            <SelectField
              label="정렬"
              value={filters.sort}
              onChange={changeFilter("sort")}
              options={SORT_OPTIONS}
            />
          </Row>

          {list.status === "loading" && (
            <Spinner label="결과지 목록을 불러오고 있어요." />
          )}
          {list.status === "error" && (
            <ErrorState
              title="결과지 목록을 불러오지 못했어요."
              description={getErrorMessage(list.error)}
              onRetry={() => {
                setList({ status: "loading" });
                setReloadCount((count) => count + 1);
              }}
            />
          )}
          {list.status === "ready" && (
            <>
              <Muted>조건에 맞는 결과지 {list.data.totalCount}건</Muted>
              <ExamResultTable rows={list.data.items} onSelect={openDetail} />
              <Pagination
                page={list.data.page + 1}
                totalPages={list.data.totalPages}
                onPageChange={(next) => {
                  setPage(next - 1);
                  setList({ status: "loading" });
                }}
              />
            </>
          )}
        </Stack>
      </Card>

      {detail && (
        <ExamResultPanel
          key={detail.id}
          state={detail}
          onRetry={() => openDetail(detail.id)}
          onClose={() => setDetail(null)}
          onReviewed={handleReviewed}
        />
      )}
    </Stack>
  );
}
