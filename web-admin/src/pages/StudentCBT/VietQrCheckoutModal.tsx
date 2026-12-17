import React, { useEffect, useState, useCallback, useRef } from 'react';
import type { PaymentOrderItem } from '../../types/commerce';
import {
  cancelPaymentOrder,
  createPaymentOrder,
  fetchPaymentOrder
} from '../../services/api';
import {
  formatCountdown,
  formatTransactionStatusVi,
  formatVndStrict,
  getOrderQrUrl,
  isPaymentOrderCompleted
} from '../../utils/cbt';
import { useFeedback } from '../../components/common/useFeedback';

export type VietQrCheckoutTarget =
  | { type: 'EXAM'; examId: number; title: string; price?: number }
  | { type: 'PACKAGE'; packageId: number; title: string; price?: number }
  | { type: 'EXISTING_ORDER'; orderCode: string; title?: string };

interface VietQrCheckoutModalProps {
  isOpen: boolean;
  target: VietQrCheckoutTarget | null;
  onClose: () => void;
  onPaymentSuccess?: () => void;
  onEntitlementsRefreshed?: () => void;
  successActionLabel?: string;
  onSuccessAction?: () => void;
  secondaryActionLabel?: string;
  onSecondaryAction?: () => void;
}

export const VietQrCheckoutModal: React.FC<VietQrCheckoutModalProps> = ({
  isOpen,
  target,
  onClose,
  onPaymentSuccess,
  onEntitlementsRefreshed,
  successActionLabel,
  onSuccessAction,
  secondaryActionLabel,
  onSecondaryAction
}) => {
  const { toast, confirm } = useFeedback();
  const [order, setOrder] = useState<PaymentOrderItem | null>(null);
  const [loading, setLoading] = useState<boolean>(false);
  const [cancelling, setCancelling] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const [copiedField, setCopiedField] = useState<string | null>(null);
  const [secondsLeft, setSecondsLeft] = useState<number>(900);
  const successNotifiedRef = useRef<boolean>(false);

  const initOrder = useCallback(async () => {
    if (!target) return;
    setLoading(true);
    setError(null);
    setOrder(null);
    successNotifiedRef.current = false;
    try {
      let result: PaymentOrderItem;
      if (target.type === 'EXISTING_ORDER') {
        result = await fetchPaymentOrder(target.orderCode);
      } else if (target.type === 'EXAM') {
        result = await createPaymentOrder({ examId: target.examId });
      } else {
        result = await createPaymentOrder({ packageId: target.packageId });
      }
      setOrder(result);
      if (result.expiresAt) {
        const ms = Date.parse(result.expiresAt) - Date.now();
        setSecondsLeft(Math.max(0, Math.floor(ms / 1000)));
      } else {
        setSecondsLeft(900);
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Không thể khởi tạo đơn thanh toán VietQR.');
    } finally {
      setLoading(false);
    }
  }, [target]);

  useEffect(() => {
    if (!isOpen || !target) return;
    let cancelled = false;
    successNotifiedRef.current = false;

    const reqPromise =
      target.type === 'EXISTING_ORDER'
        ? fetchPaymentOrder(target.orderCode)
        : target.type === 'EXAM'
        ? createPaymentOrder({ examId: target.examId })
        : createPaymentOrder({ packageId: target.packageId });

    Promise.resolve()
      .then(() => {
        if (cancelled) return;
        setLoading(true);
        setError(null);
        setOrder(null);
      })
      .then(() => reqPromise)
      .then((result) => {
        if (cancelled) return;
        setOrder(result);
        if (result.expiresAt) {
          const ms = Date.parse(result.expiresAt) - Date.now();
          setSecondsLeft(Math.max(0, Math.floor(ms / 1000)));
        } else {
          setSecondsLeft(900);
        }
      })
      .catch((err: unknown) => {
        if (cancelled) return;
        setError(err instanceof Error ? err.message : 'Không thể khởi tạo đơn thanh toán VietQR.');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [isOpen, target]);

  const completed = isPaymentOrderCompleted(order?.status);
  const isTerminal =
    completed ||
    order?.status === 'FAILED' ||
    order?.status === 'EXPIRED' ||
    order?.status === 'REFUNDED';

  // Auto-celebration callback once upon completion (refresh entitlements in background, keep modal open!)
  useEffect(() => {
    if (completed && !successNotifiedRef.current) {
      successNotifiedRef.current = true;
      toast('success', 'Thanh toán thành công! Đề thi đã được mở khóa cho tài khoản của bạn.');
      onEntitlementsRefreshed?.();
      onPaymentSuccess?.();
    }
  }, [completed, onEntitlementsRefreshed, onPaymentSuccess, toast]);

  // Escape key closes modal
  useEffect(() => {
    if (!isOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [isOpen, onClose]);

  // 15-minute expiry countdown timer
  useEffect(() => {
    if (!isOpen || !order || isTerminal) return;
    const timer = window.setInterval(() => {
      if (order.expiresAt) {
        const ms = Date.parse(order.expiresAt) - Date.now();
        setSecondsLeft(Math.max(0, Math.floor(ms / 1000)));
      } else {
        setSecondsLeft((prev) => Math.max(0, prev - 1));
      }
    }, 1000);
    return () => window.clearInterval(timer);
  }, [isOpen, order, isTerminal]);

  // Poll order status every 4 seconds while PENDING / MANUAL_REVIEW
  useEffect(() => {
    if (!isOpen || !order?.orderCode || isTerminal) return;
    let cancelled = false;

    const poll = async () => {
      try {
        const latest = await fetchPaymentOrder(order.orderCode);
        if (!cancelled) {
          setOrder(latest);
        }
      } catch {
        // Ignore transient polling failures
      }
    };

    const interval = window.setInterval(poll, 4000);
    return () => {
      cancelled = true;
      window.clearInterval(interval);
    };
  }, [isOpen, order?.orderCode, isTerminal]);

  const handleCopy = async (label: string, value?: string | null) => {
    if (!value) return;
    try {
      await navigator.clipboard.writeText(value);
      setCopiedField(label);
      toast('info', `Đã sao chép ${label}.`);
      window.setTimeout(() => setCopiedField(null), 2000);
    } catch {
      toast('warning', 'Không thể sao chép tự động, vui lòng bôi đen để sao chép.');
    }
  };

  const handleManualCheck = async () => {
    if (!order?.orderCode) return;
    try {
      const latest = await fetchPaymentOrder(order.orderCode);
      setOrder(latest);
      if (!isPaymentOrderCompleted(latest.status)) {
        toast('info', 'Hệ thống chưa ghi nhận giao dịch chuyển khoản. Vui lòng đợi 10–30 giây sau khi chuyển.');
      }
    } catch (err: unknown) {
      toast('error', err instanceof Error ? err.message : 'Không thể kiểm tra trạng thái đơn hàng.');
    }
  };

  const handleCancelOrder = async () => {
    if (!order?.orderCode) return;
    const ok = await confirm({
      title: 'Hủy đơn hàng VietQR',
      message: `Bạn có chắc muốn hủy đơn thanh toán ${order.orderCode}? Nếu bạn đã chuyển khoản, đừng hủy mà hãy liên hệ hỗ trợ.`,
      confirmText: 'Hủy đơn hàng',
      cancelText: 'Giữ lại',
      danger: true
    });
    if (!ok) return;

    setCancelling(true);
    try {
      const cancelledOrder = await cancelPaymentOrder(order.orderCode);
      setOrder(cancelledOrder);
      toast('info', 'Đã hủy đơn thanh toán.');
    } catch (err: unknown) {
      toast('error', err instanceof Error ? err.message : 'Không thể hủy đơn thanh toán.');
    } finally {
      setCancelling(false);
    }
  };

  if (!isOpen) return null;

  const qrUrl = getOrderQrUrl(order);
  const statusInfo = formatTransactionStatusVi(order?.status);

  return (
    <div
      className="fixed inset-0 z-50 bg-black/60 flex items-center justify-center p-4 overflow-y-auto"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="vietqr-checkout-modal-title"
        className="bg-surface-container-lowest w-full max-w-2xl rounded-2xl border border-outline-variant/40 shadow-2xl overflow-hidden my-auto"
      >
        {/* Header */}
        <div className="px-6 py-4 border-b border-outline-variant/20 bg-surface-container-low/50 flex items-center justify-between gap-3">
          <div className="flex items-center gap-2.5 min-w-0">
            <div className="w-9 h-9 rounded-xl bg-primary/10 text-primary flex items-center justify-center flex-shrink-0">
              <span className="material-symbols-outlined text-[20px]">qr_code_2</span>
            </div>
            <div className="min-w-0">
              <h2 id="vietqr-checkout-modal-title" className="font-headline-sm text-base font-bold text-on-surface truncate">
                Thanh toán chuyển khoản VietQR
              </h2>
              <p className="text-xs text-outline truncate">
                {order?.itemName || target?.title || 'Mở khóa quyền truy cập đề thi V-SAT'}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="w-8 h-8 rounded-lg flex items-center justify-center text-outline hover:bg-surface-container hover:text-on-surface"
            aria-label="Đóng cửa sổ thanh toán"
          >
            <span className="material-symbols-outlined text-[20px]">close</span>
          </button>
        </div>

        {/* Body */}
        <div className="p-6">
          {loading ? (
            <div className="py-12 text-center space-y-3 text-outline">
              <span className="material-symbols-outlined text-4xl animate-spin text-primary block">sync</span>
              <p className="text-sm font-medium">Đang khởi tạo mã VietQR và thông tin chuyển khoản...</p>
            </div>
          ) : error ? (
            <div className="p-5 rounded-xl bg-rose-50 border border-rose-200 text-center space-y-4">
              <span className="material-symbols-outlined text-4xl text-rose-600 block">error</span>
              <div className="text-sm font-semibold text-rose-800">{error}</div>
              <div className="flex items-center justify-center gap-2">
                <button
                  type="button"
                  onClick={initOrder}
                  className="px-4 py-2 rounded-xl bg-primary text-on-primary text-xs font-bold hover:bg-primary/90"
                >
                  Thử tạo lại đơn
                </button>
                <button
                  type="button"
                  onClick={onClose}
                  className="px-4 py-2 rounded-xl bg-surface-container text-on-surface text-xs font-bold"
                >
                  Đóng
                </button>
              </div>
            </div>
          ) : completed ? (
            <div className="py-8 text-center space-y-4">
              <div className="w-16 h-16 rounded-full bg-emerald-100 text-emerald-600 flex items-center justify-center mx-auto shadow-sm">
                <span className="material-symbols-outlined text-[38px]">celebration</span>
              </div>
              <div className="space-y-1">
                <h3 className="text-xl font-black text-emerald-800">Thanh toán thành công!</h3>
                <p className="text-sm text-on-surface-variant">
                  Đơn hàng <span className="font-mono font-bold text-primary">{order?.orderCode}</span> đã được xác nhận. Quyền làm bài đã được kích hoạt ngay lập tức.
                </p>
              </div>
              <div className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-900 text-xs font-semibold">
                <span>Số tiền: {formatVndStrict(order?.amount)}</span>
                <span>•</span>
                <span>Trạng thái: Hoàn tất</span>
              </div>
              <div className="pt-2 flex flex-wrap items-center justify-center gap-2.5">
                <button
                  type="button"
                  onClick={() => {
                    if (onSuccessAction) {
                      onSuccessAction();
                    } else {
                      onClose();
                    }
                  }}
                  className="px-6 py-2.5 rounded-xl bg-primary text-on-primary font-bold text-sm hover:bg-primary/90 shadow-sm"
                >
                  {successActionLabel || 'Vào làm bài ngay'}
                </button>
                {onSecondaryAction && (
                  <button
                    type="button"
                    onClick={onSecondaryAction}
                    className="px-5 py-2.5 rounded-xl border border-primary/30 text-primary font-bold text-sm hover:bg-primary/5"
                  >
                    {secondaryActionLabel || 'Xem gói của tôi'}
                  </button>
                )}
              </div>
            </div>
          ) : order ? (
            <div className="space-y-5">
              {/* Top status & timer bar */}
              <div className="flex flex-wrap items-center justify-between gap-2 p-3.5 rounded-xl bg-surface-container-low border border-outline-variant/30">
                <div className="flex items-center gap-2">
                  <span className={`text-[11px] font-bold px-2.5 py-0.5 rounded-full border ${statusInfo.badgeClass}`}>
                    {statusInfo.label}
                  </span>
                  <span className="text-xs font-mono font-bold text-on-surface">
                    Mã đơn: {order.orderCode}
                  </span>
                </div>
                {!isTerminal && (
                  <div className={`flex items-center gap-1.5 text-xs font-mono font-bold ${
                    secondsLeft <= 120 ? 'text-rose-600' : 'text-primary'
                  }`}>
                    <span className="material-symbols-outlined text-[16px]">timer</span>
                    <span>Hết hạn sau: {formatCountdown(secondsLeft)}</span>
                  </div>
                )}
              </div>

              {isTerminal ? (
                <div className="p-5 rounded-xl bg-surface-container-low border border-outline-variant/40 text-center space-y-3">
                  <span className="material-symbols-outlined text-3xl text-outline">receipt_long</span>
                  <p className="text-sm font-semibold text-on-surface">
                    Đơn thanh toán hiện đang ở trạng thái: {statusInfo.label}
                  </p>
                  <button
                    type="button"
                    onClick={onClose}
                    className="px-4 py-2 rounded-xl bg-primary text-on-primary text-xs font-bold"
                  >
                    Đóng
                  </button>
                </div>
              ) : (
                <div className="grid grid-cols-1 md:grid-cols-12 gap-5 items-start">
                  {/* Left: QR Code */}
                  <div className="md:col-span-5 flex flex-col items-center p-4 rounded-2xl bg-white border border-outline-variant/40 shadow-sm space-y-2.5">
                    {qrUrl ? (
                      <img
                        src={qrUrl}
                        alt={`Mã QR thanh toán ${order.orderCode}`}
                        className="w-52 h-52 object-contain rounded-xl border border-outline-variant/20"
                      />
                    ) : (
                      <div className="w-52 h-52 rounded-xl bg-surface-container-low border border-dashed border-outline-variant/50 flex flex-col items-center justify-center text-outline text-xs text-center p-4 gap-2">
                        <span className="material-symbols-outlined text-3xl">qr_code_2</span>
                        <span>Vui lòng chuyển khoản thủ công theo thông tin bên cạnh</span>
                      </div>
                    )}
                    <p className="text-[11px] text-center text-on-surface-variant leading-snug">
                      Mở ứng dụng ngân hàng bất kỳ và quét mã VietQR để điền tự động số tiền & nội dung.
                    </p>
                  </div>

                  {/* Right: Bank Transfer Info */}
                  <div className="md:col-span-7 space-y-3">
                    <div className="rounded-xl border border-outline-variant/30 divide-y divide-outline-variant/20 bg-surface-container-low/50 text-xs">
                      <div className="p-3 flex items-center justify-between gap-2">
                        <span className="text-outline">Ngân hàng</span>
                        <span className="font-bold text-on-surface">{order.bankCode || 'MB / VietQR'}</span>
                      </div>
                      <div className="p-3 flex items-center justify-between gap-2">
                        <span className="text-outline">Số tài khoản</span>
                        <div className="flex items-center gap-2">
                          <span className="font-mono font-bold text-on-surface">{order.accountNumber || '—'}</span>
                          {order.accountNumber && (
                            <button
                              type="button"
                              onClick={() => handleCopy('số tài khoản', order.accountNumber)}
                              className="px-2 py-0.5 rounded bg-primary/10 text-primary font-bold text-[11px] hover:bg-primary/20"
                            >
                              {copiedField === 'số tài khoản' ? 'Đã chép' : 'Sao chép'}
                            </button>
                          )}
                        </div>
                      </div>
                      <div className="p-3 flex items-center justify-between gap-2">
                        <span className="text-outline">Chủ tài khoản</span>
                        <span className="font-bold text-on-surface text-right">{order.accountName || 'VSAT COMPASS'}</span>
                      </div>
                      <div className="p-3 flex items-center justify-between gap-2">
                        <span className="text-outline">Số tiền cần chuyển</span>
                        <div className="flex items-center gap-2">
                          <span className="font-mono text-sm font-black text-primary">
                            {formatVndStrict(order.amount)}
                          </span>
                          <button
                            type="button"
                            onClick={() => handleCopy('số tiền', String(Math.round(order.amount)))}
                            className="px-2 py-0.5 rounded bg-primary/10 text-primary font-bold text-[11px] hover:bg-primary/20"
                          >
                            {copiedField === 'số tiền' ? 'Đã chép' : 'Sao chép'}
                          </button>
                        </div>
                      </div>
                      <div className="p-3 flex items-center justify-between gap-2 bg-amber-50/70">
                        <span className="text-amber-900 font-semibold">Nội dung CK *</span>
                        <div className="flex items-center gap-2">
                          <span className="font-mono font-black text-amber-900">
                            {order.transferContent || order.orderCode}
                          </span>
                          <button
                            type="button"
                            onClick={() => handleCopy('nội dung chuyển khoản', order.transferContent || order.orderCode)}
                            className="px-2 py-0.5 rounded bg-amber-600 text-white font-bold text-[11px] hover:bg-amber-700"
                          >
                            {copiedField === 'nội dung chuyển khoản' ? 'Đã chép' : 'Sao chép'}
                          </button>
                        </div>
                      </div>
                    </div>

                    <div className="p-3 rounded-xl bg-primary/5 border border-primary/20 text-[11px] text-on-surface-variant flex items-start gap-2">
                      <span className="material-symbols-outlined text-primary text-[16px] flex-shrink-0 animate-spin">sync</span>
                      <span>
                        Hệ thống tự động kiểm tra trạng thái mỗi 4 giây. Vui lòng giữ nguyên <strong>nội dung chuyển khoản</strong> để hệ thống kích hoạt tự động.
                      </span>
                    </div>

                    <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
                      <button
                        type="button"
                        onClick={handleCancelOrder}
                        disabled={cancelling}
                        className="px-3.5 py-2 rounded-xl border border-rose-300 text-rose-700 hover:bg-rose-50 text-xs font-bold transition-colors disabled:opacity-50"
                      >
                        {cancelling ? 'Đang hủy...' : 'Hủy đơn hàng'}
                      </button>

                      <button
                        type="button"
                        onClick={handleManualCheck}
                        className="px-4 py-2 rounded-xl bg-primary text-on-primary hover:bg-primary/90 text-xs font-bold flex items-center gap-1.5 shadow-sm"
                      >
                        <span className="material-symbols-outlined text-[16px]">refresh</span>
                        <span>Tôi đã chuyển khoản</span>
                      </button>
                    </div>
                  </div>
                </div>
              )}
            </div>
          ) : null}
        </div>
      </div>
    </div>
  );
};
