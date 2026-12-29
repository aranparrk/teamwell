import { useEffect, useState } from "react";
import { Copy } from "lucide-react";
import styled from "styled-components";
import { getErrorCode, getErrorMessage } from "../../api/errorMessage";
import { getCompany, resendInvitation } from "../../api/opsCompanyApi";
import StatusBadge from "../../components/display/StatusBadge";
import Alert from "../../components/feedback/Alert";
import ErrorState from "../../components/feedback/ErrorState";
import Modal from "../../components/feedback/Modal";
import Spinner from "../../components/feedback/Spinner";
import Button from "../../components/form/Button";
import IconButton from "../../components/form/IconButton";
import { formatBusinessNumber } from "../../components/ops/formatBusinessNumber";
import CompanyEditForm from "./CompanyEditForm";
import { formatRegisteredDate, getSignupBadge } from "./companyLabels";

const EDIT_FORM_ID = "company-edit-form";

const Stack = styled.div`
  display: grid;
  gap: var(--space-lg);
`;

const SectionTitle = styled.h3`
  margin-block-end: var(--space-sm);
`;

const Details = styled.dl`
  display: grid;
  grid-template-columns: minmax(6rem, 8rem) minmax(0, 1fr);
  align-items: center;
  gap: var(--space-sm) var(--space-md);
  margin: 0;
  padding: var(--space-lg);
  border-radius: var(--radius-md);
  background: var(--color-bg);

  dt {
    color: var(--color-text-muted);
  }

  dd {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: var(--space-sm);
    min-width: 0;
    margin: 0;
    color: var(--color-text-strong);
    overflow-wrap: anywhere;
  }
`;

/**
 * 기업 상세 카드(OPS-03-01·02, API-OPS-004·008·009). 정보 확인과 수정, 초대 보내기를 맡는다.
 * 공통 토스트는 열린 창 뒤에 가려지므로 결과를 창 안에서 알린다.
 * @param {{ companyId: number, onClose: () => void, onChanged: () => void }} props onChanged는 목록을 다시 받아야 할 때 부른다
 */
