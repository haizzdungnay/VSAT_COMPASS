import React from 'react';
import { VSAT_SPEC } from '../../types/exam';

/**
 * Scoring Standards Card preserving the WEB-009 DOM contract:
 * first `<h3>` ("Quy chuẩn Điểm số & Chấm thi") and first `<p>` ("150 điểm thô" + "Đúng/Sai").
 */
export const ScoringStandardsCard: React.FC = () => {
  return (
    <div className="p-6 rounded-2xl bg-surface border border-outline-variant/30 shadow-sm space-y-4">
      <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-primary/10 text-primary text-[11px] font-bold">
        <span className="material-symbols-outlined text-[16px]">gavel</span>
        <span>QUY CHUẨN ĐIỂM SỐ KHẢO THÍ V-SAT 2026</span>
      </div>

      <h3 className="text-xl font-black text-on-surface tracking-tight">
        Quy chuẩn Điểm số &amp; Chấm thi
      </h3>

      <p className="text-sm text-on-surface-variant leading-relaxed max-w-4xl">
        Mỗi đề thi chuẩn V-SAT gồm đúng 25 câu hỏi (6.0 điểm/câu) với tổng điểm tối đa là 150 điểm
        thô. Thang điểm được cấu trúc theo 4 phần: Phần I gồm 9 câu Đúng/Sai áp dụng thang điểm lũy
        tiến 1-2-3-6đ theo số ý đúng (54 điểm thô); Phần II gồm 6 câu trắc nghiệm 4 lựa chọn (36 điểm
        thô); Phần III gồm 5 câu ghép hợp Cột A–B (30 điểm thô); và Phần IV gồm 5 câu trả lời ngắn
        điền số/từ khóa (30 điểm thô).
      </p>

      <div className="overflow-x-auto rounded-xl border border-outline-variant/20">
        <table className="w-full text-left text-xs">
          <thead className="bg-surface-container-high/60 text-on-surface-variant font-bold border-b border-outline-variant/20">
            <tr>
              <th className="py-2.5 px-3.5">Phần thi</th>
              <th className="py-2.5 px-3.5">Định dạng câu hỏi</th>
              <th className="py-2.5 px-3.5 text-center">Số câu</th>
              <th className="py-2.5 px-3.5 text-center">Điểm mỗi câu</th>
              <th className="py-2.5 px-3.5 text-center">Tổng điểm phần</th>
              <th className="py-2.5 px-3.5">Quy tắc chấm điểm chi tiết</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-outline-variant/10 text-on-surface">
            {VSAT_SPEC.parts.map((part) => (
              <tr key={part.type} className="hover:bg-surface-container-low/40">
                <td className="py-2.5 px-3.5 font-bold text-primary whitespace-nowrap">
                  Phần {part.roman}
                </td>
                <td className="py-2.5 px-3.5 font-medium">{part.label}</td>
                <td className="py-2.5 px-3.5 text-center font-mono font-bold">
                  {part.questionCount}
                </td>
                <td className="py-2.5 px-3.5 text-center font-mono">
                  {part.pointsPerQuestion.toFixed(1)} đ
                </td>
                <td className="py-2.5 px-3.5 text-center font-mono font-bold text-primary">
                  {part.totalPoints.toFixed(1)} đ
                </td>
                <td className="py-2.5 px-3.5 text-on-surface-variant">{part.scoringRule}</td>
              </tr>
            ))}
            <tr className="bg-primary/5 font-bold border-t-2 border-primary/20">
              <td className="py-2.5 px-3.5 text-primary" colSpan={2}>
                TỔNG TOÀN ĐỀ CHUẨN
              </td>
              <td className="py-2.5 px-3.5 text-center font-mono text-primary font-black">
                {VSAT_SPEC.totalQuestions} câu
              </td>
              <td className="py-2.5 px-3.5 text-center font-mono text-primary">
                {VSAT_SPEC.pointsPerQuestion.toFixed(1)} đ
              </td>
              <td className="py-2.5 px-3.5 text-center font-mono text-primary font-black">
                {VSAT_SPEC.maxRawScore.toFixed(1)} đ
              </td>
              <td className="py-2.5 px-3.5 text-primary font-medium">
                Thời gian: 90 phút (Toán học, Ngữ văn) | 60 phút (6 môn còn lại)
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  );
};
