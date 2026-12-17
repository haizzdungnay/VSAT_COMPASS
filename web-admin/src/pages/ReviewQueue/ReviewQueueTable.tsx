import React from 'react';
import type { FullQuestionItem } from '../../types/exam';
import { resolveMediaUrl } from '../../services/api';
import { MathView } from '../../components/MathView';
import { PaginationBar } from '../../components/common/PaginationBar';
import {
  formatDifficultyVi,
  getQuestionStatusBadge,
  getQuestionTypeMeta
} from '../../utils/questionLabels';

export interface ReviewQueueTableProps {
  questions: FullQuestionItem[];
  rawCount: number;
  pageSize: number;
  loading: boolean;
  statusFilter: string;
  page: number;
  loadingDetailId: number | null;
  onPageChange: (nextPage: number) => void;
  onOpenDetail: (id: number) => void;
}

export const ReviewQueueTable: React.FC<ReviewQueueTableProps> = ({
  questions,
  rawCount,
  pageSize,
  loading,
  statusFilter,
  page,
  loadingDetailId,
  onPageChange,
  onOpenDetail
}) => {
  const hasNextPage = rawCount >= pageSize;
  const totalPages = hasNextPage ? page + 2 : page + 1;

  return (
    <div className="rounded-xl border border-outline-variant/30 bg-surface-container-lowest overflow-hidden shadow-sm">
      {loading ? (
        <div className="p-12 text-center text-outline flex flex-col items-center gap-2">
          <span className="material-symbols-outlined text-[32px] animate-spin text-primary">
            sync
          </span>
          <span>Đang tải hàng đợi duyệt...</span>
        </div>
      ) : questions.length === 0 ? (
        <div className="p-12 text-center text-outline flex flex-col items-center gap-2">
          <span className="material-symbols-outlined text-[48px] text-outline/50">inbox</span>
          <p className="font-headline-sm text-on-surface">Không có câu hỏi nào trong hàng đợi</p>
          <p className="text-body-sm text-outline max-w-sm">
            Hiện tại không có câu hỏi nào khớp với bộ lọc trạng thái{' '}
            {statusFilter === 'ALL' ? 'đã chọn' : statusFilter}.
          </p>
        </div>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="border-b border-outline-variant/20 bg-surface-container-low/40 text-outline font-label-sm text-[11px] uppercase tracking-wider">
                <th className="py-3 px-4">Mã câu hỏi</th>
                <th className="py-3 px-4">Môn & Dạng thức</th>
                <th className="py-3 px-4">Nội dung tóm tắt</th>
                <th className="py-3 px-4">Độ khó</th>
                <th className="py-3 px-4">Trạng thái</th>
                <th className="py-3 px-4 text-right">Thao tác</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-outline-variant/20 font-body-sm">
              {questions.map((q) => {
                const typeMeta = getQuestionTypeMeta(q.questionType);
                const statusMeta = getQuestionStatusBadge(q.status);
                const rawAudioUrl = q.audioUrl || q.questionGroup?.audioUrl;
                const resolvedAudioUrl = rawAudioUrl
                  ? resolveMediaUrl(rawAudioUrl) || rawAudioUrl
                  : null;

                return (
                  <tr key={q.id} className="hover:bg-surface-container-low/50 transition-colors">
                    <td className="py-3 px-4 font-mono font-bold text-primary whitespace-nowrap">
                      {q.questionCode}
                    </td>
                    <td className="py-3 px-4 whitespace-nowrap">
                      <div className="flex flex-col gap-1">
                        <span className="font-medium text-on-surface">
                          {q.subjectName || 'Toán học'}
                        </span>
                        <div>
                          <span
                            className={`px-2 py-0.5 rounded-md font-label-sm text-[11px] border ${typeMeta.badgeClass}`}
                          >
                            {typeMeta.shortLabel}
                          </span>
                        </div>
                      </div>
                    </td>
                    <td className="py-3 px-4 max-w-md">
                      <div className="line-clamp-2 text-on-surface">
                        <MathView content={q.questionText} />
                      </div>
                      {resolvedAudioUrl && (
                        <div className="mt-1.5 space-y-1">
                          <div className="flex items-center gap-1 text-[11px] text-primary font-bold">
                            <span className="material-symbols-outlined text-[14px]">headphones</span>
                            <span>Audio Listening</span>
                          </div>
                          <audio
                            controls
                            preload="none"
                            src={resolvedAudioUrl}
                            className="w-full h-7"
                          />
                        </div>
                      )}
                    </td>
                    <td className="py-3 px-4 whitespace-nowrap">
                      <span className="px-2 py-0.5 rounded bg-surface-container font-label-sm text-[11px] text-on-surface-variant font-medium">
                        {formatDifficultyVi(q.difficulty)}
                      </span>
                    </td>
                    <td className="py-3 px-4 whitespace-nowrap">
                      <span
                        className={`inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full font-label-sm text-label-sm border ${statusMeta.badgeClass}`}
                      >
                        <span className={`w-1.5 h-1.5 rounded-full ${statusMeta.dotClass}`} />
                        {statusMeta.label}
                      </span>
                    </td>
                    <td className="py-3 px-4 text-right whitespace-nowrap">
                      <div className="flex items-center justify-end gap-1.5">
                        <button
                          type="button"
                          onClick={() => onOpenDetail(q.id)}
                          disabled={loadingDetailId === q.id}
                          className="px-3 py-1.5 rounded-lg bg-primary-container text-on-primary font-label-sm font-medium hover:opacity-90 flex items-center gap-1 shadow-sm transition-opacity disabled:opacity-50"
                        >
                          <span
                            className={`material-symbols-outlined text-[16px] ${
                              loadingDetailId === q.id ? 'animate-spin' : ''
                            }`}
                          >
                            {loadingDetailId === q.id ? 'sync' : 'visibility'}
                          </span>
                          <span>{loadingDetailId === q.id ? 'Đang mở...' : 'Xem & Duyệt'}</span>
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
          <PaginationBar
            page={page}
            totalPages={totalPages}
            totalElements={questions.length}
            itemLabel="câu hỏi hiển thị"
            disabled={loading}
            hideWhenSinglePage={false}
            onPageChange={onPageChange}
          />
        </div>
      )}
    </div>
  );
};
