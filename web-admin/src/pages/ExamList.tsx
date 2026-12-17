import React, { useState, useEffect } from 'react';
import {
  formatDifficultyVi,
  formatExamStatusVi,
  type ExamItem
} from '../types/exam';
import { fetchExams, discardDraftExam, SUBJECTS } from '../services/api';
import { formatVnd } from '../utils/cbt';
import { useFeedback } from '../components/common/useFeedback';

interface ExamListProps {
  onCreateClick: () => void;
  onDetailClick?: (exam: ExamItem) => void;
}

export const ExamList: React.FC<ExamListProps> = ({ onCreateClick, onDetailClick }) => {
  const { toast, confirm } = useFeedback();
  const [exams, setExams] = useState<ExamItem[]>([]);
  const [search, setSearch] = useState('');
  const [subjectFilter, setSubjectFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [loading, setLoading] = useState(true);
  const [apiError, setApiError] = useState<string | null>(null);

  const getSubjectId = (filter: string): number | undefined => {
    if (filter === 'ALL') return undefined;
    const match = SUBJECTS.find(s => s.code === filter);
    return match ? match.id : undefined;
  };

  const loadExams = async () => {
    setLoading(true);
    setApiError(null);
    try {
      const subjectId = getSubjectId(subjectFilter);
      const status = statusFilter !== 'ALL' ? statusFilter : undefined;
      const data = await fetchExams({ status, subjectId });
      setExams(data);
    } catch (err: unknown) {
      setExams([]);
      setApiError(err instanceof Error ? err.message : 'Không thể tải danh sách đề thi');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let ignore = false;
    const load = async () => {
      setLoading(true);
      try {
        const subjectId = getSubjectId(subjectFilter);
        const status = statusFilter !== 'ALL' ? statusFilter : undefined;
        const data = await fetchExams({ status, subjectId });
        if (!ignore) {
          setExams(data);
          setApiError(null);
        }
      } catch (err: unknown) {
        if (!ignore) {
          setExams([]);
          setApiError(err instanceof Error ? err.message : 'Không thể tải danh sách đề thi');
        }
      } finally {
        if (!ignore) setLoading(false);
      }
    };
    void load();
    return () => {
      ignore = true;
    };
  }, [subjectFilter, statusFilter]);

  const handleDelete = async (id: number) => {
    const confirmed = await confirm({
      title: 'Xóa bản nháp đề thi',
      message: 'Bạn có chắc muốn xóa bản nháp đề thi này?',
      confirmText: 'Xóa bản nháp',
      danger: true
    });
    if (!confirmed) return;
    try {
      setApiError(null);
      await discardDraftExam(id);
      toast('success', 'Đã xóa bản nháp đề thi.');
      await loadExams();
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'Không thể xóa bản nháp đề thi';
      setApiError(msg);
      toast('error', msg);
    }
  };

  const filteredExams = exams.filter(ex => {
    const matchesSearch = !search || ex.title.toLowerCase().includes(search.toLowerCase()) ||
                          ex.examCode.toLowerCase().includes(search.toLowerCase());
    return matchesSearch;
  });

  return (
    <div className="p-margin space-y-space-lg">
      {/* PAGE HEADER */}
      <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-space-md">
        <div className="space-y-1">
          <div className="flex items-center gap-space-sm flex-wrap">
            <h1 className="font-headline-lg text-headline-lg text-on-surface tracking-tight">
              Quản lý đề thi
            </h1>
            <span className="px-2 py-0.5 rounded-full font-label-sm text-label-sm bg-secondary-fixed text-on-secondary-fixed-variant">
              Quy chuẩn V-SAT 2026
            </span>
          </div>
          <p className="font-body-md text-body-md text-on-surface-variant">
            Quản lý, thẩm định ma trận cấu trúc 25 câu (150 điểm) và xuất bản đề thi V-SAT cho 8 môn học
          </p>
        </div>

        {/* Action buttons */}
        <div className="flex items-center gap-space-sm flex-wrap">
          <button
            onClick={() => void loadExams()}
            disabled={loading}
            className="h-9 px-space-md rounded-lg bg-surface-container hover:bg-surface-container-high text-on-surface font-label-md text-label-md flex items-center gap-1.5 shadow-sm transition-colors disabled:opacity-50"
            type="button"
          >
            <span className={`material-symbols-outlined text-[18px] text-outline ${loading ? 'animate-spin' : ''}`}>refresh</span>
            <span>Làm mới</span>
          </button>
          <button
            onClick={onCreateClick}
            className="h-9 px-space-md rounded-lg bg-primary hover:bg-tertiary text-on-primary font-label-md text-label-md flex items-center gap-1.5 shadow-sm transition-colors"
            type="button"
          >
            <span className="material-symbols-outlined text-[18px]">add</span>
            <span>Tạo đề thi mới</span>
          </button>
        </div>
      </div>

      {/* ERROR BANNER */}
      {apiError && (
        <div className="p-4 rounded-xl bg-red-50 border border-red-200 text-red-800 text-sm flex items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <span className="material-symbols-outlined text-red-600">error</span>
            <span>{apiError}</span>
          </div>
          <button
            type="button"
            onClick={() => void loadExams()}
            className="px-3 py-1 rounded-lg bg-red-600 text-white text-xs font-bold hover:bg-red-700"
          >
            Thử lại
          </button>
        </div>
      )}

      {/* FILTER BAR */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-space-md bg-surface-container-lowest p-space-md rounded-xl border border-outline-variant/30">
        <div className="flex flex-wrap items-center gap-space-sm w-full md:w-auto">
          <div className="relative flex-1 min-w-[200px] md:w-72">
            <span className="material-symbols-outlined absolute left-3 top-2.5 text-[18px] text-outline">
              search
            </span>
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Tìm theo mã đề, tên đề..."
              className="w-full h-9 pl-9 pr-3 text-body-sm bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
            />
          </div>

          <select
            value={subjectFilter}
            onChange={(e) => setSubjectFilter(e.target.value)}
            className="h-9 px-3 text-body-sm bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
          >
            <option value="ALL">Tất cả môn học</option>
            {SUBJECTS.map((s) => (
              <option key={s.code} value={s.code}>{s.name}</option>
            ))}
          </select>

          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            className="h-9 px-3 text-body-sm bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
          >
            <option value="ALL">Tất cả trạng thái</option>
            <option value="DRAFT">Bản nháp</option>
            <option value="PENDING_REVIEW">Chờ duyệt</option>
            <option value="PUBLISHED">Đã xuất bản</option>
            <option value="HIDDEN">Đang ẩn</option>
          </select>
        </div>

        <div className="text-body-sm text-outline font-medium self-end md:self-center">
          {loading ? 'Đang tải...' : `Tổng cộng: ${filteredExams.length} đề thi`}
        </div>
      </div>

      {/* EXAMS GRID / LOADING / EMPTY */}
      {loading ? (
        <div className="p-12 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 text-center text-outline space-y-2">
          <span className="material-symbols-outlined text-3xl animate-spin text-primary block">sync</span>
          <p className="text-sm">Đang tải danh sách đề thi V-SAT...</p>
        </div>
      ) : filteredExams.length === 0 ? (
        <div className="p-12 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 text-center text-outline space-y-3">
          <span className="material-symbols-outlined text-4xl text-outline/60 block">inventory_2</span>
          <p className="text-sm font-semibold text-on-surface">Chưa có đề thi nào phù hợp với bộ lọc</p>
          <p className="text-xs text-outline">Thử thay đổi từ khóa tìm kiếm hoặc tạo mới một đề thi chuẩn V-SAT 2026.</p>
          <button
            type="button"
            onClick={onCreateClick}
            className="px-4 py-2 rounded-xl bg-primary text-on-primary text-xs font-bold hover:bg-primary/90"
          >
            Tạo đề thi mới
          </button>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-space-md">
          {filteredExams.map((ex) => (
            <div
              key={ex.id}
              className="bg-surface-container-lowest p-space-md rounded-xl border border-outline-variant/30 shadow-sm hover:shadow-md transition-shadow flex flex-col justify-between gap-space-md"
            >
              <div className="space-y-space-sm">
                <div className="flex items-center justify-between gap-2 flex-wrap">
                  <span className="font-mono text-[11px] font-bold text-outline">
                    {ex.examCode}
                  </span>
                  <div className="flex items-center gap-1.5">
                    <span
                      className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                        ex.pricingType === 'FREE'
                          ? 'bg-emerald-50 text-emerald-700'
                          : 'bg-amber-50 text-amber-800'
                      }`}
                    >
                      {ex.pricingType === 'FREE'
                        ? 'Miễn phí'
                        : ex.pricingType === 'PACKAGE' && (!ex.price || ex.price <= 0)
                        ? 'Theo gói'
                        : formatVnd(ex.price)}
                    </span>
                    <span
                      className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                        ex.status === 'PUBLISHED'
                          ? 'bg-emerald-100 text-emerald-800'
                          : ex.status === 'DRAFT'
                          ? 'bg-amber-100 text-amber-800'
                          : ex.status === 'PENDING_REVIEW'
                          ? 'bg-sky-100 text-sky-800'
                          : 'bg-surface-container-high text-on-surface-variant'
                      }`}
                    >
                      {formatExamStatusVi(ex.status)}
                    </span>
                  </div>
                </div>

                <h3 className="font-headline-sm text-on-surface line-clamp-2">
                  {ex.title}
                </h3>

                <div className="flex items-center gap-space-sm flex-wrap text-[12px] text-outline">
                  <span className="font-semibold text-primary">{ex.subjectName}</span>
                  <span>•</span>
                  <span>{ex.questionCount ?? 0} câu</span>
                  <span>•</span>
                  <span>{ex.durationMinutes} phút</span>
                  <span>•</span>
                  <span>Độ khó: {formatDifficultyVi(ex.difficulty)}</span>
                </div>
              </div>

              <div className="flex items-center justify-between pt-space-sm border-t border-outline-variant/20">
                <span className="text-[11px] text-outline">
                  Cập nhật: {ex.updatedAt || 'Chưa cập nhật'}
                </span>

                <div className="flex items-center gap-1">
                  {ex.status === 'DRAFT' && (
                    <button
                      type="button"
                      onClick={() => void handleDelete(ex.id)}
                      className="p-1 rounded text-red-600 hover:bg-red-50 text-[11px] font-semibold"
                      title="Hủy bản nháp"
                    >
                      Xóa nháp
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => (onDetailClick ? onDetailClick(ex) : onCreateClick())}
                    className="px-2.5 py-1 rounded bg-surface-container hover:bg-surface-container-high text-primary text-[11px] font-bold transition-colors"
                  >
                    Chi tiết
                  </button>
                </div>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
