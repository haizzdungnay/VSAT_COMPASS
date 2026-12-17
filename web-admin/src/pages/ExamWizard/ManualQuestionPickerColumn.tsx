import React from 'react';
import type { QuestionPickerItem, SubjectTopicItem } from '../../types/exam';

export interface ManualQuestionPickerColumnProps {
  totalCandidates: number;
  filteredCandidates: QuestionPickerItem[];
  availableTopics: SubjectTopicItem[];
  selectedTopic: string;
  search: string;
  addedQuestionIds: ReadonlySet<number>;
  onSearchChange: (value: string) => void;
  onTopicChange: (value: string) => void;
  onAddQuestion: (question: QuestionPickerItem) => void;
}

export const ManualQuestionPickerColumn: React.FC<ManualQuestionPickerColumnProps> = ({
  totalCandidates,
  filteredCandidates,
  availableTopics,
  selectedTopic,
  search,
  addedQuestionIds,
  onSearchChange,
  onTopicChange,
  onAddQuestion
}) => {
  return (
    <div className="lg:col-span-3 bg-surface-container-lowest rounded-xl p-space-md border border-outline-variant/30 space-y-3">
      <div className="flex items-center justify-between pb-2 border-b border-outline-variant/20">
        <span className="font-label-md text-on-surface font-bold">Ngân hàng câu hỏi</span>
        <span className="text-[11px] text-outline">{totalCandidates} câu sẵn sàng</span>
      </div>

      <div className="space-y-2">
        <input
          type="text"
          value={search}
          onChange={(e) => onSearchChange(e.target.value)}
          placeholder="Tìm mã câu, nội dung..."
          className="w-full h-8 px-2.5 text-body-sm bg-surface-container-low rounded border border-outline-variant/40"
        />

        <select
          value={selectedTopic}
          onChange={(e) => onTopicChange(e.target.value)}
          className="w-full h-8 px-2 text-body-sm bg-surface-container-low rounded border border-outline-variant/40"
        >
          <option value="ALL">Tất cả chủ đề ({totalCandidates})</option>
          {availableTopics.map((topic) => (
            <option key={topic.id} value={String(topic.id)}>
              {topic.name}
            </option>
          ))}
        </select>
      </div>

      <div className="space-y-2 max-h-[500px] overflow-y-auto pr-1">
        {filteredCandidates.map((item) => {
          const isAdded = addedQuestionIds.has(item.id);
          return (
            <div
              key={item.id}
              onClick={() => {
                if (!isAdded) {
                  onAddQuestion(item);
                }
              }}
              className={`p-2.5 rounded-lg border transition-all ${
                isAdded
                  ? 'bg-surface-container-high/50 border-outline-variant/20 opacity-60 cursor-not-allowed'
                  : 'bg-surface-container-low border-outline-variant/30 hover:border-primary cursor-pointer group'
              }`}
            >
              <div className="flex items-center justify-between text-[11px] font-mono text-outline">
                <span>{item.questionCode}</span>
                <span
                  className={`font-bold ${isAdded ? 'text-outline' : 'text-primary group-hover:underline'}`}
                >
                  {isAdded ? '✓ Đã thêm' : '+ Thêm'}
                </span>
              </div>
              <div className="text-body-sm font-medium text-on-surface line-clamp-2 mt-0.5">
                {item.questionTextSnippet}
              </div>
              <div className="flex items-center gap-1.5 mt-1 text-[10px]">
                <span className="px-1.5 py-0.2 rounded bg-surface-container-high text-on-surface-variant font-medium">
                  {item.questionType}
                </span>
                <span className="text-outline">{item.difficulty}</span>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
};
