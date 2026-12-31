import { useCallback, useEffect, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router";
import { getErrorMessage } from "../../../api/errorMessage";
import {
  getFollowUpDraft,
  getFollowUpDrafts,
} from "../../../api/followUpDraftApi";
import Alert from "../../../components/feedback/Alert";
import ErrorState from "../../../components/feedback/ErrorState";
import Spinner from "../../../components/feedback/Spinner";
import PageHeader from "../../../components/layout/PageHeader";
import Pagination from "../../../components/navigation/Pagination";
import { Card, Muted, Stack } from "../../components/ui";
import { PAGE_SIZE } from "../examResults/examResultLabels";
import DraftPanel from "./DraftPanel";
import DraftTable from "./DraftTable";

/**
 * AI 분석 및 검토 화면(HEALTH-04). 아직 보내지 않은 안내 초안을 모아 보여 주고,
 * 이름을 누르면 상세 창에서 읽고 고치고 검토 완료한 뒤 보낼 수 있어요.
 * 목록은 열람 기록을 남기지 않고, 상세는 서버가 남긴다.
 */
export default function AiReviewsPage() {
  const [page, setPage] = useState(0);
  const [list, setList] = useState({ status: "loading" });
  const [reloadCount, setReloadCount] = useState(0);
  const [detail, setDetail] = useState(null);

  useEffect(() => {
    let ignore = false;
    getFollowUpDrafts({ unsent: true, page, size: PAGE_SIZE })
      .then((data) => {
        if (!ignore) setList({ status: "ready", data });
      })
      .catch((error) => {
        if (!ignore) setList({ status: "error", error });
      });
    return () => {
      ignore = true;
    };
  }, [page, reloadCount]);

  // 상세는 서버가 열람 기록을 남기니 effect가 아니라 클릭할 때 한 번만 불러요.
  const openDetail = useCallback(async (draftId) => {
    setDetail({ id: draftId, status: "loading" });
    try {
      const data = await getFollowUpDraft(draftId);
      setDetail((current) =>
        current?.id === draftId
          ? { id: draftId, status: "ready", data }
          : current,
      );
    } catch (error) {
      setDetail((current) =>
        current?.id === draftId
          ? { id: draftId, status: "error", error }
          : current,
      );
    }
  }, []);

  // 다른 화면에서 만들거나 고른 글은 바로 연다. 열람 기록이 두 번 남지 않게 한 번만 열고,
  // 새로고침·뒤로 가기에서 다시 열리지 않게 넘겨받은 값은 지운다.
  const location = useLocation();
  const navigate = useNavigate();
  const requestedDraftId = location.state?.draftId;
  const openedDraftId = useRef(null);
  useEffect(() => {
    if (!requestedDraftId || openedDraftId.current === requestedDraftId) return;
    openedDraftId.current = requestedDraftId;
    openDetail(requestedDraftId);
    navigate(".", { replace: true, state: null });
  }, [requestedDraftId, openDetail, navigate]);

  return (
    <Stack>
      <PageHeader
        title="AI 분석 및 검토"
        description="안내문을 읽고 고친 뒤 검토 완료해야 직원에게 보낼 수 있어요."
      />
      <Alert>
        초안은 사후관리 대상자 화면에서 &quot;AI 초안 만들기&quot;나 &quot;직접
        작성하기&quot;로 만들어요. AI는 초안까지만 만들고, 보내기는 담당자가
        직접 해요.
      </Alert>

      <Card>
        <Stack>
          {list.status === "loading" && (
            <Spinner label="안내 초안을 불러오고 있어요." />
          )}
          {list.status === "error" && (
            <ErrorState
              title="안내 초안을 불러오지 못했어요."
              description={getErrorMessage(list.error)}
              onRetry={() => {
                setList({ status: "loading" });
                setReloadCount((count) => count + 1);
              }}
            />
          )}
          {list.status === "ready" && (
            <>
              <Muted>보내지 않은 초안 {list.data.totalCount}건</Muted>
              <DraftTable rows={list.data.items} onSelect={openDetail} />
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
        <DraftPanel
          key={detail.id}
          state={detail}
          onRetry={() => openDetail(detail.id)}
          onClose={() => setDetail(null)}
          onSent={() => setReloadCount((count) => count + 1)}
        />
      )}
    </Stack>
  );
}
