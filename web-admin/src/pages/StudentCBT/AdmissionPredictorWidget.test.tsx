import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AdmissionPredictorWidget } from './AdmissionPredictorWidget';
import { clearAuthSession, setAuthSession } from '../../services/api';

describe('AdmissionPredictorWidget filtering, counts, and FIT delta color', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    setAuthSession('student-jwt');
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    clearAuthSession();
    vi.restoreAllMocks();
  });

  it('filters items client-side by selected university, recomputes tier counts, and colors negative FIT delta amber', async () => {
    globalThis.fetch = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          success: true,
          data: {
            totalScore: 315,
            items: [
              {
                id: 1,
                universityCode: 'HUB',
                universityName: 'ĐH Ngân hàng TP.HCM',
                majorCode: '7340201',
                majorName: 'Tài chính - Ngân hàng',
                subjectCombo: 'A00',
                year: 2025,
                cutoffScore: 295,
                delta: 20,
                tier: 'SAFE'
              },
              {
                id: 2,
                universityCode: 'UEL',
                universityName: 'ĐH Kinh tế - Luật',
                majorCode: '7340101',
                majorName: 'Kinh doanh quốc tế',
                subjectCombo: 'A01',
                year: 2025,
                cutoffScore: 320,
                delta: -5,
                tier: 'FIT'
              },
              {
                id: 3,
                universityCode: 'HCMUS',
                universityName: 'ĐH Khoa học Tự nhiên',
                majorCode: '7480201',
                majorName: 'Khoa học máy tính',
                subjectCombo: 'A00',
                year: 2025,
                cutoffScore: 340,
                delta: -25,
                tier: 'RISK'
              }
            ],
            safeCount: 1,
            fitCount: 1,
            riskCount: 1
          }
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      )
    );

    render(<AdmissionPredictorWidget initialScore={315} />);

    // Wait for initial results
    expect(await screen.findByText('Kinh doanh quốc tế')).toBeInTheDocument();
    expect(screen.getByText('Tài chính - Ngân hàng')).toBeInTheDocument();

    // Negative FIT delta (-5.0 đ) must be styled amber, NOT rose
    const fitDeltaEl = screen.getByText('-5.0 đ');
    expect(fitDeltaEl.className).toContain('text-amber-700');
    expect(fitDeltaEl.className).not.toContain('text-rose-600');

    // Select UEL only -> even if backend echoes unfiltered items, client filter narrows strictly to UEL
    const selects = screen.getAllByRole('combobox');
    const uniSelect = selects[1];
    fireEvent.change(uniSelect, { target: { value: 'UEL' } });

    await waitFor(() => {
      expect(screen.getByText('Kinh doanh quốc tế')).toBeInTheDocument();
      expect(screen.queryByText('Tài chính - Ngân hàng')).not.toBeInTheDocument();
      expect(screen.queryByText('Khoa học máy tính')).not.toBeInTheDocument();
    });

    // Total matched majors count updated to 1
    expect(screen.getByText(/Danh sách ngành xét tuyển \(1 kết quả\)/i)).toBeInTheDocument();
  });
});
