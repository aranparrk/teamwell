import { useState } from "react";
import styled from "styled-components";
import Alert from "./components/Alert";
import Button from "./components/Button";
import CheckBox from "./components/CheckBox";
import DataTable from "./components/DataTable";
import FormField from "./components/FormField";
import Modal from "./components/Modal";
import PageHeader from "./components/PageHeader";
import StatusBadge from "./components/StatusBadge";
import AppLayout from "./layouts/AppLayout";

const Preview = styled.div`
  display: grid;
  gap: 24px;
`;

const FormPreview = styled.section`
  display: grid;
  gap: 16px;
  width: 100%;
  max-width: 400px;
`;

const ButtonRow = styled.div`
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
`;

// 레이아웃 확인용 메뉴예요. 실제 화면에서는 역할별 메뉴와 라우터 경로를 전달해요.
const menuItems = [
  { label: "운영 대시보드", href: "#dashboard" },
  { label: "기업 관리", href: "#companies" },
];

// key는 행 데이터의 필드명이고, render로 셀 안에 컴포넌트를 넣을 수 있어요.
const columns = [
  { key: "name", header: "기업명" },
  { key: "code", header: "기업코드" },
  {
    key: "inviteStatus",
    header: "초대 발송 상태",
    render: ({ inviteStatus }) => (
      <StatusBadge tone={inviteStatus.tone}>{inviteStatus.label}</StatusBadge>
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

export default function App() {
  // 모달을 열고 닫는 상태는 버튼과 모달을 함께 사용하는 화면에서 관리해요.
  const [modalOpen, setModalOpen] = useState(false);

  return (
    <AppLayout
      userName="박아란"
      roleLabel="서비스 운영자"
      menuItems={menuItems}
      activePath="#companies"
    >
      {/* AppLayout의 헤더와 사이드바 옆에 표시되는 본문이에요. */}
      <Preview>
        <PageHeader
          title="공통 컴포넌트 미리보기"
          actions={
            <Button onClick={() => setModalOpen(true)}>기업 등록</Button>
          }
        />

        <Alert tone="info">
          기업 등록 버튼을 누르면 모달을 열어볼 수 있어요.
        </Alert>

        <FormPreview aria-label="입력 폼 예시">
          <FormField
            label="이메일"
            name="email"
            type="email"
            placeholder="name@example.com"
            required
          />

          <FormField
            label="기업코드"
            name="companyCode"
            defaultValue="ABC"
            error="기업코드를 다시 확인해 주세요."
          />

          <CheckBox name="terms">이용약관에 동의합니다</CheckBox>

          <ButtonRow>
            <Button>기본 버튼</Button>
            <Button variant="secondary">보조 버튼</Button>
            <Button disabled>비활성 버튼</Button>
            <Button loading>로그인</Button>
          </ButtonRow>
        </FormPreview>

        <DataTable label="등록 기업 목록" columns={columns} rows={companies} />
      </Preview>

      {/* 닫기 버튼이나 Esc를 누르면 onClose가 호출돼요. */}
      <Modal
        open={modalOpen}
        title="기업 등록"
        onClose={() => setModalOpen(false)}
      >
        <FormField
          label="기업명"
          name="companyName"
          placeholder="기업명을 입력하세요"
          required
        />
      </Modal>
    </AppLayout>
  );
}
const broken = ;