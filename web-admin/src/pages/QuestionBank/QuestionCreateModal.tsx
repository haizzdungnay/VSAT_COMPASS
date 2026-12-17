import React, { useState } from 'react';
import type {
  CognitiveLevel,
  DifficultyLevel,
  FullQuestionItem,
  QuestionType
} from '../../types/exam';
import { ApiError, createBankQuestion, updateBankQuestion } from '../../services/api';
import { MathView } from '../../components/MathView';
import { ModalShell } from '../../components/common/ModalShell';
import { useFeedback } from '../../components/common/useFeedback';
import { getErrorMessage } from '../../utils/formatters';
import {
  buildQuestionPayload,
  DEFAULT_MATCHING_PAIRS,
  DEFAULT_MCQ_OPTIONS,
  DEFAULT_SHORT_ANSWER_KEY,
  DEFAULT_TF_ITEMS
} from './questionFormUtils';
import { QuestionMetadataFields } from './QuestionMetadataFields';
import { QuestionGroupMediaSection } from './QuestionGroupMediaSection';
import { QuestionImageUploadField } from './QuestionImageUploadField';
import { QuestionAnswerEditors } from './QuestionAnswerEditors';

interface ModalProps {
  isOpen: boolean;
  onClose: () => void;
  onSuccess: (savedQuestion: FullQuestionItem) => void;
  initialData?: FullQuestionItem | null;
}

