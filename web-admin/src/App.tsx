import React, { Suspense, lazy, useCallback, useEffect, useMemo, useState } from 'react';
import {
  Link,
  Navigate,
  Route,
  Routes,
  useLocation,
  useNavigate,
  useParams,
  useSearchParams
} from 'react-router-dom';
import { Sidebar } from './components/layout/Sidebar';
import { Header } from './components/layout/Header';
import { NotFoundPage } from './components/common/NotFoundPage';
import { BrandedPageLoader } from './components/common/BrandedPageLoader';
import { ExamList } from './pages/ExamList';
import {
  clearAuthSession,
  fetchCurrentUser,
  fetchExamDetail,
  fetchPublicExamDetail,
  fetchStudentSession,
  getStoredToken,
  getStoredUser,
  logoutSession,
  mapBackendRoleToWebRole,
  type AuthUser,
  type WebRole
} from './services/api';
import {
  canAccessAdminTab,
  getDefaultHomeForRole,
  isSafeInternalRedirectPath,
  type AdminTabKey
} from './utils/rbac';
import { getExpectedVsatDuration, type BlueprintItem, type ExamDetail, type ExamItem } from './types/exam';
import type { StudentSessionInfo } from './types/student-cbt';

const CreateExamWizard = lazy(() => import('./pages/ExamWizard').then(m => ({ default: m.CreateExamWizard })));
const QuestionBank = lazy(() => import('./pages/QuestionBank').then(m => ({ default: m.QuestionBank })));
const ReviewQueue = lazy(() => import('./pages/ReviewQueue').then(m => ({ default: m.ReviewQueue })));
const ImportQuestions = lazy(() => import('./pages/ImportQuestions').then(m => ({ default: m.ImportQuestions })));
const BlueprintsPage = lazy(() => import('./pages/Blueprints').then(m => ({ default: m.BlueprintsPage })));
const SchedulesPage = lazy(() => import('./pages/Schedules').then(m => ({ default: m.SchedulesPage })));
const ExamSessionsPage = lazy(() => import('./pages/ExamSessions').then(m => ({ default: m.ExamSessionsPage })));
const UsersPage = lazy(() => import('./pages/Users').then(m => ({ default: m.UsersPage })));
const TicketsPage = lazy(() => import('./pages/Tickets').then(m => ({ default: m.TicketsPage })));
const PackagesPage = lazy(() => import('./pages/Packages').then(m => ({ default: m.PackagesPage })));
const TransactionsPage = lazy(() => import('./pages/Transactions').then(m => ({ default: m.TransactionsPage })));
const AuditLogsPage = lazy(() => import('./pages/AuditLogs').then(m => ({ default: m.AuditLogsPage })));
const Dashboard = lazy(() => import('./pages/Dashboard').then(m => ({ default: m.Dashboard })));
const SettingsPage = lazy(() => import('./pages/Settings').then(m => ({ default: m.SettingsPage })));
const LoginPage = lazy(() => import('./pages/Login').then(m => ({ default: m.LoginPage })));
const RegisterPage = lazy(() => import('./pages/Auth/RegisterPage').then(m => ({ default: m.RegisterPage })));
const ForgotPasswordPage = lazy(() => import('./pages/Auth/ForgotPasswordPage').then(m => ({ default: m.ForgotPasswordPage })));
const LandingPage = lazy(() => import('./pages/Public/LandingPage').then(m => ({ default: m.LandingPage })));
const PricingPage = lazy(() => import('./pages/Public/PricingPage').then(m => ({ default: m.PricingPage })));
const LegalPage = lazy(() => import('./pages/Public/LegalPage').then(m => ({ default: m.LegalPage })));
const StudentExamLobby = lazy(() => import('./pages/StudentCBT/StudentExamLobby').then(m => ({ default: m.StudentExamLobby })));
const StudentCBTWorkspace = lazy(() => import('./pages/StudentCBT/StudentCBTWorkspace').then(m => ({ default: m.StudentCBTWorkspace })));
const StudentScorecard = lazy(() => import('./pages/StudentCBT/StudentScorecard').then(m => ({ default: m.StudentScorecard })));
const StudentBillingPage = lazy(() => import('./pages/StudentCBT/StudentBillingPage').then(m => ({ default: m.StudentBillingPage })));
const AdmissionPredictorWidget = lazy(() => import('./pages/StudentCBT/AdmissionPredictorWidget').then(m => ({ default: m.AdmissionPredictorWidget })));

