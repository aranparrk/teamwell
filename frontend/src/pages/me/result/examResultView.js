import { EXAM_TYPE_LABELS } from "../examScheduleUtils";

/** 공식 판정(judgments)별 화면 문구와 색. 이름은 보건 담당자 화면과 같다. */
export const JUDGMENT_VIEW = {
  NORMAL_A: { label: "정상A", tone: "success" },
  NORMAL_B: { label: "정상B(경계)", tone: "warning" },
  GENERAL_DISEASE_SUSPECTED: { label: "일반 질환의심", tone: "error" },
  HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED: {
    label: "고혈압·당뇨병 질환의심",
    tone: "error",
  },
  UNDER_TREATMENT: { label: "유질환자", tone: "neutral" },
};

/** 검진 이름. 예: "2026년 정기검진" */
export function getExamName({ examYear, examType }) {
  return `${examYear}년 ${EXAM_TYPE_LABELS[examType] ?? examType}`;
}

/** 결과지에서 검진일을 확인하지 못했으면 null로 온다. */
export function formatExaminedOn(examinedOn) {
  return examinedOn ?? "확인되지 않음";
}