export default function CompanyDetailModal({ companyId, onClose, onChanged }) {
  const [detail, setDetail] = useState({ status: "loading" });
  const [reloadCount, setReloadCount] = useState(0);
  const [editing, setEditing] = useState(false);
  const [saving, setSaving] = useState(false);
  const [sending, setSending] = useState(false);
  const [notice, setNotice] = useState(null);

  useEffect(() => {
    let ignore = false;
    getCompany(companyId)
      .then((company) => {
        if (!ignore) setDetail({ status: "ready", company });
      })
      .catch((error) => {
        if (!ignore) setDetail({ status: "error", error });
      });
    return () => {
      ignore = true;
    };
  }, [companyId, reloadCount]);

  function refresh() {
    setReloadCount((count) => count + 1);
    onChanged();
  }

  async function handleSend() {
    setSending(true);
    setNotice(null);
    try {
      await resendInvitation(companyId);
      setNotice({ tone: "success", message: "초대 메일이 발송되었습니다." });
    } catch (error) {
      setNotice({ tone: "error", message: getErrorMessage(error) });
    } finally {
      setSending(false);
      // 발송에 실패해도 서버의 초대 상태는 바뀌므로 다시 받는다.
      refresh();
    }
  }

  async function handleCopy(companyCode) {
    try {
      await navigator.clipboard.writeText(companyCode);
      setNotice({ tone: "success", message: "기업코드를 복사했습니다." });
    } catch {
      // 브라우저가 클립보드를 막은 경우다. 코드는 화면에 있으므로 직접 복사하게 안내한다.
      setNotice({
        tone: "error",
        message: "복사하지 못했습니다. 기업코드를 직접 선택해 복사해 주세요.",
      });
    }
  }

  function handleSaved({ invitationStatus }) {
    setEditing(false);
    setNotice({
      tone: "success",
      message:
        invitationStatus === "NOT_SENT"
          ? "기업 정보를 저장했습니다. 초대 메일은 아직 보내지 않았습니다."
          : "기업 정보를 저장했습니다.",
    });
    refresh();
  }

  function handleSaveError(error) {
    // 수정하는 사이에 담당자가 가입했으면 고칠 수 있는 항목이 달라지므로 최신 상태로 되돌린다.
    if (getErrorCode(error) === "INVALID_STATE") {
      setEditing(false);
      setNotice({ tone: "error", message: getErrorMessage(error) });
      refresh();
    }
  }

  const company = detail.status === "ready" ? detail.company : null;
  const joined = company?.signupStatus === "COMPLETED";

  return (
    <Modal
      open
      size="lg"
      title={editing ? "기업 정보 수정" : "기업 상세"}
      closeLabel={editing ? "취소" : "닫기"}
      onClose={() => {
        if (saving) return;
        if (editing) setEditing(false);
        else onClose();
      }}
      actions={
        editing ? (
          <Button type="submit" form={EDIT_FORM_ID} loading={saving}>
            저장
          </Button>
        ) : (
          company && (
            <>
              {!joined && (
                <Button
                  variant="outline"
                  loading={sending}
                  onClick={handleSend}
                >
                  {company.invitationStatus === "NOT_SENT"
                    ? "초대 보내기"
                    : "초대 다시 보내기"}
                </Button>
              )}
              <Button
                disabled={sending}
                onClick={() => {
                  setNotice(null);
                  setEditing(true);
                }}
              >
                정보 수정
              </Button>
            </>
          )
        )
      }
    >
      {detail.status === "loading" && (
        <Spinner label="기업 정보를 불러오는 중입니다." />
      )}
      {detail.status === "error" && (
        <ErrorState
          title="기업 정보를 불러오지 못했습니다."
          description={getErrorMessage(detail.error)}
          onRetry={() => {
            setDetail({ status: "loading" });
            setReloadCount((count) => count + 1);
          }}
        />
      )}
      {company && editing && (
        <CompanyEditForm
          id={EDIT_FORM_ID}
          company={company}
          onSavingChange={setSaving}
          onSaved={handleSaved}
          onError={handleSaveError}
        />
      )}
      {company && !editing && (
        <Stack>
          {notice && <Alert tone={notice.tone}>{notice.message}</Alert>}
          <CompanyInfo company={company} onCopy={handleCopy} />
          <FirstAdminInfo company={company} />
        </Stack>
      )}
    </Modal>
  );
}

function CompanyInfo({ company, onCopy }) {
  return (
    <section>
      <SectionTitle>기업 정보</SectionTitle>
      <Details>
        <dt>기업명</dt>
        <dd>{company.companyName}</dd>
        <dt>사업자등록번호</dt>
        <dd>{formatBusinessNumber(company.businessNumber)}</dd>
        <dt>기업코드</dt>
        <dd>
          {company.companyCode ? (
            <>
              {company.companyCode}
              <IconButton
                icon={Copy}
                size="sm"
                label="기업코드 복사"
                onClick={() => onCopy(company.companyCode)}
              />
            </>
          ) : (
            "최초 담당자 등록 후 발급"
          )}
        </dd>
        <dt>등록일</dt>
        <dd>{formatRegisteredDate(company.createdAt)}</dd>
      </Details>
    </section>
  );
}

function FirstAdminInfo({ company }) {
  const { label, tone } = getSignupBadge(company);
  return (
    <section>
      <SectionTitle>최초 담당자 정보</SectionTitle>
      <Details>
        <dt>이름</dt>
        <dd>{company.firstAdmin?.name ?? "-"}</dd>
        <dt>이메일</dt>
        <dd>{company.firstAdmin?.email ?? "-"}</dd>
        <dt>사원번호</dt>
        <dd>{company.firstAdmin?.employeeNo ?? "-"}</dd>
        <dt>가입 상태</dt>
        <dd>
          <StatusBadge tone={tone}>{label}</StatusBadge>
        </dd>
      </Details>
    </section>
  );
}
