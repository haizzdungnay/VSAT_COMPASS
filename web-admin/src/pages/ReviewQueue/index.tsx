import React, { useState } from 'react';
import type { FullQuestionItem } from '../../types/exam';
import {
  approveBankQuestion,
  fetchQuestionDetail,
  fetchReviewQueue,
  rejectBankQuestion,
  requestRevisionBankQuestion,
  SUBJECTS
} from '../../services/api';
import { useAsyncResource } from '../../hooks/useAsyncResource';
import { getErrorMessage } from '../../utils/formatters';
import { filterReviewQuestions, validateReviewAction } from './reviewQueueUtils';
import { ReviewQueueTable } from './ReviewQueueTable';
import { ReviewQuestionDetailModal } from './ReviewQuestionDetailModal';

const PAGE_SIZE = 20;

const STATUS_TABS = [
  { key: 'PENDING_REVIEW', label: 'Chờ duyệt', icon: 'pending' },
  { key: 'APPROVED', label: 'Đã duyệt', icon: 'check_circle' },
  { key: 'NEEDS_REVISION', label: 'Yêu cầu sửa', icon: 'edit_note' },
  { key: 'ARCHIVED', label: 'Đã từ chối', icon: 'cancel' },
  { key: 'PUBLISHED', label: 'Đã phát hành', icon: 'public' },
  { key: 'ALL', label: 'Tất cả trạng thái', icon: 'list' }
] as const;

