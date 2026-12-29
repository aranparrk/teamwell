import client from "./client";

/**
 * 개발용 토큰 발급(백엔드 local 프로필 전용, POST /api/v1/dev/tokens).
 * 비밀번호 없이 시드 계정으로 들어갈 때 쓴다. 진짜 로그인은 아래 login()이다.
 * @param {string} email 시드 계정 이메일
 * @returns {Promise<{ accessToken: string, accountId: number, role: string }>}
 */
export async function issueDevToken(email) {
  const response = await client.post("/dev/tokens", { email });
  return response.data;
}

/**
 * 일반 로그인(API-AUTH-001, POST /api/v1/auth/login).
 * 성공하면 서버가 Refresh Token을 HttpOnly 쿠키(TW_REFRESH)로 내려준다. 화면에서는 쿠키를 다루지 않는다.
 * @param {{ email: string, password: string }} credentials
 * @returns {Promise<{ accessToken: string, tokenType: string, expiresAt: string, accountId: number, role: string, companyId: number | null, employeeId: number | null }>}
 * @throws 401 INVALID_CREDENTIALS, 403 FORBIDDEN(비활성·소속 없음), 400 VALIDATION_FAILED
 */
export async function login({ email, password }) {
  const response = await client.post(
    "/auth/login",
    { email, password },
    {
      headers: { "X-CSRF-Protection": "1" },
      // 비밀번호가 틀려서 난 401은 토큰 만료가 아니므로 갱신을 시도하지 않는다.
      skipAuthRefresh: true,
    },
  );
  return response.data.data;
}

/**
 * 로그아웃(API-AUTH-006, POST /api/v1/auth/logout).
 * 서버가 세션을 폐기하고 쿠키(TW_REFRESH)를 지운다. 이미 로그아웃한 상태여도 성공(204)한다.
 * @returns {Promise<void>}
 * @throws 403 FORBIDDEN(쿠키와 토큰이 다른 세션), 네트워크 오류
 */
export async function logout() {
  await client.post("/auth/logout", null, {
    headers: { "X-CSRF-Protection": "1" },
    // 로그아웃하려는데 토큰이 만료됐다고 갱신부터 할 필요는 없다. 쿠키만으로도 로그아웃된다.
    skipAuthRefresh: true,
  });
}

/**
 * 내 정보(API-AUTH-007, GET /api/v1/auth/me). 지금 로그인한 본인 정보만 준다.
 * @returns {Promise<{ accountId: number, email: string, role: string, companyId: number | null, employeeId: number | null, name: string | null, companyName: string | null, phoneNumber: string | null, googleLinked: boolean, passwordConfigured: boolean, emailVerified: boolean }>}
 * @throws 401 AUTH_REQUIRED(로그아웃한 세션), 403 FORBIDDEN(비활성·소속 없음)
 */
export async function getMe() {
  const response = await client.get("/auth/me");
  return response.data.data;
}

/**
 * 로그인 상태 비밀번호 변경(API-AUTH-020, PATCH /api/v1/accounts/me/password).
 * 성공하면 지금 로그인은 그대로 두고 다른 기기의 로그인만 끊는다.
 * @param {{ currentPassword: string, newPassword: string, passwordConfirmation: string }} input
 * @returns {Promise<void>}
 * @throws 401 INVALID_CREDENTIALS(현재 비밀번호 불일치), 400 VALIDATION_FAILED, 409 INVALID_STATE(Google 전용 계정), 429 RATE_LIMITED(여러 번 틀림)
 */
export async function changePassword({
  currentPassword,
  newPassword,
  passwordConfirmation,
}) {
  await client.patch("/accounts/me/password", {
    currentPassword,
    newPassword,
    passwordConfirmation,
  });
}

/**
 * 내 약관 동의 현황(API-AUTH-021, GET /api/v1/accounts/me/term-consents). 약관 본문은 getTerms()로 받는다.
 * @returns {Promise<{ allRequiredAgreed: boolean, items: Array<{ termCode: string, termVersion: string, title: string, required: boolean, agreed: boolean, agreedAt: string | null }> }>}
 * @throws 401 AUTH_REQUIRED(로그아웃한 세션), 403 FORBIDDEN(비활성·소속 없음)
 */
export async function getTermConsents() {
  const response = await client.get("/accounts/me/term-consents");
  return response.data.data;
}

