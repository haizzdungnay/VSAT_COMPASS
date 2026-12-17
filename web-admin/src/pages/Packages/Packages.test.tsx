import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { PackagesPage } from './index';
import { FeedbackProvider } from '../../components/common/FeedbackProvider';
import { clearAuthSession, setAuthSession } from '../../services/api';

const SAMPLE_PACKAGE = {
  id: 10,
  code: 'PKG_COMBO_2026',
  name: 'Combo Toán - Anh V-SAT 2026',
  description: 'Gói luyện thi chuẩn cấu trúc',
  packageType: 'COMBO_PACK',
  subjectId: 1,
  price: 199000,
  originalPrice: 299000,
  examCount: 2,
  durationDays: 90,
  aiDailyQuota: 20,
  isActive: true
};

const SAMPLE_EXAMS = [
  {
    id: 101,
    examCode: 'VSAT_MATH_01',
    title: 'Đề thi thử Toán 01',
    subjectId: 1,
    subjectName: 'Toán học',
    questionCount: 25,
    durationMinutes: 90,
    difficulty: 'MEDIUM',
    status: 'PUBLISHED'
  },
  {
    id: 102,
    examCode: 'VSAT_ENG_01',
    title: 'Đề thi thử Tiếng Anh 01',
    subjectId: 2,
    subjectName: 'Tiếng Anh',
    questionCount: 25,
    durationMinutes: 60,
    difficulty: 'MEDIUM',
    status: 'PUBLISHED'
  }
];

function renderPackagesPage() {
  return render(
    <FeedbackProvider>
      <PackagesPage />
    </FeedbackProvider>
  );
}

describe('PackagesPage edit modal race guard & optional field clearing', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    setAuthSession('super-admin-jwt', undefined, {
      id: 1,
      email: 'superadmin@vsat.vn',
      fullName: 'Super Admin',
      role: 'SUPER_ADMIN',
      emailVerified: true
    });
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    clearAuthSession();
    vi.restoreAllMocks();
  });

  it('disables Submit while fetchAdminPackageDetail is loading and on error until retry succeeds', async () => {
    let resolveDetail!: (res: Response) => void;
    let detailCallCount = 0;

    globalThis.fetch = vi.fn((input: RequestInfo | URL) => {
      const url = String(input);
      if (url.includes('/admin/packages/10')) {
        detailCallCount += 1;
        if (detailCallCount === 1) {
          return new Promise<Response>((resolve) => {
            resolveDetail = resolve;
          });
        }
        return Promise.resolve(
          new Response(
            JSON.stringify({
              success: true,
              data: {
                ...SAMPLE_PACKAGE,
                exams: [
                  { id: 101, examCode: 'VSAT_MATH_01', title: 'Đề thi thử Toán 01', subjectId: 1 }
                ]
              }
            }),
            { status: 200, headers: { 'Content-Type': 'application/json' } }
          )
        );
      }
      if (url.includes('/admin/packages')) {
        return Promise.resolve(
          new Response(
            JSON.stringify({
              success: true,
              data: { content: [SAMPLE_PACKAGE], totalElements: 1, totalPages: 1, number: 0, size: 50 }
            }),
            { status: 200, headers: { 'Content-Type': 'application/json' } }
          )
        );
      }
      if (url.includes('/admin/exams')) {
        return Promise.resolve(
          new Response(
            JSON.stringify({
              success: true,
              data: { content: SAMPLE_EXAMS, totalElements: 2, totalPages: 1 }
            }),
            { status: 200, headers: { 'Content-Type': 'application/json' } }
          )
        );
      }
      return Promise.resolve(new Response(JSON.stringify({ success: true, data: [] }), { status: 200 }));
    });

    renderPackagesPage();

    const editBtn = await screen.findByRole('button', { name: 'Chỉnh sửa' });
    fireEvent.click(editBtn);

    // While detail fetch is pending, loading message is shown and Submit is disabled
    expect(screen.getByText(/Đang tải danh sách đề thi trong gói/i)).toBeInTheDocument();
    const loadingSubmitBtn = screen.getByRole('button', { name: /Đang tải đề/i });
    expect(loadingSubmitBtn).toBeDisabled();

    // Simulate detail fetch failure -> error banner + Retry button appear and Submit stays disabled
    resolveDetail(
      new Response(
        JSON.stringify({
          success: false,
          error: { message: 'Lỗi mạng khi tải chi tiết gói' }
        }),
        { status: 500, headers: { 'Content-Type': 'application/json' } }
      )
    );

    const errorAlert = await screen.findByRole('alert');
    expect(errorAlert).toHaveTextContent('Lỗi mạng khi tải chi tiết gói');
    const saveBtnDuringError = screen.getByRole('button', { name: 'Lưu thay đổi' });
    expect(saveBtnDuringError).toBeDisabled();

    // Retry succeeds -> exam #101 is checked and Submit becomes enabled
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }));

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Lưu thay đổi' })).toBeEnabled();
    });
    expect(screen.getByText(/1 đã chọn/i)).toBeInTheDocument();
  });

  it('sends clearOriginalPrice: true and preserves loaded examIds when clearing originalPrice in edit modal', async () => {
    let capturedUpdateBody: Record<string, unknown> | null = null;

    globalThis.fetch = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const method = (init?.method || 'GET').toUpperCase();

      if (url.includes('/admin/packages/10') && method === 'GET') {
        return new Response(
          JSON.stringify({
            success: true,
            data: {
              ...SAMPLE_PACKAGE,
              exams: [
                { id: 101, examCode: 'VSAT_MATH_01', title: 'Đề thi thử Toán 01', subjectId: 1 },
                { id: 102, examCode: 'VSAT_ENG_01', title: 'Đề thi thử Tiếng Anh 01', subjectId: 2 }
              ]
            }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }

      if (url.includes('/admin/packages/10') && method === 'PUT') {
        capturedUpdateBody = JSON.parse(String(init?.body || '{}'));
        return new Response(
          JSON.stringify({
            success: true,
            data: {
              ...SAMPLE_PACKAGE,
              originalPrice: null,
              exams: [
                { id: 101, examCode: 'VSAT_MATH_01', title: 'Đề thi thử Toán 01', subjectId: 1 },
                { id: 102, examCode: 'VSAT_ENG_01', title: 'Đề thi thử Tiếng Anh 01', subjectId: 2 }
              ]
            }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }

      if (url.includes('/admin/packages')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: { content: [SAMPLE_PACKAGE], totalElements: 1, totalPages: 1, number: 0, size: 50 }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }

      if (url.includes('/admin/exams')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: { content: SAMPLE_EXAMS, totalElements: 2, totalPages: 1 }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }

      return new Response(JSON.stringify({ success: true, data: [] }), { status: 200 });
    });

    renderPackagesPage();

    const editBtn = await screen.findByRole('button', { name: 'Chỉnh sửa' });
    fireEvent.click(editBtn);

    const saveBtn = await screen.findByRole('button', { name: 'Lưu thay đổi' });
    await waitFor(() => {
      expect(saveBtn).toBeEnabled();
    });

    const originalPriceInput = screen.getByLabelText('Giá gốc gạch ngang (VNĐ)');
    fireEvent.change(originalPriceInput, { target: { value: '' } });

    fireEvent.click(saveBtn);

    await waitFor(() => {
      expect(capturedUpdateBody).not.toBeNull();
    });
    expect(capturedUpdateBody).toMatchObject({
      originalPrice: null,
      clearOriginalPrice: true,
      examIds: [101, 102]
    });
  });
});
