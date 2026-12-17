import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { PricingPage } from './PricingPage';
import { FeedbackProvider } from '../../components/common/FeedbackProvider';

describe('PricingPage error handling & catalog rendering', () => {
  const originalFetch = globalThis.fetch;

  afterEach(() => {
    globalThis.fetch = originalFetch;
    vi.restoreAllMocks();
  });

  it('shows friendly Vietnamese network error banner and HIDES the empty-state card when API fails', async () => {
    globalThis.fetch = vi.fn().mockRejectedValue(new TypeError('Failed to fetch'));

    render(
      <MemoryRouter initialEntries={['/pricing']}>
        <FeedbackProvider>
          <PricingPage isAuthenticated={false} />
        </FeedbackProvider>
      </MemoryRouter>
    );

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent(
      'Không thể kết nối đến máy chủ. Vui lòng kiểm tra mạng hoặc thử lại sau.'
    );
    expect(alert).not.toHaveTextContent('Failed to fetch');
    expect(
      screen.queryByText(/Hiện chưa có gói ôn thi trả phí nào đang mở bán/i)
    ).not.toBeInTheDocument();
  });

  it('renders active packages with VND price, discount badge, exam count, and purchase CTA', async () => {
    globalThis.fetch = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          success: true,
          data: [
            {
              id: 1,
              code: 'COMBO_A00_2026',
              name: 'Combo Toán - Lý - Hóa V-SAT 2026',
              description: 'Trọn bộ 15 đề chuẩn cấu trúc V-SAT.',
              packageType: 'COMBO_PACK',
              price: 199000,
              originalPrice: 299000,
              examCount: 15,
              durationDays: 90,
              aiDailyQuota: 30,
              isActive: true
            }
          ]
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      )
    );

    render(
      <MemoryRouter initialEntries={['/pricing']}>
        <FeedbackProvider>
          <PricingPage isAuthenticated={true} userRole="STUDENT" />
        </FeedbackProvider>
      </MemoryRouter>
    );

    expect(await screen.findByText('Combo Toán - Lý - Hóa V-SAT 2026')).toBeInTheDocument();
    expect(screen.getByText('Tiết kiệm 33%')).toBeInTheDocument();
    expect(screen.getByText(/15 đề thi/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Mua gói qua VietQR/i })).toBeInTheDocument();
  });

  it('renders the empty-state card only when API succeeds with zero packages', async () => {
    globalThis.fetch = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ success: true, data: [] }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' }
      })
    );

    render(
      <MemoryRouter initialEntries={['/pricing']}>
        <FeedbackProvider>
          <PricingPage isAuthenticated={false} />
        </FeedbackProvider>
      </MemoryRouter>
    );

    expect(
      await screen.findByText(/Hiện chưa có gói ôn thi trả phí nào đang mở bán/i)
    ).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});
