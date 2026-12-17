import React, { lazy, useEffect, useState } from 'react';
import { Navigate, useNavigate, useParams } from 'react-router-dom';
import { fetchPublicExamDetail, fetchStudentSession } from '../services/api';
import type { PublicExamSummary, StudentSessionInfo } from '../types/student-cbt';
import { getErrorMessage } from '../utils/formatters';

const StudentCBTWorkspace = lazy(() =>
  import('../pages/StudentCBT/StudentCBTWorkspace').then((m) => ({
    default: m.StudentCBTWorkspace
  }))
);
const StudentScorecard = lazy(() =>
  import('../pages/StudentCBT/StudentScorecard').then((m) => ({
    default: m.StudentScorecard
  }))
);

export interface SessionRouteViewProps {
  mode: 'workspace' | 'scorecard';
  activeCbtSession: StudentSessionInfo | null;
  cbtExamTitle: string;
  cbtDurationMinutes: number;
  onSessionHydrated: (session: StudentSessionInfo, title: string, duration: number) => void;
  onFinishSession: (submitted: StudentSessionInfo) => void;
  onExitLobby: () => void;
}

export const SessionRouteView: React.FC<SessionRouteViewProps> = ({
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
          let detail: PublicExamSummary | null = null;
          try {
            detail = await fetchPublicExamDetail(session.examId);
          } catch {
            detail = null;
          }
          if (detail?.title) title = detail.title;
          if (detail?.durationMinutes) duration = detail.durationMinutes;
        }
        if (cancelled) return;
        setFetchedSession(session);
        setFetchedTitle(title);
        setFetchedDuration(duration);
        setLoadError(null);
        setLoadedSessionId(numericSessionId);
        onSessionHydrated(session, title, duration);
      })
      .catch((err: unknown) => {
        if (cancelled) return;
        setLoadError(getErrorMessage(err, 'Không thể tải thông tin phiên thi.'));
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
        <p className="text-sm font-bold text-rose-700">
          {loadError || 'Không tìm thấy phiên thi này.'}
        </p>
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
