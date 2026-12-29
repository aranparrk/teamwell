/**
 * 숫자만 저장된 휴대전화 번호를 읽기 쉽게 끊는다. 예: "01012345678" → "010-1234-5678"
 * 010 번호 모양이 아니면 받은 값을 그대로 보여 준다.
 */
export default function formatPhoneNumber(phoneNumber) {
  return phoneNumber.replace(/^(01\d)(\d{3,4})(\d{4})$/, "$1-$2-$3");
}
