import React, { useEffect, useMemo, useState } from 'react';
import {
  VSAT_SPEC,
  type BlueprintItem,
  type ExamDetail,
  type ExamQuestionDetail,
  type QuestionPickerItem,
  type SubjectTopicItem
} from '../../types/exam';
import {
  addQuestionToExam,
  fetchBlueprints,
  fetchExamQuestions,
  fetchQuestionPicker,
  fetchSubjectTopics,
  generateByMatrix,
  removeQuestionFromExam
} from '../../services/api';
import { getErrorMessage } from '../../utils/formatters';
import { ManualQuestionPickerColumn } from './ManualQuestionPickerColumn';
import { VsatPartSectionCard } from './VsatPartSectionCard';
import { MatrixInspectorColumn } from './MatrixInspectorColumn';
import { MatrixGeneratorPanel } from './MatrixGeneratorPanel';

interface Step2Props {
  exam: ExamDetail;
  onChange: (updated: Partial<ExamDetail>) => void;
  initialBlueprintId?: number;
}

const generateTempQuestionId = (): number => Date.now() % 100000;

export const Step2Composition: React.FC<Step2Props> = ({ exam, onChange, initialBlueprintId }) => {
  const [mode, setMode] = useState<'MANUAL' | 'MATRIX'>(initialBlueprintId ? 'MATRIX' : 'MANUAL');
  const [selectedTopic, setSelectedTopic] = useState('ALL');
  const [search, setSearch] = useState('');
  const [candidates, setCandidates] = useState<QuestionPickerItem[]>([]);
  const [topics, setTopics] = useState<SubjectTopicItem[]>([]);
  const [blueprints, setBlueprints] = useState<BlueprintItem[]>([]);
  const [selectedBlueprintId, setSelectedBlueprintId] = useState<number>(initialBlueprintId || 1);
  const [isGenerating, setIsGenerating] = useState(false);
  const [matrixResult, setMatrixResult] = useState<string | null>(null);
  const [compositionError, setCompositionError] = useState<string | null>(null);

  const [examQuestions, setExamQuestions] = useState<ExamQuestionDetail[]>([]);
  const [variantCount, setVariantCount] = useState<number>(4);
  const [maxExposureRate, setMaxExposureRate] = useState<number>(0.3);

  useEffect(() => {
    let active = true;
    fetchQuestionPicker({ subjectId: exam.subjectId })
      .then((list) => {
        if (active) setCandidates(list);
      })
      .catch((err: unknown) => {
        if (!active) return;
        setCandidates([]);
        setCompositionError(getErrorMessage(err, 'Không thể tải danh sách câu hỏi nguồn.'));
      });

    fetchSubjectTopics(exam.subjectId)
      .then((list) => { if (active) setTopics(list); })
      .catch(() => { if (active) setTopics([]); });

    fetchBlueprints(exam.subjectId)
      .then((bps) => {
        if (!active) return;
        setBlueprints(bps);
        if (initialBlueprintId && bps.some((b) => b.id === initialBlueprintId)) {
          setSelectedBlueprintId(initialBlueprintId);
        } else if (bps.length > 0) {
          setSelectedBlueprintId(bps[0].id);
        }
      })
      .catch(() => { if (active) setBlueprints([]); });

    if (exam.id > 0) {
      fetchExamQuestions(exam.id)
        .then((qs) => { if (active && qs && qs.length > 0) setExamQuestions(qs); })
        .catch(() => { if (active) setExamQuestions([]); });
    }

    return () => {
      active = false;
    };
  }, [exam.subjectId, exam.id, initialBlueprintId]);

  const availableTopics = useMemo(() => {
    if (topics.length > 0) return topics;
    const derived = new Map<number, SubjectTopicItem>();
    for (const c of candidates) {
      if (c.topicId && !derived.has(c.topicId)) {
        derived.set(c.topicId, {
          id: c.topicId,
          subjectId: exam.subjectId,
          name: c.topicName || `Chủ đề #${c.topicId}`
        });
      }
    }
    return Array.from(derived.values());
  }, [topics, candidates, exam.subjectId]);

  const addedQuestionIds = useMemo(
    () => new Set(examQuestions.map((eq) => eq.questionId)),
    [examQuestions]
  );

  const handleAddQuestion = async (q: QuestionPickerItem) => {
    if (addedQuestionIds.has(q.id)) return;
    setCompositionError(null);
    try {
      if (exam.id > 0) {
        await addQuestionToExam(exam.id, q.id);
      }
      const newDetail: ExamQuestionDetail = {
        id: generateTempQuestionId(),
        examId: exam.id,
        questionId: q.id,
        questionOrder: examQuestions.length + 1,
        questionCode: q.questionCode,
        questionText: q.questionTextSnippet,
        questionType: q.questionType,
        difficulty: q.difficulty,
        maxRawScore: 6,
        options: []
      };
      const updated = [...examQuestions, newDetail];
      setExamQuestions(updated);
      onChange({ questionCount: updated.length });
    } catch (err: unknown) {
      setCompositionError(getErrorMessage(err, 'Không thể thêm câu hỏi vào đề thi'));
    }
  };

  const handleRemoveQuestion = async (qId: number) => {
    setCompositionError(null);
    try {
      if (exam.id > 0) {
        await removeQuestionFromExam(exam.id, qId);
      }
      const updated = examQuestions.filter((eq) => eq.questionId !== qId && eq.id !== qId);
      setExamQuestions(updated);
      onChange({ questionCount: updated.length });
    } catch (err: unknown) {
      setCompositionError(getErrorMessage(err, 'Không thể xóa câu hỏi khỏi đề thi'));
    }
  };

  const handleGenerateMatrix = async () => {
    setIsGenerating(true);
    setMatrixResult(null);
    setCompositionError(null);
    try {
      const res = await generateByMatrix(
        exam.id,
        selectedBlueprintId,
        variantCount,
        maxExposureRate
      );
      onChange({ questionCount: res.selectedQuestions || 25 });
      setMatrixResult(
        `Đã sinh thành công ${res.selectedQuestions || 25} câu hỏi theo ma trận và ${
          res.variants?.length || variantCount
        } mã đề biến thể (Tỷ lệ phơi nhiễm ≤ ${maxExposureRate * 100}%)!`
      );
      if (exam.id > 0) {
        const refreshed = await fetchExamQuestions(exam.id);
        if (refreshed && refreshed.length > 0) {
          setExamQuestions(refreshed);
        }
      }
    } catch (err: unknown) {
      setCompositionError(getErrorMessage(err, 'Không thể sinh đề tự động theo ma trận'));
    } finally {
      setIsGenerating(false);
    }
  };

  const effectiveSelectedTopic =
    selectedTopic === 'ALL' || availableTopics.some((t) => String(t.id) === selectedTopic)
      ? selectedTopic
      : 'ALL';

  const filteredCandidates = candidates.filter((q) => {
    const matchesSearch =
      !search ||
      q.questionCode.toLowerCase().includes(search.toLowerCase()) ||
      q.questionTextSnippet.toLowerCase().includes(search.toLowerCase());
    const matchesTopic =
      effectiveSelectedTopic === 'ALL' || String(q.topicId ?? '') === effectiveSelectedTopic;
    return matchesSearch && matchesTopic;
  });

  const totalScore = examQuestions.reduce((sum, q) => sum + (Number(q.maxRawScore) || 6.0), 0);

  return (
    <div className="space-y-space-md">
      {compositionError && (
        <div className="p-3 rounded-xl bg-red-50 border border-red-200 text-red-800 text-sm flex items-center gap-2">
          <span className="material-symbols-outlined text-red-600 text-[18px]">error</span>
          <span>{compositionError}</span>
        </div>
      )}

      <div className="flex items-center justify-between bg-surface-container-lowest p-space-md rounded-xl border border-outline-variant/30">
        <div className="flex items-center gap-space-sm">
          <span className="font-label-md text-on-surface">Phương thức xây dựng đề:</span>
          <div className="inline-flex rounded-lg bg-surface-container-low p-1 border border-outline-variant/30">
            <button
              type="button"
              onClick={() => setMode('MANUAL')}
              className={`px-3 py-1.5 rounded-md font-label-md text-label-md transition-all ${
                mode === 'MANUAL'
                  ? 'bg-primary text-on-primary font-bold shadow-sm'
                  : 'text-on-surface-variant hover:text-on-surface'
              }`}
            >
              Chọn câu hỏi thủ công
            </button>
            <button
              type="button"
              onClick={() => setMode('MATRIX')}
              className={`px-3 py-1.5 rounded-md font-label-md text-label-md transition-all ${
                mode === 'MATRIX'
                  ? 'bg-primary text-on-primary font-bold shadow-sm'
                  : 'text-on-surface-variant hover:text-on-surface'
              }`}
            >
              Sinh tự động theo ma trận
            </button>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <span className="px-2.5 py-1 rounded-full text-[11px] font-bold bg-secondary-fixed text-on-secondary-fixed-variant">
            Mục tiêu: 25 câu · 150 điểm thô
          </span>
        </div>
      </div>

      {mode === 'MANUAL' ? (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-space-md">
          <ManualQuestionPickerColumn
            totalCandidates={candidates.length}
            filteredCandidates={filteredCandidates}
            availableTopics={availableTopics}
            selectedTopic={effectiveSelectedTopic}
            search={search}
            addedQuestionIds={addedQuestionIds}
            onSearchChange={setSearch}
            onTopicChange={setSelectedTopic}
            onAddQuestion={(item) => void handleAddQuestion(item)}
          />

          <div className="lg:col-span-6 bg-surface-container-lowest rounded-xl p-space-md border border-outline-variant/30 space-y-4">
            <div className="flex items-center justify-between pb-2 border-b border-outline-variant/20">
              <span className="font-label-md text-on-surface font-bold">
                Cấu trúc đề thi V-SAT (4 Phần)
              </span>
              <span className="font-mono text-[11px] text-emerald-700 font-bold">
                Đã chọn: {examQuestions.length} / 25 câu · {totalScore.toFixed(1)} / 150đ
              </span>
            </div>

            {VSAT_SPEC.parts.map((part) => (
              <VsatPartSectionCard
                key={part.type}
                part={part}
                questions={examQuestions.filter((q) => q.questionType === part.type)}
                onRemoveQuestion={(id) => void handleRemoveQuestion(id)}
              />
            ))}
          </div>

          <MatrixInspectorColumn questions={examQuestions} />
        </div>
      ) : (
        <MatrixGeneratorPanel
          blueprints={blueprints}
          selectedBlueprintId={selectedBlueprintId}
          variantCount={variantCount}
          maxExposureRate={maxExposureRate}
          isGenerating={isGenerating}
          matrixResult={matrixResult}
          onBlueprintChange={setSelectedBlueprintId}
          onVariantCountChange={setVariantCount}
          onMaxExposureRateChange={setMaxExposureRate}
          onGenerate={() => void handleGenerateMatrix()}
        />
      )}
    </div>
  );
};
