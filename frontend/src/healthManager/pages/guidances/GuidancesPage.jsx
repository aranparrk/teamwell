import { useCallback, useEffect, useState } from "react";
import { useNavigate, useSearchParams } from "react-router";
import styled from "styled-components";
import { getErrorMessage } from "../../../api/errorMessage";
import {
  getFollowUpGuidance,
  getFollowUpGuidances,
} from "../../../api/followUpGuidanceApi";
import Alert from "../../../components/feedback/Alert";
import ErrorState from "../../../components/feedback/ErrorState";
import Spinner from "../../../components/feedback/Spinner";
import Checkbox from "../../../components/form/Checkbox";
import DatePicker from "../../../components/form/DatePicker";
import FormField from "../../../components/form/FormField";
import SearchInput from "../../../components/form/SearchInput";
import PageHeader from "../../../components/layout/PageHeader";
import Pagination from "../../../components/navigation/Pagination";
import SelectField from "../../components/SelectField";
import SummaryCards from "../../components/SummaryCards";
import { Card, Muted, Row, Stack } from "../../components/ui";
import { formatDate } from "../../rules";
import { PATHS } from "../../paths";
import { PAGE_SIZE } from "../examResults/examResultLabels";
import GuidancePanel from "./GuidancePanel";
import GuidanceTable from "./GuidanceTable";
import {
  DELIVERY_STATUS_OPTIONS,
  READ_STATUS_OPTIONS,
  formatReadRate,
} from "./guidanceLabels";
import RetryGuidanceModal from "./RetryGuidanceModal";

// 공통 입력 칸은 칸을 가득 채워서, 날짜 칸 두 개가 한 줄에 나란히 놓이도록 너비를 정해 둬요.
const DateField = styled.div`
  flex: 0 0 auto;
  width: 180px;
  max-width: 100%;
`;

const INITIAL_FILTERS = {
  from: "",
  to: "",
  readStatus: "",
  deliveryStatus: "",
  unreadOver7Days: false,
};

// 대시보드의 "다시 안내"처럼 주소로 넘겨받은 조건. 처음 한 번만 쓰고, 형식이 틀린 날짜는 버린다.
function getInitialFilters(params) {
  const from = params.get("from") ?? "";
  return {
    ...INITIAL_FILTERS,
    from: /^\d{4}-\d{2}-\d{2}$/.test(from) ? from : "",
    unreadOver7Days: params.get("unreadOver7Days") === "true",
  };
}

function sentNotice(result) {
  const { additionalExam } = result;
  return additionalExam
    ? `안내를 다시 보냈어요. 병원 검사 결과지 제출 기한은 ${formatDate(additionalExam.dueOn)}이에요.`
    : "안내를 다시 보냈어요.";
}

/**
 * 안내 발송 결과 화면(HEALTH-05). 기간 안에 보낸 안내의 성공·실패와 직원이 열어 봤는지를 보여 주고,
 * 발송에 실패한 안내는 같은 안내로 다시 보낼 수 있어요. 건수와 확인율은 발송에 성공한 건만 세요.
 * 목록은 열람 기록을 남기지 않고, 상세는 서버가 남겨요.
 */
