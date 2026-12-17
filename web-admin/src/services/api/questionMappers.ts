import type {
  FullQuestionItem,
  QuestionGroupItem,
  QuestionPickerItem,
  QuestionType
} from '../../types/exam';
import type {
  BankQuestionSubmitPayload,
  QuestionOptionSubmitPayload,
  RawMatchingPairInputItem,
  RawQuestionPayload,
  RawQuestionPickerPayload,
  RawTrueFalseInputItem
} from './types';
import { getSubjectNameById } from './subjectCatalog';

export function mapBankQuestionSummary(q: RawQuestionPayload): FullQuestionItem {
  const id = q.id ?? 0;
  const subjectId = q.subjectId || 1;
  return {
    id,
    questionCode: q.questionCode || `Q_${id}`,
    subjectId,
    subjectName: getSubjectNameById(subjectId),
    topicId: q.topicId,
    topicName: q.topicName || 'Kiến thức cốt lõi',
    questionType: q.questionType || 'SINGLE_CHOICE',
    cognitiveLevel: q.cognitiveLevel || 'UNDERSTANDING',
    difficulty: q.difficulty || 'MEDIUM',
    questionText: q.questionTextSnippet || q.questionText || 'Nội dung câu hỏi...',
    imageUrl: q.imageUrl || undefined,
    status: q.status || 'APPROVED',
    rawPoints: 6.0,
    audioUrl: q.audioUrl || q.questionGroup?.audioUrl,
    updatedAt: q.updatedAt ? q.updatedAt.substring(0, 10) : ''
  };
}

export function mapReviewQueueItem(q: RawQuestionPayload): FullQuestionItem {
  const id = q.id ?? 0;
  const subjectId = q.subjectId || 1;
  return {
    id,
    questionCode: q.questionCode || `Q_${id}`,
    subjectId,
    subjectName: getSubjectNameById(subjectId),
    topicName: q.topicName || `Chủ đề #${q.topicId || 1}`,
    questionType: q.questionType || 'SINGLE_CHOICE',
    cognitiveLevel: q.cognitiveLevel || 'UNDERSTANDING',
    difficulty: q.difficulty || 'MEDIUM',
    questionText: q.questionTextSnippet || q.questionText || '(Chưa có nội dung xem trước)',
    status: q.status || 'PENDING_REVIEW',
    rawPoints: 6.0,
    audioUrl: q.audioUrl || q.questionGroup?.audioUrl,
    updatedAt: q.updatedAt ? q.updatedAt.substring(0, 10) : undefined
  };
}

export function mapQuestionPickerItem(q: RawQuestionPickerPayload): QuestionPickerItem {
  return {
    id: q.id,
    questionCode: q.questionCode || `Q_${q.id}`,
    questionTextSnippet: q.questionTextSnippet || 'Câu hỏi V-SAT...',
    subjectId: q.subjectId,
    topicId: q.topicId,
    topicName: q.topicName,
    questionType: q.questionType || 'SINGLE_CHOICE',
    difficulty: q.difficulty || 'MEDIUM',
    status: q.status || 'APPROVED',
    imageUrl: q.imageUrl
  };
}

