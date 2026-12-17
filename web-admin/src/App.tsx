import React, { Suspense, lazy, useCallback, useEffect, useMemo, useState } from 'react';
import { Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom';
import { Sidebar } from './components/layout/Sidebar';
import { Header } from './components/layout/Header';
import { StudentNavBar } from './components/layout/StudentNavBar';
import { VerifyEmailBanner } from './components/layout/VerifyEmailBanner';
import { NotFoundPage } from './components/common/NotFoundPage';
import { BrandedPageLoader } from './components/common/BrandedPageLoader';
import { ExamList } from './pages/ExamList';
import { fetchExamDetail } from './services/api';
import { canAccessAdminTab, getDefaultHomeForRole, type AdminTabKey } from './utils/rbac';
import type { BlueprintItem, ExamDetail, ExamItem } from './types/exam';
import type { StudentSessionInfo } from './types/student-cbt';
import { useAuthSession } from './hooks/useAuthSession';
import {
  TAB_TITLES,
  TAB_TO_PATH,
  buildFallbackExamDetail,
  getDocumentTitle,
  getTabFromPath
} from './routes/routeConfig';
import { LoggedOutRoutes } from './routes/LoggedOutRoutes';
import { SessionRouteView } from './routes/SessionRouteView';
import { AdminSessionsRoute, RoleProtectedRoute } from './routes/RoleProtectedRoute';

const CreateExamWizard = lazy(() => import('./pages/ExamWizard').then((m) => ({ default: m.CreateExamWizard })));
const QuestionBank = lazy(() => import('./pages/QuestionBank').then((m) => ({ default: m.QuestionBank })));
const ReviewQueue = lazy(() => import('./pages/ReviewQueue').then((m) => ({ default: m.ReviewQueue })));
const ImportQuestions = lazy(() => import('./pages/ImportQuestions').then((m) => ({ default: m.ImportQuestions })));
const BlueprintsPage = lazy(() => import('./pages/Blueprints').then((m) => ({ default: m.BlueprintsPage })));
const SchedulesPage = lazy(() => import('./pages/Schedules').then((m) => ({ default: m.SchedulesPage })));
const UsersPage = lazy(() => import('./pages/Users').then((m) => ({ default: m.UsersPage })));
const TicketsPage = lazy(() => import('./pages/Tickets').then((m) => ({ default: m.TicketsPage })));
const PackagesPage = lazy(() => import('./pages/Packages').then((m) => ({ default: m.PackagesPage })));
const TransactionsPage = lazy(() => import('./pages/Transactions').then((m) => ({ default: m.TransactionsPage })));
const AuditLogsPage = lazy(() => import('./pages/AuditLogs').then((m) => ({ default: m.AuditLogsPage })));
const Dashboard = lazy(() => import('./pages/Dashboard').then((m) => ({ default: m.Dashboard })));
const SettingsPage = lazy(() => import('./pages/Settings').then((m) => ({ default: m.SettingsPage })));
const PricingPage = lazy(() => import('./pages/Public/PricingPage').then((m) => ({ default: m.PricingPage })));
const LegalPage = lazy(() => import('./pages/Public/LegalPage').then((m) => ({ default: m.LegalPage })));
const StudentExamLobby = lazy(() => import('./pages/StudentCBT/StudentExamLobby').then((m) => ({ default: m.StudentExamLobby })));
const StudentBillingPage = lazy(() => import('./pages/StudentCBT/StudentBillingPage').then((m) => ({ default: m.StudentBillingPage })));
const AdmissionPredictorWidget = lazy(() => import('./pages/StudentCBT/AdmissionPredictorWidget').then((m) => ({ default: m.AdmissionPredictorWidget })));

export const App: React.FC = () => {
  const navigate = useNavigate();
  const location = useLocation();

  const [sidebarOpen, setSidebarOpen] = useState<boolean>(false);
  const [dismissedVerifyBanner, setDismissedVerifyBanner] = useState<boolean>(false);
  const [selectedBlueprintForWizard, setSelectedBlueprintForWizard] = useState<BlueprintItem | null>(null);
  const [editingExam, setEditingExam] = useState<ExamDetail | null>(null);
  const [activeCbtSession, setActiveCbtSession] = useState<StudentSessionInfo | null>(null);
  const [cbtExamTitle, setCbtExamTitle] = useState<string>('Đề thi V-SAT 2026');
  const [cbtDurationMinutes, setCbtDurationMinutes] = useState<number>(90);

  const handleWorkspaceReset = useCallback(() => {
    setActiveCbtSession(null);
    setSelectedBlueprintForWizard(null);
    setEditingExam(null);
    setSidebarOpen(false);
  }, []);

  const {
    currentUser,
    setCurrentUser,
    checkingAuth,
    role,
    handleLoginSuccess,
    handleLogout
  } = useAuthSession({ onSessionCleared: handleWorkspaceReset });

  const currentTab = useMemo(() => getTabFromPath(location.pathname), [location.pathname]);

  useEffect(() => {
    document.title = getDocumentTitle(location.pathname, currentTab);
  }, [location.pathname, currentTab]);

  const handleSelectTab = useCallback(
    (tab: string) => {
      if (role !== 'ADMIN' && !tab.startsWith('student-')) return;
      if (role === 'ADMIN' && !canAccessAdminTab(currentUser?.role, tab as AdminTabKey)) return;
      if (tab !== 'create-exam') {
        setSelectedBlueprintForWizard(null);
        setEditingExam(null);
      }
      const targetPath = TAB_TO_PATH[tab];
      if (targetPath) navigate(targetPath);
    },
    [navigate, role, currentUser?.role]
  );

  const handleOpenExamDetail = useCallback(
    async (examItem: ExamItem) => {
      setSelectedBlueprintForWizard(null);
      const hydrated = await fetchExamDetail(examItem.id);
      setEditingExam(hydrated || buildFallbackExamDetail(examItem));
      navigate('/admin/exams/new');
    },
    [navigate]
  );

  const handleSessionHydrated = useCallback(
    (session: StudentSessionInfo, title: string, duration: number) => {
      setActiveCbtSession(session);
      setCbtExamTitle(title);
      setCbtDurationMinutes(duration);
    },
    []
  );

  if (checkingAuth) {
    return <BrandedPageLoader message="Đang xác thực phiên đăng nhập..." fullScreen />;
  }

  if (role === 'LOGGED_OUT') {
    return <LoggedOutRoutes onLoginSuccess={handleLoginSuccess} />;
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

  const guardAdmin = (tab: AdminTabKey, element: React.ReactNode) => (
    <RoleProtectedRoute allowed={canTab(tab)} fallbackPath={defaultHome}>
      {element}
    </RoleProtectedRoute>
  );

  const guardStudent = (element: React.ReactNode) => (
    <RoleProtectedRoute allowed={!isAdmin} fallbackPath={defaultHome}>
      {element}
    </RoleProtectedRoute>
  );

  const sessionRouteElement = (mode: 'workspace' | 'scorecard') =>
    guardStudent(
      <SessionRouteView
        mode={mode}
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
    );

  const settingsElement = (
    <div className="p-margin">
      <SettingsPage
        currentUser={currentUser}
        onUserUpdated={setCurrentUser}
        onAccountDeleted={handleLogout}
      />
    </div>
  );

  return (
    <div className="min-h-screen bg-surface font-body-md text-on-surface antialiased">
      {isAdmin && (
        <Sidebar
          currentTab={currentTab}
          onSelectTab={handleSelectTab}
          userRole={currentUser?.role}
          isOpen={sidebarOpen}
          onClose={() => setSidebarOpen(false)}
        />
      )}

      <div className={isAdmin ? 'pl-0 lg:pl-[260px]' : 'pl-0'}>
        <Header
          currentTabName={TAB_TITLES[currentTab] || 'V-SAT Compass'}
          role={role}
          currentUser={currentUser}
          onLogout={handleLogout}
          onToggleSidebar={isAdmin ? () => setSidebarOpen((v) => !v) : undefined}
          onHomeClick={() => navigate(defaultHome)}
          onProfileClick={() => navigate(isAdmin ? '/admin/settings' : '/student/settings')}
        />

        <main className="relative pt-16 w-full min-h-screen bg-background">
          <Suspense fallback={<BrandedPageLoader message="Đang tải V-SAT Compass..." fullScreen={false} />}>
            {showStudentNavBar && <StudentNavBar currentTab={currentTab} onNavigate={navigate} />}
            {showVerifyEmailBanner && (
              <VerifyEmailBanner onDismiss={() => setDismissedVerifyBanner(true)} />
            )}

            <Routes>
              <Route path="/" element={<Navigate to={defaultHome} replace />} />
              <Route path="/login" element={<Navigate to={defaultHome} replace />} />
              <Route path="/register" element={<Navigate to={defaultHome} replace />} />
              <Route path="/pricing" element={<Navigate to={isAdmin ? '/admin/packages' : '/student/pricing'} replace />} />
              <Route path="/privacy" element={<LegalPage type="privacy" embedded />} />
              <Route path="/terms" element={<LegalPage type="terms" embedded />} />

              {/* Role-guarded Admin Routes */}
              <Route path="/admin/dashboard" element={guardAdmin('dashboard', <div className="p-margin"><Dashboard onNavigate={handleSelectTab} /></div>)} />
              <Route
                path="/admin/exams"
                element={guardAdmin(
                  'exams',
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
                )}
              />
              <Route
                path="/admin/exams/new"
                element={guardAdmin(
                  'create-exam',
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
                )}
              />
              <Route
                path="/admin/blueprints"
                element={guardAdmin(
                  'blueprints',
                  <BlueprintsPage
                    onCreateExamClick={(bp) => {
                      setSelectedBlueprintForWizard(bp || null);
                      setEditingExam(null);
                      navigate('/admin/exams/new');
                    }}
                  />
                )}
              />
              <Route
                path="/admin/schedules"
                element={guardAdmin(
                  'schedules',
                  <SchedulesPage
                    onViewSessions={(windowId) => {
                      navigate(windowId ? `/admin/sessions?windowId=${windowId}` : '/admin/sessions');
                    }}
                  />
                )}
              />
              <Route path="/admin/sessions" element={guardAdmin('sessions', <AdminSessionsRoute />)} />
              <Route path="/admin/question-bank" element={guardAdmin('question-bank', <QuestionBank />)} />
              <Route path="/admin/review-queue" element={guardAdmin('review-queue', <ReviewQueue />)} />
              <Route path="/admin/import-questions" element={guardAdmin('import-questions', <ImportQuestions />)} />
              <Route path="/admin/packages" element={guardAdmin('packages', <PackagesPage />)} />
              <Route path="/admin/transactions" element={guardAdmin('transactions', <TransactionsPage />)} />
              <Route path="/admin/users" element={guardAdmin('users', <UsersPage />)} />
              <Route path="/admin/tickets" element={guardAdmin('tickets', <TicketsPage />)} />
              <Route path="/admin/audit-logs" element={guardAdmin('audit-logs', <AuditLogsPage />)} />
              <Route path="/admin/settings" element={guardAdmin('settings', settingsElement)} />

              {/* Role-guarded Student Routes */}
              <Route
                path="/student/lobby"
                element={guardStudent(
                  <StudentExamLobby
                    onStartExam={(sessionInfo, examTitle, durationMinutes) => {
                      setActiveCbtSession(sessionInfo);
                      setCbtExamTitle(examTitle);
                      setCbtDurationMinutes(durationMinutes);
                      navigate(`/student/sessions/${sessionInfo.id}`);
                    }}
                  />
                )}
              />
              <Route path="/student/pricing" element={guardStudent(<PricingPage isAuthenticated={true} userRole={currentUser?.role} />)} />
              <Route path="/student/billing" element={guardStudent(<StudentBillingPage />)} />
              <Route path="/student/sessions/:sessionId" element={sessionRouteElement('workspace')} />
              <Route path="/student/sessions/:sessionId/result" element={sessionRouteElement('scorecard')} />
              <Route path="/student/admission" element={guardStudent(<div className="p-margin max-w-5xl mx-auto"><AdmissionPredictorWidget initialScore={330} /></div>)} />
              <Route path="/student/settings" element={guardStudent(settingsElement)} />

              <Route path="*" element={<NotFoundPage role={role} />} />
            </Routes>
          </Suspense>
        </main>
      </div>
    </div>
  );
};

export default App;
