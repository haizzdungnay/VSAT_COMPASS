import React, { useState } from 'react';
import type { FullQuestionItem } from '../../types/exam';
import {
  approveBankQuestion,
  fetchBankQuestions,
  fetchQuestionDetail,
  getStoredUser,
  rejectBankQuestion,
  SUBJECTS,
  submitQuestionForReview
} from '../../services/api';
import { normalizeBackendRole } from '../../utils/rbac';
import { getSubjectIdByCode } from '../../utils/questionLabels';
import { useDebouncedValue } from '../../hooks/useDebouncedValue';
import { useAsyncResource } from '../../hooks/useAsyncResource';
import { useFeedback } from '../../components/common/useFeedback';
import { QuestionCreateModal } from './QuestionCreateModal';
import { QuestionBankFilters } from './QuestionBankFilters';
import { QuestionBankCard } from './QuestionBankCard';

export const QuestionBank: React.FC = () => {
  const { toast } = useFeedback();
  const currentRole = normalizeBackendRole(getStoredUser()?.role);
  const canModerate = currentRole === 'SUPER_ADMIN' || currentRole === 'CONTENT_ADMIN';

  const [search, setSearch] = useState('');
  const debouncedSearch = useDebouncedValue(search, 300);
  const [subjectFilter, setSubjectFilter] = useState('ALL');
  const [typeFilter, setTypeFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingQuestion, setEditingQuestion] = useState<FullQuestionItem | null>(null);
  const [actionId, setActionId] = useState<number | null>(null);

  const {
    data: questions,
    loading,
    error: apiError,
    reload,
    setData: setQuestions
  } = useAsyncResource<FullQuestionItem[]>(
    () =>
      fetchBankQuestions({
        status: statusFilter,
        subjectId: getSubjectIdByCode(SUBJECTS, subjectFilter),
        questionType: typeFilter,
        q: debouncedSearch
      }),
    [subjectFilter, typeFilter, statusFilter, debouncedSearch],
    {
      initialData: [],
      resetOnError: true,
      fallbackError: 'Không thể tải ngân hàng câu hỏi'
    }
  );

  const handleApprove = async (id: number) => {
    setActionId(id);
    try {
      const res = await approveBankQuestion(id);
      if (res.ok) {
        setQuestions((prev) => prev.map((q) => (q.id === id ? { ...q, status: 'APPROVED' } : q)));
        toast('success', 'Đã phê duyệt câu hỏi thành công.');
      } else {
        toast('error', res.error || 'Không thể phê duyệt câu hỏi.');
      }
    } finally {
      setActionId(null);
    }
  };

  const handleReject = async (id: number) => {
    setActionId(id);
    try {
      const res = await rejectBankQuestion(id, 'Từ chối từ Ngân hàng câu hỏi');
      if (res.ok) {
        setQuestions((prev) => prev.map((q) => (q.id === id ? { ...q, status: 'ARCHIVED' } : q)));
        toast('success', 'Đã chuyển câu hỏi sang trạng thái Từ chối.');
      } else {
        toast('error', res.error || 'Không thể từ chối câu hỏi.');
      }
    } finally {
      setActionId(null);
    }
  };

  const handleSubmitForReview = async (id: number) => {
    setActionId(id);
    try {
      const res = await submitQuestionForReview(id);
      if (res.ok) {
        setQuestions((prev) =>
          prev.map((q) => (q.id === id ? { ...q, status: 'PENDING_REVIEW' } : q))
        );
        toast('success', 'Đã gửi câu hỏi vào hàng đợi duyệt.');
      } else {
        toast('error', res.error || 'Không thể gửi duyệt câu hỏi.');
      }
    } finally {
      setActionId(null);
    }
  };

  const handleEdit = async (id: number) => {
    try {
      const detail = await fetchQuestionDetail(id);
      const target = detail || questions.find((q) => q.id === id) || null;
      setEditingQuestion(target);
      setIsModalOpen(true);
    } catch {
      const fallback = questions.find((q) => q.id === id) || null;
      setEditingQuestion(fallback);
      setIsModalOpen(true);
    }
  };

  const handleOpenCreate = () => {
    setEditingQuestion(null);
    setIsModalOpen(true);
  };

  const handleSaved = (savedQ: FullQuestionItem) => {
    setQuestions((prev) => {
      const exists = prev.some((q) => q.id === savedQ.id);
      if (exists) {
        return prev.map((q) => (q.id === savedQ.id ? savedQ : q));
      }
      return [savedQ, ...prev];
    });
  };

  const filtered = questions.filter((q) => {
    const matchesSearch =
      !search ||
      q.questionCode.toLowerCase().includes(search.toLowerCase()) ||
      q.questionText.toLowerCase().includes(search.toLowerCase());
    const matchesType = typeFilter === 'ALL' || q.questionType === typeFilter;
    const matchesStatus = statusFilter === 'ALL' || q.status === statusFilter;
    return matchesSearch && matchesType && matchesStatus;
  });

  return (
    <div className="p-margin space-y-space-lg">
      <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-space-md">
        <div className="space-y-1">
          <div className="flex items-center gap-space-sm">
            <h1 className="font-headline-lg text-headline-lg text-on-surface tracking-tight">
              Ngân hàng câu hỏi V-SAT 2026
            </h1>
            <span className="px-2 py-0.5 rounded-full font-label-sm text-label-sm bg-secondary-fixed text-on-secondary-fixed-variant">
              Tích hợp KaTeX Math Engine
            </span>
          </div>
          <p className="font-body-md text-body-md text-on-surface-variant">
            Quản trị kho câu hỏi 4 dạng thức chuẩn khảo thí V-SAT cho 8 môn: Đúng/Sai, Trắc nghiệm 4
            lựa chọn, Ghép hợp, Điền số
          </p>
        </div>

        <div className="flex items-center gap-space-sm">
          <button
            onClick={() => void reload()}
            type="button"
            className="h-9 px-space-md rounded-lg bg-surface-container hover:bg-surface-container-high text-on-surface font-label-md text-label-md flex items-center gap-1.5 shadow-sm transition-colors"
          >
            <span className="material-symbols-outlined text-[18px] text-outline">refresh</span>
            <span>Làm mới</span>
          </button>
          <button
            onClick={handleOpenCreate}
            type="button"
            className="h-9 px-space-md rounded-lg bg-primary hover:bg-tertiary text-on-primary font-label-md text-label-md flex items-center gap-1.5 shadow-sm transition-colors"
          >
            <span className="material-symbols-outlined text-[18px]">add</span>
            <span>Thêm câu hỏi mới</span>
          </button>
        </div>
      </div>

      {apiError && (
        <div className="p-4 rounded-xl bg-red-50 border border-red-200 text-red-800 text-sm flex items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <span className="material-symbols-outlined text-red-600">error</span>
            <span>{apiError}</span>
          </div>
          <button
            type="button"
            onClick={() => void reload()}
            className="px-3 py-1 rounded-lg bg-red-600 text-white text-xs font-bold hover:bg-red-700"
          >
            Thử lại
          </button>
        </div>
      )}

      <QuestionBankFilters
        search={search}
        onSearchChange={setSearch}
        subjectFilter={subjectFilter}
        onSubjectFilterChange={setSubjectFilter}
        typeFilter={typeFilter}
        onTypeFilterChange={setTypeFilter}
        statusFilter={statusFilter}
        onStatusFilterChange={setStatusFilter}
        loading={loading}
        resultCount={filtered.length}
      />

      <div className="space-y-4">
        {loading && questions.length === 0 ? (
          <div className="p-12 text-center bg-surface-container-lowest rounded-xl border border-outline-variant/30 text-outline flex flex-col items-center gap-2">
            <span className="material-symbols-outlined text-[32px] animate-spin text-primary">
              progress_activity
            </span>
            <span className="text-body-sm">Đang tải ngân hàng câu hỏi...</span>
          </div>
        ) : filtered.length === 0 ? (
          <div className="p-12 text-center bg-surface-container-lowest rounded-xl border border-outline-variant/30 text-outline space-y-2">
            <span className="material-symbols-outlined text-[42px] text-outline/40">quiz</span>
            <div className="font-headline-sm text-on-surface">Chưa có câu hỏi phù hợp</div>
            <p className="text-body-sm text-outline">
              Thử thay đổi bộ lọc môn học / dạng câu hỏi hoặc thêm câu hỏi mới.
            </p>
          </div>
        ) : (
          filtered.map((q) => (
            <QuestionBankCard
              key={q.id}
              question={q}
              canModerate={canModerate}
              isBusy={actionId === q.id}
              onEdit={(id) => void handleEdit(id)}
              onApprove={(id) => void handleApprove(id)}
              onReject={(id) => void handleReject(id)}
              onSubmitForReview={(id) => void handleSubmitForReview(id)}
            />
          ))
        )}
      </div>

      <QuestionCreateModal
        key={editingQuestion?.id ? `edit-${editingQuestion.id}` : 'new'}
        isOpen={isModalOpen}
        onClose={() => {
          setIsModalOpen(false);
          setEditingQuestion(null);
        }}
        onSuccess={handleSaved}
        initialData={editingQuestion}
      />
    </div>
  );
};
