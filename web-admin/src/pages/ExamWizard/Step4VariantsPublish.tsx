import React, { useEffect, useState } from 'react';
import type { ExamDetail, ExamQuestionDetail, ExamVariantItem } from '../../types/exam';
import {
  fetchExamQuestions,
  fetchExamVariants,
  generateExamVariants,
  publishExam,
  submitExamForReview
} from '../../services/api';
import { getErrorMessage } from '../../utils/formatters';
import { evaluateVsatExamValidation } from './vsatValidation';
import { ExamVariantsListCard } from './ExamVariantsListCard';

interface Step4Props {
  exam: ExamDetail;
  onPublishSuccess: () => void;
  onSaveDraftAndExit?: () => Promise<void> | void;
}

export const Step4VariantsPublish: React.FC<Step4Props> = ({
  exam,
  onPublishSuccess,
  onSaveDraftAndExit
}) => {
  const [shuffleQuestions, setShuffleQuestions] = useState(true);
  const [shuffleMcq, setShuffleMcq] = useState(true);
  const [shuffleMatching, setShuffleMatching] = useState(true);
  const [isPublishing, setIsPublishing] = useState(false);
  const [isSubmittingReview, setIsSubmittingReview] = useState(false);
  const [isGenerating, setIsGenerating] = useState(false);
  const [isSavingDraft, setIsSavingDraft] = useState(false);
  const [variants, setVariants] = useState<ExamVariantItem[]>([]);
  const [questions, setQuestions] = useState<ExamQuestionDetail[]>([]);
  const [feedback, setFeedback] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [canSubmitReview, setCanSubmitReview] = useState(false);

  useEffect(() => {
    if (exam.id <= 0) return;
    let active = true;
    fetchExamVariants(exam.id)
      .then((list) => {
        if (active) setVariants(list);
      })
      .catch((err: unknown) => {
        if (active) {
          setErrorMessage(getErrorMessage(err, 'Không thể tải danh sách mã đề hoán vị.'));
        }
      });
    fetchExamQuestions(exam.id)
      .then((list) => {
        if (active) setQuestions(list);
      })
      .catch(() => {
        if (active) setQuestions([]);
      });
    return () => {
      active = false;
    };
  }, [exam.id]);

  const validation = evaluateVsatExamValidation(exam, questions);
  const { counts, expectedDuration, isDurationValid, isCountValid, isStructureValid } = validation;
  const isExamValid = validation.isStructureAndDurationValid;

  const handleRegenerate = async () => {
    if (exam.id <= 0) {
      setErrorMessage('Vui lòng lưu nháp đề thi trước khi sinh mã đề hoán vị.');
      return;
    }
    setIsGenerating(true);
    setErrorMessage(null);
    setFeedback(null);
    try {
      const list = await generateExamVariants(exam.id, {
        variantCount: 4,
        shuffleQuestions,
        shuffleMcq,
        shuffleMatching
      });
      setVariants(list);
      setFeedback(`Đã sinh và lưu ${list.length} mã đề hoán vị vào cơ sở dữ liệu.`);
    } catch (err: unknown) {
      setErrorMessage(getErrorMessage(err, 'Không thể sinh mã đề hoán vị.'));
    } finally {
      setIsGenerating(false);
    }
  };

  const handlePublish = async () => {
    setIsPublishing(true);
    setFeedback(null);
    setErrorMessage(null);
    setCanSubmitReview(false);
    try {
      await publishExam(exam.id);
      setFeedback('Đề thi đã được xuất bản thành công lên hệ thống!');
      window.setTimeout(() => {
        onPublishSuccess();
      }, 1000);
    } catch (err: unknown) {
      const msg = getErrorMessage(err, 'Có lỗi khi xuất bản đề thi.');
      setErrorMessage(msg);
      if (
        msg.includes('Quản trị cấp cao') ||
        msg.includes('không có quyền') ||
        msg.includes('SUPER_ADMIN') ||
        msg.includes('403')
      ) {
        setCanSubmitReview(true);
      }
    } finally {
      setIsPublishing(false);
    }
  };

  const handleSubmitReview = async () => {
    setIsSubmittingReview(true);
    setFeedback(null);
    setErrorMessage(null);
    try {
      await submitExamForReview(exam.id);
      setFeedback('Đã nộp đề thi để duyệt (Review queued)');
      window.setTimeout(() => {
        onPublishSuccess();
      }, 1200);
    } catch (err: unknown) {
      setErrorMessage(getErrorMessage(err, 'Có lỗi khi gửi duyệt đề thi.'));
    } finally {
      setIsSubmittingReview(false);
    }
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-space-lg">
      <div className="lg:col-span-8 flex flex-col gap-space-lg">
        <div className="bg-surface-container-lowest rounded-xl p-space-lg border border-outline-variant/30 shadow-sm flex flex-col gap-space-md">
          <div className="flex items-center justify-between pb-space-xs border-b border-outline-variant/20">
            <div className="flex items-center gap-space-sm">
              <div className="w-8 h-8 rounded-lg bg-surface-container flex items-center justify-center text-primary">
                <span className="material-symbols-outlined text-[20px]">shuffle</span>
              </div>
              <div>
                <h2 className="font-headline-sm text-on-surface">
                  Cấu hình Thuật toán Sinh Mã Đề Hoán Vị
                </h2>
                <p className="font-body-sm text-outline">
                  Xáo trộn câu hỏi và đáp án bảo đảm tính đẳng trị sư phạm
                </p>
              </div>
            </div>
            <span className="bg-secondary-fixed text-on-secondary-fixed-variant font-label-sm text-[11px] px-space-sm py-1 rounded-full font-bold">
              Chuẩn V-SAT Core v3.2
            </span>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-space-md p-space-md rounded-lg bg-surface-container-low">
            <div>
              <div className="font-label-sm text-outline">Số lượng mã đề sinh ra</div>
              <div className="font-headline-sm text-on-surface mt-0.5">
                {variants.length} mã đề hoán vị
              </div>
            </div>
            <div>
              <div className="font-label-sm text-outline">Dãy mã đề chuẩn</div>
              <div className="font-headline-sm font-mono text-primary mt-0.5">
                {variants.map((v) => v.variantCode).join(' · ')}
              </div>
            </div>
            <div>
              <div className="font-label-sm text-outline">Random Seed</div>
              <div className="font-mono text-body-sm text-on-surface mt-1">
                {variants[0]?.randomSeed || `seed_${exam.examCode}`}
              </div>
            </div>
          </div>

          <div className="space-y-2 pt-1">
            <div className="font-label-md text-on-surface font-semibold">
              Tùy chọn xáo trộn theo quy chuẩn V-SAT:
            </div>

            <label className="flex items-center gap-2 text-body-sm text-on-surface cursor-pointer">
              <input
                type="checkbox"
                checked={shuffleQuestions}
                onChange={(e) => setShuffleQuestions(e.target.checked)}
                className="w-4 h-4 text-primary rounded"
              />
              <span>Xáo trộn thứ tự câu hỏi trong từng phần riêng biệt</span>
            </label>

            <label className="flex items-center gap-2 text-body-sm text-on-surface cursor-pointer">
              <input
                type="checkbox"
                checked={shuffleMcq}
                onChange={(e) => setShuffleMcq(e.target.checked)}
                className="w-4 h-4 text-primary rounded"
              />
              <span>Xáo trộn các phương án A, B, C, D của câu hỏi Trắc nghiệm 4 lựa chọn</span>
            </label>

            <label className="flex items-center gap-2 text-body-sm text-on-surface cursor-pointer">
              <input
                type="checkbox"
                checked={shuffleMatching}
                onChange={(e) => setShuffleMatching(e.target.checked)}
                className="w-4 h-4 text-primary rounded"
              />
              <span>Xáo trộn các lựa chọn của câu hỏi Ghép hợp</span>
            </label>

            <div className="p-2.5 rounded bg-surface-container-low text-[11px] text-outline flex items-center gap-1.5">
              <span className="material-symbols-outlined text-[16px] text-amber-600">info</span>
              <span>
                Lưu ý: Mệnh đề a, b, c, d của câu hỏi Đúng/Sai được giữ nguyên thứ tự sư phạm.
              </span>
            </div>
          </div>
        </div>

        <ExamVariantsListCard
          variants={variants}
          isGenerating={isGenerating}
          onRegenerate={() => void handleRegenerate()}
        />
      </div>

      <div className="lg:col-span-4 bg-surface-container-lowest rounded-xl p-space-lg border border-outline-variant/30 shadow-sm flex flex-col justify-between gap-space-lg">
        <div className="space-y-space-md">
          <div className="border-b border-outline-variant/20 pb-2">
            <h3 className="font-headline-sm text-on-surface">Thẩm định & Xuất bản</h3>
            <p className="text-body-sm text-outline">Đề thi sẵn sàng phát hành cho học sinh</p>
          </div>

          {feedback && (
            <div className="p-3 rounded-lg bg-emerald-50 border border-emerald-200 text-emerald-800 text-body-sm flex items-center gap-2">
              <span className="material-symbols-outlined text-[20px] text-emerald-600">
                check_circle
              </span>
              <span>{feedback}</span>
            </div>
          )}

          {errorMessage && (
            <div className="p-3 rounded-lg bg-red-50 border border-red-200 text-red-800 text-body-sm space-y-2">
              <div className="flex items-center gap-2">
                <span className="material-symbols-outlined text-[20px] text-red-600">error</span>
                <span>{errorMessage}</span>
              </div>
              {canSubmitReview && (
                <button
                  type="button"
                  onClick={() => void handleSubmitReview()}
                  disabled={isSubmittingReview}
                  className="px-3 py-1.5 rounded bg-primary text-white text-xs font-semibold hover:bg-tertiary transition-colors disabled:opacity-50"
                >
                  {isSubmittingReview ? 'Đang gửi duyệt...' : 'Gửi đề thi để phê duyệt'}
                </button>
              )}
            </div>
          )}

          <div className="space-y-2">
            {[
              {
                text: `Đầy đủ 25 câu hỏi chuẩn V-SAT (${questions.length}/25 câu)`,
                ok: isCountValid
              },
              {
                text: `Cấu trúc tỷ lệ 9/6/5/5 (${counts.TRUE_FALSE} Đ/S, ${counts.SINGLE_CHOICE} TN, ${counts.MATCHING} Ghép, ${counts.SHORT_ANSWER} Điền)`,
                ok: isStructureValid
              },
              {
                text: 'Đúng 150 điểm thô chuẩn V-SAT',
                ok: validation.isScoreValid
              },
              {
                text: `Đã sinh ${variants.length} mã đề hoán vị đẳng trị`,
                ok: variants.length > 0
              },
              {
                text: `Thời lượng làm bài: ${exam.durationMinutes} phút (chuẩn ${expectedDuration} phút)`,
                ok: isDurationValid
              },
              {
                text: 'Phân quyền xuất bản: Quản trị cấp cao (hoặc gửi duyệt)',
                ok: Boolean(exam.id > 0)
              }
            ].map((item, i) => (
              <div key={i} className="flex items-center gap-2 text-body-sm text-on-surface">
                <span
                  className={`material-symbols-outlined text-[18px] ${
                    item.ok ? 'text-emerald-600' : 'text-amber-600'
                  }`}
                >
                  {item.ok ? 'check_circle' : 'warning'}
                </span>
                <span className={item.ok ? '' : 'text-amber-800 font-medium'}>{item.text}</span>
              </div>
            ))}
          </div>
        </div>

        <div className="space-y-2 pt-4 border-t border-outline-variant/20">
          <button
            type="button"
            onClick={() => void handlePublish()}
            disabled={isPublishing || !isExamValid}
            aria-describedby={!isExamValid ? 'publish-validation-warning' : undefined}
            className="w-full h-11 rounded-lg bg-primary hover:bg-tertiary text-on-primary font-label-md font-bold flex items-center justify-center gap-2 shadow-sm transition-all disabled:opacity-50 disabled:cursor-not-allowed"
          >
            {isPublishing ? (
              <>
                <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
                <span>Đang xuất bản đề thi...</span>
              </>
            ) : (
              <>
                <span className="material-symbols-outlined text-[20px]">publish</span>
                <span>XUẤT BẢN ĐỀ THI V-SAT</span>
              </>
            )}
          </button>
          {!isExamValid && (
            <p
              id="publish-validation-warning"
              className="text-[12px] text-amber-800 bg-amber-50 border border-amber-200 p-2 rounded-lg"
            >
              Nút xuất bản bị khóa: Đề thi chưa đủ 25 câu chuẩn cấu trúc V-SAT (9 Đúng/Sai, 6 Trắc
              nghiệm, 5 Ghép hợp, 5 Điền số). Hiện có: {questions.length}/25 câu.
            </p>
          )}

          <button
            type="button"
            disabled={isSavingDraft}
            onClick={async () => {
              if (!onSaveDraftAndExit) {
                onPublishSuccess();
                return;
              }
              setIsSavingDraft(true);
              try {
                await onSaveDraftAndExit();
              } finally {
                setIsSavingDraft(false);
              }
            }}
            className="w-full h-9 rounded-lg bg-surface-container-low hover:bg-surface-container-high text-on-surface-variant font-label-md text-label-md disabled:opacity-50"
          >
            {isSavingDraft ? 'Đang lưu bản nháp...' : 'Lưu bản nháp & Quay lại'}
          </button>
        </div>
      </div>
    </div>
  );
};