/**
 * 약관 재동의(API-AUTH-022, POST /api/v1/accounts/me/term-consents). 동의 시각은 서버가 기록한다.
 * @param {Array<{ termCode: string, termVersion: string }>} consents 동의한 약관만 보낸다
 * @returns {Promise<Array<{ termCode: string, termVersion: string, agreedAt: string }>>}
 * @throws 409 CONSENT_VERSION_MISMATCH(그 사이 약관이 또 바뀜), 400 VALIDATION_FAILED
 */
export async function agreeToTerms(consents) {
  const response = await client.post("/accounts/me/term-consents", {
    consents,
  });
  return response.data.data.items;
}

// 아래는 가입 전에 부르는 API다. 로그인 전이라 401이 토큰 만료가 아니므로 갱신을 시도하지 않는다.

/**
 * 최초 인사 담당자 초대 링크 확인(API-AUTH-008, POST /api/v1/auth/invitations/verify).
 * 만료·취소된 링크도 오류가 아니라 status로 알려 준다. VALID가 아니면 나머지 값은 null이다.
 * @param {string} invitationToken 메일 링크의 token 값
 * @returns {Promise<{ status: "VALID" | "EXPIRED" | "REVOKED" | "USED" | "INVALID", expiresAt: string | null, signupToken: string | null, registrationType: string | null, employeeNo: string | null, name: string | null, companyName: string | null, invitedEmailMasked: string | null, missingFields: string[] | null }>}
 * @throws 400 VALIDATION_FAILED(토큰 형식 오류)
 */
export async function verifyInvitation(invitationToken) {
  const response = await client.post(
    "/auth/invitations/verify",
    { invitationToken },
    { skipAuthRefresh: true },
  );
  return response.data.data;
}

/**
 * 기업코드·사번 소속 확인(API-AUTH-009, POST /api/v1/auth/affiliations/verify).
 * @param {{ companyCode: string, employeeNo: string }} input
 * @returns {Promise<{ affiliationToken: string, phoneLast4: string, expiresAt: string }>}
 * @throws 404 RESOURCE_NOT_FOUND(기업코드·사번 불일치), 429 RATE_LIMITED, 400 VALIDATION_FAILED
 */
export async function verifyAffiliation({ companyCode, employeeNo }) {
  const response = await client.post(
    "/auth/affiliations/verify",
    { companyCode, employeeNo },
    { skipAuthRefresh: true },
  );
  return response.data.data;
}

/**
 * 가입 인증번호 발송·재발송(API-AUTH-010, POST /api/v1/auth/sms-verifications).
 * @param {string} affiliationToken 소속 확인 증표
 * @returns {Promise<{ verificationToken: string, expiresAt: string, resendAvailableAt: string, remainingAttempts: number }>}
 * @throws 401 AUTH_REQUIRED(소속 확인 만료), 429 RATE_LIMITED, 503 SERVICE_UNAVAILABLE(발송 실패)
 */
export async function sendSmsVerification(affiliationToken) {
  const response = await client.post(
    "/auth/sms-verifications",
    { affiliationToken },
    { skipAuthRefresh: true },
  );
  return response.data.data;
}

/**
 * 가입 인증번호 확인(API-AUTH-011, POST /api/v1/auth/sms-verifications/confirm).
 * @param {{ affiliationToken: string, verificationToken: string, code: string }} input
 * @returns {Promise<{ signupToken: string, registrationType: string, expiresAt: string }>}
 * @throws 400 VALIDATION_FAILED(번호 불일치), 401 AUTH_REQUIRED(만료), 429 RATE_LIMITED(5회 실패)
 */
export async function confirmSmsVerification({
  affiliationToken,
  verificationToken,
  code,
}) {
  const response = await client.post(
    "/auth/sms-verifications/confirm",
    { affiliationToken, verificationToken, code },
    { skipAuthRefresh: true },
  );
  return response.data.data;
}

/**
 * 가입 약관 조회(API-AUTH-012, GET /api/v1/auth/terms).
 * @returns {Promise<Array<{ termCode: string, termVersion: string, title: string, content: string, required: boolean }>>}
 */
export async function getTerms() {
  const response = await client.get("/auth/terms", { skipAuthRefresh: true });
  return response.data.data.items;
}

