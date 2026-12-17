import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { VietQrCheckoutModal } from '../../pages/StudentCBT/VietQrCheckoutModal';
import { FeedbackProvider } from '../common/FeedbackProvider';
import { clearAuthSession, setAuthSession } from '../../services/api';

describe('VietQrCheckoutModal', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    setAuthSession('student-jwt');
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    clearAuthSession();
    vi.restoreAllMocks();
  });

  it('renders VietQR image, transfer details, dialog accessibility attributes, and closes on Escape', async () => {
    const onClose = vi.fn();
    globalThis.fetch = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          success: true,
          data: {
            transactionId: 501,
            orderCode: 'VSAT2026ABCD',
            amount: 149000,
            status: 'PENDING',
            packageId: 2,
            itemName: 'Gói Toán V-SAT 2026',
            bankCode: 'MB',
            accountNumber: '0987654321',
            accountName: 'VSAT COMPASS',
            transferContent: 'VSAT2026ABCD',
            qrImageUrl: 'https://img.vietqr.io/image/MB-0987654321-compact2.png',
            expiresAt: new Date(Date.now() + 900_000).toISOString()
          }
        }),
        { status: 201, headers: { 'Content-Type': 'application/json' } }
      )
    );

    render(
      <FeedbackProvider>
        <VietQrCheckoutModal
          isOpen={true}
          target={{ type: 'PACKAGE', packageId: 2, title: 'Gói Toán V-SAT 2026', price: 149000 }}
          onClose={onClose}
        />
      </FeedbackProvider>
    );

    const dialog = screen.getByRole('dialog');
    expect(dialog).toHaveAttribute('aria-modal', 'true');

    const qrImg = await screen.findByAltText('Mã QR thanh toán VSAT2026ABCD');
    expect(qrImg).toHaveAttribute('src', 'https://img.vietqr.io/image/MB-0987654321-compact2.png');
    expect(screen.getByText('VSAT2026ABCD')).toBeInTheDocument();
    expect(screen.getByText('0987654321')).toBeInTheDocument();

    fireEvent.keyDown(window, { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('keeps success celebration visible on COMPLETED status until user clicks CTA', async () => {
    const onClose = vi.fn();
    const onEntitlementsRefreshed = vi.fn();
    const onSuccessAction = vi.fn();
    const onSecondaryAction = vi.fn();

    globalThis.fetch = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          success: true,
          data: {
            transactionId: 502,
            orderCode: 'VSAT2026DONE',
            amount: 199000,
            status: 'COMPLETED',
            packageId: 3,
            itemName: 'Combo VIP 2026'
          }
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      )
    );

    render(
      <FeedbackProvider>
        <VietQrCheckoutModal
          isOpen={true}
          target={{ type: 'EXISTING_ORDER', orderCode: 'VSAT2026DONE', title: 'Combo VIP 2026' }}
          onClose={onClose}
          onEntitlementsRefreshed={onEntitlementsRefreshed}
          successActionLabel="Vào làm bài ngay"
          onSuccessAction={onSuccessAction}
          secondaryActionLabel="Xem gói của tôi"
          onSecondaryAction={onSecondaryAction}
        />
      </FeedbackProvider>
    );

    expect(await screen.findByText('Thanh toán thành công!')).toBeInTheDocument();
    expect(screen.getByText('VSAT2026DONE')).toBeInTheDocument();

    await waitFor(() => {
      expect(onEntitlementsRefreshed).toHaveBeenCalledTimes(1);
    });
    // Modal MUST NOT auto-close on completion
    expect(onClose).not.toHaveBeenCalled();
    expect(onSuccessAction).not.toHaveBeenCalled();

    // User clicks primary CTA
    fireEvent.click(screen.getByRole('button', { name: 'Vào làm bài ngay' }));
    expect(onSuccessAction).toHaveBeenCalledTimes(1);

    // Secondary CTA also available
    fireEvent.click(screen.getByRole('button', { name: 'Xem gói của tôi' }));
    expect(onSecondaryAction).toHaveBeenCalledTimes(1);
  });
});
