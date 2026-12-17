import React from 'react';
import { ModalShell } from '../../components/common/ModalShell';
import {
  usePaymentOrderPolling,
  type VietQrCheckoutTarget
} from './hooks/usePaymentOrderPolling';
import { VietQrSuccessState } from './components/VietQrSuccessState';
import { VietQrTransferDetails } from './components/VietQrTransferDetails';

export type { VietQrCheckoutTarget };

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
  const {
    order,
    loading,
    cancelling,
    error,
    secondsLeft,
    completed,
    isTerminal,
    initOrder,
    handleManualCheck,
    handleCancelOrder
  } = usePaymentOrderPolling({
    isOpen,
    target,
    onPaymentSuccess,
    onEntitlementsRefreshed
  });

  const modalHeader = (
    <div className="px-6 py-4 border-b border-outline-variant/20 bg-surface-container-low/50 flex items-center justify-between gap-3">
      <div className="flex items-center gap-2.5 min-w-0">
        <div className="w-9 h-9 rounded-xl bg-primary/10 text-primary flex items-center justify-center flex-shrink-0">
          <span className="material-symbols-outlined text-[20px]">qr_code_2</span>
        </div>
        <div className="min-w-0">
          <h2
            id="vietqr-checkout-modal-title"
            className="font-headline-sm text-base font-bold text-on-surface truncate"
          >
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
  );

  return (
    <ModalShell
      isOpen={isOpen}
      onClose={onClose}
      maxWidthClass="max-w-2xl"
      backdropClassName="bg-black/60 overflow-y-auto"
      panelClassName="my-auto"
      ariaLabelledBy="vietqr-checkout-modal-title"
      header={modalHeader}
    >
      <div className="p-6">
        {loading ? (
          <div className="py-12 text-center space-y-3 text-outline">
            <span className="material-symbols-outlined text-4xl animate-spin text-primary block">
              sync
            </span>
            <p className="text-sm font-medium">
              Đang khởi tạo mã VietQR và thông tin chuyển khoản...
            </p>
          </div>
        ) : error ? (
          <div className="p-5 rounded-xl bg-rose-50 border border-rose-200 text-center space-y-4">
            <span className="material-symbols-outlined text-4xl text-rose-600 block">error</span>
            <div className="text-sm font-semibold text-rose-800">{error}</div>
            <div className="flex items-center justify-center gap-2">
              <button
                type="button"
                onClick={() => void initOrder()}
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
          <VietQrSuccessState
            order={order}
            onClose={onClose}
            successActionLabel={successActionLabel}
            onSuccessAction={onSuccessAction}
            secondaryActionLabel={secondaryActionLabel}
            onSecondaryAction={onSecondaryAction}
          />
        ) : order ? (
          <VietQrTransferDetails
            order={order}
            secondsLeft={secondsLeft}
            isTerminal={isTerminal}
            cancelling={cancelling}
            onClose={onClose}
            onCancelOrder={() => void handleCancelOrder()}
            onManualCheck={() => void handleManualCheck()}
          />
        ) : null}
      </div>
    </ModalShell>
  );
};
