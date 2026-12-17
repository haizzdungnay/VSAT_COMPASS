import React, { Suspense, lazy } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { BrandedPageLoader } from '../components/common/BrandedPageLoader';
import { NotFoundPage } from '../components/common/NotFoundPage';
import type { AuthUser } from '../services/api';

const LoginPage = lazy(() => import('../pages/Login').then((m) => ({ default: m.LoginPage })));
const RegisterPage = lazy(() =>
  import('../pages/Auth/RegisterPage').then((m) => ({ default: m.RegisterPage }))
);
const ForgotPasswordPage = lazy(() =>
  import('../pages/Auth/ForgotPasswordPage').then((m) => ({ default: m.ForgotPasswordPage }))
);
const LandingPage = lazy(() =>
  import('../pages/Public/LandingPage').then((m) => ({ default: m.LandingPage }))
);
const PricingPage = lazy(() =>
  import('../pages/Public/PricingPage').then((m) => ({ default: m.PricingPage }))
);
const LegalPage = lazy(() =>
  import('../pages/Public/LegalPage').then((m) => ({ default: m.LegalPage }))
);

interface LoggedOutRoutesProps {
  onLoginSuccess: (user: AuthUser) => void;
}

export const LoggedOutRoutes: React.FC<LoggedOutRoutesProps> = ({ onLoginSuccess }) => {
  const location = useLocation();

  return (
    <Suspense fallback={<BrandedPageLoader message="Đang tải V-SAT Compass..." fullScreen />}>
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/pricing" element={<PricingPage isAuthenticated={false} />} />
        <Route path="/privacy" element={<LegalPage type="privacy" />} />
        <Route path="/terms" element={<LegalPage type="terms" />} />
        <Route path="/login" element={<LoginPage onLoginSuccess={onLoginSuccess} />} />
        <Route path="/register" element={<RegisterPage onLoginSuccess={onLoginSuccess} />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ForgotPasswordPage />} />
        <Route
          path="/admin/*"
          element={<Navigate to="/login" state={{ from: location }} replace />}
        />
        <Route
          path="/student/*"
          element={<Navigate to="/login" state={{ from: location }} replace />}
        />
        <Route path="*" element={<NotFoundPage role="LOGGED_OUT" />} />
      </Routes>
    </Suspense>
  );
};
