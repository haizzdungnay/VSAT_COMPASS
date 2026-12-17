import React from 'react';

const WORD_TEMPLATE_EXAMPLE = `[Q]
[SUBJECT: ENG]
[TOPIC: Listening Comprehension]
[TYPE: SINGLE_CHOICE]
[DIFFICULTY: MEDIUM]
[AUDIO: https://storage.vsatcompass.edu.vn/audio/sample_01.mp3]
[MAX_PLAYS: 2]
[STEM: Listen to the conversation and answer the question: What is the main topic?]
[OPTIONS]
A. Environmental protection in modern cities
B. Economic growth and industry development
C. Scientific discovery in astronomy
D. Healthcare system improvements
[/OPTIONS]
[ANSWER: A]
[EXPLANATION: In the first passage, the speaker emphasizes urban green spaces.]
[/Q]`;

export interface ImportWordGuideCardProps {
  onClose: () => void;
}

export const ImportWordGuideCard: React.FC<ImportWordGuideCardProps> = ({ onClose }) => {
  return (
    <div className="p-6 bg-surface-container-lowest border border-outline-variant/30 rounded-2xl space-y-3">
      <div className="flex items-center justify-between border-b border-outline-variant/20 pb-3">
        <h3 className="font-headline-sm text-on-surface flex items-center gap-2">
          <span className="material-symbols-outlined text-primary text-[22px]">description</span>
          Quy chuẩn định dạng file Word (.docx) & Plain Text (.txt)
        </h3>
        <button
          type="button"
          onClick={onClose}
          className="text-outline hover:text-on-surface text-sm"
        >
          Đóng
        </button>
      </div>
      <p className="text-body-sm text-outline">
        Hệ thống hỗ trợ parse tự động tài liệu Word hoặc Text định dạng theo cặp thẻ chuẩn V-SAT:
      </p>
      <pre className="p-4 rounded-xl bg-surface-container-low text-on-surface font-mono text-xs overflow-x-auto border border-outline-variant/30 leading-relaxed">
        {WORD_TEMPLATE_EXAMPLE}
      </pre>
    </div>
  );
};