/**
 * 이메일·비밀번호 회원가입(API-AUTH-013, POST /api/v1/auth/registrations).
 * @param {{ signupToken: string, email: string, password: string, passwordConfirmation: string, consents: Array<{ termCode: string, termVersion: string }>, profile?: object }} input profile은 최초 인사 담당자만 보낸다
 * @returns {Promise<{ accountId: number, role: string, registrationType: string, loginRequired: boolean }>}
 * @throws 401 AUTH_REQUIRED(가입 증표 만료), 409 DUPLICATE_RESOURCE(이미 쓰는 이메일), 409 INVALID_STATE(약관 변경 등), 400 VALIDATION_FAILED
 */
export async function register({
  signupToken,
  email,
  password,
  passwordConfirmation,
  consents,
  profile,
}) {
  const response = await client.post(
    "/auth/registrations",
    { signupToken, email, password, passwordConfirmation, consents, profile },
    { headers: { "X-CSRF-Protection": "1" }, skipAuthRefresh: true },
  );
  return response.data.data;
}

/**
 * Google 회원가입(API-AUTH-014, POST /api/v1/auth/registrations/google). 비밀번호 없는 계정이 만들어진다.
 * @param {{ signupToken: string, googleProofToken: string, consents: Array<{ termCode: string, termVersion: string }>, profile?: object }} input 결과 교환(API-AUTH-004)에서 받은 값
 * @returns {Promise<{ accountId: number, role: string, registrationType: string, loginRequired: boolean }>}
 * @throws 401 AUTH_REQUIRED(증표 만료), 409 DUPLICATE_RESOURCE(이미 쓰는 이메일·Google 계정), 409 INVALID_STATE(약관 변경, 확인되지 않은 Google 이메일), 400 VALIDATION_FAILED
 */
export async function registerWithGoogle({
  signupToken,
  googleProofToken,
  consents,
  profile,
}) {
  const response = await client.post(
    "/auth/registrations/google",
    { signupToken, googleProofToken, consents, profile },
    { headers: { "X-CSRF-Protection": "1" }, skipAuthRefresh: true },
  );
  return response.data.data;
}

/**
 * 재소속용 본인 확인(API-AUTH-015, POST /api/v1/auth/reaffiliations/identity). 로그인되지는 않는다.
 * @param {{ email: string, password: string }} credentials 이전 회사에서 쓰던 계정
 * @returns {Promise<{ accountProofToken: string, expiresAt: string }>}
 * @throws 401 INVALID_CREDENTIALS, 403 FORBIDDEN(비활성·운영자), 409 INVALID_STATE(이전 소속이 남음), 429 RATE_LIMITED
 */
export async function verifyReaffiliationIdentity({ email, password }) {
  const response = await client.post(
    "/auth/reaffiliations/identity",
    { email, password },
    { skipAuthRefresh: true },
  );
  return response.data.data;
}

/**
 * 기존 계정을 새 회사에 연결(API-AUTH-016, POST /api/v1/auth/reaffiliations).
 * 최초 인사 담당자는 바로 로그인되어 login이 오고, 임직원은 login이 null이라 다시 로그인해야 한다.
 * @param {{ signupToken: string, accountProofToken: string, profile?: object }} input profile은 최초 인사 담당자만 보낸다
 * @returns {Promise<{ accountId: number, role: string, registrationType: string, loginRequired: boolean, login: object | null }>}
 * @throws 401 AUTH_REQUIRED(증표 만료), 403 FORBIDDEN, 409 INVALID_STATE(이전 소속이 남음·명부 상태), 409 DUPLICATE_RESOURCE(명부에 다른 계정이 연결됨), 400 VALIDATION_FAILED
 */
export async function reaffiliate({ signupToken, accountProofToken, profile }) {
  const response = await client.post(
    "/auth/reaffiliations",
    { signupToken, accountProofToken, profile },
    { headers: { "X-CSRF-Protection": "1" }, skipAuthRefresh: true },
  );
  return response.data.data;
}