const TAB_TO_PATH: Record<string, string> = {
  dashboard: '/admin/dashboard',
  exams: '/admin/exams',
  'create-exam': '/admin/exams/new',
  blueprints: '/admin/blueprints',
  schedules: '/admin/schedules',
  sessions: '/admin/sessions',
  'question-bank': '/admin/question-bank',
  'review-queue': '/admin/review-queue',
  'import-questions': '/admin/import-questions',
  packages: '/admin/packages',
  transactions: '/admin/transactions',
  users: '/admin/users',
  tickets: '/admin/tickets',
  'audit-logs': '/admin/audit-logs',
  settings: '/admin/settings',
  'student-pricing': '/student/pricing',
  'student-billing': '/student/billing',
  'student-admission': '/student/admission',
  'student-settings': '/student/settings'
};

const TAB_TITLES: Record<string, string> = {
  dashboard: 'Dashboard Tổng quan',
  exams: 'Quản lý đề thi V-SAT 2026',
  'create-exam': 'Tạo đề thi mới (Wizard 4 bước)',
  blueprints: 'Ma trận đề thi V-SAT',
  schedules: 'Ca thi & Lịch thi',
  sessions: 'Giám sát & Bảng điểm thi',
  'question-bank': 'Ngân hàng câu hỏi V-SAT 2026',
  'review-queue': 'Hàng đợi duyệt câu hỏi V-SAT',
  'import-questions': 'Import câu hỏi',
  packages: 'Quản lý Gói ôn thi',
  transactions: 'Đơn hàng & Đối soát VietQR',
  users: 'Quản lý người dùng',
  tickets: 'Báo lỗi & Phản hồi (Ticket)',
  'audit-logs': 'Nhật ký kiểm toán',
  settings: 'Cấu hình & Quy chuẩn',
  'student-lobby': 'Cổng thi trực tuyến (CBT)',
  'student-pricing': 'Gói ôn thi & Bảng giá',
  'student-billing': 'Lịch sử giao dịch & Đề đã mở khóa',
  'student-workspace': 'Phòng thi trực tuyến (CBT)',
  'student-scorecard': 'Bảng điểm & Rà soát kết quả',
  'student-admission': 'Dự đoán trúng tuyển Đại học',
  'student-settings': 'Hồ sơ & Bảo mật tài khoản'
};

function getDocumentTitle(pathname: string, currentTab: string): string {
  const suffix = 'V-SAT Compass';
  if (currentTab && TAB_TITLES[currentTab]) {
    return `${TAB_TITLES[currentTab]} — ${suffix}`;
  }
  if (pathname === '/login') return `Đăng nhập — ${suffix}`;
  if (pathname === '/register') return `Đăng ký tài khoản — ${suffix}`;
  if (pathname === '/forgot-password' || pathname === '/reset-password') return `Khôi phục mật khẩu — ${suffix}`;
  if (pathname === '/pricing') return `Bảng giá Gói ôn thi — ${suffix}`;
  if (pathname === '/privacy') return `Chính sách bảo mật — ${suffix}`;
  if (pathname === '/terms') return `Điều khoản sử dụng — ${suffix}`;
  return 'V-SAT Compass — Nền tảng Ôn luyện & Thi thử V-SAT 2026';
}

function getTabFromPath(pathname: string): string {
  if (pathname === '/student/lobby' || pathname.startsWith('/student/lobby/')) {
    return 'student-lobby';
  }
  if (pathname.startsWith('/student/sessions/') && pathname.endsWith('/result')) {
    return 'student-scorecard';
  }
  if (pathname.startsWith('/student/sessions/')) {
    return 'student-workspace';
  }
  if (pathname === '/admin/exams/new') {
    return 'create-exam';
  }
  const match = Object.entries(TAB_TO_PATH).find(([, path]) => pathname === path || pathname.startsWith(`${path}/`));
  return match ? match[0] : '';
}

