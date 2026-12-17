import React from 'react';
import type { PaymentOrderItem } from '../../../types/commerce';
import { formatVndStrict } from '../../../utils/cbt';

export interface VietQrSuccessStateProps {
  order: PaymentOrderItem | null;
  onClose: () => void;
  successActionLabel?: string;
  onSuccessAction?: () => void;
  secondaryActionLabel?: string;
  onSecondaryAction?: () => void;
}

export const VietQrSuccessState: React.FC<VietQrSuccessStateProps> = ({
  order,
  onClose,
  successActionLabel,
  onSuccessAction,
  secondaryActionLabel,
  onSecondaryAction
}) => {
  return (
    <div className="py-8 text-center space-y-4">
      <div className="w-16 h-16 rounded-full bg-emerald-100 text-emerald-600 flex items-center justify-center mx-auto shadow-sm">
        <span className="material-symbols-outlined text-[38px]">celebration</span>
      </div>
      <div className="space-y-1">
        <h3 className="text-xl font-black text-emerald-800">Thanh toán thành công!</h3>
        <p className="text-sm text-on-surface-variant">
          Đơn hàng <span className="font-mono font-bold text-primary">{order?.orderCode}</span> đã
          được xác nhận. Quyền làm bài đã được kích hoạt ngay lập tức.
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
  );
};