/**
 * Google 인증 시작(API-AUTH-002, POST /api/v1/auth/google/authorizations).
 * @param {{ purpose: "LOGIN" | "SIGNUP" | "REAFFILIATION" | "LINK", signupToken?: string, consents?: Array<object>, profile?: object, currentPassword?: string }} body SIGNUP은 signupToken·consents(·profile), REAFFILIATION은 signupToken(·profile), LINK는 currentPassword가 필요하다
 * @returns {Promise<{ authorizationUrl: string, expiresAt: string }>} 브라우저가 이동할 Google 주소
 * @throws 401 AUTH_REQUIRED(가입 증표 만료), 401 INVALID_CREDENTIALS(현재 비밀번호 불일치), 409 INVALID_STATE(이미 연결됨), 429 RATE_LIMITED, 503 SERVICE_UNAVAILABLE(서버에 Google 설정 없음)
 */
export async function startGoogleAuthorization(body) {
  const response = await client.post("/auth/google/authorizations", body, {
    headers: { "X-CSRF-Protection": "1" },
    // 연결(LINK)만 로그인한 상태에서 부르므로 토큰이 만료됐으면 갱신하고 다시 보낸다.
    skipAuthRefresh: body.purpose !== "LINK",
  });
  return response.data.data;
}

/**
 * Google 인증 결과 교환(API-AUTH-004, POST /api/v1/auth/google/exchange). 같은 결과는 한 번만 받을 수 있다.
 * @returns {Promise<{ status: "AUTHENTICATED" | "SIGNUP_VERIFIED" | "REAFFILIATION_VERIFIED" | "LINKED" | "CANCELLED" | "FAILED", purpose: "LOGIN" | "SIGNUP" | "REAFFILIATION" | "LINK", login: object | null, signupToken: string | null, registrationType: string | null, consents: Array<object> | null, profile: object | null, googleProofToken: string | null, accountProofToken: string | null }>}
 * @throws 401 AUTH_REQUIRED(만료되거나 이미 쓴 결과), 401 INVALID_CREDENTIALS(연결된 계정 없음), 403 FORBIDDEN(비활성·소속 없음), 409 DUPLICATE_RESOURCE(다른 계정에 연결된 Google), 409 INVALID_STATE(재소속인데 이전 소속이 남음)
 */
export async function exchangeGoogleResult() {
  const response = await client.post("/auth/google/exchange", null, {
    headers: { "X-CSRF-Protection": "1" },
    skipAuthRefresh: true,
  });
  return response.data.data;
}

/**
 * 비밀번호 재설정 인증번호 요청(API-AUTH-017, POST /api/v1/auth/password-resets).
 * 가입된 이메일이 아니어도 같은 모양으로 성공한다. 가입 여부를 알려 주지 않으려는 것이다.
 * @param {string} email 로그인 이메일
 * @returns {Promise<{ resetToken: string, expiresAt: string, resendAvailableAt: string, message: string }>}
 * @throws 429 RATE_LIMITED(요청이 너무 많음), 400 VALIDATION_FAILED
 */
export async function requestPasswordReset(email) {
  const response = await client.post(
    "/auth/password-resets",
    { email },
    { skipAuthRefresh: true },
  );
  return response.data.data;
}

/**
 * 비밀번호 재설정 인증번호 재발송(API-AUTH-018, POST /api/v1/auth/password-resets/resend).
 * @param {string} resetToken 재설정 증표
 * @returns {Promise<{ resendAvailableAt: string, message: string }>}
 * @throws 429 RATE_LIMITED(30초 전, 횟수 초과)
 */
export async function resendPasswordResetCode(resetToken) {
  const response = await client.post(
    "/auth/password-resets/resend",
    { resetToken },
    { skipAuthRefresh: true },
  );
  return response.data.data;
}

/**
 * 비밀번호 재설정 완료(API-AUTH-019, POST /api/v1/auth/password-resets/complete).
 * 성공하면 서버가 그 계정의 로그인을 모두 끊는다. 새로 로그인시키지는 않는다.
 * @param {{ resetToken: string, smsCode: string, newPassword: string, passwordConfirmation: string }} input
 * @returns {Promise<void>}
 * @throws 400 VALIDATION_FAILED(입력값 오류, 인증번호 불일치·만료), 429 RATE_LIMITED(5회 실패)
 */
export async function completePasswordReset({
  resetToken,
  smsCode,
  newPassword,
  passwordConfirmation,
}) {
  await client.post(
    "/auth/password-resets/complete",
    { resetToken, smsCode, newPassword, passwordConfirmation },
    { skipAuthRefresh: true },
  );
}
