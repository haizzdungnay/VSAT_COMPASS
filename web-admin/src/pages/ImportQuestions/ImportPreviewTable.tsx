import React from 'react';
import type { QuestionImportResult } from '../../types/exam';
import { MathView } from '../../components/MathView';

export interface ImportPreviewTableProps {
  previewResult: QuestionImportResult;
  loading: boolean;
  onReset: () => void;
  onCommit: () => void;
}

export const ImportPreviewTable: React.FC<ImportPreviewTableProps> = ({
  previewResult,
  loading,
  onReset,
  onCommit
}) => {
  return (
    <div className="space-y-6">
      <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
        <div className="bg-surface-container-lowest p-5 rounded-2xl border border-outline-variant/30">
          <span className="font-label-sm uppercase text-outline">Tổng số dòng</span>
          <div className="font-headline-lg font-bold text-on-surface mt-1">
            {previewResult.totalRows}
          </div>
        </div>
        <div className="bg-surface-container-lowest p-5 rounded-2xl border border-emerald-500/20 bg-emerald-500/5">
          <span className="font-label-sm uppercase text-emerald-700">Hợp lệ</span>
          <div className="font-headline-lg font-bold text-emerald-700 mt-1">
            {previewResult.validCount}
          </div>
        </div>
        <div className="bg-surface-container-lowest p-5 rounded-2xl border border-rose-500/20 bg-rose-500/5">
          <span className="font-label-sm uppercase text-rose-700">Dòng có lỗi</span>
          <div className="font-headline-lg font-bold text-rose-700 mt-1">
            {previewResult.errorCount}
          </div>
        </div>
        <div className="bg-surface-container-lowest p-5 rounded-2xl border border-outline-variant/30">
          <span className="font-label-sm uppercase text-outline">Chế độ</span>
          <div className="font-headline-sm font-semibold text-primary mt-1">Preview (Dry-run)</div>
        </div>
      </div>

      {previewResult.errors && previewResult.errors.length > 0 && (
        <div className="p-5 bg-amber-500/10 border border-amber-500/30 rounded-2xl space-y-2">
          <div className="font-bold text-amber-900 flex items-center gap-2">
            <span className="material-symbols-outlined text-[20px]">warning</span>
            Chi tiết các lỗi cần khắc phục ({previewResult.errors.length}):
          </div>
          <ul className="list-disc pl-5 space-y-1 text-body-sm text-amber-800">
            {previewResult.errors.map((err, i) => (
              <li key={i}>{err}</li>
            ))}
          </ul>
        </div>
      )}

      <div className="bg-surface-container-lowest rounded-2xl border border-outline-variant/30 overflow-hidden shadow-sm">
        <div className="p-4 border-b border-outline-variant/20 flex justify-between items-center bg-surface-container-low/40">
          <h3 className="font-headline-sm text-on-surface">
            2. Bảng xem trước nội dung ({previewResult.items.length} câu)
          </h3>
          <div className="text-body-sm text-outline">
            Kiểm tra hiển thị công thức toán KaTeX và đáp án đúng
          </div>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left text-body-sm border-collapse">
            <thead>
              <tr className="border-b border-outline-variant/20 bg-surface-container-low font-label-md text-on-surface-variant">
                <th className="p-3 w-16">Hàng</th>
                <th className="p-3 w-24">Trạng thái</th>
                <th className="p-3 w-32">Sheet / Nhóm</th>
                <th className="p-3 w-28">Độ khó</th>
                <th className="p-3 min-w-[280px]">Nội dung câu hỏi & Lựa chọn</th>
                <th className="p-3 w-24">Đáp án</th>
                <th className="p-3 min-w-[200px]">Lời giải / Ghi chú</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-outline-variant/10">
              {previewResult.items.map((item, idx) => (
                <tr
                  key={idx}
                  className={
                    item.valid
                      ? 'hover:bg-surface-container-low/30'
                      : 'bg-rose-500/5 hover:bg-rose-500/10'
                  }
                >
                  <td className="p-3 text-outline font-mono text-[12px]">{item.rowNumber}</td>
                  <td className="p-3">
                    {item.valid ? (
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-bold bg-emerald-500/10 text-emerald-700">
                        <span className="material-symbols-outlined text-[14px]">check</span>
                        Hợp lệ
                      </span>
                    ) : (
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-bold bg-rose-500/10 text-rose-700">
                        <span className="material-symbols-outlined text-[14px]">close</span>
                        Lỗi
                      </span>
                    )}
                  </td>
                  <td className="p-3">
                    <div className="font-medium text-on-surface">{item.sheetName}</div>
                    {item.groupCode && (
                      <div className="text-[11px] text-primary font-mono mt-0.5">
                        [{item.groupCode}]
                      </div>
                    )}
                  </td>
                  <td className="p-3">
                    <span className="px-2 py-0.5 rounded bg-surface-container-high text-on-surface-variant font-mono text-[11px]">
                      {item.difficulty || 'MEDIUM'}
                    </span>
                  </td>
                  <td className="p-3 space-y-2">
                    {item.passageText && (
                      <div className="p-2.5 rounded-lg bg-surface-container-low text-[12px] border border-outline-variant/20 italic text-outline max-h-24 overflow-y-auto">
                        <strong className="not-italic text-on-surface">Ngữ liệu chung: </strong>
                        <MathView content={item.passageText} />
                      </div>
                    )}
                    {item.audioUrl && (
                      <div className="flex items-center gap-2 p-2 rounded-lg bg-sky-500/10 border border-sky-500/30 text-sky-900 text-xs">
                        <span className="material-symbols-outlined text-[16px] text-sky-600">
                          volume_up
                        </span>
                        <span className="font-mono truncate max-w-[220px]" title={item.audioUrl}>
                          {item.audioUrl}
                        </span>
                        <span className="ml-auto font-bold px-1.5 py-0.5 rounded bg-sky-200/60 text-sky-800 text-[10px]">
                          Tối đa {item.maxPlays || 2} lượt nghe
                        </span>
                      </div>
                    )}
                    <div className="font-medium text-on-surface">
                      <MathView content={item.questionText} />
                    </div>
                    {item.options && (
                      <div className="grid grid-cols-2 gap-1 text-[12px] pt-1">
                        {item.options.map((opt, oIdx) => {
                          const label = String.fromCharCode(65 + oIdx);
                          const isCorrect = item.correctAnswer?.toUpperCase().includes(label);
                          return (
                            <div
                              key={oIdx}
                              className={`px-2 py-1 rounded ${
                                isCorrect
                                  ? 'bg-emerald-500/15 text-emerald-800 font-semibold border border-emerald-500/30'
                                  : 'bg-surface-container-low text-on-surface-variant'
                              }`}
                            >
                              <span className="font-bold mr-1">{label}.</span>
                              <MathView content={opt} />
                            </div>
                          );
                        })}
                      </div>
                    )}
                    {item.error && (
                      <div className="text-[12px] text-rose-600 font-semibold flex items-center gap-1 pt-1">
                        <span className="material-symbols-outlined text-[14px]">error</span>
                        {item.error}
                      </div>
                    )}
                  </td>
                  <td className="p-3">
                    <span className="font-mono font-bold text-primary px-2 py-1 rounded bg-primary-container/20">
                      {item.correctAnswer}
                    </span>
                  </td>
                  <td className="p-3 text-[12px] text-outline">
                    <MathView content={item.explanation || '-'} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        <div className="p-5 bg-surface-container-low/40 border-t border-outline-variant/20 flex flex-col sm:flex-row justify-between items-center gap-4">
          <div className="text-body-sm text-outline">
            {previewResult.errorCount > 0
              ? `Có ${previewResult.errorCount} dòng lỗi. Vui lòng chỉnh sửa file Excel để khắc phục toàn bộ lỗi trước khi nạp vào CSDL.`
              : previewResult.validCount > 0
                ? `Sẵn sàng nạp ${previewResult.validCount} câu hỏi hợp lệ vào cơ sở dữ liệu.`
                : 'Không có câu hỏi hợp lệ nào để nạp.'}
          </div>

          <div className="flex gap-3">
            <button
              type="button"
              onClick={onReset}
              disabled={loading}
              className="px-4 py-2 text-outline hover:text-on-surface font-label-md transition"
            >
              Hủy bỏ
            </button>
            <button
              type="button"
              onClick={onCommit}
              disabled={loading || previewResult.validCount === 0 || previewResult.errorCount > 0}
              className="flex items-center gap-2 px-6 py-2.5 bg-emerald-600 text-white hover:bg-emerald-700 disabled:opacity-50 rounded-xl font-label-md font-semibold transition shadow-sm"
            >
              <span className="material-symbols-outlined text-[20px]">
                {loading ? 'progress_activity' : 'cloud_done'}
              </span>
              {loading ? 'Đang nạp vào DB...' : `Xác nhận nạp (${previewResult.validCount} câu)`}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