export const ReviewQueue: React.FC = () => {
  const [statusFilter, setStatusFilter] = useState<string>('PENDING_REVIEW');
  const [page, setPage] = useState<number>(0);
  const [subjectFilter, setSubjectFilter] = useState<string>('ALL');
  const [typeFilter, setTypeFilter] = useState<string>('ALL');
  const [search, setSearch] = useState<string>('');

  const [selectedQuestion, setSelectedQuestion] = useState<FullQuestionItem | null>(null);
  const [loadingDetailId, setLoadingDetailId] = useState<number | null>(null);
  const [comment, setComment] = useState<string>('');
  const [submittingAction, setSubmittingAction] = useState<boolean>(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const {
    data: questions,
    loading,
    error: fetchError,
    reload
  } = useAsyncResource<FullQuestionItem[]>(
    () => fetchReviewQueue({ status: statusFilter, page, size: PAGE_SIZE }),
    [statusFilter, page],
    {
      initialData: [],
      resetOnError: true,
      fallbackError: 'Không thể tải danh sách duyệt từ máy chủ.'
    }
  );

  const handleOpenDetail = async (id: number) => {
    setLoadingDetailId(id);
    setErrorMessage(null);
    setComment('');
    try {
      const detail = await fetchQuestionDetail(id);
      if (detail) {
        setSelectedQuestion(detail);
      } else {
        setErrorMessage('Không thể tải chi tiết câu hỏi từ máy chủ.');
      }
    } catch (err: unknown) {
      setErrorMessage(getErrorMessage(err, 'Không thể tải chi tiết câu hỏi.'));
    } finally {
      setLoadingDetailId(null);
    }
  };

  const handleReviewAction = async (
    action: 'APPROVE' | 'REQUEST_REVISION' | 'REJECT',
    id: number
  ) => {
    if (!selectedQuestion) return;
    const validation = validateReviewAction(action, selectedQuestion.status, comment);
    if (!validation.allowed) {
      setErrorMessage(validation.error || 'Không thể thực hiện thao tác duyệt câu hỏi này.');
      return;
    }

    setSubmittingAction(true);
    setErrorMessage(null);
    try {
      const res =
        action === 'APPROVE'
          ? await approveBankQuestion(id, validation.normalizedComment)
          : action === 'REQUEST_REVISION'
            ? await requestRevisionBankQuestion(id, validation.normalizedComment)
            : await rejectBankQuestion(id, validation.normalizedComment);

      if (res.ok) {
        setSelectedQuestion(null);
        await reload();
      } else {
        const fallback =
          action === 'APPROVE'
            ? 'Duyệt thất bại.'
            : action === 'REQUEST_REVISION'
              ? 'Yêu cầu sửa thất bại.'
              : 'Từ chối thất bại.';
        setErrorMessage(res.error || fallback);
      }
    } catch (err: unknown) {
      setErrorMessage(getErrorMessage(err, 'Không thể thực hiện thao tác duyệt.'));
    } finally {
      setSubmittingAction(false);
    }
  };

  const filtered = filterReviewQuestions(questions, {
    subject: subjectFilter,
    type: typeFilter,
    search
  });

  return (
    <div className="p-margin space-y-space-lg">
      <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-space-md">
        <div className="space-y-1">
          <div className="flex items-center gap-space-sm">
            <h1 className="font-headline-lg text-headline-lg text-on-surface tracking-tight">
              Hàng đợi duyệt câu hỏi V-SAT
            </h1>
            <span className="px-2 py-0.5 rounded-full font-label-sm text-label-sm bg-primary-fixed text-on-primary-fixed font-medium">
              Q-ADM Workflow
            </span>
          </div>
          <p className="font-body-md text-body-md text-on-surface-variant">
            Phê duyệt, yêu cầu sửa đổi hoặc từ chối câu hỏi do Cộng tác viên gửi lên ngân hàng câu
            hỏi
          </p>
        </div>

        <div className="flex items-center gap-space-sm">
          <button
            type="button"
            onClick={() => void reload()}
            disabled={loading}
            className="h-9 px-space-md rounded-lg bg-surface-container hover:bg-surface-container-high text-on-surface font-label-md text-label-md flex items-center gap-1.5 shadow-sm transition-colors disabled:opacity-50"
          >
            <span
              className={`material-symbols-outlined text-[18px] text-outline ${
                loading ? 'animate-spin' : ''
              }`}
            >
              refresh
            </span>
            <span>Làm mới</span>
          </button>
        </div>
      </div>

      {fetchError && (
        <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 flex items-center justify-between gap-3 font-body-sm">
          <div className="flex items-center gap-2">
            <span className="material-symbols-outlined text-[20px] text-rose-600">error</span>
            <span>{fetchError}</span>
          </div>
          <button
            type="button"
            onClick={() => void reload()}
            className="px-3 py-1 rounded-lg bg-rose-600 text-white font-label-sm font-medium hover:bg-rose-700"
          >
            Thử lại
          </button>
        </div>
      )}

      <div className="flex items-center gap-2 border-b border-outline-variant/30 pb-3 overflow-x-auto">
        {STATUS_TABS.map((tab) => (
          <button
            key={tab.key}
            type="button"
            onClick={() => {
              setStatusFilter(tab.key);
              setPage(0);
            }}
            className={`px-3.5 py-1.5 rounded-lg font-label-md text-label-md flex items-center gap-1.5 transition-colors whitespace-nowrap ${
              statusFilter === tab.key
                ? 'bg-primary text-on-primary font-medium shadow-sm'
                : 'bg-surface-container-low hover:bg-surface-container text-on-surface-variant'
            }`}
          >
            <span className="material-symbols-outlined text-[16px]">{tab.icon}</span>
            <span>{tab.label}</span>
          </button>
        ))}
      </div>

      <div className="flex flex-col md:flex-row gap-space-sm items-stretch md:items-center justify-between">
        <div className="flex-1 relative max-w-md">
          <span className="material-symbols-outlined absolute left-3 top-2.5 text-[18px] text-outline">
            search
          </span>
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Tìm theo mã câu hỏi hoặc từ khóa..."
            className="w-full h-10 pl-9 pr-3 rounded-lg border border-outline-variant/40 bg-surface-container-lowest font-body-sm text-on-surface placeholder:text-outline focus:outline-none focus:border-primary focus:ring-1 focus:ring-primary transition-colors"
          />
        </div>

        <div className="flex items-center gap-2 flex-wrap">
          <select
            value={subjectFilter}
            onChange={(e) => setSubjectFilter(e.target.value)}
            className="h-10 px-3 rounded-lg border border-outline-variant/40 bg-surface-container-lowest font-body-sm text-on-surface focus:outline-none focus:border-primary"
          >
            <option value="ALL">Tất cả môn học</option>
            {SUBJECTS.map((s) => (
              <option key={s.code} value={s.code}>
                {s.name}
              </option>
            ))}
          </select>

          <select
            value={typeFilter}
            onChange={(e) => setTypeFilter(e.target.value)}
            className="h-10 px-3 rounded-lg border border-outline-variant/40 bg-surface-container-lowest font-body-sm text-on-surface focus:outline-none focus:border-primary"
          >
            <option value="ALL">Tất cả dạng câu</option>
            <option value="TRUE_FALSE">Đúng / Sai</option>
            <option value="SINGLE_CHOICE">Trắc nghiệm 4 lựa chọn</option>
            <option value="MULTIPLE_CHOICE">Nhiều lựa chọn</option>
            <option value="FILL_IN_BLANK">Điền khuyết</option>
            <option value="MATCHING">Ghép hợp</option>
            <option value="SHORT_ANSWER">Điền số</option>
          </select>
        </div>
      </div>

      <ReviewQueueTable
        questions={filtered}
        rawCount={questions.length}
        pageSize={PAGE_SIZE}
        loading={loading}
        statusFilter={statusFilter}
        page={page}
        loadingDetailId={loadingDetailId}
        onPageChange={setPage}
        onOpenDetail={(id) => void handleOpenDetail(id)}
      />

      <ReviewQuestionDetailModal
        question={selectedQuestion}
        comment={comment}
        onCommentChange={setComment}
        errorMessage={errorMessage}
        submittingAction={submittingAction}
        onClose={() => setSelectedQuestion(null)}
        onApprove={(id) => void handleReviewAction('APPROVE', id)}
        onRequestRevision={(id) => void handleReviewAction('REQUEST_REVISION', id)}
        onReject={(id) => void handleReviewAction('REJECT', id)}
      />
    </div>
  );
};
