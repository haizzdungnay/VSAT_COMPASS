import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { StudentScorecard } from './StudentScorecard';
import type { AiExplanationPayload, StudentSessionInfo } from '../../types/student-cbt';
import { clearAuthSession, setAuthSession } from '../../services/api';

describe('StudentScorecard unreleased answers & TRUE_FALSE rendering', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    setAuthSession('student-jwt');
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    clearAuthSession();
    vi.restoreAllMocks();
  });

  it('hides AI explanation button and displays "Đáp án chưa được công bố" when answersReleased is false', async () => {
    const session: StudentSessionInfo = {
      id: 800,
      examId: 20,
      mode: 'MOCK_EXAM',
      status: 'SUBMITTED',
      score: 8.4,
      rawScore: 126,
      maxRawScore: 150,
      scorePercentage: 84,
      correctCount: 21,
      totalQuestions: 1,
      timeSpentSeconds: 1800,
      orderedQuestionIds: [3001],
      scoreReleased: true,
      answersReleased: false,
      resultPolicy: 'AFTER_WINDOW_SCORE'
    };

    globalThis.fetch = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/sessions/800/questions/3001')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: {
              id: 3001,
              questionCode: 'TF_REV_01',
              questionType: 'TRUE_FALSE',
              content: 'Xét tính đúng sai của hàm số y = sin(x).',
              options: [
                { id: 1, optionLabel: 'a', optionText: 'Hàm số tuần hoàn chu kì 2π' },
                { id: 2, optionLabel: 'b', optionText: 'Tập giá trị là [-1; 1]' }
              ]
            }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      if (url.endsWith('/sessions/800/answers')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: [{ questionId: 3001, answerPayload: { a: true, b: true } }]
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      if (url.includes('/admissions/predict')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: { totalScore: 378, items: [], safeCount: 0, fitCount: 0, riskCount: 0 }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      return new Response(JSON.stringify({ success: true, data: {} }), { status: 200 });
    });

    render(
      <StudentScorecard
        session={session}
        examTitle="Đề khảo sát Toán 2026"
        onReturnToLobby={vi.fn()}
      />
    );

    expect(await screen.findByText('Hàm số tuần hoàn chu kì 2π')).toBeInTheDocument();
    expect(screen.getByText('Tập giá trị là [-1; 1]')).toBeInTheDocument();
    expect(screen.getAllByText(/Đáp án chưa được công bố/i).length).toBeGreaterThanOrEqual(2);
    expect(screen.queryByText(/CHƯA CÓ KEY/i)).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Giải thích bằng AI/i })).not.toBeInTheDocument();
  });

  it('renders SINGLE_CHOICE, MATCHING, and SHORT_ANSWER student answers in neutral styling (no rose incorrect classes) when answersReleased is false', async () => {
    const session: StudentSessionInfo = {
      id: 801,
      examId: 21,
      mode: 'MOCK_EXAM',
      status: 'SUBMITTED',
      score: 7.5,
      rawScore: 112.5,
      maxRawScore: 150,
      scorePercentage: 75,
      correctCount: 19,
      totalQuestions: 3,
      timeSpentSeconds: 1500,
      orderedQuestionIds: [4001, 4002, 4003],
      scoreReleased: true,
      answersReleased: false,
      resultPolicy: 'AFTER_WINDOW_SCORE'
    };

    globalThis.fetch = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/sessions/801/questions/4001')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: {
              id: 4001,
              questionCode: 'MCQ_REV_01',
              questionType: 'SINGLE_CHOICE',
              content: 'Giá trị của 2 + 2 bằng bao nhiêu?',
              options: [
                { id: 101, optionLabel: 'A', optionText: '3' },
                { id: 102, optionLabel: 'B', optionText: '4' }
              ]
            }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      if (url.endsWith('/sessions/801/questions/4002')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: {
              id: 4002,
              questionCode: 'MATCH_REV_01',
              questionType: 'MATCHING',
              content: 'Ghép công thức phù hợp:',
              options: [{ id: 201, optionLabel: '1', optionText: 'Đạo hàm của x^2' }],
              matchingChoices: [{ key: 'A', text: '2x' }]
            }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      if (url.endsWith('/sessions/801/questions/4003')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: {
              id: 4003,
              questionCode: 'SA_REV_01',
              questionType: 'SHORT_ANSWER',
              content: 'Tính diện tích hình vuông cạnh 5.'
            }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      if (url.endsWith('/sessions/801/answers')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: [
              { questionId: 4001, selectedOptionId: 102 },
              { questionId: 4002, answerPayload: { '1': 'A' } },
              { questionId: 4003, answerPayload: { value: '25' } }
            ]
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      if (url.includes('/admissions/predict')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: { totalScore: 337.5, items: [], safeCount: 0, fitCount: 0, riskCount: 0 }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      return new Response(JSON.stringify({ success: true, data: {} }), { status: 200 });
    });

    render(
      <StudentScorecard
        session={session}
        examTitle="Đề khảo sát tổng hợp V-SAT"
        onReturnToLobby={vi.fn()}
      />
    );

    // SINGLE_CHOICE selected option card & "Bạn chọn" badge must be neutral, not rose
    const selectedBadge = await screen.findByText('Bạn chọn');
    expect(selectedBadge.className).not.toMatch(/rose/);
    expect(selectedBadge.className).toContain('bg-primary/15');
    const selectedOptionCard = selectedBadge.closest('.rounded-xl');
    expect(selectedOptionCard).not.toBeNull();
    expect(selectedOptionCard!.className).not.toMatch(/rose/);
    expect(selectedOptionCard!.className).toContain('bg-primary/5');

    // MATCHING student answer pill must be neutral, not rose
    const matchingAnswer = screen.getByText(/Bạn chọn:\s*A/);
    expect(matchingAnswer.className).not.toMatch(/rose/);
    expect(matchingAnswer.className).toContain('bg-primary/5');

    // SHORT_ANSWER student answer chip must be neutral, not rose
    const shortAnswer = screen.getByText('25');
    expect(shortAnswer.className).not.toMatch(/rose/);
    expect(shortAnswer.className).toContain('bg-primary/5');
  });

  it('passes selectedOptionId & AI mode (EXPLAIN/HINT/TRAP_ANALYSIS), renders weak topics, and supports wrong-question redo drill when answersReleased is true', async () => {
    const session: StudentSessionInfo = {
      id: 802,
      examId: 22,
      mode: 'MOCK_EXAM',
      status: 'SUBMITTED',
      score: 5.0,
      rawScore: 75,
      maxRawScore: 150,
      scorePercentage: 50,
      correctCount: 1,
      totalQuestions: 2,
      timeSpentSeconds: 600,
      orderedQuestionIds: [5001, 5002],
      scoreReleased: true,
      answersReleased: true,
      resultPolicy: 'IMMEDIATE'
    };

    const aiBodies: AiExplanationPayload[] = [];
    globalThis.fetch = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.endsWith('/sessions/802/answer-keys')) {
        return new Response(JSON.stringify({
          success: true,
          data: {
            sessionId: 802,
            examId: 22,
            questions: [
              { questionId: 5001, correctOptionIds: [11], explanation: '2+2=4' },
              { questionId: 5002, correctOptionIds: [22], explanation: '3+3=6' }
            ]
          }
        }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      if (url.endsWith('/sessions/802/questions/5001')) {
        return new Response(JSON.stringify({
          success: true,
          data: {
            id: 5001, questionCode: 'Q_WRONG', questionType: 'SINGLE_CHOICE', content: '2 + 2 = ?',
            options: [{ id: 10, optionLabel: 'A', optionText: '3' }, { id: 11, optionLabel: 'B', optionText: '4' }]
          }
        }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      if (url.endsWith('/sessions/802/questions/5002')) {
        return new Response(JSON.stringify({
          success: true,
          data: {
            id: 5002, questionCode: 'Q_RIGHT', questionType: 'SINGLE_CHOICE', content: '3 + 3 = ?',
            options: [{ id: 21, optionLabel: 'A', optionText: '5' }, { id: 22, optionLabel: 'B', optionText: '6' }]
          }
        }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      if (url.endsWith('/sessions/802/answers')) {
        return new Response(JSON.stringify({
          success: true,
          data: [
            { questionId: 5001, selectedOptionId: 10 },
            { questionId: 5002, selectedOptionId: 22 }
          ]
        }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      if (url.includes('/my-stats/weak-topics')) {
        return new Response(JSON.stringify({
          success: true,
          data: [{ topic_id: 3, topic_name: 'Hàm số và khảo sát', correct: 1, total: 5, percentage: 20 }]
        }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      if (url.endsWith('/ai/explain')) {
        aiBodies.push(JSON.parse(String(init?.body || '{}')) as AiExplanationPayload);
        return new Response(JSON.stringify({
          success: true,
          data: { questionId: 5001, explanation: 'Chọn **B** vì $2+2=4$.', cached: false }
        }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      if (url.includes('/admissions/predict')) {
        return new Response(JSON.stringify({
          success: true,
          data: { totalScore: 225, items: [], safeCount: 0, fitCount: 0, riskCount: 0 }
        }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      return new Response(JSON.stringify({ success: true, data: {} }), { status: 200 });
    });

    render(
      <StudentScorecard
        session={session}
        examTitle="Đề kiểm tra AI & Redo"
        onReturnToLobby={vi.fn()}
      />
    );

    expect(await screen.findByText('Hàm số và khảo sát')).toBeInTheDocument();
    expect(await screen.findByText('Q_WRONG')).toBeInTheDocument();

    const hintButtons = await screen.findAllByRole('button', { name: /Gợi ý Socratic/i });
    fireEvent.click(hintButtons[0]);

    await waitFor(() => {
      expect(aiBodies.length).toBe(1);
    });
    expect(aiBodies[0]).toEqual({ questionId: 5001, selectedOptionId: 10, mode: 'HINT' });
    expect(await screen.findByText('Gia sư AI — Gợi ý Socratic từng bước:')).toBeInTheDocument();

    // Filter to wrong questions only (should hide Q_RIGHT)
    fireEvent.click(screen.getByRole('button', { name: /Chỉ câu sai \(1\)/i }));
    expect(screen.getByText('Q_WRONG')).toBeInTheDocument();
    expect(screen.queryByText('Q_RIGHT')).not.toBeInTheDocument();

    // Switch to Redo Drill mode and answer Q_WRONG correctly (B -> 4)
    fireEvent.click(screen.getByRole('button', { name: /Làm lại câu sai/i }));
    expect(await screen.findByText(/Chế độ Làm lại câu sai/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /B\./i }));
    fireEvent.click(screen.getByRole('button', { name: /Kiểm tra lại/i }));
    expect(await screen.findByText(/Chính xác! Bạn đã sửa đúng câu này\./i)).toBeInTheDocument();
  });
});
