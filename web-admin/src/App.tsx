import React, { Suspense, lazy, useCallback, useEffect, useMemo, useState } from 'react';
import {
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
import { ExamList } from './pages/ExamList';
import {
  clearAuthSession,
  fetchCurrentUser,
  fetchPublicExamDetail,
  fetchStudentSession,
  getStoredToken,
  getStoredUser,
  logoutSession,
  mapBackendRoleToWebRole,
  type AuthUser,
  type WebRole
} from './services/api';
import type { BlueprintItem, ExamDetail } from './types/exam';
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
const Dashboard = lazy(() => import('./pages/Dashboard').then(m => ({ default: m.Dashboard })));
const SettingsPage = lazy(() => import('./pages/Settings').then(m => ({ default: m.SettingsPage })));
const LoginPage = lazy(() => import('./pages/Login').then(m => ({ default: m.LoginPage })));
const StudentExamLobby = lazy(() => import('./pages/StudentCBT/StudentExamLobby').then(m => ({ default: m.StudentExamLobby })));
const StudentCBTWorkspace = lazy(() => import('./pages/StudentCBT/StudentCBTWorkspace').then(m => ({ default: m.StudentCBTWorkspace })));
const StudentScorecard = lazy(() => import('./pages/StudentCBT/StudentScorecard').then(m => ({ default: m.StudentScorecard })));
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
  users: '/admin/users',
  tickets: '/admin/tickets',
  settings: '/admin/settings',
  'student-lobby': '/student/lobby',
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
  users: 'Quản lý người dùng',
  tickets: 'Báo lỗi & Phản hồi (Ticket)',
  settings: 'Cấu hình & Quy chuẩn',
  'student-lobby': 'Cổng thi trực tuyến (CBT)',
  'student-workspace': 'Phòng thi trực tuyến (CBT)',
  'student-scorecard': 'Bảng điểm & Rà soát kết quả',
  'student-admission': 'Dự đoán trúng tuyển Đại học',
  'student-settings': 'Hồ sơ & Bảo mật tài khoản'
};

