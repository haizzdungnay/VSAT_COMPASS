import React, { useEffect, useRef, useState } from 'react';
import { VSAT_SPEC, type BlueprintCellItem, type BlueprintItem } from '../../types/exam';
import {
  createBlueprint,
  deleteBlueprint,
  fetchBlueprints,
  fetchSubjects,
  updateBlueprint
} from '../../services/api';
import { useAsyncResource } from '../../hooks/useAsyncResource';
import { getErrorMessage } from '../../utils/formatters';
import { useFeedback } from '../../components/common/useFeedback';
import { createBlueprintDraft } from './blueprintDefaults';
import { BlueprintKpiGrid } from './BlueprintKpiGrid';
import { BlueprintDistributionBar } from './BlueprintDistributionBar';
import { BlueprintMatrixTable } from './BlueprintMatrixTable';
import { BlueprintFormModal } from './BlueprintFormModal';

interface BlueprintsPageProps {
  onCreateExamClick?: (blueprint?: BlueprintItem) => void;
}

export const BlueprintsPage: React.FC<BlueprintsPageProps> = ({ onCreateExamClick }) => {
  const { toast, confirm } = useFeedback();
  const [selectedSubjectId, setSelectedSubjectId] = useState<number | null>(null);
  const [selectedBlueprintId, setSelectedBlueprintId] = useState<number | null>(null);
  const [copySuccess, setCopySuccess] = useState<boolean>(false);
  const copyTimeoutRef = useRef<number | null>(null);

  const [isModalOpen, setIsModalOpen] = useState<boolean>(false);
  const [modalMode, setModalMode] = useState<'create' | 'edit'>('create');
  const [editingBlueprint, setEditingBlueprint] = useState<Partial<BlueprintItem>>({});
  const [savingModal, setSavingModal] = useState<boolean>(false);
  const [modalError, setModalError] = useState<string>('');

  useEffect(() => {
    return () => {
      if (copyTimeoutRef.current !== null) {
        window.clearTimeout(copyTimeoutRef.current);
        copyTimeoutRef.current = null;
      }
    };
  }, []);

  const { data: subjects } = useAsyncResource<Array<{ id: number; code: string; name: string }>>(
    () => fetchSubjects(),
    [],
    {
      initialData: [],
      resetOnError: true
    }
  );

  const effectiveSubjectId = selectedSubjectId ?? subjects[0]?.id ?? 1;

  const {
    data: blueprints,
    loading,
    error: apiError,
    setData: setBlueprints
  } = useAsyncResource<BlueprintItem[]>(
    () => fetchBlueprints(effectiveSubjectId),
    [effectiveSubjectId],
    {
      enabled: Boolean(effectiveSubjectId),
      initialData: [],
      resetOnError: true,
      fallbackError: 'Không thể tải danh sách ma trận đề thi'
    }
  );

  const subjectBlueprints = blueprints.filter((b) => b.subjectId === effectiveSubjectId);
  const currentBlueprint: BlueprintItem | undefined =
    blueprints.find((b) => b.id === selectedBlueprintId) || subjectBlueprints[0] || blueprints[0];

  const handleCopyJson = () => {
    if (!currentBlueprint) return;
    void navigator.clipboard.writeText(JSON.stringify(currentBlueprint, null, 2));
    setCopySuccess(true);
    if (copyTimeoutRef.current !== null) {
      window.clearTimeout(copyTimeoutRef.current);
    }
    copyTimeoutRef.current = window.setTimeout(() => {
      copyTimeoutRef.current = null;
      setCopySuccess(false);
    }, 2000);
  };

  const handleOpenCreateModal = () => {
    setModalMode('create');
    setModalError('');
    const currentSub = subjects.find((s) => s.id === effectiveSubjectId);
    setEditingBlueprint(createBlueprintDraft(currentSub, effectiveSubjectId, currentBlueprint));
    setIsModalOpen(true);
  };

  const handleOpenEditModal = () => {
    if (!currentBlueprint) return;
    setModalMode('edit');
    setModalError('');
    setEditingBlueprint({
      ...currentBlueprint,
      cells: currentBlueprint.cells.map((cell) => ({ ...cell }))
    });
    setIsModalOpen(true);
  };

  const handleCellChange = (
    idx: number,
    field: keyof BlueprintCellItem,
    value: string | number
  ) => {
    setEditingBlueprint((prev) => {
      const cells = [...(prev.cells || [])];
      if (!cells[idx]) return prev;
      cells[idx] = { ...cells[idx], [field]: value };
      const totalQ = cells.reduce((sum, c) => sum + (Number(c.questionCount) || 0), 0);
      return { ...prev, cells, totalQuestions: totalQ };
    });
  };

  const handleSaveModal = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingBlueprint.code?.trim() || !editingBlueprint.name?.trim()) {
      setModalError('Vui lòng nhập đầy đủ Mã ma trận và Tên ma trận.');
      return;
    }
    setSavingModal(true);
    setModalError('');
    try {
      const cells = editingBlueprint.cells || [];
      const totalQ = cells.reduce((sum, c) => sum + (Number(c.questionCount) || 0), 0);
      const selectedSub = subjects.find((s) => s.id === editingBlueprint.subjectId);
      const payload: Partial<BlueprintItem> = {
        ...editingBlueprint,
        subjectCode: selectedSub?.code || editingBlueprint.subjectCode,
        subjectName: selectedSub?.name || editingBlueprint.subjectName,
        totalQuestions: totalQ,
        maxRawScore: Number(editingBlueprint.maxRawScore) || 150
      };

      if (modalMode === 'create') {
        const created = await createBlueprint(payload);
        setBlueprints((prev) => [...prev, created]);
        if (created.subjectId && created.subjectId !== effectiveSubjectId) {
          setSelectedSubjectId(created.subjectId);
        }
        setSelectedBlueprintId(created.id);
        toast('success', 'Đã tạo ma trận đề thi mới.');
      } else if (editingBlueprint.id) {
        const updated = await updateBlueprint(editingBlueprint.id, payload);
        setBlueprints((prev) => prev.map((b) => (b.id === updated.id ? updated : b)));
        setSelectedBlueprintId(updated.id);
        toast('success', 'Đã cập nhật ma trận đề thi.');
      }
      setIsModalOpen(false);
    } catch (err: unknown) {
      setModalError(getErrorMessage(err, 'Lỗi khi lưu ma trận đề thi'));
    } finally {
      setSavingModal(false);
    }
  };

  const handleDeleteBlueprint = async () => {
    if (!editingBlueprint.id) return;
    const ok = await confirm({
      title: 'Xác nhận xóa ma trận đề thi',
      message: `Bạn có chắc chắn muốn xóa ma trận "${editingBlueprint.name || editingBlueprint.code}"? Hành động này không thể hoàn tác.`,
      confirmText: 'Xóa ma trận',
      danger: true
    });
    if (!ok) return;

    setSavingModal(true);
    setModalError('');
    try {
      await deleteBlueprint(editingBlueprint.id);
      setBlueprints((prev) => {
        const remaining = prev.filter((b) => b.id !== editingBlueprint.id);
        setSelectedBlueprintId(remaining[0]?.id ?? null);
        return remaining;
      });
      setIsModalOpen(false);
      toast('success', 'Đã xóa ma trận đề thi.');
    } catch (err: unknown) {
      setModalError(getErrorMessage(err, 'Không thể xóa ma trận đề thi'));
    } finally {
      setSavingModal(false);
    }
  };

  const totalCellQuestions = (currentBlueprint?.cells || []).reduce(
    (sum, cell) => sum + (Number(cell.questionCount) || 0),
    0
  );
  const totalCellScore = totalCellQuestions * VSAT_SPEC.pointsPerQuestion;

  return (
    <div className="p-margin max-w-7xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-4 bg-surface-container-lowest p-6 rounded-2xl border border-outline-variant/30 shadow-sm">
        <div>
          <h1 className="font-headline-lg text-on-surface flex items-center gap-2">
            <span className="material-symbols-outlined text-primary text-[32px]">grid_view</span>
            Khung Ma trận Khảo thí V-SAT 2026
          </h1>
          <p className="text-body-md text-outline mt-1">
            Quy chuẩn cấu trúc 25 câu hỏi × Thang điểm 150 thô theo chương trình GDPT 2018 Bộ GD&ĐT.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={handleCopyJson}
            disabled={!currentBlueprint}
            className="flex items-center gap-1.5 px-3.5 py-2 bg-surface-container-high hover:bg-surface-container-highest text-on-surface rounded-xl font-label-md transition border border-outline-variant/20 disabled:opacity-50"
          >
            <span className="material-symbols-outlined text-[18px]">
              {copySuccess ? 'check' : 'content_copy'}
            </span>
            {copySuccess ? 'Đã sao chép' : 'Sao chép JSON'}
          </button>

          <button
            type="button"
            onClick={() => onCreateExamClick?.(currentBlueprint)}
            disabled={!currentBlueprint}
            className="flex items-center gap-2 px-4 py-2 bg-primary text-on-primary hover:bg-primary/90 rounded-xl font-label-md font-semibold transition shadow-sm disabled:opacity-50"
          >
            <span className="material-symbols-outlined text-[18px]">add_circle</span>
            Soạn đề mới theo ma trận này
          </button>

          <button
            type="button"
            onClick={handleOpenCreateModal}
            className="flex items-center gap-1.5 px-3.5 py-2 bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl font-label-md font-semibold transition shadow-sm"
          >
            <span className="material-symbols-outlined text-[18px]">add</span>
            Tạo ma trận mới
          </button>

          <button
            type="button"
            onClick={handleOpenEditModal}
            disabled={!currentBlueprint}
            className="flex items-center gap-1.5 px-3.5 py-2 bg-surface-container-high hover:bg-surface-container-highest text-on-surface rounded-xl font-label-md font-semibold transition border border-outline-variant/20 disabled:opacity-50"
          >
            <span className="material-symbols-outlined text-[18px]">edit</span>
            Chỉnh sửa ma trận
          </button>
        </div>
      </div>

      {apiError && (
        <div className="p-4 rounded-xl bg-red-50 border border-red-200 text-red-800 text-sm flex items-center gap-2">
          <span className="material-symbols-outlined text-red-600">error</span>
          <span>{apiError}</span>
        </div>
      )}

      <div className="flex items-center gap-2 overflow-x-auto pb-1">
        {subjects.map((sub) => (
          <button
            key={sub.id}
            type="button"
            onClick={() => {
              setSelectedSubjectId(sub.id);
              setSelectedBlueprintId(null);
            }}
            className={`px-4 py-2.5 rounded-xl font-label-md font-medium whitespace-nowrap transition-all border ${
              sub.id === effectiveSubjectId
                ? 'bg-primary text-on-primary border-primary shadow-sm'
                : 'bg-surface-container-lowest text-on-surface-variant hover:bg-surface-container-high border-outline-variant/30'
            }`}
          >
            {sub.name} ({sub.code})
          </button>
        ))}
      </div>

      {subjectBlueprints.length > 1 && (
        <div className="flex items-center gap-2 overflow-x-auto bg-surface-container-lowest p-3 rounded-xl border border-outline-variant/30">
          <span className="text-xs font-bold text-outline uppercase tracking-wider pl-1">
            Phiên bản ma trận:
          </span>
          {subjectBlueprints.map((bp) => (
            <button
              key={bp.id}
              type="button"
              onClick={() => setSelectedBlueprintId(bp.id)}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold border transition-all ${
                bp.id === currentBlueprint?.id
                  ? 'bg-primary/10 border-primary text-primary font-bold'
                  : 'bg-surface-container-lowest border-outline-variant/40 text-outline hover:bg-surface-container-high'
              }`}
            >
              {bp.name} ({bp.code})
            </button>
          ))}
        </div>
      )}

      {loading ? (
        <div className="p-12 text-center text-outline bg-surface-container-lowest rounded-2xl border border-outline-variant/30">
          <span className="material-symbols-outlined text-[36px] animate-spin text-primary">
            progress_activity
          </span>
          <div className="mt-2 text-body-md">Đang tải ma trận môn thi...</div>
        </div>
      ) : currentBlueprint ? (
        <div className="space-y-6">
          <BlueprintKpiGrid blueprint={currentBlueprint} />
          <BlueprintDistributionBar
            cells={currentBlueprint.cells}
            totalQuestions={totalCellQuestions}
            totalScore={totalCellScore}
          />
          <BlueprintMatrixTable
            blueprint={currentBlueprint}
            totalQuestions={totalCellQuestions}
            totalScore={totalCellScore}
          />
        </div>
      ) : (
        <div className="p-12 text-center text-outline bg-surface-container-lowest rounded-2xl border border-outline-variant/30">
          Chưa có ma trận cho môn học này.
        </div>
      )}

      <BlueprintFormModal
        isOpen={isModalOpen}
        mode={modalMode}
        blueprint={editingBlueprint}
        subjects={subjects}
        selectedSubjectId={effectiveSubjectId}
        saving={savingModal}
        error={modalError}
        onClose={() => setIsModalOpen(false)}
        onChange={setEditingBlueprint}
        onCellChange={handleCellChange}
        onSubmit={(e) => void handleSaveModal(e)}
        onDelete={() => void handleDeleteBlueprint()}
      />
    </div>
  );
};
