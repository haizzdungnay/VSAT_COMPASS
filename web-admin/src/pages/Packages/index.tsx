import React, { useCallback, useEffect, useRef, useState } from 'react';
import type {
  AdminPackagePayload,
  AdminPackageUpdateRequest,
  PackageSummaryItem,
  PackageType
} from '../../types/commerce';
import type { ExamItem } from '../../types/exam';
import {
  createAdminPackage,
  fetchAdminPackageDetail,
  fetchAdminPackages,
  fetchExams,
  getStoredUser,
  getSubjectNameById,
  setAdminPackageStatus,
  SUBJECTS,
  updateAdminPackage
} from '../../services/api';
import {
  computeDiscountPercent,
  formatPackageTypeVi,
  formatVnd,
  formatVndStrict
} from '../../utils/cbt';
import { isSuperAdminRole } from '../../utils/rbac';
import { useFeedback } from '../../components/common/useFeedback';

const PACKAGE_TYPES: PackageType[] = ['SINGLE_EXAM', 'SUBJECT_PACK', 'COMBO_PACK', 'SUBSCRIPTION'];

export const PackagesPage: React.FC = () => {
  const { toast } = useFeedback();
  const currentUser = getStoredUser();
  const canMutate = isSuperAdminRole(currentUser?.role);

  const [packages, setPackages] = useState<PackageSummaryItem[]>([]);
  const [exams, setExams] = useState<ExamItem[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);

  // Modal state
  const [modalOpen, setModalOpen] = useState<boolean>(false);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [editingInitialPkg, setEditingInitialPkg] = useState<PackageSummaryItem | null>(null);
  const [saving, setSaving] = useState<boolean>(false);
  const [modalError, setModalError] = useState<string | null>(null);
  const [loadingDetail, setLoadingDetail] = useState<boolean>(false);
  const [detailError, setDetailError] = useState<string | null>(null);
  const detailReqSeqRef = useRef<number>(0);

  // Form fields
  const [code, setCode] = useState('');
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [packageType, setPackageType] = useState<PackageType>('COMBO_PACK');
  const [subjectId, setSubjectId] = useState<string>('');
  const [price, setPrice] = useState<string>('99000');
  const [originalPrice, setOriginalPrice] = useState<string>('149000');
  const [durationDays, setDurationDays] = useState<string>('90');
  const [aiDailyQuota, setAiDailyQuota] = useState<string>('20');
  const [isActive, setIsActive] = useState<boolean>(true);
  const [selectedExamIds, setSelectedExamIds] = useState<number[]>([]);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [pkgPage, examList] = await Promise.all([
        fetchAdminPackages(0, 50),
        fetchExams({ size: 100 }).catch(() => [])
      ]);
      setPackages(pkgPage.content);
      setExams(examList);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Không thể tải danh sách gói ôn thi.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let cancelled = false;
    Promise.all([
      fetchAdminPackages(0, 50),
      fetchExams({ size: 100 }).catch(() => [])
    ])
      .then(([pkgPage, examList]) => {
        if (cancelled) return;
        setPackages(pkgPage.content);
        setExams(examList);
        setError(null);
      })
      .catch((err: unknown) => {
        if (cancelled) return;
        setError(err instanceof Error ? err.message : 'Không thể tải danh sách gói ôn thi.');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const closeModal = useCallback(() => {
    detailReqSeqRef.current += 1;
    setModalOpen(false);
    setLoadingDetail(false);
    setDetailError(null);
  }, []);

  const loadPackageDetail = useCallback(async (pkgId: number) => {
    const reqSeq = ++detailReqSeqRef.current;
    setLoadingDetail(true);
    setDetailError(null);
    try {
      const detail = await fetchAdminPackageDetail(pkgId);
      if (detailReqSeqRef.current !== reqSeq) return;
      setSelectedExamIds(detail.exams.map((ex) => ex.id));
    } catch (err: unknown) {
      if (detailReqSeqRef.current !== reqSeq) return;
      const message = err instanceof Error ? err.message : 'Không thể tải danh sách đề trong gói.';
      setDetailError(message);
      toast('warning', message);
    } finally {
      if (detailReqSeqRef.current === reqSeq) {
        setLoadingDetail(false);
      }
    }
  }, [toast]);

  useEffect(() => {
    if (!modalOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !saving) {
        closeModal();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [modalOpen, saving, closeModal]);

  const openCreateModal = () => {
    detailReqSeqRef.current += 1;
    setEditingId(null);
    setEditingInitialPkg(null);
    setCode(`PKG_VSAT_${String(Date.now()).slice(-4)}`);
    setName('');
    setDescription('');
    setPackageType('COMBO_PACK');
    setSubjectId('');
    setPrice('99000');
    setOriginalPrice('149000');
    setDurationDays('90');
    setAiDailyQuota('20');
    setIsActive(true);
    setSelectedExamIds([]);
    setLoadingDetail(false);
    setDetailError(null);
    setModalError(null);
    setModalOpen(true);
  };

  const openEditModal = (pkg: PackageSummaryItem) => {
    setEditingId(pkg.id);
    setEditingInitialPkg(pkg);
    setCode(pkg.code);
    setName(pkg.name);
    setDescription(pkg.description || '');
    setPackageType(pkg.packageType);
    setSubjectId(pkg.subjectId ? String(pkg.subjectId) : '');
    setPrice(String(pkg.price ?? 0));
    setOriginalPrice(pkg.originalPrice !== null && pkg.originalPrice !== undefined ? String(pkg.originalPrice) : '');
    setDurationDays(pkg.durationDays ? String(pkg.durationDays) : '');
    setAiDailyQuota(pkg.aiDailyQuota ? String(pkg.aiDailyQuota) : '');
    setIsActive(Boolean(pkg.isActive));
    setSelectedExamIds([]);
    setModalError(null);
    setModalOpen(true);
    void loadPackageDetail(pkg.id);
  };

  const toggleExamSelection = (examId: number) => {
    setSelectedExamIds((prev) =>
      prev.includes(examId) ? prev.filter((id) => id !== examId) : [...prev, examId]
    );
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (editingId && (loadingDetail || detailError)) {
      return;
    }
    setModalError(null);
    const trimmedCode = code.trim().toUpperCase();
    if (!editingId && !/^[A-Z][A-Z0-9_]{2,49}$/.test(trimmedCode)) {
      setModalError('Mã gói phải bắt đầu bằng chữ in hoa, dài 3–50 ký tự (chỉ gồm A-Z, 0-9, _).');
      return;
    }
    if (!name.trim()) {
      setModalError('Tên gói không được để trống.');
      return;
    }

    const basePayload: AdminPackagePayload = {
      code: editingId ? undefined : trimmedCode,
      name: name.trim(),
      description: description.trim() || undefined,
      packageType,
      subjectId: subjectId ? Number(subjectId) : null,
      price: Math.max(0, Number(price) || 0),
      originalPrice: originalPrice.trim() ? Math.max(0, Number(originalPrice)) : null,
      durationDays: durationDays.trim() ? Math.max(1, Number(durationDays)) : null,
      aiDailyQuota: aiDailyQuota.trim() ? Math.max(1, Number(aiDailyQuota)) : null,
      isActive,
      examIds: selectedExamIds
    };

    setSaving(true);
    try {
      if (editingId) {
        const updatePayload: AdminPackageUpdateRequest = {
          ...basePayload,
          clearOriginalPrice:
            editingInitialPkg?.originalPrice !== null &&
            editingInitialPkg?.originalPrice !== undefined &&
            !originalPrice.trim()
              ? true
              : undefined,
          clearDurationDays:
            editingInitialPkg?.durationDays !== null &&
            editingInitialPkg?.durationDays !== undefined &&
            !durationDays.trim()
              ? true
              : undefined,
          clearAiDailyQuota:
            editingInitialPkg?.aiDailyQuota !== null &&
            editingInitialPkg?.aiDailyQuota !== undefined &&
            !aiDailyQuota.trim()
              ? true
              : undefined,
          clearSubjectId:
            editingInitialPkg?.subjectId !== null &&
            editingInitialPkg?.subjectId !== undefined &&
            !subjectId
              ? true
              : undefined
        };
        await updateAdminPackage(editingId, updatePayload);
        toast('success', 'Đã cập nhật gói ôn thi thành công.');
      } else {
        await createAdminPackage(basePayload);
        toast('success', 'Đã tạo gói ôn thi mới thành công.');
      }
      closeModal();
      await loadData();
    } catch (err: unknown) {
      setModalError(err instanceof Error ? err.message : 'Lưu gói ôn thi thất bại.');
    } finally {
      setSaving(false);
    }
  };

  const handleToggleStatus = async (pkg: PackageSummaryItem) => {
    try {
      await setAdminPackageStatus(pkg.id, !pkg.isActive);
      toast('success', !pkg.isActive ? `Đã kích hoạt gói "${pkg.name}".` : `Đã tạm ẩn gói "${pkg.name}".`);
      await loadData();
    } catch (err: unknown) {
      toast('error', err instanceof Error ? err.message : 'Không thể đổi trạng thái gói.');
    }
  };

  return (
    <div className="p-margin max-w-7xl mx-auto space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 bg-surface-container-lowest p-6 rounded-2xl border border-outline-variant/30 shadow-sm">
        <div>
          <h1 className="font-headline-lg text-2xl font-black text-on-surface flex items-center gap-2">
            <span className="material-symbols-outlined text-primary text-[28px]">workspace_premium</span>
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
            <span className={`material-symbols-outlined text-[16px] ${loading ? 'animate-spin' : ''}`}>refresh</span>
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
          <span>Bạn đang xem ở chế độ chỉ đọc (Quản trị học thuật). Chỉ Quản trị cấp cao có quyền tạo, sửa hoặc bật/tắt gói ôn thi.</span>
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

      {/* Packages Table */}
      <div className="rounded-2xl bg-surface-container-lowest border border-outline-variant/30 overflow-hidden shadow-sm">
        {loading ? (
          <div className="p-12 text-center text-outline text-sm">Đang tải danh sách gói ôn thi...</div>
        ) : packages.length === 0 ? (
          <div className="p-12 text-center text-outline text-sm">
            Chưa có gói ôn thi nào. Nhấn &ldquo;Tạo gói mới&rdquo; để bắt đầu bán gói trên trang Bảng giá.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs border-collapse">
              <thead>
                <tr className="border-b border-outline-variant/20 bg-surface-container-low text-[11px] font-bold text-outline uppercase">
                  <th className="p-3.5">Mã &amp; Tên gói</th>
                  <th className="p-3.5">Loại gói / Môn</th>
                  <th className="p-3.5">Giá bán</th>
                  <th className="p-3.5 text-center">Số đề</th>
                  <th className="p-3.5 text-center">Hiệu lực / AI</th>
                  <th className="p-3.5">Trạng thái</th>
                  {canMutate && <th className="p-3.5 text-right">Thao tác</th>}
                </tr>
              </thead>
              <tbody className="divide-y divide-outline-variant/15">
                {packages.map((pkg) => {
                  const discount = computeDiscountPercent(pkg.price, pkg.originalPrice);
                  return (
                    <tr key={pkg.id} className="hover:bg-surface-container-low/40">
                      <td className="p-3.5 max-w-xs">
                        <div className="font-mono text-[11px] font-bold text-primary">{pkg.code}</div>
                        <div className="font-bold text-on-surface mt-0.5">{pkg.name}</div>
                        {pkg.description && (
                          <div className="text-[11px] text-outline line-clamp-1 mt-0.5">{pkg.description}</div>
                        )}
                      </td>
                      <td className="p-3.5 whitespace-nowrap">
                        <span className="px-2 py-0.5 rounded bg-secondary-fixed text-on-secondary-fixed-variant font-bold text-[11px]">
                          {formatPackageTypeVi(pkg.packageType)}
                        </span>
                        {pkg.subjectId && (
                          <div className="text-[11px] text-outline mt-1">{getSubjectNameById(pkg.subjectId)}</div>
                        )}
                      </td>
                      <td className="p-3.5 whitespace-nowrap">
                        <div className="font-mono font-bold text-primary">{formatVnd(pkg.price)}</div>
                        {pkg.originalPrice && pkg.originalPrice > pkg.price && (
                          <div className="text-[11px] text-outline flex items-center gap-1">
                            <span className="line-through">{formatVndStrict(pkg.originalPrice)}</span>
                            <span className="text-rose-600 font-bold">-{discount}%</span>
                          </div>
                        )}
                      </td>
                      <td className="p-3.5 text-center font-mono font-bold text-on-surface">
                        {pkg.examCount} đề
                      </td>
                      <td className="p-3.5 text-center text-[11px] text-on-surface-variant whitespace-nowrap">
                        <div>{pkg.durationDays ? `${pkg.durationDays} ngày` : 'Trọn đời'}</div>
                        <div>AI: {pkg.aiDailyQuota ? `${pkg.aiDailyQuota}/ngày` : 'Mặc định'}</div>
                      </td>
                      <td className="p-3.5 whitespace-nowrap">
                        <span
                          className={`inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full text-[11px] font-bold ${
                            pkg.isActive
                              ? 'bg-emerald-100 text-emerald-800'
                              : 'bg-slate-100 text-slate-600'
                          }`}
                        >
                          <span className={`w-1.5 h-1.5 rounded-full ${pkg.isActive ? 'bg-emerald-600' : 'bg-slate-400'}`} />
                          {pkg.isActive ? 'Đang mở bán' : 'Đang ẩn'}
                        </span>
                      </td>
                      {canMutate && (
                        <td className="p-3.5 text-right whitespace-nowrap">
                          <div className="inline-flex items-center gap-1.5">
                            <button
                              type="button"
                              onClick={() => openEditModal(pkg)}
                              className="px-2.5 py-1 rounded-lg bg-primary/10 hover:bg-primary/20 text-primary font-bold text-[11px]"
                            >
                              Chỉnh sửa
                            </button>
                            <button
                              type="button"
                              onClick={() => void handleToggleStatus(pkg)}
                              className={`px-2.5 py-1 rounded-lg font-bold text-[11px] border ${
                                pkg.isActive
                                  ? 'border-amber-300 bg-amber-50 text-amber-800 hover:bg-amber-100'
                                  : 'border-emerald-300 bg-emerald-50 text-emerald-800 hover:bg-emerald-100'
                              }`}
                            >
                              {pkg.isActive ? 'Tạm ẩn' : 'Mở bán'}
                            </button>
                          </div>
                        </td>
                      )}
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Create / Edit Package Modal */}
      {modalOpen && (
        <div
          className="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4 overflow-y-auto"
          onClick={(e) => {
            if (e.target === e.currentTarget && !saving) closeModal();
          }}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="package-modal-title"
            className="bg-surface-container-lowest w-full max-w-2xl rounded-2xl border border-outline-variant/40 shadow-2xl overflow-hidden max-h-[90vh] flex flex-col"
          >
            <div className="p-5 border-b border-outline-variant/20 flex items-center justify-between bg-surface-container-low/50">
              <h2 id="package-modal-title" className="font-headline-sm font-bold text-base text-on-surface">
                {editingId ? 'Chỉnh sửa gói ôn thi' : 'Tạo gói ôn thi mới'}
              </h2>
              <button
                type="button"
                onClick={closeModal}
                aria-label="Đóng cửa sổ gói ôn thi"
                className="text-outline hover:text-on-surface"
              >
                <span className="material-symbols-outlined">close</span>
              </button>
            </div>

            <form onSubmit={handleSave} className="p-5 overflow-y-auto space-y-4 text-xs">
              {modalError && (
                <div className="p-3 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 font-semibold">
                  {modalError}
                </div>
              )}

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div className="space-y-1">
                  <label className="font-bold text-on-surface">Mã gói (Code) *</label>
                  <input
                    type="text"
                    value={code}
                    onChange={(e) => setCode(e.target.value.toUpperCase())}
                    disabled={Boolean(editingId)}
                    required
                    placeholder="PKG_TOAN_2026"
                    className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low font-mono disabled:opacity-60"
                  />
                </div>
                <div className="space-y-1">
                  <label className="font-bold text-on-surface">Loại gói *</label>
                  <select
                    value={packageType}
                    onChange={(e) => setPackageType(e.target.value as PackageType)}
                    className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low"
                  >
                    {PACKAGE_TYPES.map((t) => (
                      <option key={t} value={t}>
                        {formatPackageTypeVi(t)} ({t})
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              <div className="space-y-1">
                <label className="font-bold text-on-surface">Tên hiển thị gói *</label>
                <input
                  type="text"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  required
                  placeholder="VD: Gói Combo Toán - Lý - Anh V-SAT 2026"
                  className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low"
                />
              </div>

              <div className="space-y-1">
                <label className="font-bold text-on-surface">Mô tả gói</label>
                <textarea
                  rows={2}
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  placeholder="Quyền lợi nổi bật của gói..."
                  className="w-full p-2.5 rounded-lg border border-outline-variant/50 bg-surface-container-low"
                />
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                <div className="space-y-1">
                  <label htmlFor="package-price-input" className="font-bold text-on-surface">Giá bán (VNĐ) *</label>
                  <input
                    id="package-price-input"
                    type="number"
                    min={0}
                    step={1000}
                    value={price}
                    onChange={(e) => setPrice(e.target.value)}
                    required
                    className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low font-mono"
                  />
                </div>
                <div className="space-y-1">
                  <label htmlFor="package-original-price-input" className="font-bold text-on-surface">Giá gốc gạch ngang (VNĐ)</label>
                  <input
                    id="package-original-price-input"
                    type="number"
                    min={0}
                    step={1000}
                    value={originalPrice}
                    onChange={(e) => setOriginalPrice(e.target.value)}
                    className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low font-mono"
                  />
                </div>
                <div className="space-y-1">
                  <label htmlFor="package-subject-select" className="font-bold text-on-surface">Môn học (tùy chọn)</label>
                  <select
                    id="package-subject-select"
                    value={subjectId}
                    onChange={(e) => setSubjectId(e.target.value)}
                    className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low"
                  >
                    <option value="">Đa môn / Toàn hệ thống</option>
                    {SUBJECTS.map((s) => (
                      <option key={s.id} value={s.id}>{s.name}</option>
                    ))}
                  </select>
                </div>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 items-center">
                <div className="space-y-1">
                  <label className="font-bold text-on-surface">Thời hạn (ngày)</label>
                  <input
                    type="number"
                    min={1}
                    value={durationDays}
                    onChange={(e) => setDurationDays(e.target.value)}
                    placeholder="Bỏ trống = trọn đời"
                    className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low font-mono"
                  />
                </div>
                <div className="space-y-1">
                  <label className="font-bold text-on-surface">Quota AI / ngày</label>
                  <input
                    type="number"
                    min={1}
                    value={aiDailyQuota}
                    onChange={(e) => setAiDailyQuota(e.target.value)}
                    placeholder="VD: 20"
                    className="w-full h-9 px-3 rounded-lg border border-outline-variant/50 bg-surface-container-low font-mono"
                  />
                </div>
                <label className="flex items-center gap-2 pt-4 cursor-pointer font-semibold text-on-surface">
                  <input
                    type="checkbox"
                    checked={isActive}
                    onChange={(e) => setIsActive(e.target.checked)}
                    className="rounded text-primary"
                  />
                  <span>Mở bán công khai ngay</span>
                </label>
              </div>

              {/* Included Exams multi-select */}
              <div className="space-y-2 pt-2 border-t border-outline-variant/20">
                <div className="flex items-center justify-between">
                  <label className="font-bold text-on-surface">
                    Đề thi bao gồm trong gói ({loadingDetail ? 'đang tải...' : `${selectedExamIds.length} đã chọn`})
                  </label>
                </div>
                {loadingDetail ? (
                  <div className="p-4 rounded-xl border border-outline-variant/30 bg-surface-container-low/40 text-center text-outline flex items-center justify-center gap-2">
                    <span className="material-symbols-outlined text-[18px] animate-spin text-primary">progress_activity</span>
                    <span>Đang tải danh sách đề thi trong gói...</span>
                  </div>
                ) : detailError ? (
                  <div
                    role="alert"
                    className="p-3.5 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 font-semibold flex items-center justify-between gap-3"
                  >
                    <div className="flex items-center gap-2">
                      <span className="material-symbols-outlined text-[18px] text-rose-600">error</span>
                      <span>{detailError}</span>
                    </div>
                    {editingId && (
                      <button
                        type="button"
                        onClick={() => void loadPackageDetail(editingId)}
                        className="px-3 py-1 rounded-lg bg-rose-600 hover:bg-rose-700 text-white font-bold shrink-0"
                      >
                        Thử lại
                      </button>
                    )}
                  </div>
                ) : (
                  <div className="max-h-48 overflow-y-auto rounded-xl border border-outline-variant/30 divide-y divide-outline-variant/15 bg-surface-container-low/40">
                    {exams.length === 0 ? (
                      <div className="p-4 text-center text-outline">Chưa có đề thi nào để gán.</div>
                    ) : (
                      exams.map((ex) => {
                        const checked = selectedExamIds.includes(ex.id);
                        return (
                          <label
                            key={ex.id}
                            className="p-2.5 flex items-center justify-between gap-2 cursor-pointer hover:bg-surface-container"
                          >
                            <div className="flex items-center gap-2 min-w-0">
                              <input
                                type="checkbox"
                                checked={checked}
                                onChange={() => toggleExamSelection(ex.id)}
                                className="rounded text-primary flex-shrink-0"
                              />
                              <span className="font-medium text-on-surface truncate">{ex.title}</span>
                            </div>
                            <span className="font-mono text-[10px] text-outline flex-shrink-0">
                              {ex.examCode}
                            </span>
                          </label>
                        );
                      })
                    )}
                  </div>
                )}
              </div>

              <div className="flex justify-end gap-2 pt-3 border-t border-outline-variant/20">
                <button
                  type="button"
                  onClick={closeModal}
                  className="px-4 py-2 rounded-xl border border-outline-variant/40 text-outline font-bold hover:bg-surface-container"
                >
                  Hủy
                </button>
                <button
                  type="submit"
                  disabled={saving || loadingDetail || Boolean(detailError)}
                  className="px-5 py-2 rounded-xl bg-primary text-on-primary font-bold hover:bg-primary/90 disabled:opacity-50"
                >
                  {saving ? 'Đang lưu...' : loadingDetail ? 'Đang tải đề...' : editingId ? 'Lưu thay đổi' : 'Tạo gói ôn thi'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
