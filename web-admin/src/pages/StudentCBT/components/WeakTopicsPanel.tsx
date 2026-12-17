import React from 'react';
import type { WeakTopicStat } from '../../../types/student-cbt';

export interface WeakTopicsPanelProps {
  weakTopics: WeakTopicStat[];
  onReturnToLobby: () => void;
}

export const WeakTopicsPanel: React.FC<WeakTopicsPanelProps> = ({
  weakTopics,
  onReturnToLobby
}) => {
  if (weakTopics.length === 0) return null;

  return (
    <div className="p-5 rounded-2xl bg-surface-container-lowest border border-amber-300/60 shadow-sm space-y-3">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <span className="material-symbols-outlined text-amber-600 text-[20px]">target</span>
          <div>
            <h3 className="font-headline-sm font-bold text-sm text-on-surface">
              Chuyên đề cần ôn bù ngay (Weak-Spot Remediation)
            </h3>
            <p className="text-[11px] text-outline">
              Tổng hợp tự động từ lịch sử làm bài của bạn để ưu tiên lấp lỗ hổng kiến thức.
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={onReturnToLobby}
          className="self-start sm:self-center px-3 py-1.5 rounded-lg bg-amber-600 hover:bg-amber-700 text-white text-xs font-bold transition-colors"
        >
          Ôn bù tại Sảnh thi
        </button>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
        {weakTopics.map((topic) => (
          <div
            key={topic.topic_id}
            className="p-3 rounded-xl bg-surface-container-low border border-outline-variant/20 space-y-1.5"
          >
            <div className="flex items-center justify-between text-xs font-semibold">
              <span className="text-on-surface truncate pr-2">{topic.topic_name}</span>
              <span
                className={
                  topic.percentage < 50 ? 'text-rose-600 font-bold' : 'text-amber-700 font-bold'
                }
              >
                {topic.percentage}% ({topic.correct}/{topic.total})
              </span>
            </div>
            <div className="h-1.5 w-full rounded-full bg-surface-container-high overflow-hidden">
              <div
                className={`h-full rounded-full ${topic.percentage < 50 ? 'bg-rose-500' : 'bg-amber-500'}`}
                style={{ width: `${Math.max(4, Math.min(100, topic.percentage))}%` }}
              />
            </div>
          </div>
        ))}
      </div>
    </div>
  );
};
