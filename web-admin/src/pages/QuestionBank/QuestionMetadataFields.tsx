import React from 'react';
import type { CognitiveLevel, DifficultyLevel, QuestionType } from '../../types/exam';
import { SUBJECTS } from '../../services/api';

export interface QuestionMetadataFieldsProps {
  subjectId: number;
  questionType: QuestionType;
  cognitiveLevel: CognitiveLevel;
  difficulty: DifficultyLevel;
  onSubjectChange: (value: number) => void;
  onQuestionTypeChange: (value: QuestionType) => void;
  onCognitiveLevelChange: (value: CognitiveLevel) => void;
  onDifficultyChange: (value: DifficultyLevel) => void;
}

export const QuestionMetadataFields: React.FC<QuestionMetadataFieldsProps> = ({
  subjectId,
  questionType,
  cognitiveLevel,
  difficulty,
  onSubjectChange,
  onQuestionTypeChange,
  onCognitiveLevelChange,
  onDifficultyChange
}) => {
  return (
    <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
      <div className="space-y-1">
        <label className="font-label-md text-on-surface font-semibold">Môn thi</label>
        <select
          value={subjectId}
          onChange={(e) => onSubjectChange(Number(e.target.value))}
          className="w-full h-9 px-2 text-body-sm bg-surface-container-low rounded border border-outline-variant/40"
        >
          {SUBJECTS.map((s) => (
            <option key={s.id} value={s.id}>
              {s.name}
            </option>
          ))}
        </select>
      </div>

      <div className="space-y-1">
        <label className="font-label-md text-on-surface font-semibold">Dạng câu hỏi V-SAT</label>
        <select
          value={questionType}
          onChange={(e) => onQuestionTypeChange(e.target.value as QuestionType)}
          className="w-full h-9 px-2 text-body-sm bg-surface-container-low rounded border border-outline-variant/40 font-bold text-primary"
        >
          <option value="TRUE_FALSE">Phần 1: Đúng / Sai</option>
          <option value="SINGLE_CHOICE">Phần 2: MCQ 4 lựa chọn</option>
          <option value="MATCHING">Phần 3: Ghép hợp (Matching)</option>
          <option value="SHORT_ANSWER">Phần 4: Điền số / Trả lời ngắn</option>
        </select>
      </div>

      <div className="space-y-1">
        <label className="font-label-md text-on-surface font-semibold">Mức độ nhận thức</label>
        <select
          value={cognitiveLevel}
          onChange={(e) => onCognitiveLevelChange(e.target.value as CognitiveLevel)}
          className="w-full h-9 px-2 text-body-sm bg-surface-container-low rounded border border-outline-variant/40"
        >
          <option value="RECOGNITION">Nhận biết (NB)</option>
          <option value="UNDERSTANDING">Thông hiểu (TH)</option>
          <option value="APPLICATION">Vận dụng (VD)</option>
          <option value="HIGH_APPLICATION">Vận dụng cao (VDC)</option>
        </select>
      </div>

      <div className="space-y-1">
        <label className="font-label-md text-on-surface font-semibold">Độ khó</label>
        <select
          value={difficulty}
          onChange={(e) => onDifficultyChange(e.target.value as DifficultyLevel)}
          className="w-full h-9 px-2 text-body-sm bg-surface-container-low rounded border border-outline-variant/40"
        >
          <option value="EASY">Dễ (EASY)</option>
          <option value="MEDIUM">Trung bình (MEDIUM)</option>
          <option value="HARD">Khó (HARD)</option>
          <option value="VERY_HARD">Rất khó (VERY_HARD)</option>
        </select>
      </div>
    </div>
  );
};
