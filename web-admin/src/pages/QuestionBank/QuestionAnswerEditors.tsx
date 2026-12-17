import React from 'react';
import type { QuestionType } from '../../types/exam';
import { MathView } from '../../components/MathView';
import type {
  MatchingDraftPair,
  McqDraftOption,
  ShortAnswerDraftKey,
  TrueFalseDraftItem
} from './questionFormUtils';

export interface QuestionAnswerEditorsProps {
  questionType: QuestionType;
  tfItems: TrueFalseDraftItem[];
  onTfItemsChange: (items: TrueFalseDraftItem[]) => void;
  mcqOptions: McqDraftOption[];
  onMcqOptionsChange: (options: McqDraftOption[]) => void;
  matchingPairs: MatchingDraftPair[];
  onMatchingPairsChange: (pairs: MatchingDraftPair[]) => void;
  saKey: ShortAnswerDraftKey;
  onSaKeyChange: (next: ShortAnswerDraftKey) => void;
}

export const QuestionAnswerEditors: React.FC<QuestionAnswerEditorsProps> = ({
  questionType,
  tfItems,
  onTfItemsChange,
  mcqOptions,
  onMcqOptionsChange,
  matchingPairs,
  onMatchingPairsChange,
  saKey,
  onSaKeyChange
}) => {
  if (questionType === 'TRUE_FALSE') {
    return (
      <div className="p-4 rounded-xl bg-cyan-50/40 border border-cyan-200 space-y-3">
        <div className="flex items-center justify-between">
          <span className="font-label-md text-cyan-900 font-bold">
            4 Mệnh đề Đúng / Sai (a, b, c, d)
          </span>
          <span className="text-[11px] text-cyan-800">Quy chuẩn thang điểm 0-1-2-3-6đ</span>
        </div>

        <div className="space-y-2">
          {tfItems.map((item, idx) => (
            <div
              key={item.key}
              className="flex items-center gap-3 p-2 bg-surface-container-lowest rounded-lg border border-cyan-100"
            >
              <span className="font-bold text-primary font-mono w-6">{item.key})</span>
              <input
                type="text"
                value={item.text}
                onChange={(e) => {
                  onTfItemsChange(
                    tfItems.map((t, i) => (i === idx ? { ...t, text: e.target.value } : t))
                  );
                }}
                placeholder={`Nội dung khẳng định ${item.key} (hỗ trợ LaTeX)... `}
                className="flex-1 h-8 px-2 text-body-sm bg-surface-container-low rounded border border-outline-variant/30"
              />

              <div className="flex items-center gap-2">
                <label className="flex items-center gap-1 text-[12px] font-semibold text-emerald-800 cursor-pointer">
                  <input
                    type="radio"
                    name={`tf_${item.key}`}
                    checked={item.isCorrect}
                    onChange={() => {
                      onTfItemsChange(
                        tfItems.map((t, i) => (i === idx ? { ...t, isCorrect: true } : t))
                      );
                    }}
                  />
                  <span>Đúng</span>
                </label>

                <label className="flex items-center gap-1 text-[12px] font-semibold text-red-800 cursor-pointer">
                  <input
                    type="radio"
                    name={`tf_${item.key}`}
                    checked={!item.isCorrect}
                    onChange={() => {
                      onTfItemsChange(
                        tfItems.map((t, i) => (i === idx ? { ...t, isCorrect: false } : t))
                      );
                    }}
                  />
                  <span>Sai</span>
                </label>
              </div>
            </div>
          ))}
        </div>
      </div>
    );
  }

  if (questionType === 'SINGLE_CHOICE') {
    return (
      <div className="p-4 rounded-xl bg-sky-50/50 border border-sky-200 space-y-3">
        <div className="flex items-center justify-between">
          <span className="font-label-md text-sky-900 font-bold">
            4 Phương án trắc nghiệm (Chọn 1 đáp án đúng)
          </span>
          <span className="text-[11px] text-sky-800">Mỗi câu đúng 6.0 điểm</span>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
          {mcqOptions.map((opt, idx) => (
            <div
              key={opt.label}
              className="p-2.5 bg-surface-container-lowest rounded-lg border border-sky-200/70 space-y-1.5"
            >
              <div className="flex items-center justify-between">
                <span className="font-bold text-primary font-mono">Phương án {opt.label}</span>
                <label className="flex items-center gap-1 text-[11px] font-bold text-sky-800 cursor-pointer">
                  <input
                    type="radio"
                    name="mcq_correct"
                    checked={opt.isCorrect}
                    onChange={() => {
                      onMcqOptionsChange(
                        mcqOptions.map((o, i) => ({ ...o, isCorrect: i === idx }))
                      );
                    }}
                  />
                  <span>Đáp án đúng</span>
                </label>
              </div>

              <input
                type="text"
                value={opt.text}
                onChange={(e) => {
                  onMcqOptionsChange(
                    mcqOptions.map((o, i) => (i === idx ? { ...o, text: e.target.value } : o))
                  );
                }}
                placeholder="Nội dung phương án (hỗ trợ LaTeX)..."
                className="w-full h-8 px-2 text-body-sm bg-surface-container-low rounded border border-outline-variant/30"
              />

              {opt.text && (
                <div className="text-[12px] text-on-surface">
                  <MathView content={opt.text} />
                </div>
              )}
            </div>
          ))}
        </div>
      </div>
    );
  }

  if (questionType === 'MATCHING') {
    return (
      <div className="p-4 rounded-xl bg-amber-50/40 border border-amber-200 space-y-3">
        <div className="flex items-center justify-between">
          <span className="font-label-md text-amber-900 font-bold">
            4 Cặp ghép hợp (Cột 1 ghép với Cột 2)
          </span>
          <span className="text-[11px] text-amber-800">6.0 điểm / câu chuẩn (1.5đ/cặp)</span>
        </div>

        <div className="space-y-2">
          {matchingPairs.map((pair, idx) => (
            <div
              key={idx}
              className="grid grid-cols-1 md:grid-cols-2 gap-2 p-2 bg-surface-container-lowest rounded-lg border border-amber-100"
            >
              <input
                type="text"
                value={pair.left}
                onChange={(e) => {
                  onMatchingPairsChange(
                    matchingPairs.map((p, i) => (i === idx ? { ...p, left: e.target.value } : p))
                  );
                }}
                placeholder={`Vế ${idx + 1} ở Cột 1...`}
                className="h-8 px-2 text-body-sm bg-surface-container-low rounded border border-outline-variant/30"
              />
              <input
                type="text"
                value={pair.right}
                onChange={(e) => {
                  onMatchingPairsChange(
                    matchingPairs.map((p, i) => (i === idx ? { ...p, right: e.target.value } : p))
                  );
                }}
                placeholder="Vế tương ứng ở Cột 2..."
                className="h-8 px-2 text-body-sm bg-surface-container-low rounded border border-outline-variant/30"
              />
            </div>
          ))}
        </div>
      </div>
    );
  }

  return (
    <div className="p-4 rounded-xl bg-emerald-50/40 border border-emerald-200 space-y-3">
      <div className="flex items-center justify-between">
        <span className="font-label-md text-emerald-900 font-bold">
          Khóa đáp án Điền số / Trả lời ngắn
        </span>
        <span className="text-[11px] text-emerald-800">Đúng hoàn toàn = 6.0 điểm</span>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
        <div className="space-y-1">
          <label className="font-label-sm text-outline">Đáp án chuẩn (Số hoặc chuỗi) *</label>
          <input
            type="text"
            value={saKey.acceptedAnswer}
            onChange={(e) => onSaKeyChange({ ...saKey, acceptedAnswer: e.target.value })}
            placeholder="VD: 37 hoặc 7.44"
            className="w-full h-8 px-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40 font-mono font-bold"
            required
          />
        </div>

        <div className="space-y-1">
          <label className="font-label-sm text-outline">Dung sai cho phép (Tolerance)</label>
          <input
            type="number"
            step="0.01"
            value={saKey.tolerance ?? 0}
            onChange={(e) => onSaKeyChange({ ...saKey, tolerance: Number(e.target.value) })}
            className="w-full h-8 px-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40 font-mono"
          />
        </div>

        <div className="space-y-1">
          <label className="font-label-sm text-outline">Đơn vị (Unit)</label>
          <input
            type="text"
            value={saKey.unit ?? ''}
            onChange={(e) => onSaKeyChange({ ...saKey, unit: e.target.value })}
            placeholder="VD: cm, m/s, lít..."
            className="w-full h-8 px-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40"
          />
        </div>
      </div>
    </div>
  );
};
