import React from 'react';
import type {
  PublicExamSummary,
  PublicExamWindow,
  StudentExamMode
} from '../../../types/student-cbt';

export interface ActiveWindowsGridProps {
  windows: PublicExamWindow[];
  exams: PublicExamSummary[];
  disabled: boolean;
  onJoinWindow: (exam: PublicExamSummary, mode: StudentExamMode, windowId: number) => void;
}

export const ActiveWindowsGrid: React.FC<ActiveWindowsGridProps> = ({
  windows,
  exams,
  disabled,
  onJoinWindow
}) => {
  if (windows.length === 0) return null;

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between">
        <h2 className="font-headline-sm font-bold text-lg text-on-surface flex items-center gap-2">
          <span className="material-symbols-outlined text-primary text-[22px]">timer</span>
          Ca thi trực tuyến sắp &amp; đang diễn ra
        </h2>
        <span className="text-xs text-on-surface-variant font-medium">
          {windows.length} ca thi đang mở
        </span>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        {windows.map((win) => (
          <div
            key={win.id}
            className="p-4 rounded-xl bg-surface-container-lowest border border-outline-variant/40 hover:border-primary/50 transition-all space-y-3 flex flex-col justify-between"
          >
            <div className="space-y-1.5">
              <div className="flex items-center justify-between gap-2">
                <span className="text-[11px] font-mono px-2 py-0.5 rounded bg-surface-container-high text-on-surface font-semibold">
                  {win.windowCode}
                </span>
                <span
                  className={`text-[10px] font-bold px-2 py-0.5 rounded-full flex items-center gap-1 ${
                    win.status === 'RUNNING'
                      ? 'bg-emerald-100 text-emerald-800'
                      : 'bg-amber-100 text-amber-800'
                  }`}
                >
                  <span
                    className={`w-1.5 h-1.5 rounded-full ${
                      win.status === 'RUNNING' ? 'bg-emerald-600' : 'bg-amber-600'
                    }`}
                  />
                  {win.status === 'RUNNING' ? 'Đang diễn ra' : 'Sắp diễn ra'}
                </span>
              </div>
              <h3 className="font-headline-sm font-semibold text-sm text-on-surface line-clamp-2">
                {win.name}
              </h3>
              <div className="text-xs text-on-surface-variant flex items-center gap-2">
                <span>Môn: {win.subjectName || 'V-SAT'}</span>
                <span>•</span>
                <span>{win.activeCandidates ?? 0} thí sinh</span>
              </div>
            </div>

            <button
              type="button"
              onClick={() => {
                const matchedExam: PublicExamSummary = exams.find((e) => e.id === win.examId) || {
                  id: win.examId,
                  examCode: win.examCode,
                  title: win.examTitle,
                  subjectId: 1,
                  subjectName: win.subjectName || 'Toán học',
                  questionCount: 25,
                  durationMinutes: 90,
                  difficulty: 'HARD'
                };
                onJoinWindow(matchedExam, win.mode, win.id);
              }}
              disabled={disabled}
              className="w-full py-2 px-3 rounded-lg bg-primary text-on-primary font-label-md text-xs font-semibold hover:bg-primary/90 transition-colors flex items-center justify-center gap-1.5 shadow-sm disabled:opacity-50"
            >
              <span className="material-symbols-outlined text-[16px]">play_circle</span>
              <span>Vào thi ca này</span>
            </button>
          </div>
        ))}
      </div>
    </div>
  );
};
