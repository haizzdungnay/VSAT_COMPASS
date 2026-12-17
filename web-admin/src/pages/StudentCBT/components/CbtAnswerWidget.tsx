import React from 'react';
import type { StudentQuestionContent } from '../../../types/student-cbt';
import { resolveMediaUrl } from '../../../services/api';
import { MathView } from '../../../components/MathView';
import { MatchingQuestionPanel } from '../MatchingQuestionPanel';
import { getTrueFalseItems, type LocalAnswerState } from '../cbtWorkspaceTypes';

export interface CbtAnswerWidgetProps {
  question: StudentQuestionContent;
  answer: LocalAnswerState;
  onSelectOption: (optId: number) => void;
  onToggleTrueFalse: (itemKey: string, val: boolean) => void;
  onMatchingChange: (nextMatching: Record<string, string>) => void;
  onShortAnswerChange: (text: string) => void;
  onShortAnswerBlur: () => void;
}

export const CbtAnswerWidget: React.FC<CbtAnswerWidgetProps> = ({
  question,
  answer,
  onSelectOption,
  onToggleTrueFalse,
  onMatchingChange,
  onShortAnswerChange,
  onShortAnswerBlur
}) => {
  if (question.questionType === 'SINGLE_CHOICE') {
    const options = question.options || [];
    return (
      <div className="space-y-3 pt-2">
        {options.map((opt, optIndex) => {
          const isSelected = answer.selectedOptionId === opt.id;
          const shortcutKey = optIndex + 1;
          const label = opt.optionLabel || String.fromCharCode(65 + optIndex);

          return (
            <button
              key={opt.id}
              type="button"
              onClick={() => onSelectOption(opt.id)}
              className={`w-full p-3.5 sm:p-4 rounded-xl border text-left transition-all flex items-start gap-3 ${
                isSelected
                  ? 'border-primary bg-primary/10 ring-1 ring-primary text-on-surface shadow-sm'
                  : 'border-outline-variant/40 bg-surface-container-lowest hover:bg-surface-container-high text-on-surface'
              }`}
            >
              <div
                className={`w-7 h-7 rounded-lg flex items-center justify-center font-bold text-xs flex-shrink-0 transition-colors ${
                  isSelected
                    ? 'bg-primary text-on-primary'
                    : 'bg-surface-container-high text-outline'
                }`}
              >
                {label}
              </div>
              <div className="flex-1 text-sm md:text-base leading-relaxed pt-0.5 space-y-2 min-w-0">
                <MathView content={opt.optionText} />
                {opt.imageUrl && (
                  <img
                    src={resolveMediaUrl(opt.imageUrl) || opt.imageUrl}
                    alt={`Hình minh họa phương án ${label}`}
                    className="max-h-40 max-w-full rounded-lg border border-outline-variant/30 object-contain bg-white"
                  />
                )}
              </div>
              <span className="hidden sm:inline-block text-[10px] font-mono text-outline px-1.5 py-0.5 rounded bg-surface-container-low border border-outline-variant/30 flex-shrink-0">
                Phím {shortcutKey}
              </span>
            </button>
          );
        })}
      </div>
    );
  }

  if (question.questionType === 'TRUE_FALSE') {
    const items = getTrueFalseItems(question);

    if (items.length === 0) {
      return (
        <div className="p-4 rounded-xl bg-amber-50 border border-amber-200 text-amber-900 text-xs font-medium flex items-start gap-2">
          <span className="material-symbols-outlined text-[18px] text-amber-700 flex-shrink-0">
            warning
          </span>
          <span>
            Dữ liệu các mệnh đề Đúng/Sai của câu hỏi này chưa được tải đầy đủ từ máy chủ. Vui lòng
            thử tải lại trang hoặc báo cáo sự cố sau khi nộp bài.
          </span>
        </div>
      );
    }

    const tfPayload = (answer.answerPayload as Record<string, boolean>) || {};

    return (
      <div className="space-y-3 pt-2">
        <div className="text-xs text-outline italic">
          Quy chuẩn chấm lũy tiến V-SAT: Đúng 1 ý (1đ), 2 ý (2đ), 3 ý (3đ), 4 ý (6đ)
        </div>

        <div className="divide-y divide-outline-variant/30 border border-outline-variant/40 rounded-xl overflow-hidden bg-surface-container-lowest">
          {items.map((item) => {
            const currentVal = tfPayload[item.key];

            return (
              <div
                key={item.key}
                className="p-3.5 sm:p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
              >
                <div className="flex items-start gap-3 flex-1 min-w-0">
                  <span className="w-6 h-6 rounded-full bg-surface-container-high text-outline text-xs font-bold flex items-center justify-center flex-shrink-0 mt-0.5">
                    {item.key}
                  </span>
                  <div className="text-sm text-on-surface leading-relaxed min-w-0">
                    <MathView content={item.text} />
                  </div>
                </div>

                <div className="flex items-center gap-2 self-end sm:self-center flex-shrink-0">
                  <button
                    type="button"
                    onClick={() => onToggleTrueFalse(item.key, true)}
                    className={`px-4 py-1.5 rounded-lg text-xs font-bold border transition-all ${
                      currentVal === true
                        ? 'bg-emerald-600 text-white border-emerald-600 shadow-sm'
                        : 'bg-surface-container-low text-outline border-outline-variant/40 hover:bg-emerald-50 hover:text-emerald-700'
                    }`}
                  >
                    Đúng
                  </button>
                  <button
                    type="button"
                    onClick={() => onToggleTrueFalse(item.key, false)}
                    className={`px-4 py-1.5 rounded-lg text-xs font-bold border transition-all ${
                      currentVal === false
                        ? 'bg-rose-600 text-white border-rose-600 shadow-sm'
                        : 'bg-surface-container-low text-outline border-outline-variant/40 hover:bg-rose-50 hover:text-rose-700'
                    }`}
                  >
                    Sai
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      </div>
    );
  }

  if (question.questionType === 'MATCHING') {
    const matchingPayload = (answer.answerPayload as Record<string, string>) || {};
    return (
      <MatchingQuestionPanel
        question={question}
        matchingPayload={matchingPayload}
        onChangeMatching={onMatchingChange}
      />
    );
  }

  const shortVal = (answer.answerPayload?.value as string) || '';

  return (
    <div className="space-y-3 pt-2">
      <label className="block text-xs font-bold text-outline uppercase tracking-wide">
        Nhập câu trả lời ngắn (Đáp số)
      </label>
      <div className="relative max-w-md">
        <input
          type="text"
          value={shortVal}
          onChange={(e) => onShortAnswerChange(e.target.value)}
          onBlur={onShortAnswerBlur}
          placeholder="Ví dụ: 12 hoặc 3.5 hoặc -4..."
          className="w-full px-4 py-3 rounded-xl border border-outline-variant/50 bg-surface-container-lowest text-on-surface font-mono text-base focus:border-primary focus:ring-2 focus:ring-primary/20 outline-none transition-all shadow-sm"
        />
      </div>
      <p className="text-xs text-on-surface-variant">
        Ghi chú: Thí sinh điền số nguyên hoặc số thập phân theo yêu cầu câu hỏi. Nhấn ra ngoài ô nhập
        để lưu ngay lên máy chủ.
      </p>
    </div>
  );
};
