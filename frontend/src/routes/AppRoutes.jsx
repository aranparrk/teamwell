import { Navigate, Route, Routes } from "react-router";
import App from "../App";
import { useAuth } from "../auth/AuthContext";
import { MY_HEALTH_ROLES, ROLES, ROLE_AREAS, getHomePath } from "../auth/roles";
import Spinner from "../components/feedback/Spinner";
import DevLoginPage from "../pages/auth/DevLoginPage";
import GoogleCompletePage from "../pages/auth/google/GoogleCompletePage";
import InvitationAcceptPage from "../pages/auth/invitation/InvitationAcceptPage";
import LoginPage from "../pages/auth/LoginPage";
import CorpExamAssignmentsPage from "../pages/corp/CorpExamAssignmentsPage";
import CompanyCodePage from "../pages/corp/CompanyCodePage";
import EmployeeManagementPage from "../pages/corp/EmployeeManagementPage";
import EmployeeExcelUploadPage from "../pages/corp/EmployeeExcelUploadPage";
import CorpDashboardPage from "../pages/corp/CorpDashboardPage";
import CorpExamRemindersPage from "../pages/corp/CorpExamRemindersPage";
import RoleManagementPage from "../pages/corp/RoleManagementPage";
import PasswordResetPage from "../pages/auth/passwordReset/PasswordResetPage";
import SignupPage from "../pages/auth/signup/SignupPage";
import AiReviewsPage from "../healthManager/pages/aiReviews/AiReviewsPage";
import DashboardPage from "../healthManager/pages/dashboard/DashboardPage";
import ExamResultsPage from "../healthManager/pages/examResults/ExamResultsPage";
import FollowUpCasesPage from "../healthManager/pages/followUps/FollowUpCasesPage";
import GuidancesPage from "../healthManager/pages/guidances/GuidancesPage";
import GuidanceDetailPage from "../pages/me/guidance/GuidanceDetailPage";
import GuidanceListPage from "../pages/me/guidance/GuidanceListPage";
import MyHealthHomePage from "../pages/me/MyHealthHomePage";
import ExamResultDetailPage from "../pages/me/result/ExamResultDetailPage";
import ExamResultListPage from "../pages/me/result/ExamResultListPage";
import ExamSubmissionPage from "../pages/me/submission/ExamSubmissionPage";
import SubmissionHistoryPage from "../pages/me/submission/SubmissionHistoryPage";
import MyPage from "../pages/myPage/MyPage";
import NotFoundPage from "../pages/NotFoundPage";
import CompanyRegistrationPage from "../pages/ops/CompanyRegistrationPage";
import CompanyListPage from "../pages/ops/CompanyListPage";
import OpsDashboardPage from "../pages/ops/OpsDashboardPage";
import PlaceholderPage from "../pages/PlaceholderPage";
import AppShell from "./AppShell";
import { MENUS, flattenMenus } from "./menus";
import RequireAuth from "./RequireAuth";

// 영역별 메뉴마다 빈 화면 자리를 만든다. 담당자는 element를 실제 화면으로 바꾸고, 하위 화면(상세 등)을 추가한다.
function placeholderRoutes(area) {
  return flattenMenus(MENUS[area]).map(
    ({ label, title = label, path, implemented }) => {
      if (implemented) return null;
      const child = path.split("/").slice(2).join("/");
      return child ? (
        <Route
          key={path}
          path={child}
          element={<PlaceholderPage title={title} />}
        />
      ) : (
        <Route key={path} index element={<PlaceholderPage title={title} />} />
      );
    },
  );
}

// "/"로 오면 로그인 상태에 맞는 첫 화면으로 보낸다.
function HomeRedirect() {
  const { status, account } = useAuth();
  if (status === "loading") {
    return <Spinner label="로그인 정보를 확인하고 있어요." />;
  }
  if (status === "anonymous") {
    return <Navigate to="/login" replace />;
  }
  return <Navigate to={getHomePath(account.role)} replace />;
}

// 마이페이지는 네 역할이 같은 주소를 쓰므로, 사이드바 메뉴는 로그인한 역할의 것을 보여 준다.
function MyPageShell() {
  const { account } = useAuth();
  return <AppShell area={ROLE_AREAS[account.role]} />;
}

/**
 * 전체 라우트 목록. 라우트는 이 파일 한 곳에서만 관리한다(FE-12). 이 파일은 공통 파일이다(COM-05).
 */
