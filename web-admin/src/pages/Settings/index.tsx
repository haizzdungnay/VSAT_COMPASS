import React from 'react';
import { getStoredUser, type AuthUser } from '../../services/api';
import { ScoringStandardsCard } from './ScoringStandardsCard';
import { EmailVerificationBanner } from './EmailVerificationBanner';
import { ProfileSettingsForm } from './ProfileSettingsForm';
import { ChangePasswordForm } from './ChangePasswordForm';
import { DeleteAccountDangerZone } from './DeleteAccountDangerZone';

interface SettingsPageProps {
  currentUser?: AuthUser | null;
  onUserUpdated?: (user: AuthUser) => void;
  onAccountDeleted?: () => void;
}

export const SettingsPage: React.FC<SettingsPageProps> = ({
  currentUser,
  onUserUpdated,
  onAccountDeleted
}) => {
  const initialUser = currentUser ?? getStoredUser();

  return (
    <div className="space-y-6">
      {/* Header Banner - Strict WEB-009 DOM Contract: First h1; keep intro subtitle as div (NOT p) */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl md:text-3xl font-black text-on-surface tracking-tight">
            Cấu hình &amp; Quy chuẩn
          </h1>
          <div className="text-xs text-on-surface-variant font-medium mt-1">
            Quy chuẩn kỹ thuật khảo thí, barem điểm số và thiết lập tài khoản cá nhân trên V-SAT
            2026
          </div>
        </div>
      </div>

      <ScoringStandardsCard />

      <EmailVerificationBanner
        email={initialUser?.email}
        isEmailVerified={Boolean(initialUser?.emailVerified)}
        onUserUpdated={onUserUpdated}
      />

      <ProfileSettingsForm initialUser={initialUser} onUserUpdated={onUserUpdated} />

      <ChangePasswordForm />

      <DeleteAccountDangerZone
        hasGoogleLinked={Boolean(initialUser?.hasGoogleLinked)}
        onAccountDeleted={onAccountDeleted}
      />
    </div>
  );
};
