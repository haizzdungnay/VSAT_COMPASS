import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { StudentCBTWorkspace } from './StudentCBTWorkspace';
import type { StudentSessionInfo } from '../../types/student-cbt';
import { clearAuthSession, setAuthSession } from '../../services/api';

class MockWorker {
  onmessage: ((e: MessageEvent) => void) | null = null;
  postMessage = vi.fn();
  terminate = vi.fn();
}

describe('StudentCBTWorkspace keyboard guard & TRUE_FALSE real statement rendering', () => {
  const originalFetch = globalThis.fetch;
  const originalWorker = globalThis.Worker;
  const originalCreateObjectURL = URL.createObjectURL;
  const originalRevokeObjectURL = URL.revokeObjectURL;

  beforeEach(() => {
    setAuthSession('student-jwt');
    localStorage.removeItem('vsat_cbt_answers_700');
    globalThis.Worker = MockWorker as unknown as typeof Worker;
    URL.createObjectURL = vi.fn(() => 'blob:mock-worker');
    URL.revokeObjectURL = vi.fn();
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    globalThis.Worker = originalWorker;
    URL.createObjectURL = originalCreateObjectURL;
    URL.revokeObjectURL = originalRevokeObjectURL;
    clearAuthSession();
    vi.restoreAllMocks();
  });

  const baseSession: StudentSessionInfo = {
    id: 700,
    examId: 10,
    mode: 'MOCK_EXAM',
    status: 'IN_PROGRESS',
    totalQuestions: 2,
    startedAt: new Date().toISOString(),
    deadlineAt: new Date(Date.now() + 3600_000).toISOString(),
    orderedQuestionIds: [1001, 1002]
  };

  it('does NOT jump questions on ArrowLeft/ArrowRight when focused inside SHORT_ANSWER input, and renders real TRUE_FALSE statements from options[]', async () => {
    globalThis.fetch = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/sessions/700/answers')) {
        return new Response(JSON.stringify({ success: true, data: [] }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' }
        });
      }
      if (url.endsWith('/sessions/700/audio-plays')) {
        return new Response(JSON.stringify({ success: true, data: {} }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' }
        });
      }
      if (url.endsWith('/sessions/700/questions/1001')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: {
              id: 1001,
              questionCode: 'SA_01',
              questionType: 'SHORT_ANSWER',
              content: 'Tính giá trị của 15 + 27.'
            }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      if (url.endsWith('/sessions/700/questions/1002')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: {
              id: 1002,
              questionCode: 'TF_02',
              questionType: 'TRUE_FALSE',
              content: 'Xét tính đúng sai của các mệnh đề về tam giác vuông.',
              options: [
                { id: 11, optionLabel: 'a', optionText: 'Tổng ba góc bằng 180 độ' },
                { id: 12, optionLabel: 'b', optionText: 'Cạnh huyền là cạnh lớn nhất' },
                { id: 13, optionLabel: 'c', optionText: 'Có hai góc tù' },
                { id: 14, optionLabel: 'd', optionText: 'Áp dụng định lý Pytago' }
              ]
            }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      return new Response(JSON.stringify({ success: true, data: {} }), { status: 200 });
    });

    render(
      <StudentCBTWorkspace
        session={baseSession}
        examTitle="Đề thi thử Toán V-SAT 2026"
        durationMinutes={90}
        onFinishSession={vi.fn()}
        onExitLobby={vi.fn()}
      />
    );

    // Wait for Q1 (SHORT_ANSWER)
    const input = await screen.findByPlaceholderText('Ví dụ: 12 hoặc 3.5 hoặc -4...');
    expect(screen.getByText('SA_01')).toBeInTheDocument();

    // Focus the input and press ArrowRight / ArrowLeft -> MUST STAY on Q1!
    input.focus();
    expect(document.activeElement).toBe(input);
    fireEvent.keyDown(window, { key: 'ArrowRight' });
    fireEvent.keyDown(window, { key: 'ArrowLeft' });
    expect(screen.getByText('SA_01')).toBeInTheDocument();
    expect(screen.queryByText('TF_02')).not.toBeInTheDocument();

    // Blur input and press ArrowRight -> navigates to Q2 (TRUE_FALSE)
    input.blur();
    fireEvent.keyDown(window, { key: 'ArrowRight' });

    expect(await screen.findByText('TF_02')).toBeInTheDocument();
    // Real statements derived from options[] MUST render, NEVER fake placeholder text!
    expect(screen.getByText('Tổng ba góc bằng 180 độ')).toBeInTheDocument();
    expect(screen.getByText('Cạnh huyền là cạnh lớn nhất')).toBeInTheDocument();
    expect(screen.queryByText(/Mệnh đề a\) của bài toán/i)).not.toBeInTheDocument();
  });

  it('renders clear fallback message instead of fake placeholders when TRUE_FALSE has zero statements', async () => {
    const emptyTfSession: StudentSessionInfo = {
      ...baseSession,
      id: 701,
      totalQuestions: 1,
      orderedQuestionIds: [2001]
    };

    globalThis.fetch = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/sessions/701/questions/2001')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: {
              id: 2001,
              questionCode: 'TF_EMPTY',
              questionType: 'TRUE_FALSE',
              content: 'Câu hỏi Đúng/Sai thiếu mệnh đề',
              options: []
            }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      return new Response(JSON.stringify({ success: true, data: [] }), { status: 200 });
    });

    render(
      <StudentCBTWorkspace
        session={emptyTfSession}
        examTitle="Đề kiểm tra"
        durationMinutes={60}
        onFinishSession={vi.fn()}
        onExitLobby={vi.fn()}
      />
    );

    await waitFor(() => {
      expect(screen.getByText('TF_EMPTY')).toBeInTheDocument();
    });
    expect(
      screen.getByText(/Dữ liệu các mệnh đề Đúng\/Sai của câu hỏi này chưa được tải đầy đủ/i)
    ).toBeInTheDocument();
    expect(screen.queryByText(/Mệnh đề a\) của bài toán/i)).not.toBeInTheDocument();
  });
});
