import React, { lazy } from 'react';
import { Navigate, useSearchParams } from 'react-router-dom';

const ExamSessionsPage = lazy(() =>
  import('../pages/ExamSessions').then((m) => ({ default: m.ExamSessionsPage }))
);

export interface RoleProtectedRouteProps {
  allowed: boolean;
  fallbackPath: string;
  children: React.ReactNode;
}

export const RoleProtectedRoute: React.FC<RoleProtectedRouteProps> = ({
  allowed,
  fallbackPath,
  children
}) => {
  if (!allowed) {
    return <Navigate to={fallbackPath} replace />;
  }
  return <>{children}</>;
};

export const AdminSessionsRoute: React.FC = () => {
  const [searchParams] = useSearchParams();
  const rawWindowId = searchParams.get('windowId');
  const parsedWindowId =
    rawWindowId && Number.isFinite(Number(rawWindowId)) ? Number(rawWindowId) : null;

  return <ExamSessionsPage key={parsedWindowId ?? 'all'} initialWindowId={parsedWindowId} />;
};
