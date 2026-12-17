import React, { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import type { PackageDetailItem, PackageSummaryItem } from '../../types/commerce';
import {
  fetchMyEntitlements,
  fetchPublicPackageDetail,
  fetchPublicPackages,
  formatFriendlyNetworkError,
  getSubjectNameById
} from '../../services/api';
import {
  computeDiscountPercent,
  formatPackageTypeVi,
  formatVnd,
  formatVndStrict
} from '../../utils/cbt';
import { VietQrCheckoutModal, type VietQrCheckoutTarget } from '../StudentCBT/VietQrCheckoutModal';
import { useFeedback } from '../../components/common/useFeedback';
import {
  AlertCircleIcon,
  AwardIcon,
  CompassLogoIcon,
  ShoppingCartIcon,
  SpinnerIcon
} from '../../components/common/BrandIcons';

interface PricingPageProps {
  isAuthenticated?: boolean;
  userRole?: string;
}

export const PricingPage: React.FC<PricingPageProps> = ({
  isAuthenticated = false,
  userRole
}) => {
  const navigate = useNavigate();
  const location = useLocation();
  const { toast } = useFeedback();

  const [packages, setPackages] = useState<PackageSummaryItem[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);
  const [expandedDetail, setExpandedDetail] = useState<Record<number, PackageDetailItem>>({});
  const [loadingDetailId, setLoadingDetailId] = useState<number | null>(null);
  const [checkoutTarget, setCheckoutTarget] = useState<VietQrCheckoutTarget | null>(null);

  const loadPackages = async () => {
    setLoading(true);
    setError(null);
    try {
      const list = await fetchPublicPackages();
      setPackages(list);
    } catch (err: unknown) {
      setError(formatFriendlyNetworkError(err, 'Không thể tải danh sách gói ôn thi.'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let cancelled = false;
    fetchPublicPackages()
      .then((list) => {
        if (cancelled) return;
        setPackages(list);
        setError(null);
      })
      .catch((err: unknown) => {
        if (cancelled) return;
        setError(formatFriendlyNetworkError(err, 'Không thể tải danh sách gói ôn thi.'));
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const handleToggleExams = async (pkgId: number) => {
    if (expandedDetail[pkgId]) {
      setExpandedDetail((prev) => {
        const copy = { ...prev };
        delete copy[pkgId];
        return copy;
      });
      return;
    }
    setLoadingDetailId(pkgId);
    try {
      const detail = await fetchPublicPackageDetail(pkgId);
      setExpandedDetail((prev) => ({ ...prev, [pkgId]: detail }));
    } catch (err: unknown) {
      toast('error', err instanceof Error ? err.message : 'Không thể tải danh sách đề thi trong gói.');
    } finally {
      setLoadingDetailId(null);
    }
  };

  const handleBuyPackage = (pkg: PackageSummaryItem) => {
    if (!isAuthenticated) {
      navigate('/login', { state: { from: location } });
      return;
    }
    if (userRole && userRole.toUpperCase() !== 'STUDENT') {
      toast('info', 'Tính năng mua gói VietQR dành cho tài khoản Thí sinh. Quản trị viên có thể cấp quyền thủ công tại mục Đơn hàng & Đối soát.');
      return;
    }
    setCheckoutTarget({
      type: 'PACKAGE',
      packageId: pkg.id,
      title: pkg.name,
      price: pkg.price
    });
  };

  return (
    <div className={isAuthenticated ? 'p-margin max-w-6xl mx-auto space-y-6' : 'min-h-screen bg-surface flex flex-col'}>
      {!isAuthenticated && (
        <header className="sticky top-0 z-40 bg-surface-container-lowest/95 border-b border-outline-variant/40">
          <div className="max-w-7xl mx-auto px-3 sm:px-6 lg:px-8 h-16 flex items-center justify-between gap-2">
            <Link to="/" className="flex items-center gap-2 shrink-0 whitespace-nowrap">
              <div className="w-8 h-8 sm:w-9 sm:h-9 rounded-xl bg-primary text-on-primary flex items-center justify-center shadow-sm shrink-0">
                <CompassLogoIcon className="w-5 h-5" />
              </div>
              <span className="font-bold text-sm sm:text-[15px] text-primary tracking-tight whitespace-nowrap shrink-0">
                V-SAT COMPASS
              </span>
            </Link>
            <div className="flex items-center gap-1.5 sm:gap-2.5 shrink-0">
              <Link
                to="/login"
                className="px-3 sm:px-4 py-2 rounded-xl text-xs font-bold text-primary hover:bg-primary/10 transition-colors whitespace-nowrap shrink-0"
              >
                Đăng nhập
              </Link>
              <Link
                to="/register"
                className="px-3 sm:px-4 py-2 rounded-xl bg-primary text-on-primary text-xs font-bold hover:bg-primary/90 shadow-sm whitespace-nowrap shrink-0"
              >
                Đăng ký
              </Link>
            </div>
          </div>
        </header>
      )}

      <div className={isAuthenticated ? 'space-y-6' : 'max-w-6xl mx-auto px-4 sm:px-6 lg:px-8 py-12 space-y-8 flex-1 w-full'}>
        {/* Header */}
        <div className="text-center max-w-2xl mx-auto space-y-2">
          <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-primary/10 text-primary text-xs font-bold">
            <AwardIcon className="w-4 h-4 shrink-0" />
            <span>GÓI ÔN LUYỆN &amp; THI THỬ V-SAT 2026</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-black text-on-surface tracking-tight">
            Bảng giá Gói đề thi &amp; Luyện tập AI
          </h1>
          <p className="text-sm text-on-surface-variant">
            Mở khóa toàn bộ kho đề thi chuẩn hóa V-SAT 2026, nhận lượt giải thích AI hàng ngày và kích hoạt tự động trong vài giây qua VietQR.
          </p>
        </div>

        {error && (
          <div role="alert" className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 text-sm flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex items-center gap-2">
              <AlertCircleIcon className="w-5 h-5 text-rose-600 shrink-0" />
              <span>{error}</span>
            </div>
            <button
              type="button"
              onClick={loadPackages}
              className="self-start sm:self-auto px-3.5 py-1.5 rounded-lg bg-rose-600 hover:bg-rose-700 text-white text-xs font-bold whitespace-nowrap shrink-0"
            >
              Thử lại
            </button>
          </div>
        )}

        {loading ? (
          <div className="py-16 text-center text-outline flex flex-col items-center gap-3">
            <SpinnerIcon className="w-8 h-8 animate-spin text-primary" />
            <p className="text-sm">Đang tải danh sách gói ôn thi...</p>
          </div>
        ) : error ? null : packages.length === 0 ? (
          <div className="p-12 rounded-2xl bg-surface-container-lowest border border-outline-variant/30 text-center space-y-3">
            <span className="material-symbols-outlined text-4xl text-outline">inventory_2</span>
            <h3 className="font-bold text-base text-on-surface">Hiện chưa có gói ôn thi trả phí nào đang mở bán</h3>
            <p className="text-xs text-on-surface-variant">
              Bạn vẫn có thể luyện tập ngay các đề thi miễn phí trong Cổng thi CBT!
            </p>
            <div>
              <Link
                to={isAuthenticated ? '/student/lobby' : '/register'}
                className="inline-flex items-center gap-1.5 px-5 py-2.5 rounded-xl bg-primary text-on-primary text-xs font-bold"
              >
                <span>{isAuthenticated ? 'Vào Cổng thi CBT' : 'Bắt đầu miễn phí'}</span>
              </Link>
            </div>
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
            {packages.map((pkg) => {
              const discountPct = computeDiscountPercent(pkg.price, pkg.originalPrice);
              const detail = expandedDetail[pkg.id];
              const isHighlighted = pkg.packageType === 'COMBO_PACK' || pkg.packageType === 'SUBSCRIPTION';

              return (
                <div
                  key={pkg.id}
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
                        {pkg.description || 'Trọn bộ đề thi thử V-SAT 2026 chuẩn cấu trúc kèm giải thích chi tiết và chấm điểm tự động.'}
                      </p>
                    </div>

                    {/* Price Block */}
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
                        {pkg.durationDays ? `Hiệu lực ${pkg.durationDays} ngày kể từ khi kích hoạt` : 'Quyền truy cập trọn đời'}
                      </div>
                    </div>

                    {/* Included Features */}
                    <ul className="space-y-2 text-xs text-on-surface">
                      <li className="flex items-center gap-2">
                        <span className="material-symbols-outlined text-emerald-600 text-[18px]">check_circle</span>
                        <span>
                          Bao gồm <strong>{pkg.examCount} đề thi</strong> chuẩn V-SAT 2026
                        </span>
                      </li>
                      {pkg.subjectId && (
                        <li className="flex items-center gap-2">
                          <span className="material-symbols-outlined text-emerald-600 text-[18px]">menu_book</span>
                          <span>Chuyên sâu môn {getSubjectNameById(pkg.subjectId)}</span>
                        </li>
                      )}
                      {pkg.aiDailyQuota && (
                        <li className="flex items-center gap-2">
                          <span className="material-symbols-outlined text-emerald-600 text-[18px]" aria-hidden="true">auto_stories</span>
                          <span>
                            Trợ lý AI giải thích: <strong>{pkg.aiDailyQuota} lượt/ngày</strong>
                          </span>
                        </li>
                      )}
                      <li className="flex items-center gap-2">
                        <span className="material-symbols-outlined text-emerald-600 text-[18px]">qr_code_2</span>
                        <span>Kích hoạt tự động 24/7 qua VietQR</span>
                      </li>
                    </ul>

                    {/* Expandable included exams list */}
                    <div>
                      <button
                        type="button"
                        onClick={() => handleToggleExams(pkg.id)}
                        className="text-xs font-bold text-primary hover:underline flex items-center gap-1"
                      >
                        <span>
                          {loadingDetailId === pkg.id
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
                                <span className="font-mono text-[10px] text-outline flex-shrink-0">{ex.examCode}</span>
                              </div>
                            ))
                          )}
                        </div>
                      )}
                    </div>
                  </div>

                  <button
                    type="button"
                    onClick={() => handleBuyPackage(pkg)}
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
            })}
          </div>
        )}
      </div>

      {!isAuthenticated && (
        <footer className="border-t border-outline-variant/30 bg-surface-container-lowest py-6">
          <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 flex flex-wrap items-center justify-between gap-3 text-xs text-on-surface-variant">
            <span>© 2026 V-SAT Compass</span>
            <div className="flex items-center gap-4 font-semibold">
              <Link to="/" className="hover:text-primary">Trang chủ</Link>
              <Link to="/privacy" className="hover:text-primary">Chính sách bảo mật</Link>
              <Link to="/terms" className="hover:text-primary">Điều khoản sử dụng</Link>
            </div>
          </div>
        </footer>
      )}

      <VietQrCheckoutModal
        isOpen={Boolean(checkoutTarget)}
        target={checkoutTarget}
        onClose={() => setCheckoutTarget(null)}
        onEntitlementsRefreshed={() => {
          void fetchMyEntitlements().catch(() => {});
        }}
        successActionLabel="Vào làm bài ngay"
        onSuccessAction={() => {
          setCheckoutTarget(null);
          navigate('/student/lobby');
        }}
        secondaryActionLabel="Xem gói của tôi"
        onSecondaryAction={() => {
          setCheckoutTarget(null);
          navigate('/student/billing');
        }}
      />
    </div>
  );
};
