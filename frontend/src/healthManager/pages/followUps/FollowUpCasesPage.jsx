import { useState } from "react";
import Alert from "../../../components/feedback/Alert";
import PageHeader from "../../../components/layout/PageHeader";
import Tabs from "../../../components/navigation/Tabs";
import SelectField from "../../components/SelectField";
import { Row, Stack } from "../../components/ui";
import { getYearOptions } from "../examResults/examResultLabels";
import CandidateList from "./CandidateList";
import FollowUpCaseList from "./FollowUpCaseList";

/**
 * 사후관리 대상자 화면(HEALTH-03). 대상자 목록과 지정 후보 목록을 탭으로 나눠 보여 줘요.
 * 후보를 지정하면 두 목록을 다시 받고 대상자 탭으로 옮겨요.
 */
export default function FollowUpCasesPage() {
  const [thisYear] = useState(() => new Date().getFullYear());
  const [examYear, setExamYear] = useState(String(thisYear));
  const [tab, setTab] = useState("cases");
  const [reloadCount, setReloadCount] = useState(0);
  const [notice, setNotice] = useState("");

  const handleDesignated = (candidate) => {
    setNotice(`${candidate.employeeName}님을 사후관리 대상으로 지정했어요.`);
    setReloadCount((count) => count + 1);
    setTab("cases");
  };

  return (
    <Stack>
      <PageHeader title="사후관리 대상자" />

      {notice && <Alert tone="success">{notice}</Alert>}

      <Row>
        <SelectField
          label="검진 연도"
          value={examYear}
          onChange={setExamYear}
          options={getYearOptions(thisYear).map((year) => ({
            value: String(year),
            label: `${year}년`,
          }))}
        />
      </Row>

      <Tabs
        label="사후관리 보기"
        value={tab}
        onChange={(next) => {
          setTab(next);
          setNotice("");
        }}
        items={[
          {
            value: "cases",
            label: "사후관리 대상자",
            content: (
              <FollowUpCaseList
                key={examYear}
                examYear={examYear}
                reloadCount={reloadCount}
              />
            ),
          },
          {
            value: "candidates",
            label: "지정 후보",
            content: (
              <CandidateList
                key={examYear}
                examYear={examYear}
                reloadCount={reloadCount}
                onDesignated={handleDesignated}
              />
            ),
          },
        ]}
      />
    </Stack>
  );
}
