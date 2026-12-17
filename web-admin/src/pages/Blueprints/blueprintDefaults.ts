import type { BlueprintCellItem, BlueprintItem } from '../../types/exam';

const DEFAULT_BLUEPRINT_CELLS: BlueprintCellItem[] = [
  {
    id: 1,
    topicId: 1,
    topicName: 'Phần I: Câu hỏi Đúng / Sai',
    questionType: 'TRUE_FALSE',
    cognitiveLevel: 'UNDERSTANDING',
    difficulty: 'MEDIUM',
    questionCount: 9
  },
  {
    id: 2,
    topicId: 2,
    topicName: 'Phần II: Trắc nghiệm 4 lựa chọn (MCQ)',
    questionType: 'SINGLE_CHOICE',
    cognitiveLevel: 'APPLICATION',
    difficulty: 'MEDIUM',
    questionCount: 6
  },
  {
    id: 3,
    topicId: 3,
    topicName: 'Phần III: Ghép hợp (Matching)',
    questionType: 'MATCHING',
    cognitiveLevel: 'APPLICATION',
    difficulty: 'HARD',
    questionCount: 5
  },
  {
    id: 4,
    topicId: 4,
    topicName: 'Phần IV: Trả lời ngắn / Điền số',
    questionType: 'SHORT_ANSWER',
    cognitiveLevel: 'HIGH_APPLICATION',
    difficulty: 'HARD',
    questionCount: 5
  }
];

export function createBlueprintDraft(
  subject: { id: number; code: string; name: string } | undefined,
  selectedSubjectId: number,
  sourceBlueprint?: BlueprintItem
): Partial<BlueprintItem> {
  const defaultCells: BlueprintCellItem[] = sourceBlueprint?.cells
    ? sourceBlueprint.cells.map((cell) => ({ ...cell }))
    : DEFAULT_BLUEPRINT_CELLS.map((cell) => ({ ...cell }));

  return {
    code: `BP_${subject?.code || 'SUB'}_${Math.floor(100 + Math.random() * 900)}`,
    name: `Ma trận ${subject?.name || 'V-SAT'} tùy chỉnh`,
    subjectId: selectedSubjectId,
    subjectCode: subject?.code,
    subjectName: subject?.name,
    totalQuestions: defaultCells.reduce((s, c) => s + c.questionCount, 0),
    maxRawScore: 150,
    version: 1,
    cells: defaultCells
  };
}
