import React from 'react';
import { useNavigate } from 'react-router-dom';
import type { WebRole } from '../../services/api';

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
      : '/login';

  const homeLabel =
    role === 'ADMIN'
      ? 'Về trang Quản trị đề thi'
      : role === 'STUDENT'
      ? 'Về Cổng thi CBT'
      : 'Về trang Đăng nhập';

  return (
    <div className="min-h-[70vh] flex items-center justify-center p-6">
      <div className="max-w-md w-full rounded-2xl bg-surface-container-lowest border border-outline-variant/40 shadow-sm p-8 text-center space-y-4">
        <div className="inline-flex items-center justify-center w-14 h-14 rounded-2xl bg-primary/10 text-primary">
          <span className="material-symbols-outlined text-[32px]">explore_off</span>
        </div>
        <div className="space-y-1">
          <div className="text-xs font-mono font-bold uppercase tracking-widest text-primary">
            HTTP 404
          </div>
          <h1 className="text-xl font-black text-on-surface">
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
          <span className="material-symbols-outlined text-[16px]">home</span>
          <span>{homeLabel}</span>
        </button>
      </div>
    </div>
  );
};