export default function GuidancesPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const [filters, setFilters] = useState(() => getInitialFilters(searchParams));
  const [keyword, setKeyword] = useState("");
  const [appliedKeyword, setAppliedKeyword] = useState("");
  const [page, setPage] = useState(0);
  const [list, setList] = useState({ status: "loading" });
  const [reloadCount, setReloadCount] = useState(0);
  const [detail, setDetail] = useState(null);
  const [retryTarget, setRetryTarget] = useState(null);
  const [notice, setNotice] = useState("");

  const periodError =
    filters.from && filters.to && filters.from > filters.to
      ? "시작일은 종료일보다 늦을 수 없어요."
      : "";

  // 글자를 칠 때마다 서버를 부르지 않도록 잠깐 멈추면 검색해요.
  useEffect(() => {
    const timer = setTimeout(() => {
      setAppliedKeyword(keyword.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(timer);
  }, [keyword]);

  useEffect(() => {
    if (periodError) return undefined;
    let ignore = false;
    getFollowUpGuidances({
      ...filters,
      unreadOver7Days: filters.unreadOver7Days || undefined,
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
  }, [filters, appliedKeyword, page, reloadCount, periodError]);

  const changeFilter = (name) => (value) => {
    setFilters((current) => ({ ...current, [name]: value }));
    setPage(0);
    setList({ status: "loading" });
  };

  const reload = useCallback(() => setReloadCount((count) => count + 1), []);

  // 상세는 서버가 열람 기록을 남기니 effect가 아니라 클릭할 때 한 번만 불러요.
  const openDetail = useCallback(async (notificationId) => {
    setDetail({ id: notificationId, status: "loading" });
    try {
      const data = await getFollowUpGuidance(notificationId);
      setDetail((current) =>
        current?.id === notificationId
          ? { id: notificationId, status: "ready", data }
          : current,
      );
    } catch (error) {
      setDetail((current) =>
        current?.id === notificationId
          ? { id: notificationId, status: "error", error }
          : current,
      );
    }
  }, []);

  const startRetry = (row) => {
    setNotice("");
    setRetryTarget({
      notificationId: row.notificationId,
      employeeName: row.employeeName,
      caseStatus: row.caseStatus,
    });
  };

  // 재안내는 보냈던 안내문을 검토 화면에서 열어 다시 보낸다.
  const resend = (draftId) => navigate(PATHS.AI_REVIEW, { state: { draftId } });

  const handleSent = (result) => {
    setRetryTarget(null);
    // 상세 창은 보낼 때의 모습이라, 닫고 필요하면 다시 열게 한다(다시 열면 열람 기록이 남는다).
    setDetail(null);
    setNotice(sentNotice(result));
    setList({ status: "loading" });
    reload();
  };

  const counts = list.status === "ready" ? list.data.counts : null;

  return (
    <Stack>
      <PageHeader
        title="안내 발송 결과"
        description="보낸 안내가 잘 갔는지, 직원이 열어 봤는지 확인하고 실패한 안내는 다시 보내요."
      />

      {notice && <Alert tone="success">{notice}</Alert>}

      {counts && (
        <SummaryCards
          items={[
            { label: "발송 성공", value: counts.sent, unit: "건" },
            { label: "열람", value: counts.read, unit: "건" },
            { label: "미열람", value: counts.unread, unit: "건" },
            {
              label: "확인율",
              value: formatReadRate(counts.readRate),
              unit: counts.readRate == null ? undefined : "%",
            },
          ]}
        />
      )}

      <Card>
        <Stack>
          <Row>
            <DateField>
              <FormField label="시작일">
                <DatePicker
                  value={filters.from}
                  onChange={(event) => changeFilter("from")(event.target.value)}
                />
              </FormField>
            </DateField>
            <DateField>
              <FormField label="종료일">
                <DatePicker
                  value={filters.to}
                  onChange={(event) => changeFilter("to")(event.target.value)}
                />
              </FormField>
            </DateField>
            <SelectField
              label="열람 상태"
              value={filters.readStatus}
              onChange={changeFilter("readStatus")}
              options={READ_STATUS_OPTIONS}
            />
            <SelectField
              label="발송 상태"
              value={filters.deliveryStatus}
              onChange={changeFilter("deliveryStatus")}
              options={DELIVERY_STATUS_OPTIONS}
            />
            <SearchInput
              aria-label="이름 또는 사번 검색"
              placeholder="이름 또는 사번 검색"
              value={keyword}
              onChange={(event) => setKeyword(event.target.value)}
            />
          </Row>
          <Checkbox
            label="안내 후 7일이 지나도 열지 않은 건만 보기"
            checked={filters.unreadOver7Days}
            onChange={(event) =>
              changeFilter("unreadOver7Days")(event.target.checked)
            }
          />
          <Muted>
            기간을 고르지 않으면 최근 30일이에요. 기간은 안내를 만든 날짜(한국
            시각) 기준이에요.
          </Muted>

          {periodError && <Alert tone="error">{periodError}</Alert>}
          {!periodError && list.status === "loading" && (
            <Spinner label="안내 발송 이력을 불러오고 있어요." />
          )}
          {!periodError && list.status === "error" && (
            <ErrorState
              title="안내 발송 이력을 불러오지 못했어요."
              description={getErrorMessage(list.error)}
              onRetry={() => {
                setList({ status: "loading" });
                reload();
              }}
            />
          )}
          {!periodError && list.status === "ready" && (
            <>
              <Muted>조건에 맞는 안내 {list.data.totalCount}건</Muted>
              <GuidanceTable
                rows={list.data.items}
                onSelect={openDetail}
                onRetry={startRetry}
                onResend={resend}
              />
              <Pagination
                page={list.data.page + 1}
                totalPages={list.data.totalPages}
                onPageChange={(next) => {
                  setPage(next - 1);
                  setList({ status: "loading" });
                }}
              />
              <Muted>
                발송에 실패한 안내도 목록에 나오지만 건수와 확인율에는 들어가지
                않아요. 완료되었거나 지정이 취소된 건의 안내는 다시 보낼 수
                없어요.
              </Muted>
            </>
          )}
        </Stack>
      </Card>

      {detail && (
        <GuidancePanel
          key={`panel-${detail.id}`}
          state={detail}
          onRetryLoad={() => openDetail(detail.id)}
          onClose={() => setDetail(null)}
          onRetry={startRetry}
          onResend={resend}
        />
      )}

      {retryTarget && (
        <RetryGuidanceModal
          key={`retry-${retryTarget.notificationId}`}
          target={retryTarget}
          onClose={() => setRetryTarget(null)}
          onSent={handleSent}
          onChanged={reload}
        />
      )}
    </Stack>
  );
}
