import React from 'react';
import type { PackageType } from '../../types/commerce';
import type { ExamItem } from '../../types/exam';
import { SUBJECTS } from '../../services/api';
import { formatPackageTypeVi } from '../../utils/cbt';
import { ModalShell } from '../../components/common/ModalShell';
import { PACKAGE_TYPES, type PackageFormValues } from './packagePayloadUtils';

export interface PackageFormModalProps {
  isOpen: boolean;
  editingId: number | null;
  values: PackageFormValues;
  exams: ExamItem[];
  saving: boolean;
  modalError: string | null;
  loadingDetail: boolean;
  detailError: string | null;
  onClose: () => void;
  onChange: <K extends keyof PackageFormValues>(field: K, value: PackageFormValues[K]) => void;
  onToggleExam: (examId: number) => void;
  onRetryDetail: () => void;
  onSubmit: (e: React.FormEvent) => void;
}

export const PackageFormModal: React.FC<PackageFormModalProps> = ({
  isOpen,
  editingId,
  values,
  exams,
  saving,
  modalError,
  loadingDetail,
  detailError,
  onClose,
  onChange,
  onToggleExam,
  onRetryDetail,
  onSubmit
}) => {
  const header = (
    <div className="p-5 border-b border-outline-variant/20 flex items-center justify-between bg-surface-container-low/50">
      <h2 id="package-modal-title" className="font-headline-sm font-bold text-base text-on-surface">
        {editingId ? 'Chỉnh sửa gói ôn thi' : 'Tạo gói ôn thi mới'}
      </h2>
      <button
        type="button"
        onClick={onClose}
        disabled={saving}
        aria-label="Đóng cửa sổ gói ôn thi"
        className="text-outline hover:text-on-surface disabled:opacity-50"
      >
        <span className="material-symbols-outlined">close</span>
      </button>
    </div>
  );

  return (
    <ModalShell
      isOpen={isOpen}
      onClose={onClose}
      disableClose={saving}
      maxWidthClass="max-w-2xl"
      backdropClassName="overflow-y-auto"
      panelClassName="max-h-[90vh] flex flex-col"
      ariaLabelledBy="package-modal-title"
      header={header}
    >
      <form onSubmit={onSubmit} className="p-5 overflow-y-auto space-y-4 text-xs">
        {modalError && (
          <div className="p-3 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 font-semibold">
            {modalError}
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div className="space-y-1">
            <label className="font-bold text-on-surface">Mã gói (Code) *</label>
            <input
              type="text"
              value={values.code}
              onChange={(e) => onChange('code', e.target.value.toUpperCase())}
              disabled={Boolean(editingId)}
              required
              placeholder="PKG_TOAN_2026"
              className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low font-mono disabled:opacity-60"
            />
          </div>
          <div className="space-y-1">
            <label className="font-bold text-on-surface">Loại gói *</label>
            <select
              value={values.packageType}
              onChange={(e) => onChange('packageType', e.target.value as PackageType)}
              className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low"
            >
              {PACKAGE_TYPES.map((t) => (
                <option key={t} value={t}>
                  {formatPackageTypeVi(t)} ({t})
                </option>
              ))}
            </select>
          </div>
        </div>

        <div className="space-y-1">
          <label className="font-bold text-on-surface">Tên hiển thị gói *</label>
          <input
            type="text"
            value={values.name}
            onChange={(e) => onChange('name', e.target.value)}
            required
            placeholder="VD: Gói Combo Toán - Lý - Anh V-SAT 2026"
            className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low"
          />
        </div>

        <div className="space-y-1">
          <label className="font-bold text-on-surface">Mô tả gói</label>
          <textarea
            rows={2}
            value={values.description}
            onChange={(e) => onChange('description', e.target.value)}
            placeholder="Quyền lợi nổi bật của gói..."
            className="w-full p-2.5 rounded-lg border border-outline-variant/50 bg-surface-container-low"
          />
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
          <div className="space-y-1">
            <label htmlFor="package-price-input" className="font-bold text-on-surface">
              Giá bán (VNĐ) *
            </label>
            <input
              id="package-price-input"
              type="number"
              min={0}
              step={1000}
              value={values.price}
              onChange={(e) => onChange('price', e.target.value)}
              required
              className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low font-mono"
            />
          </div>
          <div className="space-y-1">
            <label htmlFor="package-original-price-input" className="font-bold text-on-surface">
              Giá gốc gạch ngang (VNĐ)
            </label>
            <input
              id="package-original-price-input"
              type="number"
              min={0}
              step={1000}
              value={values.originalPrice}
              onChange={(e) => onChange('originalPrice', e.target.value)}
              className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low font-mono"
            />
          </div>
          <div className="space-y-1">
            <label htmlFor="package-subject-select" className="font-bold text-on-surface">
              Môn học (tùy chọn)
            </label>
            <select
              id="package-subject-select"
              value={values.subjectId}
              onChange={(e) => onChange('subjectId', e.target.value)}
              className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low"
            >
              <option value="">Đa môn / Toàn hệ thống</option>
              {SUBJECTS.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
            </select>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 items-center">
          <div className="space-y-1">
            <label className="font-bold text-on-surface">Thời hạn (ngày)</label>
            <input
              type="number"
              min={1}
              value={values.durationDays}
              onChange={(e) => onChange('durationDays', e.target.value)}
              placeholder="Bỏ trống = trọn đời"
              className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low font-mono"
            />
          </div>
          <div className="space-y-1">
            <label className="font-bold text-on-surface">Quota AI / ngày</label>
            <input
              type="number"
              min={1}
              value={values.aiDailyQuota}
              onChange={(e) => onChange('aiDailyQuota', e.target.value)}
              placeholder="VD: 20"
              className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low font-mono"
            />
          </div>
          <label className="flex items-center gap-2 pt-4 cursor-pointer font-semibold text-on-surface">
            <input
              type="checkbox"
              checked={values.isActive}
              onChange={(e) => onChange('isActive', e.target.checked)}
              className="rounded text-primary"
            />
            <span>Mở bán công khai ngay</span>
          </label>
        </div>

        <div className="space-y-2 pt-2 border-t border-outline-variant/20">
          <div className="flex items-center justify-between">
            <label className="font-bold text-on-surface">
              Đề thi bao gồm trong gói (
              {loadingDetail ? 'đang tải...' : `${values.selectedExamIds.length} đã chọn`})
            </label>
          </div>
          {loadingDetail ? (
            <div className="p-4 rounded-xl border border-outline-variant/30 bg-surface-container-low/40 text-center text-outline flex items-center justify-center gap-2">
              <span className="material-symbols-outlined text-[18px] animate-spin text-primary">
                progress_activity
              </span>
              <span>Đang tải danh sách đề thi trong gói...</span>
            </div>
          ) : detailError ? (
            <div
              role="alert"
              className="p-3.5 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 font-semibold flex items-center justify-between gap-3"
            >
              <div className="flex items-center gap-2">
                <span className="material-symbols-outlined text-[18px] text-rose-600">error</span>
                <span>{detailError}</span>
              </div>
              {editingId && (
                <button
                  type="button"
                  onClick={onRetryDetail}
                  className="px-3 py-1 rounded-lg bg-rose-600 hover:bg-rose-700 text-white font-bold shrink-0"
                >
                  Thử lại
                </button>
              )}
            </div>
          ) : (
            <div className="max-h-48 overflow-y-auto rounded-xl border border-outline-variant/30 divide-y divide-outline-variant/15 bg-surface-container-low/40">
              {exams.length === 0 ? (
                <div className="p-4 text-center text-outline">Chưa có đề thi nào để gán.</div>
              ) : (
                exams.map((ex) => {
                  const checked = values.selectedExamIds.includes(ex.id);
                  return (
                    <label
                      key={ex.id}
                      className="p-2.5 flex items-center justify-between gap-2 cursor-pointer hover:bg-surface-container"
                    >
                      <div className="flex items-center gap-2 min-w-0">
                        <input
                          type="checkbox"
                          checked={checked}
                          onChange={() => onToggleExam(ex.id)}
                          className="rounded text-primary flex-shrink-0"
                        />
                        <span className="font-medium text-on-surface truncate">{ex.title}</span>
                      </div>
                      <span className="font-mono text-[10px] text-outline flex-shrink-0">
                        {ex.examCode}
                      </span>
                    </label>
                  );
                })
              )}
            </div>
          )}
        </div>

        <div className="flex justify-end gap-2 pt-3 border-t border-outline-variant/20">
          <button
            type="button"
            onClick={onClose}
            disabled={saving}
            className="px-4 py-2 rounded-xl border border-outline-variant/40 text-outline font-bold hover:bg-surface-container disabled:opacity-50"
          >
            Hủy
          </button>
          <button
            type="submit"
            disabled={saving || loadingDetail || Boolean(detailError)}
            className="px-5 py-2 rounded-xl bg-primary text-on-primary font-bold hover:bg-primary/90 disabled:opacity-50"
          >
            {saving
              ? 'Đang lưu...'
              : loadingDetail
                ? 'Đang tải đề...'
                : editingId
                  ? 'Lưu thay đổi'
                  : 'Tạo gói ôn thi'}
          </button>
        </div>
      </form>
    </ModalShell>
  );
};
