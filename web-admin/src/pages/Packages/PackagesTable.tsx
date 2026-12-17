import React from 'react';
import type { PackageSummaryItem } from '../../types/commerce';
import { getSubjectNameById } from '../../services/api';
import {
  computeDiscountPercent,
  formatPackageTypeVi,
  formatVnd,
  formatVndStrict
} from '../../utils/cbt';

export interface PackagesTableProps {
  packages: PackageSummaryItem[];
  loading: boolean;
  canMutate: boolean;
  onEdit: (pkg: PackageSummaryItem) => void;
  onToggleStatus: (pkg: PackageSummaryItem) => void;
}

export const PackagesTable: React.FC<PackagesTableProps> = ({
  packages,
  loading,
  canMutate,
  onEdit,
  onToggleStatus
}) => {
  return (
    <div className="rounded-2xl bg-surface-container-lowest border border-outline-variant/30 overflow-hidden shadow-sm">
      {loading ? (
        <div className="p-12 text-center text-outline text-sm">Đang tải danh sách gói ôn thi...</div>
      ) : packages.length === 0 ? (
        <div className="p-12 text-center text-outline text-sm">
          Chưa có gói ôn thi nào. Nhấn &ldquo;Tạo gói mới&rdquo; để bắt đầu bán gói trên trang Bảng
          giá.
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
                        <div className="text-[11px] text-outline line-clamp-1 mt-0.5">
                          {pkg.description}
                        </div>
                      )}
                    </td>
                    <td className="p-3.5 whitespace-nowrap">
                      <span className="px-2 py-0.5 rounded bg-secondary-fixed text-on-secondary-fixed-variant font-bold text-[11px]">
                        {formatPackageTypeVi(pkg.packageType)}
                      </span>
                      {pkg.subjectId && (
                        <div className="text-[11px] text-outline mt-1">
                          {getSubjectNameById(pkg.subjectId)}
                        </div>
                      )}
                    </td>
                    <td className="p-3.5 whitespace-nowrap">
                      <div className="font-mono font-bold text-primary">{formatVnd(pkg.price)}</div>
                      {pkg.originalPrice && pkg.originalPrice > pkg.price && (
                        <div className="text-[11px] text-outline flex items-center gap-1">
                          <span className="line-through">
                            {formatVndStrict(pkg.originalPrice)}
                          </span>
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
                        <span
                          className={`w-1.5 h-1.5 rounded-full ${
                            pkg.isActive ? 'bg-emerald-600' : 'bg-slate-400'
                          }`}
                        />
                        {pkg.isActive ? 'Đang mở bán' : 'Đang ẩn'}
                      </span>
                    </td>
                    {canMutate && (
                      <td className="p-3.5 text-right whitespace-nowrap">
                        <div className="inline-flex items-center gap-1.5">
                          <button
                            type="button"
                            onClick={() => onEdit(pkg)}
                            className="px-2.5 py-1 rounded-lg bg-primary/10 hover:bg-primary/20 text-primary font-bold text-[11px]"
                          >
                            Chỉnh sửa
                          </button>
                          <button
                            type="button"
                            onClick={() => onToggleStatus(pkg)}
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
  );
};
