import { useCallback, useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import {
  clearAuthSession,
  fetchCurrentUser,
  getStoredToken,
  getStoredUser,
  logoutSession,
  mapBackendRoleToWebRole,
  type AuthUser,
  type WebRole
} from '../services/api';
import { getDefaultHomeForRole, isSafeInternalRedirectPath } from '../utils/rbac';

interface RedirectLocationState {
  from?: {
    pathname?: string;
    search?: string;
  };
}

export interface UseAuthSessionOptions {
  onSessionCleared?: () => void;
}

export function useAuthSession(options?: UseAuthSessionOptions) {
  const navigate = useNavigate();
  const location = useLocation();
  const onSessionClearedRef = useRef(options?.onSessionCleared);

  useEffect(() => {
    onSessionClearedRef.current = options?.onSessionCleared;
  });

  const [currentUser, setCurrentUser] = useState<AuthUser | null>(() =>
    getStoredToken() ? getStoredUser() : null
  );
  const [checkingAuth, setCheckingAuth] = useState<boolean>(() => Boolean(getStoredToken()));

  const role: WebRole | 'LOGGED_OUT' = currentUser
    ? mapBackendRoleToWebRole(currentUser.role)
    : 'LOGGED_OUT';

  const resetSessionState = useCallback(() => {
    setCurrentUser(null);
    onSessionClearedRef.current?.();
  }, []);

  const refreshCurrentUser = useCallback(async (): Promise<AuthUser | null> => {
    const verifiedUser = await fetchCurrentUser();
    if (verifiedUser) {
      setCurrentUser(verifiedUser);
      return verifiedUser;
    }
    clearAuthSession();
    resetSessionState();
    return null;
  }, [resetSessionState]);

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

  const handleLoginSuccess = useCallback(
    (user: AuthUser) => {
      setCurrentUser(user);
      const nextRole = mapBackendRoleToWebRole(user.role);
      const defaultTarget = getDefaultHomeForRole(user.role);
      const state = location.state as RedirectLocationState | null;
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
    },
    [location.state, navigate]
  );

  const handleLogout = useCallback(async () => {
    await logoutSession();
    resetSessionState();
    navigate('/login', { replace: true });
  }, [navigate, resetSessionState]);

  return {
    currentUser,
    setCurrentUser,
    checkingAuth,
    role,
    handleLoginSuccess,
    handleLogout,
    refreshCurrentUser
  };
}
