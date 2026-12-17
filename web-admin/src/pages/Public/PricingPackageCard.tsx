import React from 'react';
import type { PackageDetailItem, PackageSummaryItem } from '../../types/commerce';
import { getSubjectNameById } from '../../services/api';
import {
  computeDiscountPercent,
  formatPackageTypeVi,
  formatVnd,
  formatVndStrict
} from '../../utils/cbt';
import { ShoppingCartIcon } from '../../components/common/BrandIcons';

export interface PricingPackageCardProps {
  pkg: PackageSummaryItem;
  detail?: PackageDetailItem;
  isLoadingDetail: boolean;
  isAuthenticated: boolean;
  onToggleExams: (pkgId: number) => void;
  onBuy: (pkg: PackageSummaryItem) => void;
}

export const PricingPackageCard: React.FC<PricingPackageCardProps> = ({
  pkg,
  detail,
  isLoadingDetail,
  isAuthenticated,
  onToggleExams,
  onBuy
}) => {
  const discountPct = computeDiscountPercent(pkg.price, pkg.originalPrice);
  const isHighlighted = pkg.packageType === 'COMBO_PACK' || pkg.packageType === 'SUBSCRIPTION';

  return (
    <div
      className={`rounded-2xl bg-surface-container-lowest border p-6 flex flex-col justify-between gap-5 shadow-sm transition-all hover:shadow-md ${
        isHighlighted ? 'border-primary ring-1 ring-primary/30' : 'border-outline-variant/40'
      }`}
    >
      <div className="space-y-4">
        <div className="flex items-center justify-between gap-2">
          <span className="px-2.5 py-0.5 rounded-full text-[11px] font-bold bg-primary/10 text-primary">
            {formatPackageTypeVi(pkg.packageType)}
          </span>
          {discountPct > 0 && (
            <span className="px-2.5 py-0.5 rounded-full text-[11px] font-bold bg-rose-100 text-rose-700">
              Tiết kiệm {discountPct}%
            </span>
          )}
        </div>

        <div>
          <h2 className="text-lg font-black text-on-surface leading-snug">{pkg.name}</h2>
          <p className="text-xs text-on-surface-variant mt-1 leading-relaxed">
            {pkg.description ||
              'Trọn bộ đề thi thử V-SAT 2026 chuẩn cấu trúc kèm giải thích chi tiết và chấm điểm tự động.'}
          </p>
        </div>

        <div className="p-4 rounded-xl bg-surface-container-low border border-outline-variant/20 space-y-1">
          <div className="flex items-baseline gap-2 flex-wrap">
            <span className="text-2xl font-black text-primary font-mono tabular-nums">
              {formatVnd(pkg.price)}
            </span>
            {pkg.originalPrice && pkg.originalPrice > pkg.price && (
              <span className="text-xs font-mono tabular-nums text-outline line-through">
                {formatVndStrict(pkg.originalPrice)}
              </span>
            )}
          </div>
          <div className="text-[11px] text-outline">
            {pkg.durationDays
              ? `Hiệu lực ${pkg.durationDays} ngày kể từ khi kích hoạt`
              : 'Quyền truy cập trọn đời'}
          </div>
        </div>

        <ul className="space-y-2 text-xs text-on-surface">
          <li className="flex items-center gap-2">
            <span className="material-symbols-outlined text-emerald-600 text-[18px]">
              check_circle
            </span>
            <span>
              Bao gồm <strong>{pkg.examCount} đề thi</strong> chuẩn V-SAT 2026
            </span>
          </li>
          {pkg.subjectId && (
            <li className="flex items-center gap-2">
              <span className="material-symbols-outlined text-emerald-600 text-[18px]">
                menu_book
              </span>
              <span>Chuyên sâu môn {getSubjectNameById(pkg.subjectId)}</span>
            </li>
          )}
          {pkg.aiDailyQuota && (
            <li className="flex items-center gap-2">
              <span
                className="material-symbols-outlined text-emerald-600 text-[18px]"
                aria-hidden="true"
              >
                auto_stories
              </span>
              <span>
                Trợ lý AI giải thích: <strong>{pkg.aiDailyQuota} lượt/ngày</strong>
              </span>
            </li>
          )}
          <li className="flex items-center gap-2">
            <span className="material-symbols-outlined text-emerald-600 text-[18px]">
              qr_code_2
            </span>
            <span>Kích hoạt tự động 24/7 qua VietQR</span>
          </li>
        </ul>

        <div>
          <button
            type="button"
            onClick={() => onToggleExams(pkg.id)}
            className="text-xs font-bold text-primary hover:underline flex items-center gap-1"
          >
            <span>
              {isLoadingDetail
                ? 'Đang tải danh sách đề...'
                : detail
                  ? 'Ẩn danh sách đề thi trong gói'
                  : 'Xem danh sách đề thi bao gồm'}
            </span>
            <span className="material-symbols-outlined text-[16px]">
              {detail ? 'expand_less' : 'expand_more'}
            </span>
          </button>

          {detail && (
            <div className="mt-2 p-3 rounded-xl bg-surface-container-low border border-outline-variant/30 space-y-1.5 max-h-44 overflow-y-auto">
              {detail.exams.length === 0 ? (
                <p className="text-[11px] text-outline">Chưa có đề thi nào được gán vào gói này.</p>
              ) : (
                detail.exams.map((ex) => (
                  <div key={ex.id} className="text-[11px] flex items-center justify-between gap-2">
                    <span className="truncate font-medium text-on-surface">{ex.title}</span>
                    <span className="font-mono text-[10px] text-outline flex-shrink-0">
                      {ex.examCode}
                    </span>
                  </div>
                ))
              )}
            </div>
          )}
        </div>
      </div>

      <button
        type="button"
        onClick={() => onBuy(pkg)}
        className={`w-full py-3 rounded-xl text-xs font-bold transition-all flex items-center justify-center gap-1.5 shadow-sm ${
          isHighlighted
            ? 'bg-primary text-on-primary hover:bg-primary/90'
            : 'bg-primary-container text-on-primary hover:bg-primary'
        }`}
      >
        <ShoppingCartIcon className="w-4 h-4 shrink-0" />
        <span>{isAuthenticated ? 'Mua gói qua VietQR' : 'Đăng nhập để mua gói'}</span>
      </button>
    </div>
  );
};
