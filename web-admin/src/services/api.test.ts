import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  clearAuthSession,
  fetchAdminAuditLogs,
  fetchPublicPackages,
  fetchSessionQuestion,
  formatFriendlyNetworkError,
  getStoredToken,
  getStoredUser,
  loginWithCredentials,
  resolveMediaUrl,
  saveSessionAnswer,
  setAuthSession,
  updateBankQuestion
} from './api';

describe('API client auth, contracts & CBT auto-save reliability', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    clearAuthSession();
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    clearAuthSession();
    vi.restoreAllMocks();
  });

  it('stores and clears auth session cleanly', () => {
    setAuthSession('jwt-abc', 'ref-xyz', {
      id: 42,
      email: 'student@vsat.vn',
      fullName: 'Nguyễn Văn A',
      role: 'STUDENT',
      emailVerified: true
    });
    expect(getStoredToken()).toBe('jwt-abc');
    expect(getStoredUser()?.email).toBe('student@vsat.vn');

    clearAuthSession();
    expect(getStoredToken()).toBeNull();
    expect(getStoredUser()).toBeNull();
  });

  it('returns clear error when loginWithCredentials receives HTTP 401', async () => {
    globalThis.fetch = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ message: 'Email hoặc mật khẩu không đúng.' }), {
        status: 401,
        headers: { 'Content-Type': 'application/json' }
      })
    );

    const result = await loginWithCredentials('bad@vsat.vn', 'wrongpass1');
    expect(result.ok).toBe(false);
    expect(result.error).toContain('Email hoặc mật khẩu không đúng');
    expect(getStoredToken()).toBeNull();
  });

  it('does NOT swallow server errors in saveSessionAnswer (returns { ok: false, error })', async () => {
    setAuthSession('valid-token');
    globalThis.fetch = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ message: 'Phiên thi đã kết thúc' }), {
        status: 409,
        headers: { 'Content-Type': 'application/json' }
      })
    );

    const res = await saveSessionAnswer(101, {
      questionId: 55,
      selectedOptionId: 1,
      timeSpentSeconds: 18
    });

    expect(res.ok).toBe(false);
    expect(res.error).toContain('Phiên thi đã kết thúc');
  });

  it('reports friendly Vietnamese network failure in saveSessionAnswer instead of returning ok: true', async () => {
    setAuthSession('valid-token');
    globalThis.fetch = vi.fn().mockRejectedValue(new TypeError('Failed to fetch'));

    const res = await saveSessionAnswer(101, {
      questionId: 55,
      answerPayload: { a: true, b: false },
      timeSpentSeconds: 12
    });

    expect(res.ok).toBe(false);
    expect(res.error).toContain('Không thể kết nối đến máy chủ');
  });

  it('resolves relative /api/v1/ media URLs against backend origin while preserving absolute URLs', () => {
    const resolved = resolveMediaUrl('/api/v1/media/public/avatar.png');
    expect(resolved).toMatch(/^https?:\/\/.*\/api\/v1\/media\/public\/avatar\.png$/);
    expect(resolveMediaUrl('https://cdn.example.com/q1.png')).toBe('https://cdn.example.com/q1.png');
    expect(resolveMediaUrl(null)).toBeNull();
  });

  it('derives trueFalseItems from options[] in fetchSessionQuestion for TRUE_FALSE questions', async () => {
    setAuthSession('student-jwt');
    globalThis.fetch = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          success: true,
          data: {
            id: 501,
            questionCode: 'VSAT_TF_01',
            questionType: 'TRUE_FALSE',
            content: 'Cho hàm số y = x^2 - 2x.',
            options: [
              { id: 1, optionLabel: 'A', optionText: 'Hàm số đạt cực tiểu tại x = 1' },
              { id: 2, optionLabel: 'B', optionText: 'Đồ thị đi qua gốc tọa độ O(0;0)' },
              { id: 3, optionLabel: 'C', optionText: 'Giá trị nhỏ nhất là -1' },
              { id: 4, optionLabel: 'D', optionText: 'Hàm số nghịch biến trên (1; +∞)' }
            ]
          }
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      )
    );

    const q = await fetchSessionQuestion(99, 501);
    expect(q).not.toBeNull();
    expect(q?.trueFalseItems).toEqual([
      { key: 'a', text: 'Hàm số đạt cực tiểu tại x = 1' },
      { key: 'b', text: 'Đồ thị đi qua gốc tọa độ O(0;0)' },
      { key: 'c', text: 'Giá trị nhỏ nhất là -1' },
      { key: 'd', text: 'Hàm số nghịch biến trên (1; +∞)' }
    ]);
  });

  it('maps actorUserId, actorEmail, actorFullName in fetchAdminAuditLogs', async () => {
    setAuthSession('admin-jwt');
    globalThis.fetch = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          success: true,
          data: {
            content: [
              {
                id: 77,
                actorUserId: 1,
                actorEmail: 'superadmin@vsat.vn',
                actorFullName: 'Super Admin',
                action: 'APPROVE_TX',
                entityType: 'TRANSACTION',
                entityId: 888,
                description: 'Duyệt đơn thủ công',
                createdAt: '2026-06-01T10:00:00Z'
              }
            ],
            totalElements: 1,
            totalPages: 1,
            number: 0,
            size: 25
          }
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      )
    );

    const page = await fetchAdminAuditLogs({ action: 'APPROVE_TX', entityType: 'TRANSACTION' });
    expect(page.content).toHaveLength(1);
    expect(page.content[0].userId).toBe(1);
    expect(page.content[0].userEmail).toBe('superadmin@vsat.vn');
    expect(page.content[0].userFullName).toBe('Super Admin');
    expect(page.content[0].action).toBe('APPROVE_TX');
    expect(page.content[0].entityType).toBe('TRANSACTION');
  });

  it('normalizes options, trueFalseItems, and subjectName in updateBankQuestion', async () => {
    setAuthSession('admin-jwt');
    globalThis.fetch = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          success: true,
          data: {
            id: 301,
            questionCode: 'Q_MATH_301',
            subjectId: 1,
            questionType: 'SINGLE_CHOICE',
            difficulty: 'HARD',
            questionText: 'Giải phương trình 2x = 4',
            status: 'DRAFT',
            lockVersion: 2,
            options: [
              { optionLabel: 'A', optionText: 'x = 1', isCorrect: false },
              { optionLabel: 'B', optionText: 'x = 2', isCorrect: true },
              { optionLabel: 'C', optionText: 'x = 3', isCorrect: false },
              { optionLabel: 'D', optionText: 'x = 4', isCorrect: false }
            ]
          }
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      )
    );

    const updated = await updateBankQuestion(301, {
      subjectId: 1,
      questionType: 'SINGLE_CHOICE',
      questionText: 'Giải phương trình 2x = 4',
      options: [
        { label: 'A', text: 'x = 1', isCorrect: false },
        { label: 'B', text: 'x = 2', isCorrect: true },
        { label: 'C', text: 'x = 3', isCorrect: false },
        { label: 'D', text: 'x = 4', isCorrect: false }
      ]
    });

    expect(updated).not.toBeNull();
    expect(updated?.subjectName).toBe('Toán học');
    expect(updated?.options).toEqual([
      { label: 'A', text: 'x = 1', isCorrect: false },
      { label: 'B', text: 'x = 2', isCorrect: true },
      { label: 'C', text: 'x = 3', isCorrect: false },
      { label: 'D', text: 'x = 4', isCorrect: false }
    ]);
  });

  it('automatically refreshes token on HTTP 401 and retries original request', async () => {
    setAuthSession('expired-access-token', 'valid-refresh-token', {
      id: 1,
      email: 'admin@vsat.vn',
      fullName: 'Admin',
      role: 'SUPER_ADMIN'
    });

    const fetchMock = vi.fn()
      // 1st call: original endpoint returns 401
      .mockResolvedValueOnce(new Response(JSON.stringify({ message: 'Token expired' }), { status: 401 }))
      // 2nd call: /auth/refresh succeeds with fresh access token
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            success: true,
            data: {
              accessToken: 'fresh-access-token',
              refreshToken: 'rotated-refresh-token'
            }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        )
      )
      // 3rd call: retried original endpoint succeeds with new token
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            success: true,
            data: { content: [], totalElements: 0, totalPages: 1, number: 0, size: 25 }
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        )
      );

    globalThis.fetch = fetchMock;

    const result = await fetchAdminAuditLogs();
    expect(result.content).toEqual([]);
    expect(fetchMock).toHaveBeenCalledTimes(3);
    expect(getStoredToken()).toBe('fresh-access-token');

    const retryInit = fetchMock.mock.calls[2][1] as RequestInit;
    const retryHeaders = retryInit.headers as Record<string, string>;
    expect(retryHeaders.Authorization).toBe('Bearer fresh-access-token');
  });

  it('maps raw TypeError: Failed to fetch into friendly Vietnamese network message', async () => {
    expect(formatFriendlyNetworkError(new TypeError('Failed to fetch'))).toBe(
      'Không thể kết nối đến máy chủ. Vui lòng kiểm tra mạng hoặc thử lại sau.'
    );

    globalThis.fetch = vi.fn().mockRejectedValue(new TypeError('Failed to fetch'));
    await expect(fetchPublicPackages()).rejects.toThrow(
      'Không thể kết nối đến máy chủ. Vui lòng kiểm tra mạng hoặc thử lại sau.'
    );
  });
});
