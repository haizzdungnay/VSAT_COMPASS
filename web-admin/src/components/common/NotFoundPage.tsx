import React from 'react';
import { useNavigate } from 'react-router-dom';
import type { WebRole } from '../../services/api';
import { CompassOffIcon, HomeIcon } from './BrandIcons';

interface NotFoundPageProps {
  role: WebRole | 'LOGGED_OUT';
}

export const NotFoundPage: React.FC<NotFoundPageProps> = ({ role }) => {
  const navigate = useNavigate();

  const homePath =
    role === 'ADMIN'
      ? '/admin/exams'
      : role === 'STUDENT'
      ? '/student/lobby'
      : '/';

  const homeLabel =
    role === 'ADMIN'
      ? 'Về trang Quản trị đề thi'
      : role === 'STUDENT'
      ? 'Về Cổng thi CBT'
      : 'Về trang chủ';

  return (
    <div className="min-h-[70vh] flex items-center justify-center p-4 sm:p-6">
      <div className="max-w-md w-full rounded-2xl bg-surface-container-lowest border border-outline-variant/40 shadow-sm p-5 sm:p-8 text-center space-y-4">
        <div className="inline-flex items-center justify-center w-14 h-14 rounded-2xl bg-primary/10 text-primary">
          <CompassOffIcon className="w-8 h-8" />
        </div>
        <div className="space-y-1">
          <div className="text-xs font-mono font-bold uppercase tracking-widest text-primary">
            HTTP 404
          </div>
          <h1 className="text-xl sm:text-2xl font-black tracking-tight text-on-surface">
            404 — Không tìm thấy trang
          </h1>
          <p className="text-xs text-on-surface-variant leading-relaxed">
            Đường dẫn bạn truy cập không tồn tại hoặc bạn không có quyền mở trang này.
          </p>
        </div>
        <button
          type="button"
          onClick={() => navigate(homePath, { replace: true })}
          className="px-5 py-2.5 rounded-xl bg-primary text-on-primary text-xs font-bold hover:bg-primary/90 transition-colors inline-flex items-center gap-1.5"
        >
          <HomeIcon className="w-4 h-4" />
          <span>{homeLabel}</span>
        </button>
      </div>
    </div>
  );
};
