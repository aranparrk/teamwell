import { useEffect, useState } from "react";
import { getErrorMessage } from "../../../api/errorMessage";
import { getFollowUpCandidates } from "../../../api/followUpApi";
import Alert from "../../../components/feedback/Alert";
import ErrorState from "../../../components/feedback/ErrorState";
import Spinner from "../../../components/feedback/Spinner";
import Pagination from "../../../components/navigation/Pagination";
import { Card, Muted, Stack } from "../../components/ui";
import { PAGE_SIZE } from "../examResults/examResultLabels";
import CandidateTable from "./CandidateTable";
import DesignateModal from "./DesignateModal";

/**
 * 사후관리 후보 목록과 지정 창(API-HEALTH-006, 007).
 * 승인된 최신 정기검진 결과지 중 질환의심·유질환자 판정이 있고 아직 대상이 아닌 직원이에요.
 * reloadCount가 바뀌면 다시 받고, 지정에 성공하면 onDesignated(후보)를 불러요.
 */
export default function CandidateList({ examYear, reloadCount, onDesignated }) {
  const [page, setPage] = useState(0);
  const [list, setList] = useState({ status: "loading" });
  const [retryCount, setRetryCount] = useState(0);
  const [target, setTarget] = useState(null);

  useEffect(() => {
    let ignore = false;
    getFollowUpCandidates({
      examYear: Number(examYear),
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
  }, [examYear, page, reloadCount, retryCount]);

  const reload = () => {
    setList({ status: "loading" });
    setRetryCount((count) => count + 1);
  };

  return (
    <Card>
      <Stack>
        <Alert>
          다른 보건 담당자가 있으면 본인의 결과지는 후보에 나오지 않아요.
          질환의심 판정이 먼저 보여요.
        </Alert>

        {list.status === "loading" && (
          <Spinner label="후보를 불러오고 있어요." />
        )}
        {list.status === "error" && (
          <ErrorState
            title="후보를 불러오지 못했어요."
            description={getErrorMessage(list.error)}
            onRetry={reload}
          />
        )}
        {list.status === "ready" && (
          <>
            <Muted>지정할 수 있는 후보 {list.data.totalCount}명</Muted>
            <CandidateTable rows={list.data.items} onDesignate={setTarget} />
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

      {target && (
        <DesignateModal
          key={target.submissionId}
          candidate={target}
          onClose={({ refresh }) => {
            setTarget(null);
            if (refresh) reload();
          }}
          onDesignated={(candidate) => {
            setTarget(null);
            onDesignated(candidate);
          }}
        />
      )}
    </Card>
  );
}
