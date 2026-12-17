import React from 'react';
import type {
  BlueprintCellItem,
  BlueprintItem,
  CognitiveLevel,
  QuestionType
} from '../../types/exam';
import { ModalShell } from '../../components/common/ModalShell';

export interface BlueprintFormModalProps {
  isOpen: boolean;
  mode: 'create' | 'edit';
  blueprint: Partial<BlueprintItem>;
  subjects: Array<{ id: number; code: string; name: string }>;
  selectedSubjectId: number;
  saving: boolean;
  error: string;
  onClose: () => void;
  onChange: (updater: (prev: Partial<BlueprintItem>) => Partial<BlueprintItem>) => void;
  onCellChange: (idx: number, field: keyof BlueprintCellItem, value: string | number) => void;
  onSubmit: (e: React.FormEvent) => void;
  onDelete: () => void;
}

export const BlueprintFormModal: React.FC<BlueprintFormModalProps> = ({
  isOpen,
  mode,
  blueprint,
  subjects,
  selectedSubjectId,
  saving,
  error,
  onClose,
  onChange,
  onCellChange,
  onSubmit,
  onDelete
}) => {
  const header = (
    <div className="p-5 border-b border-outline-variant/20 flex items-center justify-between bg-surface-container-low/40">
      <h2 id="blueprint-modal-title" className="text-xl font-bold text-on-surface flex items-center gap-2">
        <span className="material-symbols-outlined text-primary text-[24px]">
          {mode === 'create' ? 'add_box' : 'edit_note'}
        </span>
        {mode === 'create' ? 'Tạo Ma trận đề thi mới' : 'Chỉnh sửa Ma trận đề thi'}
      </h2>
      <button
        type="button"
        onClick={onClose}
        disabled={saving}
        aria-label="Đóng cửa sổ ma trận"
        className="w-8 h-8 rounded-lg flex items-center justify-center hover:bg-surface-container-high text-outline transition-colors disabled:opacity-50"
      >
        <span className="material-symbols-outlined text-[20px]">close</span>
      </button>
    </div>
  );

  return (
    <ModalShell
      isOpen={isOpen}
      onClose={onClose}
      disableClose={saving}
      maxWidthClass="max-w-3xl"
      backdropClassName="bg-black/60"
      panelClassName="bg-surface border-outline-variant/30 max-h-[90vh] flex flex-col animate-fade-in"
      ariaLabelledBy="blueprint-modal-title"
      header={header}
    >
      <form onSubmit={onSubmit} className="flex-1 overflow-y-auto p-6 space-y-5">
        {error && (
          <div className="p-3.5 rounded-xl bg-error/10 border border-error/30 text-error text-xs font-semibold">
            {error}
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div className="space-y-1.5">
            <label className="text-xs font-bold text-on-surface">Mã ma trận (Code)</label>
            <input
              type="text"
              value={blueprint.code || ''}
              onChange={(e) => onChange((prev) => ({ ...prev, code: e.target.value }))}
              placeholder="VD: BP_MATH_2026"
              className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none transition-all font-mono"
              required
            />
          </div>

          <div className="space-y-1.5">
            <label className="text-xs font-bold text-on-surface">Môn học</label>
            <select
              value={blueprint.subjectId || selectedSubjectId}
              onChange={(e) => {
                const newSubId = Number(e.target.value);
                const sub = subjects.find((s) => s.id === newSubId);
                onChange((prev) => ({
                  ...prev,
                  subjectId: newSubId,
                  subjectCode: sub?.code,
                  subjectName: sub?.name
                }));
              }}
              className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none transition-all"
            >
              {subjects.map((sub) => (
                <option key={sub.id} value={sub.id}>
                  {sub.name} ({sub.code})
                </option>
              ))}
            </select>
          </div>
        </div>

        <div className="space-y-1.5">
          <label className="text-xs font-bold text-on-surface">Tên ma trận đề thi</label>
          <input
            type="text"
            value={blueprint.name || ''}
            onChange={(e) => onChange((prev) => ({ ...prev, name: e.target.value }))}
            placeholder="VD: Ma trận khảo thí V-SAT Toán học chuẩn GDPT 2018"
            className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none transition-all"
            required
          />
        </div>

        <div className="grid grid-cols-2 sm:grid-cols-3 gap-4">
          <div className="space-y-1.5">
            <label className="text-xs font-bold text-on-surface">Thang điểm tối đa</label>
            <input
              type="number"
              value={blueprint.maxRawScore ?? 150}
              onChange={(e) =>
                onChange((prev) => ({ ...prev, maxRawScore: Number(e.target.value) }))
              }
              className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none transition-all"
            />
          </div>

          <div className="space-y-1.5">
            <label className="text-xs font-bold text-on-surface">Tổng số câu hỏi</label>
            <input
              type="number"
              disabled
              value={
                blueprint.cells?.reduce((s, c) => s + (Number(c.questionCount) || 0), 0) || 0
              }
              className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/30 bg-surface-container-low text-outline text-sm font-bold"
            />
          </div>

          <div className="space-y-1.5 col-span-2 sm:col-span-1">
            <label className="text-xs font-bold text-on-surface">Phiên bản</label>
            <input
              type="number"
              value={blueprint.version ?? 1}
              onChange={(e) => onChange((prev) => ({ ...prev, version: Number(e.target.value) }))}
              className="w-full px-3.5 py-2.5 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface text-sm focus:border-primary focus:ring-1 focus:ring-primary outline-none transition-all"
            />
          </div>
        </div>

        <div className="space-y-3 pt-2">
          <div className="flex items-center justify-between">
            <label className="text-xs font-bold text-on-surface uppercase tracking-wide">
              Cấu trúc các phần thi (Cells ma trận)
            </label>
            <span className="text-[11px] text-outline">Quy chuẩn 4 phần theo GDPT 2018</span>
          </div>

          <div className="space-y-3">
            {(blueprint.cells || []).map((cell, idx) => (
              <div
                key={cell.id || idx}
                className="p-3.5 rounded-xl border border-outline-variant/30 bg-surface-container-lowest space-y-2.5"
              >
                <div className="grid grid-cols-1 sm:grid-cols-12 gap-2.5 items-center">
                  <div className="sm:col-span-4">
                    <input
                      type="text"
                      value={cell.topicName}
                      onChange={(e) => onCellChange(idx, 'topicName', e.target.value)}
                      placeholder="Tên phần thi / chủ đề"
                      className="w-full px-2.5 py-1.5 rounded-lg border border-outline-variant/40 text-xs font-semibold text-on-surface bg-surface-container-low"
                    />
                  </div>

                  <div className="sm:col-span-3">
                    <select
                      value={cell.questionType}
                      onChange={(e) =>
                        onCellChange(idx, 'questionType', e.target.value as QuestionType)
                      }
                      className="w-full px-2 py-1.5 rounded-lg border border-outline-variant/40 text-xs text-on-surface bg-surface-container-low font-mono"
                    >
                      <option value="TRUE_FALSE">TRUE_FALSE (Đ/S)</option>
                      <option value="SINGLE_CHOICE">SINGLE_CHOICE (MCQ)</option>
                      <option value="MATCHING">MATCHING (Ghép)</option>
                      <option value="SHORT_ANSWER">SHORT_ANSWER (Điền)</option>
                    </select>
                  </div>

                  <div className="sm:col-span-3">
                    <select
                      value={cell.cognitiveLevel}
                      onChange={(e) =>
                        onCellChange(idx, 'cognitiveLevel', e.target.value as CognitiveLevel)
                      }
                      className="w-full px-2 py-1.5 rounded-lg border border-outline-variant/40 text-xs text-on-surface bg-surface-container-low"
                    >
                      <option value="RECOGNITION">Nhận biết</option>
                      <option value="UNDERSTANDING">Thông hiểu</option>
                      <option value="APPLICATION">Vận dụng</option>
                      <option value="HIGH_APPLICATION">Vận dụng cao</option>
                    </select>
                  </div>

                  <div className="sm:col-span-2 flex items-center gap-1">
                    <input
                      type="number"
                      min="0"
                      max="50"
                      value={cell.questionCount}
                      onChange={(e) => onCellChange(idx, 'questionCount', Number(e.target.value))}
                      className="w-full px-2 py-1.5 rounded-lg border border-outline-variant/40 text-xs text-center font-bold text-primary bg-surface-container-low"
                    />
                    <span className="text-[11px] text-outline">câu</span>
                  </div>
                </div>
              </div>
            ))}
          </div>
        </div>

        <div className="pt-4 border-t border-outline-variant/20 flex flex-col sm:flex-row items-center justify-between gap-3">
          {mode === 'edit' && blueprint.id ? (
            <button
              type="button"
              onClick={onDelete}
              disabled={saving}
              className="w-full sm:w-auto px-4 py-2 rounded-xl border border-error/40 text-error hover:bg-error/10 text-xs font-bold transition-all flex items-center justify-center gap-1.5 disabled:opacity-50"
            >
              <span className="material-symbols-outlined text-[16px]">delete</span>
              Xóa ma trận này
            </button>
          ) : (
            <div />
          )}

          <div className="flex items-center gap-2.5 w-full sm:w-auto justify-end">
            <button
              type="button"
              onClick={onClose}
              disabled={saving}
              className="px-4 py-2 rounded-xl border border-outline-variant/40 text-outline hover:bg-surface-container-high text-xs font-bold transition-all"
            >
              Hủy bỏ
            </button>
            <button
              type="submit"
              disabled={saving}
              className="px-5 py-2 rounded-xl bg-primary text-on-primary hover:bg-primary/90 text-xs font-bold transition-all shadow-sm flex items-center gap-1.5 disabled:opacity-50"
            >
              {saving ? (
                <span className="material-symbols-outlined animate-spin text-[16px]">sync</span>
              ) : (
                <span className="material-symbols-outlined text-[16px]">save</span>
              )}
              <span>{mode === 'create' ? 'Tạo ma trận' : 'Lưu thay đổi'}</span>
            </button>
          </div>
        </div>
      </form>
    </ModalShell>
  );
};
