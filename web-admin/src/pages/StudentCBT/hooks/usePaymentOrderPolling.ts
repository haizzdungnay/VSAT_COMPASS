import { useCallback, useEffect, useRef, useState } from 'react';
import type { PaymentOrderItem } from '../../../types/commerce';
import {
  cancelPaymentOrder,
  createPaymentOrder,
  fetchPaymentOrder
} from '../../../services/api';
import { isPaymentOrderCompleted } from '../../../utils/cbt';
import { getErrorMessage } from '../../../utils/formatters';
import { useFeedback } from '../../../components/common/useFeedback';

export type VietQrCheckoutTarget =
  | { type: 'EXAM'; examId: number; title: string; price?: number }
  | { type: 'PACKAGE'; packageId: number; title: string; price?: number }
  | { type: 'EXISTING_ORDER'; orderCode: string; title?: string };

export interface UsePaymentOrderPollingOptions {
  isOpen: boolean;
  target: VietQrCheckoutTarget | null;
  onPaymentSuccess?: () => void;
  onEntitlementsRefreshed?: () => void;
}

function computeOrderSecondsLeft(expiresAt?: string | null): number {
  if (!expiresAt) return 900;
  const ms = Date.parse(expiresAt) - Date.now();
  return Math.max(0, Math.floor(ms / 1000));
}

function requestOrderForTarget(target: VietQrCheckoutTarget): Promise<PaymentOrderItem> {
  if (target.type === 'EXISTING_ORDER') {
    return fetchPaymentOrder(target.orderCode);
  }
  if (target.type === 'EXAM') {
    return createPaymentOrder({ examId: target.examId });
  }
  return createPaymentOrder({ packageId: target.packageId });
}

export function usePaymentOrderPolling({
  isOpen,
  target,
  onPaymentSuccess,
  onEntitlementsRefreshed
}: UsePaymentOrderPollingOptions) {
  const { toast, confirm } = useFeedback();
  const [order, setOrder] = useState<PaymentOrderItem | null>(null);
  const [loading, setLoading] = useState<boolean>(false);
  const [cancelling, setCancelling] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const [secondsLeft, setSecondsLeft] = useState<number>(900);
  const successNotifiedRef = useRef<boolean>(false);
  const mountedRef = useRef<boolean>(true);
  const requestSeqRef = useRef<number>(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      requestSeqRef.current += 1;
    };
  }, []);

  const loadOrder = useCallback(async (activeTarget: VietQrCheckoutTarget) => {
    const seq = ++requestSeqRef.current;
    successNotifiedRef.current = false;

    setLoading(true);
    setError(null);
    setOrder(null);

    try {
      const result = await requestOrderForTarget(activeTarget);
      if (!mountedRef.current || seq !== requestSeqRef.current) {
        return;
      }
      setOrder(result);
      setSecondsLeft(computeOrderSecondsLeft(result.expiresAt));
    } catch (err: unknown) {
      if (!mountedRef.current || seq !== requestSeqRef.current) {
        return;
      }
      setError(getErrorMessage(err, 'Không thể khởi tạo đơn thanh toán VietQR.'));
    } finally {
      if (mountedRef.current && seq === requestSeqRef.current) {
        setLoading(false);
      }
    }
  }, []);

  const initOrder = useCallback(async () => {
    if (!target) return;
    await loadOrder(target);
  }, [loadOrder, target]);

  useEffect(() => {
    if (!isOpen || !target) return;
    const seq = ++requestSeqRef.current;
    void Promise.resolve().then(() => {
      if (!mountedRef.current || seq !== requestSeqRef.current) {
        return;
      }
      return loadOrder(target);
    });
    return () => {
      requestSeqRef.current += 1;
    };
  }, [isOpen, loadOrder, target]);

  const completed = isPaymentOrderCompleted(order?.status);
  const isTerminal =
    completed ||
    order?.status === 'FAILED' ||
    order?.status === 'EXPIRED' ||
    order?.status === 'REFUNDED';

  // Auto-celebration callback once upon completion (refresh entitlements in background, keep modal open)
  useEffect(() => {
    if (completed && !successNotifiedRef.current) {
      successNotifiedRef.current = true;
      toast('success', 'Thanh toán thành công! Đề thi đã được mở khóa cho tài khoản của bạn.');
      onEntitlementsRefreshed?.();
      onPaymentSuccess?.();
    }
  }, [completed, onEntitlementsRefreshed, onPaymentSuccess, toast]);

  // 15-minute expiry countdown timer
  useEffect(() => {
    if (!isOpen || !order || isTerminal) return;
    const timer = window.setInterval(() => {
      if (order.expiresAt) {
        setSecondsLeft(computeOrderSecondsLeft(order.expiresAt));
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
        if (!cancelled && mountedRef.current) {
          setOrder(latest);
        }
      } catch {
        // Keep current order state on transient polling failures
        if (cancelled) return;
      }
    };

    const interval = window.setInterval(() => {
      void poll();
    }, 4000);
    return () => {
      cancelled = true;
      window.clearInterval(interval);
    };
  }, [isOpen, order?.orderCode, isTerminal]);

  const currentOrderCode = order?.orderCode;

  const handleManualCheck = useCallback(async () => {
    if (!currentOrderCode) return;
    try {
      const latest = await fetchPaymentOrder(currentOrderCode);
      if (!mountedRef.current) return;
      setOrder(latest);
      if (!isPaymentOrderCompleted(latest.status)) {
        toast(
          'info',
          'Hệ thống chưa ghi nhận giao dịch chuyển khoản. Vui lòng đợi 10–30 giây sau khi chuyển.'
        );
      }
    } catch (err: unknown) {
      if (!mountedRef.current) return;
      toast('error', getErrorMessage(err, 'Không thể kiểm tra trạng thái đơn hàng.'));
    }
  }, [currentOrderCode, toast]);

  const handleCancelOrder = useCallback(async () => {
    if (!currentOrderCode) return;
    const ok = await confirm({
      title: 'Hủy đơn hàng VietQR',
      message: `Bạn có chắc muốn hủy đơn thanh toán ${currentOrderCode}? Nếu bạn đã chuyển khoản, đừng hủy mà hãy liên hệ hỗ trợ.`,
      confirmText: 'Hủy đơn hàng',
      cancelText: 'Giữ lại',
      danger: true
    });
    if (!ok || !mountedRef.current) return;

    setCancelling(true);
    try {
      const cancelledOrder = await cancelPaymentOrder(currentOrderCode);
      if (!mountedRef.current) return;
      setOrder(cancelledOrder);
      toast('info', 'Đã hủy đơn thanh toán.');
    } catch (err: unknown) {
      if (!mountedRef.current) return;
      toast('error', getErrorMessage(err, 'Không thể hủy đơn thanh toán.'));
    } finally {
      if (mountedRef.current) {
        setCancelling(false);
      }
    }
  }, [currentOrderCode, confirm, toast]);

  return {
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
  };
}