interface SessionRouteViewProps {
  mode: 'workspace' | 'scorecard';
  activeCbtSession: StudentSessionInfo | null;
  cbtExamTitle: string;
  cbtDurationMinutes: number;
  onSessionHydrated: (session: StudentSessionInfo, title: string, duration: number) => void;
  onFinishSession: (submitted: StudentSessionInfo) => void;
  onExitLobby: () => void;
}

const SessionRouteView: React.FC<SessionRouteViewProps> = ({
  mode,
  activeCbtSession,
  cbtExamTitle,
  cbtDurationMinutes,
  onSessionHydrated,
  onFinishSession,
  onExitLobby
}) => {
  const { sessionId } = useParams<{ sessionId: string }>();
  const navigate = useNavigate();
  const numericSessionId = Number(sessionId);

  const hasMatchingActive = Boolean(
    activeCbtSession && Number.isFinite(numericSessionId) && activeCbtSession.id === numericSessionId
  );

  const [fetchedSession, setFetchedSession] = useState<StudentSessionInfo | null>(null);
  const [fetchedTitle, setFetchedTitle] = useState<string>('Đề thi V-SAT 2026');
  const [fetchedDuration, setFetchedDuration] = useState<number>(90);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [loadedSessionId, setLoadedSessionId] = useState<number | null>(null);

  useEffect(() => {
    if (hasMatchingActive || !Number.isFinite(numericSessionId) || numericSessionId <= 0) {
      return;
    }
    let cancelled = false;
    fetchStudentSession(numericSessionId)
      .then(async (session) => {
        if (cancelled) return;
        let title = 'Đề thi V-SAT 2026';
        let duration = 90;
        if (session.examId) {
          try {
            const detail = await fetchPublicExamDetail(session.examId);
            if (detail?.title) title = detail.title;
            if (detail?.durationMinutes) duration = detail.durationMinutes;
          } catch {
            // Giữ giá trị mặc định nếu không lấy được metadata đề thi
          }
        }
        if (cancelled) return;
        setFetchedSession(session);
        setFetchedTitle(title);
        setFetchedDuration(duration);
        setLoadError(null);
        setLoadedSessionId(numericSessionId);
        onSessionHydrated(session, title, duration);
      })
      .catch((err) => {
        if (cancelled) return;
        setLoadError(err instanceof Error ? err.message : 'Không thể tải thông tin phiên thi.');
        setLoadedSessionId(numericSessionId);
      });

    return () => {
      cancelled = true;
    };
  }, [hasMatchingActive, numericSessionId, onSessionHydrated]);

  if (!Number.isFinite(numericSessionId) || numericSessionId <= 0) {
    return (
      <div className="p-8 max-w-xl mx-auto text-center space-y-4">
        <p className="text-sm font-bold text-rose-600">Mã phiên thi không hợp lệ.</p>
        <button
          type="button"
          onClick={onExitLobby}
          className="px-4 py-2 rounded-lg bg-primary text-on-primary text-xs font-bold"
        >
          Quay lại Cổng thi CBT
        </button>
      </div>
    );
  }

  const resolvedSession = hasMatchingActive
    ? activeCbtSession
    : fetchedSession?.id === numericSessionId
    ? fetchedSession
    : null;
  const resolvedTitle = hasMatchingActive ? cbtExamTitle : fetchedTitle;
  const resolvedDuration = hasMatchingActive ? cbtDurationMinutes : fetchedDuration;
  const isHydrating = !hasMatchingActive && loadedSessionId !== numericSessionId;

  if (isHydrating) {
    return (
      <div className="p-10 text-center text-sm text-outline">
        Đang khôi phục phiên thi #{numericSessionId}...
      </div>
    );
  }

  if (loadError || !resolvedSession) {
    return (
      <div className="p-8 max-w-xl mx-auto my-8 bg-surface-container-lowest rounded-xl border border-rose-200 text-center space-y-4">
        <p className="text-sm font-bold text-rose-700">{loadError || 'Không tìm thấy phiên thi này.'}</p>
        <button
          type="button"
          onClick={onExitLobby}
          className="px-4 py-2 rounded-lg bg-primary text-on-primary text-xs font-bold"
        >
          Quay lại Cổng thi CBT
        </button>
      </div>
    );
  }

  if (mode === 'workspace') {
    if (resolvedSession.status === 'SUBMITTED') {
      return <Navigate to={`/student/sessions/${numericSessionId}/result`} replace />;
    }
    return (
      <StudentCBTWorkspace
        key={`${resolvedSession.id}-${resolvedDuration}-${resolvedSession.deadlineAt || ''}`}
        session={resolvedSession}
        examTitle={resolvedTitle}
        durationMinutes={resolvedDuration}
        onFinishSession={onFinishSession}
        onExitLobby={onExitLobby}
      />
    );
  }

  return (
    <StudentScorecard
      session={resolvedSession}
      examTitle={resolvedTitle}
      onReturnToLobby={() => navigate('/student/lobby')}
    />
  );
};