export function normalizeFullQuestionItem(
  q: RawQuestionPayload,
  fallback?: Partial<FullQuestionItem>
): FullQuestionItem {
  const rawOptions = Array.isArray(q.options) ? q.options : [];
  const questionType: QuestionType = q.questionType || fallback?.questionType || 'SINGLE_CHOICE';
  const subjectId = q.subjectId ?? fallback?.subjectId ?? 1;

  let trueFalseItems = q.trueFalseItems;
  let matchingPairs = q.matchingPairs;
  let shortAnswerKey = q.shortAnswerKey;

  if (
    questionType === 'TRUE_FALSE' &&
    (!Array.isArray(trueFalseItems) || trueFalseItems.length === 0) &&
    rawOptions.length > 0
  ) {
    trueFalseItems = rawOptions.map((opt, idx) => ({
      key: (opt.optionLabel ?? opt.label ?? String.fromCharCode(97 + idx)).toLowerCase(),
      text: opt.optionText ?? opt.text ?? '',
      isCorrect: Boolean(opt.isCorrect)
    }));
  } else if (
    questionType === 'TRUE_FALSE' &&
    (!Array.isArray(trueFalseItems) || trueFalseItems.length === 0) &&
    fallback?.trueFalseItems
  ) {
    trueFalseItems = fallback.trueFalseItems;
  }

  if (
    questionType === 'MATCHING' &&
    (!Array.isArray(matchingPairs) || matchingPairs.length === 0) &&
    rawOptions.length > 0
  ) {
    matchingPairs = rawOptions.map((opt, idx) => {
      const textVal = String(opt.optionText ?? opt.text ?? '');
      const parts = textVal.split('⇄').map(part => part.trim());
      return {
        left: parts[0] || opt.optionLabel || opt.label || `${idx + 1}. `,
        right: parts[1] || ''
      };
    });
  } else if (
    questionType === 'MATCHING' &&
    (!Array.isArray(matchingPairs) || matchingPairs.length === 0) &&
    fallback?.matchingPairs
  ) {
    matchingPairs = fallback.matchingPairs;
  }

  if (questionType === 'SHORT_ANSWER' && !shortAnswerKey && rawOptions.length > 0) {
    shortAnswerKey = {
      acceptedAnswer: rawOptions[0].optionText ?? rawOptions[0].text ?? '',
      tolerance: 0,
      unit: ''
    };
  } else if (questionType === 'SHORT_ANSWER' && !shortAnswerKey && fallback?.shortAnswerKey) {
    shortAnswerKey = fallback.shortAnswerKey;
  }

  const audioUrl = q.audioUrl || q.questionGroup?.audioUrl || fallback?.audioUrl || undefined;
  const audioObjectKey =
    q.audioObjectKey || q.questionGroup?.audioObjectKey || fallback?.audioObjectKey || undefined;
  const maxPlays = q.maxPlays || q.questionGroup?.maxPlays || fallback?.maxPlays || 2;
  const lockVersion = q.lockVersion !== undefined ? q.lockVersion : (fallback?.lockVersion ?? 1);

  let questionGroup: QuestionGroupItem | undefined;
  if (q.questionGroup) {
    questionGroup = {
      ...q.questionGroup,
      id: q.questionGroup.id ?? q.questionGroupId ?? fallback?.questionGroupId ?? 0,
      audioUrl: audioUrl || q.questionGroup.audioUrl,
      audioObjectKey: audioObjectKey || q.questionGroup.audioObjectKey,
      audioProtected: Boolean(q.questionGroup.audioProtected || audioObjectKey),
      maxPlays
    };
  } else if (audioUrl || audioObjectKey) {
    questionGroup = {
      id: q.questionGroupId || fallback?.questionGroupId || 0,
      audioUrl,
      audioObjectKey,
      audioProtected: Boolean(audioObjectKey),
      maxPlays
    };
  } else {
    questionGroup = fallback?.questionGroup;
  }

  const normalizedOptions =
    rawOptions.length > 0
      ? rawOptions.map((opt, idx) => ({
          label: opt.optionLabel ?? opt.label ?? String.fromCharCode(65 + idx),
          text: opt.optionText ?? opt.text ?? '',
          isCorrect: Boolean(opt.isCorrect)
        }))
      : fallback?.options;

  const resolvedId = q.id ?? fallback?.id ?? 0;

  return {
    ...fallback,
    id: resolvedId,
    questionCode: q.questionCode ?? fallback?.questionCode ?? `Q_${resolvedId}`,
    subjectId,
    subjectName: getSubjectNameById(subjectId),
    topicId: q.topicId ?? fallback?.topicId,
    topicName: q.topicName ?? fallback?.topicName,
    questionGroupId: q.questionGroupId ?? fallback?.questionGroupId,
    questionGroup,
    questionType,
    cognitiveLevel: q.cognitiveLevel || fallback?.cognitiveLevel || 'UNDERSTANDING',
    difficulty: q.difficulty || fallback?.difficulty || 'MEDIUM',
    questionText: q.questionText ?? fallback?.questionText ?? '',
    imageUrl: q.imageUrl !== undefined ? (q.imageUrl || undefined) : fallback?.imageUrl,
    explanation: q.explanation ?? fallback?.explanation ?? '',
    status: q.status || fallback?.status || 'DRAFT',
    rawPoints: q.rawPoints ?? fallback?.rawPoints ?? 6.0,
    lockVersion,
    audioUrl,
    audioObjectKey,
    maxPlays,
    updatedAt: q.updatedAt ? String(q.updatedAt).substring(0, 10) : fallback?.updatedAt,
    options: normalizedOptions,
    trueFalseItems,
    matchingPairs,
    shortAnswerKey
  };
}

