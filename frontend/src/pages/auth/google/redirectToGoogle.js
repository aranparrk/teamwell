/**
 * 브라우저를 Google 로그인 화면으로 보낸다. 우리 앱 밖으로 나가는 이동이라 React Router를 쓰지 않는다(FE-11 예외).
 * @param {string} authorizationUrl 서버가 만들어 준 Google 주소(API-AUTH-002)
 */
export default function redirectToGoogle(authorizationUrl) {
  window.location.assign(authorizationUrl);
}
