import React, { useCallback, useRef, useState } from 'react';
import type { PackageSummaryItem } from '../../types/commerce';
import type { ExamItem } from '../../types/exam';
import {
  createAdminPackage,
  fetchAdminPackageDetail,
  fetchAdminPackages,
  fetchExams,
  getStoredUser,
  setAdminPackageStatus,
  updateAdminPackage
} from '../../services/api';
import { isSuperAdminRole } from '../../utils/rbac';
import { getErrorMessage } from '../../utils/formatters';
import { useAsyncResource } from '../../hooks/useAsyncResource';
import { useFeedback } from '../../components/common/useFeedback';
import {
  buildPackageCreatePayload,
  buildPackageUpdatePayload,
  INITIAL_PACKAGE_FORM_VALUES,
  packageSummaryToFormValues,
  validatePackageForm,
  type PackageFormValues
} from './packagePayloadUtils';
import { PackagesTable } from './PackagesTable';
import { PackageFormModal } from './PackageFormModal';

interface PackagesCatalogData {
  packages: PackageSummaryItem[];
  exams: ExamItem[];
}

export const PackagesPage: React.FC = () => {
  const { toast } = useFeedback();
  const currentUser = getStoredUser();
  const canMutate = isSuperAdminRole(currentUser?.role);

  const [modalOpen, setModalOpen] = useState<boolean>(false);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [editingInitialPkg, setEditingInitialPkg] = useState<PackageSummaryItem | null>(null);
  const [saving, setSaving] = useState<boolean>(false);
  const [modalError, setModalError] = useState<string | null>(null);
  const [loadingDetail, setLoadingDetail] = useState<boolean>(false);
  const [detailError, setDetailError] = useState<string | null>(null);
  const detailReqSeqRef = useRef<number>(0);

  const [formValues, setFormValues] = useState<PackageFormValues>(INITIAL_PACKAGE_FORM_VALUES);

  const {
    data: catalog,
    loading,
    error,
    reload: loadData
  } = useAsyncResource<PackagesCatalogData>(
    async () => {
      const [pkgPage, examList] = await Promise.all([
        fetchAdminPackages(0, 50),
        fetchExams({ size: 100 }).catch(() => [] as ExamItem[])
      ]);
      return { packages: pkgPage.content, exams: examList };
    },
    [],
    {
      initialData: { packages: [], exams: [] },
      fallbackError: 'Không thể tải danh sách gói ôn thi.'
    }
  );

  const closeModal = useCallback(() => {
    detailReqSeqRef.current += 1;
    setModalOpen(false);
    setLoadingDetail(false);
    setDetailError(null);
  }, []);

  const loadPackageDetail = useCallback(
    async (pkgId: number) => {
      const reqSeq = ++detailReqSeqRef.current;
      setLoadingDetail(true);
      setDetailError(null);
      try {
        const detail = await fetchAdminPackageDetail(pkgId);
        if (detailReqSeqRef.current !== reqSeq) return;
        setFormValues((prev) => ({
          ...prev,
          selectedExamIds: detail.exams.map((ex) => ex.id)
        }));
      } catch (err: unknown) {
        if (detailReqSeqRef.current !== reqSeq) return;
        const message = getErrorMessage(err, 'Không thể tải danh sách đề trong gói.');
        setDetailError(message);
        toast('warning', message);
      } finally {
        if (detailReqSeqRef.current === reqSeq) {
          setLoadingDetail(false);
        }
      }
    },
    [toast]
  );

  const openCreateModal = () => {
    detailReqSeqRef.current += 1;
    setEditingId(null);
    setEditingInitialPkg(null);
    setFormValues({
      ...INITIAL_PACKAGE_FORM_VALUES,
      code: `PKG_VSAT_${String(Date.now()).slice(-4)}`
    });
    setLoadingDetail(false);
    setDetailError(null);
    setModalError(null);
    setModalOpen(true);
  };

  const openEditModal = (pkg: PackageSummaryItem) => {
    setEditingId(pkg.id);
    setEditingInitialPkg(pkg);
    setFormValues(packageSummaryToFormValues(pkg));
    setModalError(null);
    setModalOpen(true);
    void loadPackageDetail(pkg.id);
  };

  const handleFieldChange = <K extends keyof PackageFormValues>(
    field: K,
    value: PackageFormValues[K]
  ) => {
    setFormValues((prev) => ({ ...prev, [field]: value }));
  };

  const toggleExamSelection = (examId: number) => {
    setFormValues((prev) => ({
      ...prev,
      selectedExamIds: prev.selectedExamIds.includes(examId)
        ? prev.selectedExamIds.filter((id) => id !== examId)
        : [...prev.selectedExamIds, examId]
    }));
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (editingId && (loadingDetail || detailError)) {
      return;
    }
    setModalError(null);
    const validationError = validatePackageForm(formValues, Boolean(editingId));
    if (validationError) {
      setModalError(validationError);
      return;
    }

    setSaving(true);
    try {
      if (editingId) {
        const updatePayload = buildPackageUpdatePayload(formValues, editingInitialPkg);
        await updateAdminPackage(editingId, updatePayload);
        toast('success', 'Đã cập nhật gói ôn thi thành công.');
      } else {
        await createAdminPackage(buildPackageCreatePayload(formValues));
        toast('success', 'Đã tạo gói ôn thi mới thành công.');
      }
      closeModal();
      await loadData();
    } catch (err: unknown) {
      setModalError(getErrorMessage(err, 'Lưu gói ôn thi thất bại.'));
    } finally {
      setSaving(false);
    }
  };

  const handleToggleStatus = async (pkg: PackageSummaryItem) => {
    try {
      await setAdminPackageStatus(pkg.id, !pkg.isActive);
      toast(
        'success',
        !pkg.isActive ? `Đã kích hoạt gói "${pkg.name}".` : `Đã tạm ẩn gói "${pkg.name}".`
      );
      await loadData();
    } catch (err: unknown) {
      toast('error', getErrorMessage(err, 'Không thể đổi trạng thái gói.'));
    }
  };

  return (
    <div className="p-margin max-w-7xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 bg-surface-container-lowest p-6 rounded-2xl border border-outline-variant/30 shadow-sm">
        <div>
          <h1 className="font-headline-lg text-2xl font-black text-on-surface flex items-center gap-2">
            <span className="material-symbols-outlined text-primary text-[28px]">
              workspace_premium
            </span>
            <span>Quản lý Gói ôn thi &amp; Bảng giá</span>
          </h1>
          <p className="text-xs text-on-surface-variant mt-1">
            Thiết lập gói đề thi, hạn mức giải thích AI hàng ngày và danh sách đề thi đi kèm
          </p>
        </div>

        <div className="flex items-center gap-2 flex-wrap">
          <button
            type="button"
            onClick={() => void loadData()}
            disabled={loading}
            className="h-9 px-3.5 rounded-xl bg-surface-container hover:bg-surface-container-high text-on-surface text-xs font-bold flex items-center gap-1.5"
          >
            <span className={`material-symbols-outlined text-[16px] ${loading ? 'animate-spin' : ''}`}>
              refresh
            </span>
            <span>Làm mới</span>
          </button>
          {canMutate && (
            <button
              type="button"
              onClick={openCreateModal}
              className="h-9 px-4 rounded-xl bg-primary hover:bg-primary/90 text-on-primary text-xs font-bold flex items-center gap-1.5 shadow-sm"
            >
              <span className="material-symbols-outlined text-[18px]">add_circle</span>
              <span>Tạo gói mới</span>
            </button>
          )}
        </div>
      </div>

      {!canMutate && (
        <div className="p-3.5 rounded-xl bg-amber-50 border border-amber-200 text-amber-900 text-xs flex items-center gap-2">
          <span className="material-symbols-outlined text-amber-700 text-[18px]">info</span>
          <span>
            Bạn đang xem ở chế độ chỉ đọc (Quản trị học thuật). Chỉ Quản trị cấp cao có quyền tạo,
            sửa hoặc bật/tắt gói ôn thi.
          </span>
        </div>
      )}

      {error && (
        <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 text-xs font-semibold flex items-center justify-between gap-3">
          <span>{error}</span>
          <button
            type="button"
            onClick={() => void loadData()}
            className="px-3 py-1 rounded-lg bg-rose-600 text-white font-bold"
          >
            Thử lại
          </button>
        </div>
      )}

      <PackagesTable
        packages={catalog.packages}
        loading={loading}
        canMutate={canMutate}
        onEdit={openEditModal}
        onToggleStatus={(pkg) => void handleToggleStatus(pkg)}
      />

      <PackageFormModal
        isOpen={modalOpen}
        editingId={editingId}
        values={formValues}
        exams={catalog.exams}
        saving={saving}
        modalError={modalError}
        loadingDetail={loadingDetail}
        detailError={detailError}
        onClose={closeModal}
        onChange={handleFieldChange}
        onToggleExam={toggleExamSelection}
        onRetryDetail={() => {
          if (editingId) {
            void loadPackageDetail(editingId);
          }
        }}
        onSubmit={(e) => void handleSave(e)}
      />
    </div>
  );
};
