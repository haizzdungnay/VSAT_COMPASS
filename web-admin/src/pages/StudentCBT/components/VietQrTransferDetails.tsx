import React, { useState } from 'react';
import type { PaymentOrderItem } from '../../../types/commerce';
import {
  formatCountdown,
  formatTransactionStatusVi,
  formatVndStrict,
  getOrderQrUrl
} from '../../../utils/cbt';
import { useFeedback } from '../../../components/common/useFeedback';

export interface VietQrTransferDetailsProps {
  order: PaymentOrderItem;
  secondsLeft: number;
  isTerminal: boolean;
  cancelling: boolean;
  onClose: () => void;
  onCancelOrder: () => void;
  onManualCheck: () => void;
}

export const VietQrTransferDetails: React.FC<VietQrTransferDetailsProps> = ({
  order,
  secondsLeft,
  isTerminal,
  cancelling,
  onClose,
  onCancelOrder,
  onManualCheck
}) => {
  const { toast } = useFeedback();
  const [copiedField, setCopiedField] = useState<string | null>(null);

  const qrUrl = getOrderQrUrl(order);
  const statusInfo = formatTransactionStatusVi(order.status);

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

  return (
    <div className="space-y-5">
      {/* Top status & timer bar */}
      <div className="flex flex-wrap items-center justify-between gap-2 p-3.5 rounded-xl bg-surface-container-low border border-outline-variant/30">
        <div className="flex items-center gap-2">
          <span
            className={`text-[11px] font-bold px-2.5 py-0.5 rounded-full border ${statusInfo.badgeClass}`}
          >
            {statusInfo.label}
          </span>
          <span className="text-xs font-mono font-bold text-on-surface">
            Mã đơn: {order.orderCode}
          </span>
        </div>
        {!isTerminal && (
          <div
            className={`flex items-center gap-1.5 text-xs font-mono font-bold ${
              secondsLeft <= 120 ? 'text-rose-600' : 'text-primary'
            }`}
          >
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
              Mở ứng dụng ngân hàng bất kỳ và quét mã VietQR để điền tự động số tiền &amp; nội dung.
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
                  <span className="font-mono font-bold text-on-surface">
                    {order.accountNumber || '—'}
                  </span>
                  {order.accountNumber && (
                    <button
                      type="button"
                      onClick={() => void handleCopy('số tài khoản', order.accountNumber)}
                      className="px-2 py-0.5 rounded bg-primary/10 text-primary font-bold text-[11px] hover:bg-primary/20"
                    >
                      {copiedField === 'số tài khoản' ? 'Đã chép' : 'Sao chép'}
                    </button>
                  )}
                </div>
              </div>
              <div className="p-3 flex items-center justify-between gap-2">
                <span className="text-outline">Chủ tài khoản</span>
                <span className="font-bold text-on-surface text-right">
                  {order.accountName || 'VSAT COMPASS'}
                </span>
              </div>
              <div className="p-3 flex items-center justify-between gap-2">
                <span className="text-outline">Số tiền cần chuyển</span>
                <div className="flex items-center gap-2">
                  <span className="font-mono text-sm font-black text-primary">
                    {formatVndStrict(order.amount)}
                  </span>
                  <button
                    type="button"
                    onClick={() => void handleCopy('số tiền', String(Math.round(order.amount)))}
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
                    onClick={() =>
                      void handleCopy('nội dung chuyển khoản', order.transferContent || order.orderCode)
                    }
                    className="px-2 py-0.5 rounded bg-amber-600 text-white font-bold text-[11px] hover:bg-amber-700"
                  >
                    {copiedField === 'nội dung chuyển khoản' ? 'Đã chép' : 'Sao chép'}
                  </button>
                </div>
              </div>
            </div>

            <div className="p-3 rounded-xl bg-primary/5 border border-primary/20 text-[11px] text-on-surface-variant flex items-start gap-2">
              <span className="material-symbols-outlined text-primary text-[16px] flex-shrink-0 animate-spin">
                sync
              </span>
              <span>
                Hệ thống tự động kiểm tra trạng thái mỗi 4 giây. Vui lòng giữ nguyên{' '}
                <strong>nội dung chuyển khoản</strong> để hệ thống kích hoạt tự động.
              </span>
            </div>

            <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
              <button
                type="button"
                onClick={onCancelOrder}
                disabled={cancelling}
                className="px-3.5 py-2 rounded-xl border border-rose-300 text-rose-700 hover:bg-rose-50 text-xs font-bold transition-colors disabled:opacity-50"
              >
                {cancelling ? 'Đang hủy...' : 'Hủy đơn hàng'}
              </button>

              <button
                type="button"
                onClick={onManualCheck}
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
  );
};