const QuestionCreateModalForm: React.FC<Omit<ModalProps, 'isOpen'>> = ({
  onClose,
  onSuccess,
  initialData
}) => {
  const isEditing = Boolean(initialData && initialData.id > 0);
  const { toast } = useFeedback();

  const [subjectId, setSubjectId] = useState<number>(initialData?.subjectId || 1);
  const [questionType, setQuestionType] = useState<QuestionType>(
    initialData?.questionType || 'TRUE_FALSE'
  );
  const [cognitiveLevel, setCognitiveLevel] = useState<CognitiveLevel>(
    initialData?.cognitiveLevel || 'UNDERSTANDING'
  );
  const [difficulty, setDifficulty] = useState<DifficultyLevel>(
    initialData?.difficulty || 'MEDIUM'
  );
  const [questionText, setQuestionText] = useState(initialData?.questionText || '');
  const [imageUrl, setImageUrl] = useState(initialData?.imageUrl || '');
  const [explanation, setExplanation] = useState(initialData?.explanation || '');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [conflictError, setConflictError] = useState<string | null>(null);

  const initialAudio = initialData?.audioUrl || initialData?.questionGroup?.audioUrl || '';
  const initialAudioKey =
    initialData?.audioObjectKey || initialData?.questionGroup?.audioObjectKey || '';
  const [hasGroup, setHasGroup] = useState(
    Boolean(initialData?.questionGroup || initialAudio || initialAudioKey)
  );
  const [groupTitle, setGroupTitle] = useState(initialData?.questionGroup?.title || '');
  const [passageText, setPassageText] = useState(initialData?.questionGroup?.passageText || '');
  const [audioUrl, setAudioUrl] = useState(initialAudioKey ? '' : initialAudio);
  const [audioObjectKey, setAudioObjectKey] = useState(initialAudioKey);
  const [audioPreviewUrl, setAudioPreviewUrl] = useState(initialAudioKey ? initialAudio : '');
  const [maxPlays, setMaxPlays] = useState<number>(
    initialData?.maxPlays || initialData?.questionGroup?.maxPlays || 2
  );

  const [tfItems, setTfItems] = useState(
    initialData?.trueFalseItems?.length ? initialData.trueFalseItems : DEFAULT_TF_ITEMS
  );
  const [mcqOptions, setMcqOptions] = useState(
    initialData?.options?.length ? initialData.options : DEFAULT_MCQ_OPTIONS
  );
  const [matchingPairs, setMatchingPairs] = useState(
    initialData?.matchingPairs?.length ? initialData.matchingPairs : DEFAULT_MATCHING_PAIRS
  );
  const [saKey, setSaKey] = useState(initialData?.shortAnswerKey || DEFAULT_SHORT_ANSWER_KEY);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setConflictError(null);
    if (!questionText.trim()) {
      toast('warning', 'Vui lòng nhập nội dung câu hỏi!');
      return;
    }

    setIsSubmitting(true);
    try {
      const payload = buildQuestionPayload({
        isEditing,
        initialData,
        subjectId,
        questionType,
        cognitiveLevel,
        difficulty,
        questionText,
        imageUrl,
        explanation,
        hasGroup,
        groupTitle,
        passageText,
        audioUrl,
        audioObjectKey,
        maxPlays,
        tfItems,
        mcqOptions,
        matchingPairs,
        saKey
      });

      if (isEditing && initialData) {
        const updated = await updateBankQuestion(initialData.id, payload);
        if (updated) {
          onSuccess({ ...initialData, ...payload, ...updated } as FullQuestionItem);
          onClose();
        }
      } else {
        const saved = await createBankQuestion(payload);
        onSuccess(saved);
        onClose();
      }
    } catch (err: unknown) {
      if (
        err instanceof ApiError &&
        (err.status === 409 || err.code === 'CONCURRENT_MODIFICATION')
      ) {
        setConflictError(
          err.message ||
            'Xung đột phiên bản chỉnh sửa đồng thời (HTTP 409 CONCURRENT_MODIFICATION). Dữ liệu câu hỏi đã bị người khác cập nhật, vui lòng tải lại trước khi lưu.'
        );
      } else {
        setConflictError(getErrorMessage(err, 'Đã xảy ra lỗi khi lưu câu hỏi.'));
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  const header = (
    <div className="px-6 py-4 border-b border-outline-variant/20 flex items-center justify-between">
      <div className="flex items-center gap-2">
        <span className="material-symbols-outlined text-primary text-[24px]">
          {isEditing ? 'edit_note' : 'post_add'}
        </span>
        <h2 id="question-create-modal-title" className="font-headline-sm text-on-surface">
          {isEditing
            ? `Chỉnh sửa câu hỏi ${initialData?.questionCode || `#${initialData?.id}`} (lockVersion v${initialData?.lockVersion ?? 0})`
            : 'Nhập câu hỏi mới chuẩn V-SAT 2026'}
        </h2>
      </div>
      <button
        onClick={onClose}
        type="button"
        disabled={isSubmitting}
        aria-label="Đóng cửa sổ câu hỏi"
        className="p-1 rounded text-outline hover:text-on-surface hover:bg-surface-container disabled:opacity-50"
      >
        <span className="material-symbols-outlined">close</span>
      </button>
    </div>
  );

  return (
    <ModalShell
      isOpen
      onClose={onClose}
      disableClose={isSubmitting}
      maxWidthClass="max-w-4xl"
      backdropClassName="overflow-y-auto"
      panelClassName="border-outline-variant/30 flex flex-col max-h-[90vh]"
      ariaLabelledBy="question-create-modal-title"
      header={header}
    >
      <form onSubmit={(e) => void handleSubmit(e)} className="p-6 space-y-6 overflow-y-auto flex-1">
        {conflictError && (
          <div className="p-4 rounded-xl bg-red-50 border border-red-300 text-red-900 text-body-sm flex items-start gap-2.5 shadow-sm">
            <span className="material-symbols-outlined text-red-600 text-[22px] shrink-0">
              gpp_maybe
            </span>
            <div className="space-y-0.5">
              <div className="font-bold">Cảnh báo Xung đột Phiên bản (Optimistic Locking 409)</div>
              <div className="text-xs">{conflictError}</div>
            </div>
          </div>
        )}

        <QuestionMetadataFields
          subjectId={subjectId}
          questionType={questionType}
          cognitiveLevel={cognitiveLevel}
          difficulty={difficulty}
          onSubjectChange={setSubjectId}
          onQuestionTypeChange={setQuestionType}
          onCognitiveLevelChange={setCognitiveLevel}
          onDifficultyChange={setDifficulty}
        />

        <QuestionGroupMediaSection
          hasGroup={hasGroup}
          onHasGroupChange={setHasGroup}
          groupTitle={groupTitle}
          onGroupTitleChange={setGroupTitle}
          passageText={passageText}
          onPassageTextChange={setPassageText}
          audioUrl={audioUrl}
          onAudioUrlChange={setAudioUrl}
          audioObjectKey={audioObjectKey}
          onAudioObjectKeyChange={setAudioObjectKey}
          audioPreviewUrl={audioPreviewUrl}
          onAudioPreviewUrlChange={setAudioPreviewUrl}
          maxPlays={maxPlays}
          onMaxPlaysChange={setMaxPlays}
        />

        <QuestionImageUploadField imageUrl={imageUrl} onImageUrlChange={setImageUrl} />

        <div className="space-y-2">
          <div className="flex items-center justify-between">
            <label className="font-label-md text-on-surface font-semibold">
              Nội dung câu hỏi (Hỗ trợ LaTeX kẹp trong $ hoặc $$) *
            </label>
            <span className="text-[11px] text-outline font-mono">
              Ví dụ: $f(x) = \int_0^1 x^2 dx$
            </span>
          </div>
          <textarea
            rows={3}
            value={questionText}
            onChange={(e) => setQuestionText(e.target.value)}
            placeholder="Nhập đề bài câu hỏi..."
            className="w-full p-3 text-body-sm bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
            required
          />
          {questionText && (
            <div className="p-3 rounded-lg bg-surface-container border border-outline-variant/30 space-y-1">
              <span className="font-label-sm text-outline text-[11px] uppercase tracking-wider block">
                Live KaTeX Preview:
              </span>
              <div className="text-body-md text-on-surface font-medium">
                <MathView content={questionText} />
              </div>
            </div>
          )}
        </div>

        <QuestionAnswerEditors
          questionType={questionType}
          tfItems={tfItems}
          onTfItemsChange={setTfItems}
          mcqOptions={mcqOptions}
          onMcqOptionsChange={setMcqOptions}
          matchingPairs={matchingPairs}
          onMatchingPairsChange={setMatchingPairs}
          saKey={saKey}
          onSaKeyChange={setSaKey}
        />

        <div className="space-y-2">
          <label className="font-label-md text-on-surface font-semibold">
            Lời giải chi tiết & Hướng dẫn chấm (Hỗ trợ LaTeX)
          </label>
          <textarea
            rows={2}
            value={explanation}
            onChange={(e) => setExplanation(e.target.value)}
            placeholder="Giải thích từng bước, công thức áp dụng..."
            className="w-full p-3 text-body-sm bg-surface-container-low rounded-lg border border-outline-variant/40 focus:outline-none focus:border-primary"
          />
        </div>

        <div className="flex items-center justify-end gap-3 pt-3 border-t border-outline-variant/20">
          <button
            type="button"
            onClick={onClose}
            disabled={isSubmitting}
            className="h-9 px-4 rounded-lg bg-surface-container hover:bg-surface-container-high text-on-surface font-label-md transition-colors disabled:opacity-50"
          >
            Hủy bỏ
          </button>
          <button
            type="submit"
            disabled={isSubmitting}
            className="h-9 px-5 rounded-lg bg-primary hover:bg-tertiary text-on-primary font-label-md font-bold shadow-sm transition-colors disabled:opacity-50 flex items-center gap-2"
          >
            {isSubmitting
              ? 'Đang lưu...'
              : isEditing
                ? 'Cập nhật câu hỏi'
                : 'Lưu câu hỏi vào ngân hàng'}
          </button>
        </div>
      </form>
    </ModalShell>
  );
};

export const QuestionCreateModal: React.FC<ModalProps> = ({ isOpen, ...props }) => {
  if (!isOpen) return null;
  return <QuestionCreateModalForm key={props.initialData?.id ?? 'new'} {...props} />;
};
