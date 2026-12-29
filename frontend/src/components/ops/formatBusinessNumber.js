/** 사업자등록번호를 123-45-67890 형식으로 보여 준다. 입력 중인 값도 받은 만큼만 나눈다. */
export function formatBusinessNumber(value) {
  const digits = value.replace(/\D/g, "").slice(0, 10);
  return [digits.slice(0, 3), digits.slice(3, 5), digits.slice(5)]
    .filter(Boolean)
    .join("-");
}