const AdminSessionsRoute: React.FC = () => {
  const [searchParams] = useSearchParams();
  const rawWindowId = searchParams.get('windowId');
  const parsedWindowId = rawWindowId && Number.isFinite(Number(rawWindowId)) ? Number(rawWindowId) : null;

  return (
    <ExamSessionsPage
      key={parsedWindowId ?? 'all'}
      initialWindowId={parsedWindowId}
    />
  );
};

export const App: React.FC = () => {
  const navigate = useNavigate();
  const location = useLocation();

  const [currentUser, setCurrentUser] = useState<AuthUser | null>(() => {
    return getStoredToken() ? getStoredUser() : null;
  });
  const [checkingAuth, setCheckingAuth] = useState<boolean>(() => {
    return Boolean(getStoredToken());
  });
  const [sidebarOpen, setSidebarOpen] = useState<boolean>(false);
  const [dismissedVerifyBanner, setDismissedVerifyBanner] = useState<boolean>(false);

  const role: WebRole | 'LOGGED_OUT' = currentUser ? mapBackendRoleToWebRole(currentUser.role) : 'LOGGED_OUT';

  const [selectedBlueprintForWizard, setSelectedBlueprintForWizard] = useState<BlueprintItem | null>(null);
  const [editingExam, setEditingExam] = useState<ExamDetail | null>(null);
  const [activeCbtSession, setActiveCbtSession] = useState<StudentSessionInfo | null>(null);
  const [cbtExamTitle, setCbtExamTitle] = useState<string>('Đề thi V-SAT 2026');
  const [cbtDurationMinutes, setCbtDurationMinutes] = useState<number>(90);

  const currentTab = useMemo(() => getTabFromPath(location.pathname), [location.pathname]);

  useEffect(() => {
    document.title = getDocumentTitle(location.pathname, currentTab);
  }, [location.pathname, currentTab]);

  const resetSessionState = useCallback(() => {
    setCurrentUser(null);
    setActiveCbtSession(null);
    setSelectedBlueprintForWizard(null);
    setEditingExam(null);
    setSidebarOpen(false);
  }, []);

  useEffect(() => {
    let cancelled = false;
    const token = getStoredToken();
    if (!token) {
      return;
    }

    fetchCurrentUser()
      .then((verifiedUser) => {
        if (cancelled) return;
        if (verifiedUser) {
          setCurrentUser(verifiedUser);
        } else {
          clearAuthSession();
          resetSessionState();
        }
      })
      .finally(() => {
        if (!cancelled) setCheckingAuth(false);
      });

    return () => {
      cancelled = true;
    };
  }, [resetSessionState]);

  useEffect(() => {
    const handleAuthExpired = () => {
      resetSessionState();
      navigate('/login', { replace: true });
    };
    window.addEventListener('vsat:auth-expired', handleAuthExpired);
    return () => window.removeEventListener('vsat:auth-expired', handleAuthExpired);
  }, [navigate, resetSessionState]);

  const handleLoginSuccess = useCallback((user: AuthUser) => {
    setCurrentUser(user);
    const nextRole = mapBackendRoleToWebRole(user.role);
    const defaultTarget = getDefaultHomeForRole(user.role);
    const state = location.state as { from?: { pathname?: string; search?: string } } | null;
    const fromPath = state?.from?.pathname;
    if (isSafeInternalRedirectPath(fromPath, nextRole)) {
      if (fromPath === '/pricing' && nextRole === 'STUDENT') {
        navigate('/student/pricing', { replace: true });
        return;
      }
      navigate(`${fromPath}${state?.from?.search || ''}`, { replace: true });
      return;
    }
    navigate(defaultTarget, { replace: true });
  }, [location.state, navigate]);

  const handleLogout = useCallback(async () => {
    await logoutSession();
    resetSessionState();
    navigate('/login', { replace: true });
  }, [navigate, resetSessionState]);

  const handleSelectTab = useCallback((tab: string) => {
    if (role !== 'ADMIN' && !tab.startsWith('student-')) {
      return;
    }
    if (role === 'ADMIN' && !canAccessAdminTab(currentUser?.role, tab as AdminTabKey)) {
      return;
    }
    if (tab !== 'create-exam') {
      setSelectedBlueprintForWizard(null);
      setEditingExam(null);
    }
    const targetPath = TAB_TO_PATH[tab];
    if (targetPath) {
      navigate(targetPath);
    }
  }, [navigate, role, currentUser?.role]);

  const handleOpenExamDetail = useCallback(async (examItem: ExamItem) => {
    setSelectedBlueprintForWizard(null);
    const hydrated = await fetchExamDetail(examItem.id);
    if (hydrated) {
      setEditingExam(hydrated);
    } else {
      setEditingExam({
        id: examItem.id,
        examCode: examItem.examCode,
        title: examItem.title,
        subjectId: examItem.subjectId,
        subjectName: examItem.subjectName,
        questionCount: examItem.questionCount ?? 0,
        durationMinutes: examItem.durationMinutes || getExpectedVsatDuration(examItem.subjectId, examItem.subjectName, examItem.examCode),
        difficulty: examItem.difficulty || 'MEDIUM',
        pricingType: examItem.pricingType || 'FREE',
        price: examItem.price ?? 0,
        status: examItem.status || 'DRAFT',
        lockVersion: examItem.lockVersion ?? 0,
        deliveryMode: 'PRACTICE',
        scoringProfileCode: 'VSAT_2026_DRAFT_SPEC_150'
      });
    }
    navigate('/admin/exams/new');
  }, [navigate]);

  const handleSessionHydrated = useCallback((session: StudentSessionInfo, title: string, duration: number) => {
    setActiveCbtSession(session);
    setCbtExamTitle(title);
    setCbtDurationMinutes(duration);
  }, []);

  if (checkingAuth) {
    return <BrandedPageLoader message="Đang xác thực phiên đăng nhập..." fullScreen />;
  }

  if (role === 'LOGGED_OUT') {
    return (
      <Suspense fallback={<BrandedPageLoader message="Đang tải V-SAT Compass..." fullScreen />}>
        <Routes>
          <Route path="/" element={<LandingPage />} />
          <Route path="/pricing" element={<PricingPage isAuthenticated={false} />} />
          <Route path="/privacy" element={<LegalPage type="privacy" />} />
          <Route path="/terms" element={<LegalPage type="terms" />} />
          <Route path="/login" element={<LoginPage onLoginSuccess={handleLoginSuccess} />} />
          <Route path="/register" element={<RegisterPage onLoginSuccess={handleLoginSuccess} />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />
          <Route path="/reset-password" element={<ForgotPasswordPage />} />
          <Route path="/admin/*" element={<Navigate to="/login" state={{ from: location }} replace />} />
          <Route path="/student/*" element={<Navigate to="/login" state={{ from: location }} replace />} />
          <Route path="*" element={<NotFoundPage role="LOGGED_OUT" />} />
        </Routes>
      </Suspense>
    );
  }

  const isAdmin = role === 'ADMIN';
  const defaultHome = getDefaultHomeForRole(currentUser?.role);
  const canTab = (tab: AdminTabKey) => isAdmin && canAccessAdminTab(currentUser?.role, tab);
  const isInActiveCbtWorkspace = currentTab === 'student-workspace';
  const showStudentNavBar = !isAdmin && !isInActiveCbtWorkspace;
  const showVerifyEmailBanner =
    !isAdmin &&
    !isInActiveCbtWorkspace &&
    currentTab !== 'student-settings' &&
    currentUser?.emailVerified === false &&
    !dismissedVerifyBanner;

  return (
    <div className="min-h-screen bg-surface font-body-md text-on-surface antialiased">
      {/* Responsive Left Sidebar (Admin only; drawer below lg) */}
      {isAdmin && (
        <Sidebar
          currentTab={currentTab}
          onSelectTab={handleSelectTab}
          userRole={currentUser?.role}
          isOpen={sidebarOpen}
          onClose={() => setSidebarOpen(false)}
        />
      )}

      {/* Main Content Area */}
      <div className={isAdmin ? 'pl-0 lg:pl-[260px]' : 'pl-0'}>
        {/* Fixed Header */}
        <Header
          currentTabName={TAB_TITLES[currentTab] || 'V-SAT Compass'}
          role={role}
          currentUser={currentUser}
          onLogout={handleLogout}
          onToggleSidebar={isAdmin ? () => setSidebarOpen((v) => !v) : undefined}
          onHomeClick={() => navigate(defaultHome)}
          onProfileClick={() => navigate(isAdmin ? '/admin/settings' : '/student/settings')}
        />

        {/* Dynamic Page Views */}
        <main className="relative pt-16 w-full min-h-screen bg-background">
          <Suspense fallback={<BrandedPageLoader message="Đang tải V-SAT Compass..." fullScreen={false} />}>
            {/* Compact Responsive Student Navigation Bar (hidden inside active CBT workspace; no duplicate Logout) */}
            {showStudentNavBar && (
              <div className="bg-surface-container-lowest border-b border-outline-variant/30 px-3 sm:px-margin py-2.5">
                <div className="max-w-7xl mx-auto flex items-center gap-2 overflow-x-auto pb-0.5">
                  <button
                    type="button"
                    onClick={() => navigate('/student/lobby')}
                    className={`px-3 py-1.5 rounded-lg text-xs font-bold flex items-center gap-1.5 whitespace-nowrap transition-all ${
                      currentTab === 'student-lobby' || currentTab === 'student-scorecard'
                        ? 'bg-primary text-on-primary shadow-sm'
                        : 'bg-surface-container hover:bg-surface-container-high text-on-surface-variant'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[16px]">laptop_mac</span>
                    <span>Cổng thi CBT</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => navigate('/student/pricing')}
                    className={`px-3 py-1.5 rounded-lg text-xs font-bold flex items-center gap-1.5 whitespace-nowrap transition-all ${
                      currentTab === 'student-pricing'
                        ? 'bg-primary text-on-primary shadow-sm'
                        : 'bg-surface-container hover:bg-surface-container-high text-on-surface-variant'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[16px]">workspace_premium</span>
                    <span>Gói ôn thi</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => navigate('/student/billing')}
                    className={`px-3 py-1.5 rounded-lg text-xs font-bold flex items-center gap-1.5 whitespace-nowrap transition-all ${
                      currentTab === 'student-billing'
                        ? 'bg-primary text-on-primary shadow-sm'
                        : 'bg-surface-container hover:bg-surface-container-high text-on-surface-variant'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[16px]">receipt_long</span>
                    <span>Lịch sử giao dịch</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => navigate('/student/admission')}
                    className={`px-3 py-1.5 rounded-lg text-xs font-bold flex items-center gap-1.5 whitespace-nowrap transition-all ${
                      currentTab === 'student-admission'
                        ? 'bg-primary text-on-primary shadow-sm'
                        : 'bg-surface-container hover:bg-surface-container-high text-on-surface-variant'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[16px]" aria-hidden="true">analytics</span>
                    <span>Dự đoán ĐH</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => navigate('/student/settings')}
                    className={`px-3 py-1.5 rounded-lg text-xs font-bold flex items-center gap-1.5 whitespace-nowrap transition-all ${
                      currentTab === 'student-settings'
                        ? 'bg-primary text-on-primary shadow-sm'
                        : 'bg-surface-container hover:bg-surface-container-high text-on-surface-variant'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[16px]">manage_accounts</span>
                    <span>Tài khoản</span>
                  </button>
                </div>
              </div>
            )}

            {/* Subtle unverified email reminder for students */}
            {showVerifyEmailBanner && (
              <div className="bg-amber-50 border-b border-amber-200 px-3 sm:px-margin py-2">
                <div className="max-w-7xl mx-auto flex flex-wrap items-center justify-between gap-2 text-xs text-amber-900">
                  <div className="flex items-center gap-2">
                    <span className="material-symbols-outlined text-amber-700 text-[18px]">mail_lock</span>
                    <span>Email tài khoản chưa được xác thực OTP. Xác thực để bảo mật và khôi phục mật khẩu nhanh chóng.</span>
                  </div>
                  <div className="flex items-center gap-2">
                    <Link
                      to="/student/settings"
                      className="px-3 py-1 rounded-lg bg-amber-600 hover:bg-amber-700 text-white font-bold"
                    >
                      Xác thực ngay
                    </Link>
                    <button
                      type="button"
                      onClick={() => setDismissedVerifyBanner(true)}
                      className="text-amber-700 hover:text-amber-900 font-semibold"
                    >
                      Ẩn
                    </button>
                  </div>
                </div>
              </div>
            )}

            <Routes>
              <Route path="/" element={<Navigate to={defaultHome} replace />} />
              <Route path="/login" element={<Navigate to={defaultHome} replace />} />
              <Route path="/register" element={<Navigate to={defaultHome} replace />} />
              <Route path="/pricing" element={<Navigate to={isAdmin ? '/admin/packages' : '/student/pricing'} replace />} />
              <Route path="/privacy" element={<LegalPage type="privacy" embedded />} />
              <Route path="/terms" element={<LegalPage type="terms" embedded />} />

              {/* Role-guarded Admin Routes */}
              <Route
                path="/admin/dashboard"
                element={
                  canTab('dashboard') ? (
                    <div className="p-margin">
                      <Dashboard onNavigate={handleSelectTab} />
                    </div>
                  ) : (
                    <Navigate to={defaultHome} replace />
                  )
                }
              />
              <Route
                path="/admin/exams"
                element={
                  canTab('exams') ? (
                    <ExamList
                      onCreateClick={() => {
                        setSelectedBlueprintForWizard(null);
                        setEditingExam(null);
                        navigate('/admin/exams/new');
                      }}
                      onDetailClick={(examItem) => {
                        void handleOpenExamDetail(examItem);
                      }}
                    />
                  ) : (
                    <Navigate to={defaultHome} replace />
                  )
                }
              />
              <Route
                path="/admin/exams/new"
                element={
                  canTab('create-exam') ? (
                    <CreateExamWizard
                      key={editingExam ? `edit-${editingExam.id}` : selectedBlueprintForWizard ? `bp-${selectedBlueprintForWizard.id}` : 'new-exam'}
                      initialBlueprint={selectedBlueprintForWizard}
                      initialExam={editingExam}
                      onBackToList={() => {
                        setSelectedBlueprintForWizard(null);
                        setEditingExam(null);
                        navigate('/admin/exams');
                      }}
                    />
                  ) : (
                    <Navigate to={defaultHome} replace />
                  )
                }
              />
              <Route
                path="/admin/blueprints"
                element={
                  canTab('blueprints') ? (
                    <BlueprintsPage
                      onCreateExamClick={(bp) => {
                        setSelectedBlueprintForWizard(bp || null);
                        setEditingExam(null);
                        navigate('/admin/exams/new');
                      }}
                    />
                  ) : (
                    <Navigate to={defaultHome} replace />
                  )
                }
              />
              <Route
                path="/admin/schedules"
                element={
                  canTab('schedules') ? (
                    <SchedulesPage
                      onViewSessions={(windowId) => {
                        navigate(windowId ? `/admin/sessions?windowId=${windowId}` : '/admin/sessions');
                      }}
                    />
                  ) : (
                    <Navigate to={defaultHome} replace />
                  )
                }
              />
              <Route
                path="/admin/sessions"
                element={canTab('sessions') ? <AdminSessionsRoute /> : <Navigate to={defaultHome} replace />}
              />
              <Route
                path="/admin/question-bank"
                element={canTab('question-bank') ? <QuestionBank /> : <Navigate to={defaultHome} replace />}
              />
              <Route
                path="/admin/review-queue"
                element={canTab('review-queue') ? <ReviewQueue /> : <Navigate to={defaultHome} replace />}
              />
              <Route
                path="/admin/import-questions"
                element={canTab('import-questions') ? <ImportQuestions /> : <Navigate to={defaultHome} replace />}
              />
              <Route
                path="/admin/packages"
                element={canTab('packages') ? <PackagesPage /> : <Navigate to={defaultHome} replace />}
              />
              <Route
                path="/admin/transactions"
                element={canTab('transactions') ? <TransactionsPage /> : <Navigate to={defaultHome} replace />}
              />
              <Route
                path="/admin/users"
                element={canTab('users') ? <UsersPage /> : <Navigate to={defaultHome} replace />}
              />
              <Route
                path="/admin/tickets"
                element={canTab('tickets') ? <TicketsPage /> : <Navigate to={defaultHome} replace />}
              />
              <Route
                path="/admin/audit-logs"
                element={canTab('audit-logs') ? <AuditLogsPage /> : <Navigate to={defaultHome} replace />}
              />
              <Route
                path="/admin/settings"
                element={
                  canTab('settings') ? (
                    <div className="p-margin">
                      <SettingsPage
                        currentUser={currentUser}
                        onUserUpdated={setCurrentUser}
                        onAccountDeleted={handleLogout}
                      />
                    </div>
                  ) : (
                    <Navigate to={defaultHome} replace />
                  )
                }
              />

              {/* Role-guarded Student Routes */}
              <Route
                path="/student/lobby"
                element={
                  !isAdmin ? (
                    <StudentExamLobby
                      onStartExam={(sessionInfo, examTitle, durationMinutes) => {
                        setActiveCbtSession(sessionInfo);
                        setCbtExamTitle(examTitle);
                        setCbtDurationMinutes(durationMinutes);
                        navigate(`/student/sessions/${sessionInfo.id}`);
                      }}
                    />
                  ) : (
                    <Navigate to={defaultHome} replace />
                  )
                }
              />
              <Route
                path="/student/pricing"
                element={
                  !isAdmin ? (
                    <PricingPage isAuthenticated={true} userRole={currentUser?.role} />
                  ) : (
                    <Navigate to={defaultHome} replace />
                  )
                }
              />
              <Route
                path="/student/billing"
                element={!isAdmin ? <StudentBillingPage /> : <Navigate to={defaultHome} replace />}
              />
              <Route
                path="/student/sessions/:sessionId"
                element={
                  !isAdmin ? (
                    <SessionRouteView
                      mode="workspace"
                      activeCbtSession={activeCbtSession}
                      cbtExamTitle={cbtExamTitle}
                      cbtDurationMinutes={cbtDurationMinutes}
                      onSessionHydrated={handleSessionHydrated}
                      onFinishSession={(submittedSession) => {
                        setActiveCbtSession(submittedSession);
                        navigate(`/student/sessions/${submittedSession.id}/result`);
                      }}
                      onExitLobby={() => navigate('/student/lobby')}
                    />
                  ) : (
                    <Navigate to={defaultHome} replace />
                  )
                }
              />
              <Route
                path="/student/sessions/:sessionId/result"
                element={
                  !isAdmin ? (
                    <SessionRouteView
                      mode="scorecard"
                      activeCbtSession={activeCbtSession}
                      cbtExamTitle={cbtExamTitle}
                      cbtDurationMinutes={cbtDurationMinutes}
                      onSessionHydrated={handleSessionHydrated}
                      onFinishSession={(submittedSession) => {
                        setActiveCbtSession(submittedSession);
                        navigate(`/student/sessions/${submittedSession.id}/result`);
                      }}
                      onExitLobby={() => navigate('/student/lobby')}
                    />
                  ) : (
                    <Navigate to={defaultHome} replace />
                  )
                }
              />
              <Route
                path="/student/admission"
                element={
                  !isAdmin ? (
                    <div className="p-margin max-w-5xl mx-auto">
                      <AdmissionPredictorWidget initialScore={330} />
                    </div>
                  ) : (
                    <Navigate to={defaultHome} replace />
                  )
                }
              />
              <Route
                path="/student/settings"
                element={
                  !isAdmin ? (
                    <div className="p-margin">
                      <SettingsPage
                        currentUser={currentUser}
                        onUserUpdated={setCurrentUser}
                        onAccountDeleted={handleLogout}
                      />
                    </div>
                  ) : (
                    <Navigate to={defaultHome} replace />
                  )
                }
              />

              {/* 404 Catch-all */}
              <Route path="*" element={<NotFoundPage role={role} />} />
            </Routes>
          </Suspense>
        </main>
      </div>
    </div>
  );
};

export default App;
