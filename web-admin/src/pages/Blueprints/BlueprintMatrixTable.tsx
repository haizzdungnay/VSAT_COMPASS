import React from 'react';
import { VSAT_SPEC, type BlueprintItem } from '../../types/exam';
import {
  formatDifficultyVi,
  getCognitiveLevelMeta,
  getQuestionTypeMeta
} from '../../utils/questionLabels';

export interface BlueprintMatrixTableProps {
  blueprint: BlueprintItem;
  totalQuestions: number;
  totalScore: number;
}

export const BlueprintMatrixTable: React.FC<BlueprintMatrixTableProps> = ({
  blueprint,
  totalQuestions,
  totalScore
}) => {
  return (
    <div className="bg-surface-container-lowest rounded-2xl border border-outline-variant/30 overflow-hidden shadow-sm">
      <div className="p-4 border-b border-outline-variant/20 bg-surface-container-low/40 flex flex-wrap justify-between items-center gap-2">
        <div>
          <h3 className="font-headline-sm text-on-surface">Chi tiết Ma trận 3 chiều V-SAT</h3>
          <p className="text-body-sm text-outline">
            Phân bổ {totalQuestions} câu hỏi theo Dạng thức × Mức độ nhận thức × Điểm số
          </p>
        </div>
        <span className="font-mono text-[12px] px-2.5 py-1 rounded-full bg-primary-container text-on-primary-container font-semibold">
          Phiên bản {blueprint.version}.0
        </span>
      </div>

      <div className="overflow-x-auto">
        <table className="w-full text-left text-body-sm border-collapse">
          <thead>
            <tr className="border-b border-outline-variant/20 bg-surface-container-low font-label-md text-on-surface-variant">
              <th className="p-3.5 w-12 text-center">STT</th>
              <th className="p-3.5 min-w-[220px]">Phần thi & Tên cấu trúc</th>
              <th className="p-3.5 w-36">Dạng thức</th>
              <th className="p-3.5 w-44">Mức nhận thức</th>
              <th className="p-3.5 w-28 text-center">Độ khó</th>
              <th className="p-3.5 w-28 text-center">Số câu</th>
              <th className="p-3.5 w-28 text-center">Điểm tối đa</th>
              <th className="p-3.5 w-28 text-center">Tỷ trọng</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-outline-variant/10">
            {blueprint.cells.map((cell, idx) => {
              const cog = getCognitiveLevelMeta(cell.cognitiveLevel);
              const qType = getQuestionTypeMeta(cell.questionType);
              const count = Number(cell.questionCount) || 0;
              const maxScore = count * VSAT_SPEC.pointsPerQuestion;
              const weightPct =
                totalScore > 0 ? ((maxScore / totalScore) * 100).toFixed(1) : '0.0';

              return (
                <tr key={cell.id || idx} className="hover:bg-surface-container-low/40 transition-colors">
                  <td className="p-3.5 text-center font-mono text-outline text-[12px]">{idx + 1}</td>
                  <td className="p-3.5">
                    <div className="font-semibold text-on-surface">{cell.topicName}</div>
                    <div className="text-[12px] text-outline mt-0.5">{qType.detail}</div>
                  </td>
                  <td className="p-3.5">
                    <span className="font-mono text-[11px] px-2 py-0.5 rounded bg-surface-container-high text-on-surface font-medium">
                      {cell.questionType}
                    </span>
                  </td>
                  <td className="p-3.5">
                    <span className={`text-[11px] font-bold px-2.5 py-1 rounded-full border ${cog.badgeClass}`}>
                      {cog.badgeLabel}
                    </span>
                  </td>
                  <td className="p-3.5 text-center">
                    <span className="text-[11px] text-outline font-medium">
                      {formatDifficultyVi(cell.difficulty || 'MEDIUM')}
                    </span>
                  </td>
                  <td className="p-3.5 text-center font-bold text-on-surface">{count}</td>
                  <td className="p-3.5 text-center font-bold text-primary">
                    {maxScore.toFixed(1)}
                  </td>
                  <td className="p-3.5 text-center font-mono text-outline">{weightPct}%</td>
                </tr>
              );
            })}
          </tbody>
          <tfoot>
            <tr className="bg-surface-container-low/80 font-bold border-t border-outline-variant/30 text-on-surface">
              <td colSpan={5} className="p-3.5 text-right uppercase font-label-md text-outline">
                Tổng cộng ma trận hiện tại:
              </td>
              <td className="p-3.5 text-center text-primary text-[15px]">{totalQuestions} câu</td>
              <td className="p-3.5 text-center text-primary text-[15px]">
                {totalScore.toFixed(1)} đ
              </td>
              <td className="p-3.5 text-center text-primary text-[15px]">
                {totalScore > 0 ? '100%' : '0%'}
              </td>
            </tr>
          </tfoot>
        </table>
      </div>
    </div>
  );
};
