import { useState } from "react";
import {
  Building2,
  CircleAlert,
  Info,
  LayoutGrid,
  Mail,
  PanelTop,
  Plus,
  Users,
} from "lucide-react";
import styled from "styled-components";
import Icon from "./components/Icon";
import Card from "./components/display/Card";
import Chart from "./components/display/Chart";
import DataTable from "./components/display/DataTable";
import Divider from "./components/display/Divider";
import ProgressBar from "./components/display/ProgressBar";
import StatCard from "./components/display/StatCard";
import StatusBadge from "./components/display/StatusBadge";
import Tooltip from "./components/display/Tooltip";
import Alert from "./components/feedback/Alert";
import ConfirmDialog from "./components/feedback/ConfirmDialog";
import EmptyState from "./components/feedback/EmptyState";
import ErrorState from "./components/feedback/ErrorState";
import Modal from "./components/feedback/Modal";
import Skeleton from "./components/feedback/Skeleton";
import Spinner from "./components/feedback/Spinner";
import Toast from "./components/feedback/Toast";
import Button from "./components/form/Button";
import Checkbox from "./components/form/Checkbox";
import DatePicker from "./components/form/DatePicker";
import FileUpload from "./components/form/FileUpload";
import FormField from "./components/form/FormField";
import IconButton from "./components/form/IconButton";
import Input from "./components/form/Input";
import PasswordInput from "./components/form/PasswordInput";
import Radio from "./components/form/Radio";
import SearchInput from "./components/form/SearchInput";
import Select from "./components/form/Select";
import Switch from "./components/form/Switch";
import Textarea from "./components/form/Textarea";
import PageHeader from "./components/layout/PageHeader";
import Dropdown from "./components/navigation/Dropdown";
import Pagination from "./components/navigation/Pagination";
import Tabs from "./components/navigation/Tabs";
import AppLayout from "./layouts/AppLayout";

const Stack = styled.div`
  display: grid;
  gap: var(--space-grid);
`;

const Stats = styled(Stack)`
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 220px), 1fr));
`;

const Examples = styled(Stack)`
  grid-template-columns: minmax(0, 1.4fr) minmax(0, 1fr);
  margin-block-end: var(--space-grid);

  @media (max-width: 1050px) {
    grid-template-columns: minmax(0, 1fr);
  }
`;

const ChartSummary = styled.div`
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: var(--space-sm);

  strong {
    display: block;
    font-family: var(--font-family-number);
    font-weight: var(--font-weight-bold);
    font-size: var(--font-size-num-summary);
    line-height: var(--line-height-display);
  }

  small {
    color: var(--color-text-caption);
    font-size: var(--font-size-caption);
  }
`;

const ProgressExamples = styled.ul`
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) auto;
  column-gap: var(--space-md);
  padding: 0;
  margin: var(--space-xs) 0 0;
  list-style: none;

  li {
    display: grid;
    grid-column: 1 / -1;
    grid-template-columns: subgrid;
    align-items: center;
    min-height: calc(var(--layout-button-lg-height) + var(--space-xs));
  }

  li + li {
    border-block-start: 1px solid var(--color-panel-line);
  }
`;

const Caption = styled.p`
  color: var(--color-text-caption);
`;

const Row = styled.div`
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-sm);
`;

const TableActions = styled(Row)`
  flex-wrap: nowrap;
  width: min(420px, 100%);

  > :first-child {
    flex: 1 1 310px;
    width: auto;
  }

  > :last-child {
    flex: none;
  }

  @media (max-width: 520px) {
    flex-direction: column;
    align-items: flex-start;

    > :first-child {
      flex-basis: auto;
      width: 100%;
    }
  }
`;

const FormPreview = styled(Stack)`
  max-width: var(--layout-dialog-max-width);
`;

const RadioGroup = styled.fieldset`
  display: grid;
  gap: var(--space-sm);
  padding: var(--space-sm) 0 0;
  margin: 0;
  border: 0;
`;

const groups = [
  { value: "data", label: "데이터 및 탐색", icon: LayoutGrid },
  { value: "form", label: "입력 및 조작", icon: PanelTop },
  { value: "feedback", label: "피드백", icon: CircleAlert },
];

const columns = [
  { key: "name", header: "기업명" },
  { key: "code", header: "기업코드" },
  {
    key: "inviteStatus",
    header: "초대 발송 상태",
    render: ({ inviteStatus }) => (
      <StatusBadge tone={inviteStatus.tone} showIcon={false}>
        {inviteStatus.label}
      </StatusBadge>
    ),
  },
];