export function buildOptionsForQuestion(
  q: Partial<FullQuestionItem>
): QuestionOptionSubmitPayload[] {
  const options: QuestionOptionSubmitPayload[] = [];
  const type = q.questionType;

  if (type === 'SINGLE_CHOICE') {
    if (q.options && q.options.length > 0) {
      q.options.forEach((opt, idx) => {
        options.push({
          optionLabel: opt.label || String.fromCharCode(65 + idx),
          optionText: opt.text || '',
          isCorrect: Boolean(opt.isCorrect),
          displayOrder: idx + 1
        });
      });
    }
  } else if (type === 'TRUE_FALSE') {
    if (q.trueFalseItems && q.trueFalseItems.length > 0) {
      (q.trueFalseItems as RawTrueFalseInputItem[]).forEach((item, idx) => {
        const label = (item.key || String.fromCharCode(97 + idx)).toLowerCase();
        const text = item.statement ?? item.text ?? '';
        const isCorrect = Boolean(item.isTrue !== undefined ? item.isTrue : item.isCorrect);
        options.push({
          optionLabel: label,
          optionText: text,
          isCorrect,
          displayOrder: idx + 1
        });
      });
    }
  } else if (type === 'MATCHING') {
    if (q.matchingPairs && q.matchingPairs.length > 0) {
      (q.matchingPairs as RawMatchingPairInputItem[]).forEach((pair, idx) => {
        const left = pair.leftItem ?? pair.left ?? '';
        const right = pair.rightChoice ?? pair.right ?? '';
        options.push({
          optionLabel: String(idx + 1),
          optionText: `${left} ⇄ ${right}`,
          isCorrect: true,
          displayOrder: idx + 1
        });
      });
    }
  } else if (type === 'SHORT_ANSWER') {
    if (q.shortAnswerKey) {
      const ans =
        typeof q.shortAnswerKey === 'object'
          ? (q.shortAnswerKey.acceptedAnswer ?? '')
          : String(q.shortAnswerKey);
      if (ans) {
        options.push({
          optionLabel: 'A',
          optionText: String(ans),
          isCorrect: true,
          displayOrder: 1
        });
      }
    }
  } else if (q.options && q.options.length > 0) {
    q.options.forEach((opt, idx) => {
      options.push({
        optionLabel: opt.label || String.fromCharCode(65 + idx),
        optionText: opt.text || '',
        isCorrect: Boolean(opt.isCorrect),
        displayOrder: idx + 1
      });
    });
  }

  return options;
}

export function buildQuestionPayload(
  q: Partial<FullQuestionItem>,
  applyCreateDefaults: boolean
): BankQuestionSubmitPayload {
  const options = buildOptionsForQuestion(q);
  const audioObjectKey = q.audioObjectKey ?? q.questionGroup?.audioObjectKey;
  const audioUrl = audioObjectKey ? undefined : (q.audioUrl ?? q.questionGroup?.audioUrl);
  const audioDurationSec = q.audioDurationSec || q.questionGroup?.audioDurationSec || undefined;
  const maxPlays = q.maxPlays || q.questionGroup?.maxPlays || undefined;

  return {
    subjectId: applyCreateDefaults ? (q.subjectId || 1) : q.subjectId,
    topicId: applyCreateDefaults ? (q.topicId || 1) : q.topicId,
    difficulty: applyCreateDefaults ? (q.difficulty || 'MEDIUM') : q.difficulty,
    questionType: applyCreateDefaults ? (q.questionType || 'SINGLE_CHOICE') : q.questionType,
    cognitiveLevel: applyCreateDefaults ? (q.cognitiveLevel || 'UNDERSTANDING') : q.cognitiveLevel,
    questionText: applyCreateDefaults ? (q.questionText || '') : q.questionText,
    imageUrl: q.imageUrl,
    explanation: applyCreateDefaults ? (q.explanation || '') : q.explanation,
    options,
    questionGroup: q.questionGroup,
    audioUrl,
    audioObjectKey,
    audioDurationSec,
    maxPlays,
    lockVersion: q.lockVersion
  };
}
