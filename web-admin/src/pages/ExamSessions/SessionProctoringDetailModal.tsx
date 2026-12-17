import React from 'react';
import type { AdminSessionDetail } from '../../types/exam';
import { formatDateTime } from '../../utils/formatters';
import { ModalShell } from '../../components/common/ModalShell';

export interface SessionProctoringDetailModalProps {
  isOpen: boolean;
  loading: boolean;
  detail: AdminSessionDetail | null;
  error: string | null;
  onClose: () => void;
}

export const SessionProctoringDetailModal: React.FC<SessionProctoringDetailModalProps> = ({
  isOpen,
  loading,
  detail,
  error,
  onClose
}) => {
  const header = (
    <div className="p-5 border-b border-outline-variant/20 flex items-center justify-between bg-surface-container-low/50">
      <h2
        id="session-proctoring-modal-title"
        className="font-headline-sm text-on-surface flex items-center gap-2"
      >
        <span className="material-symbols-outlined text-primary">security</span>
        Chi tiết Phiên thi & Nhật ký Giám sát
      </h2>
      <button
        type="button"
        onClick={onClose}
        aria-label="Đóng chi tiết phiên thi"
        className="text-outline hover:text-on-surface"
      >
        <span className="material-symbols-outlined">close</span>
      </button>
    </div>
  );

  return (
    <ModalShell
      isOpen={isOpen}
      onClose={onClose}
      maxWidthClass="max-w-2xl"
      panelClassName="border-outline-variant/30 shadow-xl max-h-[85vh] flex flex-col"
      ariaLabelledBy="session-proctoring-modal-title"
      header={header}
    >
      <div className="p-6 overflow-y-auto space-y-4 text-xs">
        {loading ? (
          <div className="py-10 text-center text-outline">Đang tải nhật ký phiên thi...</div>
        ) : error ? (
          <div className="p-4 rounded-xl bg-red-50 border border-red-200 text-red-800">{error}</div>
        ) : (
          detail && (
            <>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 p-4 rounded-xl bg-surface-container-low border border-outline-variant/20">
                <div>
                  <span className="text-outline">Thí sinh:</span>{' '}
                  <strong>{detail.studentName || `#${detail.userId}`}</strong>
                </div>
                <div>
                  <span className="text-outline">Email:</span>{' '}
                  <strong>{detail.studentEmail || '—'}</strong>
                </div>
                <div>
                  <span className="text-outline">Mã đề:</span>{' '}
                  <strong className="font-mono">{detail.variantCode || 'Mặc định'}</strong>
                </div>
                <div>
                  <span className="text-outline">Thiết bị / Profile:</span>{' '}
                  <strong>
                    {detail.deviceType || '—'} / {detail.scoringProfileCode || '—'}
                  </strong>
                </div>
                <div>
                  <span className="text-outline">Điểm thô:</span>{' '}
                  <strong>
                    {detail.rawScore ?? '—'} / {detail.maxRawScore ?? 150}
                  </strong>
                </div>
                <div>
                  <span className="text-outline">Vi phạm:</span>{' '}
                  <strong className="text-rose-700">{detail.violationCount}/3</strong>
                </div>
              </div>

              <div className="space-y-2">
                <h3 className="font-bold text-on-surface text-sm">
                  Nhật ký Vi phạm (Proctoring Logs)
                </h3>
                {detail.proctoringLogs.length === 0 ? (
                  <div className="p-4 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800">
                    Không ghi nhận vi phạm nào trong phiên thi này.
                  </div>
                ) : (
                  <div className="space-y-2">
                    {detail.proctoringLogs.map((entry, idx) => (
                      <div
                        key={idx}
                        className="p-3 rounded-xl bg-rose-50/60 border border-rose-200 flex items-start justify-between gap-3"
                      >
                        <div>
                          <div className="font-mono font-bold text-rose-800">
                            {entry.violationType}
                          </div>
                          {entry.details && (
                            <div className="text-on-surface-variant mt-0.5">{entry.details}</div>
                          )}
                        </div>
                        <span className="text-[11px] font-mono text-outline whitespace-nowrap">
                          {formatDateTime(entry.timestamp || entry.recordedAt, {
                            includeSeconds: true
                          })}
                        </span>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {Object.keys(detail.audioPlayCounts || {}).length > 0 && (
                <div className="space-y-2">
                  <h3 className="font-bold text-on-surface text-sm">Số lượt nghe Audio</h3>
                  <div className="flex flex-wrap gap-2">
                    {Object.entries(detail.audioPlayCounts).map(([k, count]) => (
                      <span
                        key={k}
                        className="px-2.5 py-1 rounded-lg bg-surface-container-high font-mono"
                      >
                        {k}: {count} lượt
                      </span>
                    ))}
                  </div>
                </div>
              )}
            </>
          )
        )}
      </div>
    </ModalShell>
  );
};
