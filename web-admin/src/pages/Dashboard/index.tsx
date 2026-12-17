import React from 'react';
import {
  fetchAdminStats,
  fetchBankQuestions,
  fetchExams,
  type AdminStats
} from '../../services/api';
import { useAsyncResource } from '../../hooks/useAsyncResource';
import { formatVndStrict } from '../../utils/cbt';
import { AdmissionPredictorWidget } from '../StudentCBT/AdmissionPredictorWidget';

interface DashboardProps {
  onNavigate?: (tab: string) => void;
}

interface DashboardData {
  stats: AdminStats | null;
  bankQuestionCount: number | null;
  examListCount: number | null;
}

const INITIAL_DASHBOARD_DATA: DashboardData = {
  stats: null,
  bankQuestionCount: null,
  examListCount: null
};

export const Dashboard: React.FC<DashboardProps> = ({ onNavigate }) => {
  const {
    data: dashboardData,
    loading,
    error: loadError,
    reload: loadDashboard
  } = useAsyncResource(
    async (): Promise<DashboardData> => {
      const [adminStats, exams, questions] = await Promise.all([
        fetchAdminStats(),
        fetchExams().catch(() => null),
        fetchBankQuestions().catch(() => null)
      ]);
      return {
        stats: adminStats,
        examListCount: exams ? exams.length : null,
        bankQuestionCount: questions ? questions.length : null
      };
    },
    [],
    {
      initialData: INITIAL_DASHBOARD_DATA,
      fallbackError: 'Không thể tải số liệu thống kê hệ thống.'
    }
  );

  const { stats, bankQuestionCount, examListCount } = dashboardData;

  const totalExamsDisplay = stats ? stats.totalExams : examListCount;
  const recent7DaysTotal = stats?.sessionsLast7Days?.reduce((sum, count) => sum + (count || 0), 0) ?? 0;

  return (
    <div className="space-y-6">
      {/* Header Banner - Strict WEB-001 DOM Contract: First h1 */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl md:text-3xl font-black text-on-surface tracking-tight">
            Dashboard Tổng quan
          </h1>
          <div className="text-xs text-on-surface-variant font-medium mt-1">
            Tổng quan chỉ số vận hành hệ thống khảo thí V-SAT Compass 2026
          </div>
        </div>
        <div className="flex items-center gap-2">
          {onNavigate && (
            <button
              type="button"
              onClick={() => onNavigate('create-exam')}
              className="px-4 py-2 rounded-xl bg-primary text-on-primary text-xs font-bold shadow-sm hover:bg-primary/90 transition-all flex items-center gap-1.5"
            >
              <span className="material-symbols-outlined text-[18px]">add_circle</span>
              <span>Tạo đề thi mới</span>
            </button>
          )}
        </div>
      </div>

      {/* Center Executive Card - Strict WEB-001 DOM Contract: First h3, First p containing 'phân hóa điểm số' */}
      <div className="p-6 rounded-2xl bg-surface-container-lowest border border-outline-variant/40 border-l-4 border-l-primary shadow-sm space-y-3">
        <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-lg bg-primary text-on-primary text-[11px] font-bold whitespace-nowrap max-w-full">
          <span className="material-symbols-outlined text-[16px]" aria-hidden="true">verified</span>
          <span>ĐIỀU HÀNH CHUẨN HÓA V-SAT 2026</span>
        </div>
        <h3 className="text-xl md:text-2xl font-black text-on-surface tracking-tight">
          Trung tâm Điều hành V-SAT Compass
        </h3>
        <p className="text-sm text-on-surface-variant max-w-3xl leading-relaxed">
          Nền tảng khảo thí số toàn diện hỗ trợ 8 môn thi trắc nghiệm khách quan chuẩn V-SAT 2026. Phân tích ma trận đánh giá năng lực, tối ưu độ tin cậy và phân hóa điểm số phục vụ xét tuyển đại học đa phương thức.
        </p>
      </div>

      {loadError && (
        <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 flex items-center justify-between gap-4">
          <div className="flex items-center gap-2.5 text-rose-800 text-xs font-semibold">
            <span className="material-symbols-outlined text-[20px] text-rose-600">error</span>
            <span>{loadError}</span>
          </div>
          <button
            type="button"
            onClick={() => void loadDashboard()}
            className="px-3 py-1.5 rounded-lg bg-rose-600 text-white text-xs font-bold hover:bg-rose-700 transition-colors flex-shrink-0"
          >
            Thử lại
          </button>
        </div>
      )}

      {/* KPI Cards Grid */}
      <div className="grid grid-cols-2 md:grid-cols-4 gap-4 tabular-nums">
        <div className="p-5 rounded-2xl bg-surface border border-outline-variant/30 shadow-sm space-y-2">
          <div className="flex items-center justify-between text-outline">
            <span className="text-xs font-bold text-on-surface-variant">Tổng số đề thi</span>
            <span className="material-symbols-outlined text-primary text-xl">description</span>
          </div>
          <div className="text-2xl md:text-3xl font-black text-on-surface font-mono">
            {loading ? '...' : totalExamsDisplay !== null ? totalExamsDisplay.toLocaleString('vi-VN') : '—'}
          </div>
          <div className="text-[11px] text-on-surface-variant font-semibold flex items-center gap-1">
            <span className="material-symbols-outlined text-xs text-primary">quiz</span>
            <span>
              {bankQuestionCount !== null
                ? `${bankQuestionCount.toLocaleString('vi-VN')} câu hỏi trong ngân hàng`
                : 'Đồng bộ từ máy chủ khảo thí'}
            </span>
          </div>
        </div>

        <div className="p-5 rounded-2xl bg-surface border border-outline-variant/30 shadow-sm space-y-2">
          <div className="flex items-center justify-between text-outline">
            <span className="text-xs font-bold text-on-surface-variant">Câu hỏi chờ duyệt</span>
            <span className="material-symbols-outlined text-secondary text-xl">fact_check</span>
          </div>
          <div className="text-2xl md:text-3xl font-black text-on-surface font-mono">
            {loading ? '...' : stats ? stats.pendingQuestions.toLocaleString('vi-VN') : '—'}
          </div>
          <div className="text-[11px] text-amber-700 font-semibold flex items-center gap-1">
            <span className="material-symbols-outlined text-xs">report_problem</span>
            <span>{stats ? `${stats.errorTickets} ticket báo lỗi đang mở` : 'Kiểm định nội dung'}</span>
          </div>
        </div>

        <div className="p-5 rounded-2xl bg-surface border border-outline-variant/30 shadow-sm space-y-2">
          <div className="flex items-center justify-between text-outline">
            <span className="text-xs font-bold text-on-surface-variant">Lượt thi hôm nay</span>
            <span className="material-symbols-outlined text-amber-600 text-xl">event_available</span>
          </div>
          <div className="text-2xl md:text-3xl font-black text-on-surface font-mono">
            {loading ? '...' : stats ? stats.totalSessionsToday.toLocaleString('vi-VN') : '—'}
          </div>
          <div className="text-[11px] text-amber-700 font-semibold flex items-center gap-1">
            <span className="material-symbols-outlined text-xs" aria-hidden="true">trending_up</span>
            <span>{stats ? `${recent7DaysTotal.toLocaleString('vi-VN')} lượt trong 7 ngày qua` : 'Giám sát Proctoring active'}</span>
          </div>
        </div>

        <div className="p-5 rounded-2xl bg-surface border border-outline-variant/30 shadow-sm space-y-2">
          <div className="flex items-center justify-between text-outline">
            <span className="text-xs font-bold text-on-surface-variant">Tổng người dùng</span>
            <span className="material-symbols-outlined text-primary text-xl">group</span>
          </div>
          <div className="text-2xl md:text-3xl font-black text-on-surface font-mono">
            {loading ? '...' : stats ? stats.totalUsers.toLocaleString('vi-VN') : '—'}
          </div>
          <div className="text-[11px] text-emerald-700 font-semibold flex items-center gap-1">
            <span className="material-symbols-outlined text-xs">payments</span>
            <span>
              {stats
                ? `Doanh thu hôm nay: ${formatVndStrict(stats.revenueToday)}`
                : 'Thống kê tài khoản thật'}
            </span>
          </div>
        </div>
      </div>

      {/* Embedded Admission Predictor Widget */}
      <div className="pt-2">
        <AdmissionPredictorWidget initialScore={330} />
      </div>
    </div>
  );
};
