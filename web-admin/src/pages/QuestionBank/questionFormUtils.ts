import type {
  CognitiveLevel,
  DifficultyLevel,
  FullQuestionItem,
  QuestionType
} from '../../types/exam';
import { getSubjectNameById } from '../../services/api';

export interface TrueFalseDraftItem {
  key: string;
  text: string;
  isCorrect: boolean;
}

export interface McqDraftOption {
  label: string;
  text: string;
  isCorrect: boolean;
}

export interface MatchingDraftPair {
  left: string;
  right: string;
}

export interface ShortAnswerDraftKey {
  acceptedAnswer: string;
  tolerance?: number;
  unit?: string;
}

export const DEFAULT_TF_ITEMS: TrueFalseDraftItem[] = [
  { key: 'a', text: '', isCorrect: true },
  { key: 'b', text: '', isCorrect: false },
  { key: 'c', text: '', isCorrect: true },
  { key: 'd', text: '', isCorrect: false }
];

export const DEFAULT_MCQ_OPTIONS: McqDraftOption[] = [
  { label: 'A', text: '', isCorrect: true },
  { label: 'B', text: '', isCorrect: false },
  { label: 'C', text: '', isCorrect: false },
  { label: 'D', text: '', isCorrect: false }
];

export const DEFAULT_MATCHING_PAIRS: MatchingDraftPair[] = [
  { left: '1. ', right: 'A. ' },
  { left: '2. ', right: 'B. ' },
  { left: '3. ', right: 'C. ' },
  { left: '4. ', right: 'D. ' }
];

export const DEFAULT_SHORT_ANSWER_KEY: ShortAnswerDraftKey = {
  acceptedAnswer: '',
  tolerance: 0,
  unit: ''
};

export interface QuestionFormPayloadInput {
  isEditing: boolean;
  initialData?: FullQuestionItem | null;
  subjectId: number;
  questionType: QuestionType;
  cognitiveLevel: CognitiveLevel;
  difficulty: DifficultyLevel;
  questionText: string;
  imageUrl: string;
  explanation: string;
  hasGroup: boolean;
  groupTitle: string;
  passageText: string;
  audioUrl: string;
  audioObjectKey: string;
  maxPlays: number;
  tfItems: TrueFalseDraftItem[];
  mcqOptions: McqDraftOption[];
  matchingPairs: MatchingDraftPair[];
  saKey: ShortAnswerDraftKey;
}

export function buildQuestionPayload(
  input: QuestionFormPayloadInput
): Partial<FullQuestionItem> {
  const {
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
  } = input;

  const cleanImageUrl = imageUrl.trim() || (isEditing ? '' : undefined);
  const cleanAudioObjectKey = hasGroup
    ? audioObjectKey.trim() || (isEditing ? '' : undefined)
    : isEditing
      ? ''
      : undefined;
  const cleanAudioUrl = hasGroup
    ? cleanAudioObjectKey && cleanAudioObjectKey.trim()
      ? undefined
      : audioUrl.trim() || (isEditing ? '' : undefined)
    : isEditing
      ? ''
      : undefined;
  const effectiveMaxPlays = maxPlays > 0 ? maxPlays : 2;

  const questionGroup = hasGroup
    ? {
        id: initialData?.questionGroup?.id || (Date.now() % 100000),
        title: groupTitle || undefined,
        passageText: passageText || undefined,
        audioUrl: cleanAudioUrl,
        audioObjectKey: cleanAudioObjectKey,
        audioProtected: Boolean(cleanAudioObjectKey),
        maxPlays: effectiveMaxPlays
      }
    : undefined;

  return {
    subjectId,
    subjectName: getSubjectNameById(subjectId),
    questionType,
    cognitiveLevel,
    difficulty,
    questionText,
    imageUrl: cleanImageUrl,
    explanation,
    status: initialData?.status || 'APPROVED',
    rawPoints: 6.0,
    questionGroup,
    audioUrl: cleanAudioUrl,
    audioObjectKey: cleanAudioObjectKey,
    maxPlays: effectiveMaxPlays,
    lockVersion: initialData?.lockVersion,
    trueFalseItems: questionType === 'TRUE_FALSE' ? tfItems : undefined,
    options: questionType === 'SINGLE_CHOICE' ? mcqOptions : undefined,
    matchingPairs: questionType === 'MATCHING' ? matchingPairs : undefined,
    shortAnswerKey: questionType === 'SHORT_ANSWER' ? saKey : undefined
  };
}
