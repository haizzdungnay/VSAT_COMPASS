import React from 'react';
import { CompassLogoIcon } from './BrandIcons';

interface BrandedPageLoaderProps {
  message?: string;
  fullScreen?: boolean;
}

export const BrandedPageLoader: React.FC<BrandedPageLoaderProps> = ({
  message = 'Đang tải V-SAT Compass...',
  fullScreen = true
}) => (
  <div
    className={`${
      fullScreen ? 'min-h-screen' : 'min-h-[60vh]'
    } bg-surface flex flex-col items-center justify-center p-6 text-center`}
    role="status"
    aria-live="polite"
  >
    <div className="relative flex items-center justify-center w-16 h-16 mb-4">
      <div className="absolute inset-0 rounded-full border-2 border-primary/20 border-t-primary animate-spin" />
      <div className="w-11 h-11 rounded-2xl bg-primary text-on-primary flex items-center justify-center shadow-sm">
        <CompassLogoIcon className="w-6 h-6" />
      </div>
    </div>
    <p className="text-sm font-bold text-primary tracking-tight">{message}</p>
    <p className="text-xs text-on-surface-variant mt-1">Hệ thống Khảo thí &amp; Luyện thi V-SAT 2026</p>
  </div>
);