const companies = [
  {
    id: 1,
    name: "한빛테크놀로지",
    code: "TW-001",
    inviteStatus: { label: "발송 완료", tone: "success" },
  },
  {
    id: 2,
    name: "다온금융그룹",
    code: "TW-002",
    inviteStatus: { label: "미발송", tone: "neutral" },
  },
  {
    id: 3,
    name: "세림바이오",
    code: "TW-003",
    inviteStatus: { label: "발송 실패", tone: "danger" },
  },
];

const screeningData = [42, 54, 48, 68, 72, 66, 84].map((value, index) => ({
  label: `${index + 1}월`,
  value,
}));

const progressExamples = [
  { label: "완료 상태", value: 100, tone: "success", status: "완료" },
  { label: "진행 상태", value: 65, tone: "info", status: "진행 중" },
  { label: "대기 상태", value: 0, tone: "warning", status: "대기" },
];

function DataPreview() {
  const [query, setQuery] = useState("");
  const [page, setPage] = useState(1);
  const pageSize = 2;
  const keyword = query.trim().toLowerCase();
  const matches = companies.filter(
    ({ name, code }) =>
      name.toLowerCase().includes(keyword) ||
      code.toLowerCase().includes(keyword),
  );

  return (
    <Stack>
      <Stats>
        <StatCard
          label="등록 기업"
          value={companies.length}
          unit="개"
          icon={Building2}
        />
        <StatCard label="검진 참여" value={128} unit="명" icon={Users} />
        <StatCard label="확인 필요" value={2} unit="건" icon={Mail} />
      </Stats>

      <Examples>
        <Card title="월별 검진 참여">
          <ChartSummary>
            <div>
              <strong>
                {screeningData.reduce((sum, entry) => sum + entry.value, 0)}
              </strong>
              <small>최근 7개월 합계</small>
            </div>
            <StatusBadge tone="success" showIcon={false}>
              집계 완료
            </StatusBadge>
          </ChartSummary>
          <Chart
            label="월별 검진 참여 인원"
            data={screeningData}
            variant="columns"
            maxValue={100}
            formatValue={(value) => `${value}명`}
          />
        </Card>

        <Card title="진행률 및 상태">
          <Caption>진행률과 상태 배지를 함께 표시합니다.</Caption>
          <ProgressExamples role="list">
            {progressExamples.map(({ label, value, tone, status }) => (
              <li key={label}>
                <strong>{label}</strong>
                <ProgressBar label={label} value={value} max={100} />
                <StatusBadge tone={tone} showIcon={false}>
                  {status}
                </StatusBadge>
              </li>
            ))}
          </ProgressExamples>
        </Card>
      </Examples>

      <Card
        title="등록 기업 목록"
        actions={
          <TableActions>
            <SearchInput
              aria-label="등록 기업 검색"
              placeholder="기업명 또는 기업코드 검색"
              value={query}
              onChange={(event) => {
                setQuery(event.target.value);
                setPage(1);
              }}
            />
            <Dropdown
              label="목록 설정"
              items={[
                {
                  id: "reset",
                  label: "검색 초기화",
                  onSelect: () => {
                    setQuery("");
                    setPage(1);
                  },
                },
              ]}
            />
          </TableActions>
        }
      >
        <Stack>
          {matches.length > 0 ? (
            <DataTable
              bleed
              label="등록 기업 목록"
              columns={columns}
              rows={matches.slice((page - 1) * pageSize, page * pageSize)}
            />
          ) : (
            <EmptyState
              title="검색 결과가 없어요."
              description="검색어를 확인해 주세요."
            />
          )}
          <Pagination
            page={page}
            totalPages={Math.ceil(matches.length / pageSize)}
            onPageChange={setPage}
          />
        </Stack>
      </Card>

      <Card
        title="탭"
        actions={
          <Tooltip content="방향키로 탭 사이를 이동할 수 있어요." align="end">
            <IconButton icon={Info} size="sm" label="탭 사용 안내" />
          </Tooltip>
        }
      >
        <Tabs
          label="탭 예시"
          items={[
            {
              value: "overview",
              label: "개요",
              content: <Caption>첫 번째 탭의 콘텐츠입니다.</Caption>,
            },
            {
              value: "details",
              label: "상세",
              content: <Caption>두 번째 탭의 콘텐츠입니다.</Caption>,
            },
          ]}
        />
      </Card>
    </Stack>
  );
}

