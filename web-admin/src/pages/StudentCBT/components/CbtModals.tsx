import React from 'react';
import { ModalShell } from '../../../components/common/ModalShell';
import { formatCountdown } from '../../../utils/cbt';
import type { ProctoringWarningState } from '../cbtWorkspaceTypes';

export interface CbtSubmitModalProps {
  isOpen: boolean;
  totalQuestions: number;
  answeredCount: number;
  remainingSeconds: number;
  isSubmitting: boolean;
  onClose: () => void;
  onConfirmSubmit: () => void;
}

export const CbtSubmitModal: React.FC<CbtSubmitModalProps> = ({
  isOpen,
  totalQuestions,
  answeredCount,
  remainingSeconds,
  isSubmitting,
  onClose,
  onConfirmSubmit
}) => {
  return (
    <ModalShell
      isOpen={isOpen}
      onClose={onClose}
      disableClose={isSubmitting}
      maxWidthClass="max-w-md"
      ariaLabelledBy="cbt-submit-modal-title"
      panelClassName="p-6 shadow-xl space-y-4"
    >
      <div className="flex items-center gap-3">
        <div className="w-10 h-10 rounded-xl bg-amber-100 text-amber-800 flex items-center justify-center">
          <span className="material-symbols-outlined text-[24px]">help</span>
        </div>
        <div>
          <h3 id="cbt-submit-modal-title" className="font-headline-sm font-bold text-base text-on-surface">
            Xác nhận nộp bài thi
          </h3>
          <p className="text-xs text-on-surface-variant">
            Bạn có chắc chắn muốn kết thúc bài làm và gửi kết quả chấm điểm?
          </p>
        </div>
      </div>

      <div className="p-3.5 rounded-xl bg-surface-container-low space-y-1.5 text-xs">
        <div className="flex justify-between">
          <span className="text-outline">Tổng số câu hỏi:</span>
          <span className="font-bold text-on-surface">{totalQuestions} câu</span>
        </div>
        <div className="flex justify-between">
          <span className="text-outline">Đã trả lời:</span>
          <span className="font-bold text-emerald-700">{answeredCount} câu</span>
        </div>
        <div className="flex justify-between">
          <span className="text-outline">Chưa trả lời:</span>
          <span className="font-bold text-rose-600">{totalQuestions - answeredCount} câu</span>
        </div>
        <div className="flex justify-between">
          <span className="text-outline">Thời gian còn lại:</span>
          <span className="font-bold text-primary">{formatCountdown(remainingSeconds)}</span>
        </div>
      </div>

      <div className="flex items-center justify-end gap-3 pt-2">
        <button
          type="button"
          onClick={onClose}
          disabled={isSubmitting}
          className="px-4 py-2 rounded-xl text-xs font-semibold text-outline hover:bg-surface-container-high transition-colors"
        >
          Tiếp tục làm bài
        </button>
        <button
          type="button"
          onClick={onConfirmSubmit}
          disabled={isSubmitting}
          className="px-5 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold transition-all shadow-sm flex items-center gap-1.5 disabled:opacity-50"
        >
          {isSubmitting ? (
            <>
              <span className="material-symbols-outlined text-[16px] animate-spin">sync</span>
              <span>Đang nộp...</span>
            </>
          ) : (
            <>
              <span className="material-symbols-outlined text-[16px]">check_circle</span>
              <span>Xác nhận nộp bài</span>
            </>
          )}
        </button>
      </div>
    </ModalShell>
  );
};

export interface CbtProctoringWarningModalProps {
  warningModal: ProctoringWarningState | null;
  onAcknowledge: () => void;
}

export const CbtProctoringWarningModal: React.FC<CbtProctoringWarningModalProps> = ({
  warningModal,
  onAcknowledge
}) => {
  if (!warningModal?.isOpen) return null;

  return (
    <ModalShell
      isOpen={warningModal.isOpen}
      onClose={onAcknowledge}
      disableClose={true}
      closeOnBackdropClick={false}
      maxWidthClass="max-w-md"
      backdropClassName="bg-black/75"
      panelClassName="p-6 border-2 border-rose-500 space-y-4"
      ariaLabelledBy="proctoring-warning-modal-title"
    >
      <div className="flex items-center gap-3">
        <div className="w-12 h-12 rounded-xl bg-rose-100 text-rose-600 flex items-center justify-center flex-shrink-0">
          <span className="material-symbols-outlined text-[30px]" aria-hidden="true">
            warning
          </span>
        </div>
        <div>
          <h3
            id="proctoring-warning-modal-title"
            className="font-headline-sm font-bold text-base text-rose-700"
          >
            Cảnh báo vi phạm quy chế thi ({warningModal.count}/3)
          </h3>
          <p className="text-xs text-on-surface-variant font-medium">
            Rời khỏi màn hình làm bài!
          </p>
        </div>
      </div>

      <div className="p-3.5 rounded-xl bg-rose-50 border border-rose-200 text-xs text-rose-950 space-y-2">
        <p className="font-medium leading-relaxed">{warningModal.message}</p>
        <p className="text-[11px] text-rose-800 font-semibold">
          Quy chế kỳ thi trực tuyến: Mỗi bài thi chỉ cho phép tối đa 2 lần cảnh báo vi phạm. Lần
          thứ 3 sẽ kích hoạt nộp bài tự động cưỡng chế.
        </p>
      </div>

      {warningModal.count >= 3 ? (
        <div className="p-3.5 rounded-xl bg-rose-600 text-white text-center font-bold text-xs space-y-1 shadow-md">
          <div className="text-sm">ĐÃ ĐẠT GIỚI HẠN VI PHẠM (3/3)</div>
          <div className="text-[11px] font-normal text-rose-100 flex items-center justify-center gap-1.5 pt-0.5">
            <span className="material-symbols-outlined text-[16px] animate-spin">sync</span>
            <span>Hệ thống đang tự động nộp bài cưỡng chế...</span>
          </div>
        </div>
      ) : (
        <div className="pt-2">
          <button
            type="button"
            onClick={onAcknowledge}
            className="w-full py-2.5 px-4 rounded-xl bg-rose-600 hover:bg-rose-700 text-white font-bold text-xs transition-colors shadow-sm flex items-center justify-center gap-2"
          >
            <span className="material-symbols-outlined text-[18px]">fullscreen</span>
            <span>Tôi đã hiểu và cam kết quay lại bài thi ngay</span>
          </button>
        </div>
      )}
    </ModalShell>
  );
};