function getTabFromPath(pathname: string): string {
  if (pathname.startsWith('/student/sessions/') && pathname.endsWith('/result')) {
    return 'student-scorecard';
  }
  if (pathname.startsWith('/student/sessions/')) {
    return 'student-workspace';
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

  const role: WebRole | 'LOGGED_OUT' = currentUser ? mapBackendRoleToWebRole(currentUser.role) : 'LOGGED_OUT';

  const [selectedBlueprintForWizard, setSelectedBlueprintForWizard] = useState<BlueprintItem | null>(null);
  const [editingExam, setEditingExam] = useState<ExamDetail | null>(null);
  const [activeCbtSession, setActiveCbtSession] = useState<StudentSessionInfo | null>(null);
  const [cbtExamTitle, setCbtExamTitle] = useState<string>('Đề thi V-SAT 2026');
  const [cbtDurationMinutes, setCbtDurationMinutes] = useState<number>(90);

  const resetSessionState = useCallback(() => {
    setCurrentUser(null);
    setActiveCbtSession(null);
    setSelectedBlueprintForWizard(null);
    setEditingExam(null);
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

  const handleLoginSuccess = (user: AuthUser) => {
    setCurrentUser(user);
    const nextRole = mapBackendRoleToWebRole(user.role);
    const defaultTarget = nextRole === 'ADMIN' ? '/admin/exams' : '/student/lobby';
    const state = location.state as { from?: { pathname?: string; search?: string } } | null;
    const fromPath = state?.from?.pathname;
    if (
      fromPath &&
      fromPath !== '/login' &&
      fromPath !== '/' &&
      (nextRole === 'ADMIN' || !fromPath.startsWith('/admin'))
    ) {
      navigate(`${fromPath}${state?.from?.search || ''}`, { replace: true });
      return;
    }
    navigate(defaultTarget, { replace: true });
  };

  const handleLogout = async () => {
    await logoutSession();
    resetSessionState();
    navigate('/login', { replace: true });
  };

  const handleSelectTab = useCallback((tab: string) => {
    if (role !== 'ADMIN' && !tab.startsWith('student-')) {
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
  }, [navigate, role]);

  const handleSessionHydrated = useCallback((session: StudentSessionInfo, title: string, duration: number) => {
    setActiveCbtSession(session);
    setCbtExamTitle(title);
    setCbtDurationMinutes(duration);
  }, []);

  const currentTab = useMemo(() => getTabFromPath(location.pathname), [location.pathname]);

  if (checkingAuth) {
    return (
      <div className="min-h-screen bg-surface flex items-center justify-center text-outline text-sm">
        Đang xác thực phiên đăng nhập...
      </div>
    );
  }

  if (role === 'LOGGED_OUT') {
    return (
      <Suspense fallback={<div className="p-8 text-center text-outline text-sm">Đang tải...</div>}>
        <Routes>
          <Route path="/login" element={<LoginPage onLoginSuccess={handleLoginSuccess} />} />
          <Route path="/" element={<Navigate to="/login" replace />} />
          <Route path="/admin/*" element={<Navigate to="/login" state={{ from: location }} replace />} />
          <Route path="/student/*" element={<Navigate to="/login" state={{ from: location }} replace />} />
          <Route path="*" element={<NotFoundPage role="LOGGED_OUT" />} />
        </Routes>
      </Suspense>
    );
  }

  const isAdmin = role === 'ADMIN';
  const defaultHome = isAdmin ? '/admin/exams' : '/student/lobby';

  return (
    <div className="min-h-screen bg-surface font-body-md text-on-surface antialiased">
      {/* 260px Left Sidebar (Admin only) */}
      {isAdmin && <Sidebar currentTab={currentTab} onSelectTab={handleSelectTab} userRole={currentUser?.role} />}

      {/* Main Content Area */}
      <div className={isAdmin ? 'pl-[260px]' : 'pl-0'}>
        {/* Fixed Header */}
        <Header
          currentTabName={TAB_TITLES[currentTab] || 'V-SAT Compass'}
          role={role}
          currentUser={currentUser}
          onLogout={handleLogout}
        />

        {/* Dynamic Page Views */}
        <main className="relative pt-16 w-full min-h-screen bg-background">
          <Suspense fallback={<div className="p-8 text-center text-outline text-sm">Đang tải...</div>}>
            {/* Compact Student Navigation Bar - NO h1, h3, p */}
            {!isAdmin && (
              <div className="bg-surface-container-lowest border-b border-outline-variant/30 px-margin py-2.5 flex items-center justify-between gap-4">
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => navigate('/student/lobby')}
                    className={`px-3 py-1.5 rounded-lg text-xs font-bold flex items-center gap-1.5 transition-all ${
                      currentTab === 'student-lobby' || currentTab === 'student-workspace' || currentTab === 'student-scorecard'
                        ? 'bg-primary text-on-primary shadow-xs'
                        : 'bg-surface-container hover:bg-surface-container-high text-on-surface-variant'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[16px]">laptop_mac</span>
                    <span>Làm bài thi CBT</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => navigate('/student/admission')}
                    className={`px-3 py-1.5 rounded-lg text-xs font-bold flex items-center gap-1.5 transition-all ${
                      currentTab === 'student-admission'
                        ? 'bg-primary text-on-primary shadow-xs'
                        : 'bg-surface-container hover:bg-surface-container-high text-on-surface-variant'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[16px]">psychology</span>
                    <span>Dự đoán trúng tuyển Đại học</span>
                  </button>
                </div>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => navigate('/student/settings')}
                    className={`px-2.5 py-1.5 rounded-lg text-xs font-bold transition-colors flex items-center gap-1 ${
                      currentTab === 'student-settings'
                        ? 'bg-primary text-on-primary shadow-xs'
                        : 'bg-surface-container hover:bg-surface-container-high text-on-surface-variant'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[16px]">manage_accounts</span>
                    <span>Tài khoản</span>
                  </button>
                  <button
                    type="button"
                    onClick={handleLogout}
                    className="px-2.5 py-1.5 rounded-lg text-xs font-bold text-rose-600 hover:bg-rose-50 transition-colors flex items-center gap-1"
                  >
                    <span className="material-symbols-outlined text-[16px]">logout</span>
                    <span>Đăng xuất</span>
                  </button>
                </div>
              </div>
            )}

            <Routes>
              <Route path="/" element={<Navigate to={defaultHome} replace />} />
              <Route path="/login" element={<Navigate to={defaultHome} replace />} />

              {/* Admin Routes */}
              <Route
                path="/admin/dashboard"
                element={
                  isAdmin ? (
                    <div className="p-margin">
                      <Dashboard onNavigate={handleSelectTab} />
                    </div>
                  ) : (
                    <Navigate to="/student/lobby" replace />
                  )
                }
              />
              <Route
                path="/admin/exams"
                element={
                  isAdmin ? (
                    <ExamList
                      onCreateClick={() => {
                        setSelectedBlueprintForWizard(null);
                        setEditingExam(null);
                        navigate('/admin/exams/new');
                      }}
                      onDetailClick={(examItem) => {
                        setSelectedBlueprintForWizard(null);
                        setEditingExam({
                          id: examItem.id,
                          examCode: examItem.examCode,
                          title: examItem.title,
                          subjectId: examItem.subjectId,
                          subjectName: examItem.subjectName,
                          questionCount: examItem.questionCount || 25,
                          durationMinutes: examItem.durationMinutes || 90,
                          difficulty: examItem.difficulty || 'MEDIUM',
                          pricingType: examItem.pricingType || 'FREE',
                          status: examItem.status || 'DRAFT',
                          lockVersion: examItem.lockVersion ?? 0,
                          deliveryMode: 'PRACTICE',
                          scoringProfileCode: 'VSAT_2026_DRAFT_SPEC_150'
                        });
                        navigate('/admin/exams/new');
                      }}
                    />
                  ) : (
                    <Navigate to="/student/lobby" replace />
                  )
                }
              />
              <Route
                path="/admin/exams/new"
                element={
                  isAdmin ? (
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
                    <Navigate to="/student/lobby" replace />
                  )
                }
              />
              <Route
                path="/admin/blueprints"
                element={
                  isAdmin ? (
                    <BlueprintsPage
                      onCreateExamClick={(bp) => {
                        setSelectedBlueprintForWizard(bp || null);
                        setEditingExam(null);
                        navigate('/admin/exams/new');
                      }}
                    />
                  ) : (
                    <Navigate to="/student/lobby" replace />
                  )
                }
              />
              <Route
                path="/admin/schedules"
                element={
                  isAdmin ? (
                    <SchedulesPage
                      onViewSessions={(windowId) => {
                        navigate(windowId ? `/admin/sessions?windowId=${windowId}` : '/admin/sessions');
                      }}
                    />
                  ) : (
                    <Navigate to="/student/lobby" replace />
                  )
                }
              />
              <Route
                path="/admin/sessions"
                element={isAdmin ? <AdminSessionsRoute /> : <Navigate to="/student/lobby" replace />}
              />
              <Route
                path="/admin/question-bank"
                element={isAdmin ? <QuestionBank /> : <Navigate to="/student/lobby" replace />}
              />
              <Route
                path="/admin/review-queue"
                element={isAdmin ? <ReviewQueue /> : <Navigate to="/student/lobby" replace />}
              />
              <Route
                path="/admin/import-questions"
                element={isAdmin ? <ImportQuestions /> : <Navigate to="/student/lobby" replace />}
              />
              <Route
                path="/admin/users"
                element={isAdmin ? <UsersPage /> : <Navigate to="/student/lobby" replace />}
              />
              <Route
                path="/admin/tickets"
                element={isAdmin ? <TicketsPage /> : <Navigate to="/student/lobby" replace />}
              />
              <Route
                path="/admin/settings"
                element={
                  isAdmin ? (
                    <div className="p-margin">
                      <SettingsPage
                        currentUser={currentUser}
                        onUserUpdated={setCurrentUser}
                        onAccountDeleted={handleLogout}
                      />
                    </div>
                  ) : (
                    <Navigate to="/student/lobby" replace />
                  )
                }
              />

              {/* Student Routes */}
              <Route
                path="/student/lobby"
                element={
                  <StudentExamLobby
                    onStartExam={(sessionInfo, examTitle, durationMinutes) => {
                      setActiveCbtSession(sessionInfo);
                      setCbtExamTitle(examTitle);
                      setCbtDurationMinutes(durationMinutes);
                      navigate(`/student/sessions/${sessionInfo.id}`);
                    }}
                  />
                }
              />
              <Route
                path="/student/sessions/:sessionId"
                element={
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
                }
              />
              <Route
                path="/student/sessions/:sessionId/result"
                element={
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
                }
              />
              <Route
                path="/student/admission"
                element={
                  <div className="p-margin max-w-5xl mx-auto">
                    <AdmissionPredictorWidget initialScore={330} />
                  </div>
                }
              />
              <Route
                path="/student/settings"
                element={
                  <div className="p-margin">
                    <SettingsPage
                      currentUser={currentUser}
                      onUserUpdated={setCurrentUser}
                      onAccountDeleted={handleLogout}
                    />
                  </div>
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