function InputPreview() {
  return (
    <Card title="입력 및 조작">
      <FormPreview>
        <FormField label="이메일" required>
          <Input type="email" placeholder="이메일을 입력해 주세요." />
        </FormField>

        <FormField label="기업코드" error="기업코드를 다시 확인해 주세요.">
          <Input defaultValue="TW-001" />
        </FormField>

        <FormField label="비밀번호" required>
          <PasswordInput autoComplete="current-password" />
        </FormField>

        <FormField label="부서" required>
          <Select
            placeholder="부서를 선택해 주세요."
            defaultValue=""
            options={[
              { value: "hr", label: "인사팀" },
              { value: "development", label: "개발팀" },
            ]}
          />
        </FormField>

        <FormField
          label="상담 내용"
          helperText="최대 500자까지 입력할 수 있습니다."
        >
          <Textarea maxLength={500} />
        </FormField>

        <FormField label="검진 예정일">
          <DatePicker />
        </FormField>

        <FormField
          label="검진 결과 파일"
          helperText="PDF 또는 엑셀 파일을 선택해 주세요."
        >
          <FileUpload accept=".pdf,.xls,.xlsx" />
        </FormField>

        <Checkbox label="서비스 이용약관에 동의합니다." />
        <Checkbox label="선택된 비활성화 상태" defaultChecked disabled />
        <RadioGroup>
          <legend>상담 방식</legend>
          <Row>
            <Radio
              name="consultation"
              value="offline"
              label="대면"
              defaultChecked
            />
            <Radio name="consultation" value="online" label="비대면" />
          </Row>
        </RadioGroup>
        <Switch label="이메일 알림" defaultChecked />

        <Divider />
        <Row>
          <Button>기본 버튼</Button>
          <Button variant="secondary">보조 버튼</Button>
          <Button disabled>비활성 버튼</Button>
          <Button loading>처리 중</Button>
        </Row>
      </FormPreview>
    </Card>
  );
}

function FeedbackPreview({ onConfirm }) {
  return (
    <Stack>
      <Alert tone="info">검진 내역을 확인할 수 있어요.</Alert>
      <Alert tone="warning">검진 결과 제출 기한이 다가오고 있어요.</Alert>
      <Card title="로딩 상태">
        <Stack>
          <Spinner />
          <Skeleton width="60%" />
        </Stack>
      </Card>
      <Card title="조회 실패 예시">
        <ErrorState onRetry={onConfirm} />
      </Card>
    </Stack>
  );
}

export default function App() {
  const [group, setGroup] = useState("data");
  const [modalOpen, setModalOpen] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [toast, setToast] = useState(null);

  function showToast(message, tone = "success") {
    setToast({ message, tone });
  }

  const examples = {
    data: <DataPreview />,
    form: <InputPreview />,
    feedback: <FeedbackPreview onConfirm={() => setConfirmOpen(true)} />,
  };

  return (
    <AppLayout
      userName="박아란"
      roleLabel="컴포넌트 미리보기"
      menuItems={groups.map(({ value, label, icon }) => ({
        href: `#${value}`,
        label,
        icon,
        onClick: (event) => {
          event.preventDefault();
          setGroup(value);
        },
      }))}
      activePath={`#${group}`}
    >
      <PageHeader
        title="공통 컴포넌트 미리보기"
        breadcrumbs={[
          { label: "TeamWell", href: "/" },
          { label: "공통 컴포넌트" },
        ]}
        actions={
          <Button
            leftIcon={<Icon icon={Plus} size="menu" />}
            onClick={() => setModalOpen(true)}
          >
            모달 열기
          </Button>
        }
      />

      {groups.map(({ value, label }) => (
        <section key={value} aria-label={label} hidden={group !== value}>
          {examples[value]}
        </section>
      ))}

      <Modal
        open={modalOpen}
        title="입력 모달 예시"
        onClose={() => setModalOpen(false)}
        actions={
          <Button type="submit" form="preview-form">
            확인
          </Button>
        }
      >
        <form
          id="preview-form"
          onSubmit={(event) => {
            event.preventDefault();
            event.currentTarget.reset();
            setModalOpen(false);
            showToast("입력 모달 예시를 완료했어요.");
          }}
        >
          <FormField
            label="기업명"
            name="companyName"
            placeholder="기업명을 입력하세요"
            required
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={confirmOpen}
        title="다시 시도하시겠어요?"
        onCancel={() => setConfirmOpen(false)}
        onConfirm={() => {
          setConfirmOpen(false);
          showToast("다시 시도했어요.", "info");
        }}
      >
        데이터를 다시 불러옵니다.
      </ConfirmDialog>

      <Toast tone={toast?.tone} onDismiss={() => setToast(null)}>
        {toast?.message}
      </Toast>
    </AppLayout>
  );
}