export default function AppRoutes() {
  return (
    <Routes>
      <Route path="/" element={<HomeRedirect />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/signup" element={<SignupPage />} />
      {/* 최초 인사 담당자 초대 메일의 링크 주소(AUTH-02). 서버 설정 INVITATION_BASE_URL과 같아야 한다. */}
      <Route path="/invitation/accept" element={<InvitationAcceptPage />} />
      {/* Google 인증 뒤 서버가 돌려보내는 주소. 서버의 GoogleLoginController와 같아야 한다. */}
      <Route path="/auth/google/complete" element={<GoogleCompletePage />} />
      <Route path="/password-reset" element={<PasswordResetPage />} />
      {/* 개발용 로그인(시드 계정)은 npm run dev에서만 연다. 배포 빌드에는 이 주소가 없다. */}
      {import.meta.env.DEV && (
        <Route path="/dev-login" element={<DevLoginPage />} />
      )}
      {/* 공통 컴포넌트 미리보기(원래 첫 화면이던 App.jsx) */}
      <Route path="/preview" element={<App />} />

      <Route element={<RequireAuth allowedRoles={[ROLES.OPERATOR]} />}>
        <Route path="/ops" element={<AppShell area="ops" />}>
          <Route index element={<OpsDashboardPage />} />
          <Route path="companies/new" element={<CompanyRegistrationPage />} />
          <Route path="companies" element={<CompanyListPage />} />
          {placeholderRoutes("ops")}
        </Route>
      </Route>

      <Route element={<RequireAuth allowedRoles={[ROLES.COMPANY_ADMIN]} />}>
        <Route path="/corp" element={<AppShell area="corp" />}>
          <Route index element={<CorpDashboardPage />} />
          <Route path="employees" element={<EmployeeManagementPage />} />
          <Route
            path="employees/upload"
            element={<EmployeeExcelUploadPage />}
          />
          <Route
            path="employees/:employeeId"
            element={<EmployeeManagementPage />}
          />
          <Route path="exams" element={<CorpExamAssignmentsPage />} />
          <Route path="company-code" element={<CompanyCodePage />} />
          <Route path="roles" element={<RoleManagementPage />} />
          <Route path="notifications" element={<CorpExamRemindersPage />} />
          {placeholderRoutes("corp")}
        </Route>
      </Route>

      <Route element={<RequireAuth allowedRoles={[ROLES.HEALTH_MANAGER]} />}>
        <Route path="/health" element={<AppShell area="health" />}>
          {/* 먼저 적은 길이 우선이라, 같은 주소의 빈 화면 자리보다 실제 화면이 열린다. */}
          <Route index element={<DashboardPage />} />
          <Route path="exam-results" element={<ExamResultsPage />} />
          <Route path="follow-up-cases" element={<FollowUpCasesPage />} />
          <Route path="ai-reviews" element={<AiReviewsPage />} />
          <Route path="guidance" element={<GuidancesPage />} />
          {placeholderRoutes("health")}
        </Route>
      </Route>

      <Route element={<RequireAuth allowedRoles={MY_HEALTH_ROLES} />}>
        <Route path="/me" element={<AppShell area="me" />}>
          {/* 나의 건강 홈(#94). 나머지 영역은 해당 이슈에서 이어 붙인다. */}
          <Route index element={<MyHealthHomePage />} />
          {/* 검진 결과 목록·상세(#99) */}
          <Route path="exams" element={<ExamResultListPage />} />
          <Route
            path="exams/results/:submissionId"
            element={<ExamResultDetailPage />}
          />
          {/* 결과지 제출(EMP-02, #95) */}
          <Route
            path="exams/:assignmentId/submit"
            element={<ExamSubmissionPage />}
          />
          {/* 제출 이력·검수 상태(#96) */}
          <Route
            path="exams/:assignmentId/submissions"
            element={<SubmissionHistoryPage />}
          />
          {/* 사후관리 안내 목록·상세(EMP-03, #97) */}
          <Route path="guidance" element={<GuidanceListPage />} />
          <Route
            path="guidance/:notificationId"
            element={<GuidanceDetailPage />}
          />
          {placeholderRoutes("me")}
        </Route>
      </Route>

      {/* 마이페이지(AUTH-04). 로그인한 네 역할 모두 들어간다. */}
      <Route element={<RequireAuth />}>
        <Route path="/my-page" element={<MyPageShell />}>
          <Route index element={<MyPage />} />
        </Route>
      </Route>

      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
