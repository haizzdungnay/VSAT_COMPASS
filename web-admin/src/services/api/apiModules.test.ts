import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { publishExam as barrelPublishExam } from '../api';
import { predictUniversityAdmission } from './admissions';
import { loginWithCredentials } from './auth';
import { ApiError, authenticatedFetch, unwrapPageResult } from './client';
import {
  mapEntitlement,
  mapPackageDetail,
  mapPackageSummary,
  mapPaymentOrder,
  mapTransaction
} from './commerceMappers';
import { publishExam, updateExam } from './exams';
import {
  buildOptionsForQuestion,
  buildQuestionPayload,
  normalizeFullQuestionItem
} from './questionMappers';
import { clearAuthSession, getStoredRefreshToken, getStoredToken, refreshSession, setAuthSession } from './session';
import { fetchSessionAnswerKeys, recordSessionAudioPlay } from './studentCbt';
import { mapStudentQuestionContent, mapStudentSessionInfo } from './studentCbtMappers';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' }
  });
}

function createDeferred<T>(): { promise: Promise<T>; resolve: (value: T) => void } {
  let resolveFn: (value: T) => void = () => {
    throw new Error('Deferred not initialized');
  };
  const promise = new Promise<T>((resolve) => {
    resolveFn = resolve;
  });
  return { promise, resolve: resolveFn };
}

describe('API modules unit & contract suite', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    clearAuthSession();
    localStorage.clear();
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    clearAuthSession();
    localStorage.clear();
    vi.restoreAllMocks();
  });

  describe('questionMappers', () => {
    it('normalizes SINGLE_CHOICE and derives TRUE_FALSE items from raw options', () => {
      const sc = normalizeFullQuestionItem({
        id: 10,
        subjectId: 1,
        questionType: 'SINGLE_CHOICE',
        questionText: '2 + 2 = ?',
        updatedAt: '2026-06-15T10:20:30Z',
        options: [
          { optionLabel: 'A', optionText: '3', isCorrect: false },
          { optionLabel: 'B', optionText: '4', isCorrect: true }
        ]
      });
      expect(sc.subjectName).toBe('Toán học');
      expect(sc.updatedAt).toBe('2026-06-15');
      expect(sc.options).toEqual([
        { label: 'A', text: '3', isCorrect: false },
        { label: 'B', text: '4', isCorrect: true }
      ]);

      const tf = normalizeFullQuestionItem({
        id: 11,
        subjectId: 3,
        questionType: 'TRUE_FALSE',
        options: [
          { optionLabel: 'A', optionText: 'Mệnh đề 1', isCorrect: true },
          { optionLabel: 'B', optionText: 'Mệnh đề 2', isCorrect: false }
        ]
      });
      expect(tf.trueFalseItems).toEqual([
        { key: 'a', text: 'Mệnh đề 1', isCorrect: true },
        { key: 'b', text: 'Mệnh đề 2', isCorrect: false }
      ]);
    });

    it('splits MATCHING options on ⇄ and derives SHORT_ANSWER key from options[0]', () => {
      const matching = normalizeFullQuestionItem({
        id: 12,
        subjectId: 4,
        questionType: 'MATCHING',
        options: [
          { optionLabel: '1', optionText: 'NaCl ⇄ Muối ăn', isCorrect: true },
          { optionLabel: '2', optionText: 'H2SO4 ⇄ Axit sunfuric', isCorrect: true }
        ]
      });
      expect(matching.matchingPairs).toEqual([
        { left: 'NaCl', right: 'Muối ăn' },
        { left: 'H2SO4', right: 'Axit sunfuric' }
      ]);

      const sa = normalizeFullQuestionItem({
        id: 13,
        subjectId: 1,
        questionType: 'SHORT_ANSWER',
        options: [{ optionLabel: 'A', optionText: '42.5', isCorrect: true }]
      });
      expect(sa.shortAnswerKey).toEqual({ acceptedAnswer: '42.5', tolerance: 0, unit: '' });
    });

    it('falls back audioUrl, audioObjectKey, and maxPlays from questionGroup and sets audioProtected', () => {
      const listening = normalizeFullQuestionItem({
        id: 14,
        subjectId: 2,
        questionType: 'SINGLE_CHOICE',
        questionGroupId: 50,
        questionGroup: {
          id: 50,
          audioUrl: '/api/v1/media/public/part1.mp3',
          audioObjectKey: 'listening/part1.mp3',
          maxPlays: 3
        }
      });

      expect(listening.audioUrl).toBe('/api/v1/media/public/part1.mp3');
      expect(listening.audioObjectKey).toBe('listening/part1.mp3');
      expect(listening.maxPlays).toBe(3);
      expect(listening.questionGroup?.audioProtected).toBe(true);

      const fallbackAudio = normalizeFullQuestionItem(
        { id: 15, subjectId: 2, questionType: 'SINGLE_CHOICE' },
        { audioUrl: 'https://cdn.vsat.vn/audio.mp3', maxPlays: 2 }
      );
      expect(fallbackAudio.audioUrl).toBe('https://cdn.vsat.vn/audio.mp3');
      expect(fallbackAudio.questionGroup?.audioProtected).toBe(false);
    });

    it('builds options payloads accurately for all 4 V-SAT question types', () => {
      expect(
        buildOptionsForQuestion({
          questionType: 'SINGLE_CHOICE',
          options: [
            { label: 'A', text: '1', isCorrect: false },
            { label: 'B', text: '2', isCorrect: true }
          ]
        })
      ).toEqual([
        { optionLabel: 'A', optionText: '1', isCorrect: false, displayOrder: 1 },
        { optionLabel: 'B', optionText: '2', isCorrect: true, displayOrder: 2 }
      ]);

      expect(
        buildOptionsForQuestion({
          questionType: 'TRUE_FALSE',
          trueFalseItems: [
            { key: 'A', text: 'Đúng', isCorrect: true },
            { key: 'B', text: 'Sai', isCorrect: false }
          ]
        })
      ).toEqual([
        { optionLabel: 'a', optionText: 'Đúng', isCorrect: true, displayOrder: 1 },
        { optionLabel: 'b', optionText: 'Sai', isCorrect: false, displayOrder: 2 }
      ]);

      expect(
        buildOptionsForQuestion({
          questionType: 'MATCHING',
          matchingPairs: [{ left: 'Đạo hàm x^2', right: '2x' }]
        })
      ).toEqual([{ optionLabel: '1', optionText: 'Đạo hàm x^2 ⇄ 2x', isCorrect: true, displayOrder: 1 }]);

      expect(
        buildOptionsForQuestion({
          questionType: 'SHORT_ANSWER',
          shortAnswerKey: { acceptedAnswer: '3.14' }
        })
      ).toEqual([{ optionLabel: 'A', optionText: '3.14', isCorrect: true, displayOrder: 1 }]);
    });

    it('builds create vs update payloads and omits audioUrl when protected audioObjectKey is present', () => {
      const createPayload = buildQuestionPayload(
        {
          questionText: 'Nghe đoạn hội thoại',
          audioUrl: 'https://cdn.vsat.vn/temp.mp3',
          audioObjectKey: 'protected/listen_01.mp3',
          maxPlays: 2
        },
        true
      );
      expect(createPayload.subjectId).toBe(1);
      expect(createPayload.difficulty).toBe('MEDIUM');
      expect(createPayload.questionType).toBe('SINGLE_CHOICE');
      expect(createPayload.audioObjectKey).toBe('protected/listen_01.mp3');
      expect(createPayload.audioUrl).toBeUndefined();

      const updatePayload = buildQuestionPayload(
        {
          questionText: 'Cập nhật nội dung',
          audioUrl: 'https://cdn.vsat.vn/public.mp3',
          lockVersion: 4
        },
        false
      );
      expect(updatePayload.subjectId).toBeUndefined();
      expect(updatePayload.audioUrl).toBe('https://cdn.vsat.vn/public.mp3');
      expect(updatePayload.lockVersion).toBe(4);
    });
  });

  describe('exams.ts & barrel publishExam', () => {
    it('throws role-restricted ApiError(403) on publishExam 403 and NEVER calls submit-review', async () => {
      setAuthSession('content-admin-jwt');
      const fetchMock = vi
        .fn()
        .mockResolvedValue(jsonResponse({ message: 'Forbidden' }, 403));
      globalThis.fetch = fetchMock;

      await expect(barrelPublishExam(42)).rejects.toMatchObject({
        name: 'ApiError',
        status: 403,
        message: 'Chỉ Quản trị cấp cao mới được phát hành đề'
      });

      await expect(publishExam(42)).rejects.toBeInstanceOf(ApiError);

      const calledUrls = fetchMock.mock.calls.map((call) => String(call[0]));
      expect(calledUrls).toHaveLength(2);
      expect(calledUrls.every((url) => url.endsWith('/admin/exams/42/publish'))).toBe(true);
      expect(calledUrls.some((url) => url.includes('submit-review'))).toBe(false);
    });

    it('throws ApiError(status=409, code=CONCURRENT_MODIFICATION) on optimistic-lock conflict in updateExam', async () => {
      setAuthSession('admin-jwt');
      globalThis.fetch = vi.fn().mockResolvedValue(
        jsonResponse({ error: { message: 'Đề thi đã bị sửa bởi người khác' } }, 409)
      );

      let caught: unknown;
      try {
        await updateExam(77, { title: 'Đề Toán mới', lockVersion: 1 });
      } catch (err: unknown) {
        caught = err;
      }

      expect(caught).toBeInstanceOf(ApiError);
      const apiErr = caught as ApiError;
      expect(apiErr.status).toBe(409);
      expect(apiErr.code).toBe('CONCURRENT_MODIFICATION');
      expect(apiErr.message).toBe('Đề thi đã bị sửa bởi người khác');
    });
  });

  describe('client.ts unwrapPageResult', () => {
    it('normalizes Spring Page payloads with optional item mapper', () => {
      const result = unwrapPageResult(
        {
          content: [{ id: 1 }, { id: 2 }],
          totalElements: 42,
          totalPages: 5,
          number: 2,
          size: 10
        },
        { page: 0, size: 20 },
        (item) => `item-${item.id}`
      );

      expect(result).toEqual({
        content: ['item-1', 'item-2'],
        totalElements: 42,
        totalPages: 5,
        page: 2,
        size: 10
      });
    });

    it('normalizes plain array envelopes and nullish fallbacks cleanly', () => {
      const fromArray = unwrapPageResult([10, 20, 30], { page: 0, size: 10 }, (n) => n * 2);
      expect(fromArray).toEqual({
        content: [20, 40, 60],
        totalElements: 3,
        totalPages: 1,
        page: 0,
        size: 10
      });

      const fromEmpty = unwrapPageResult<number>(null, { page: 1, size: 25, emptyTotalPages: 0 });
      expect(fromEmpty).toEqual({
        content: [],
        totalElements: 0,
        totalPages: 0,
        page: 1,
        size: 25
      });
    });
  });

  describe('studentCbtMappers & studentCbt', () => {
    it('maps student session info with defaults and overrides, and strips matching answer half for CBT students', () => {
      const mapped = mapStudentSessionInfo(
        {
          id: 501,
          examId: 9,
          orderedQuestionIds: [1, 2, 3],
          scoreReleased: true,
          answersReleased: false
        },
        { status: 'IN_PROGRESS', proctoringEnabled: true }
      );
      expect(mapped.id).toBe(501);
      expect(mapped.mode).toBe('MOCK_EXAM');
      expect(mapped.status).toBe('IN_PROGRESS');
      expect(mapped.proctoringEnabled).toBe(true);
      expect(mapped.deadlineAt).toBeNull();
      expect(mapped.orderedQuestionIds).toEqual([1, 2, 3]);

      const matchingQ = mapStudentQuestionContent({
        id: 88,
        questionType: 'MATCHING',
        content: 'Ghép cột A với cột B',
        options: [{ id: 1, optionLabel: '1', optionText: 'Công thức nước ⇄ H2O' }]
      });
      expect(matchingQ.options?.[0].optionText).toBe('Công thức nước');
    });

    it('throws ApiError(status=403, code=RESULT_NOT_RELEASED) from fetchSessionAnswerKeys', async () => {
      setAuthSession('student-jwt');
      globalThis.fetch = vi.fn().mockResolvedValue(
        jsonResponse({ message: 'Chờ kết thúc ca thi để xem đáp án' }, 403)
      );

      await expect(fetchSessionAnswerKeys(900)).rejects.toMatchObject({
        name: 'ApiError',
        status: 403,
        code: 'RESULT_NOT_RELEASED',
        message: 'Chờ kết thúc ca thi để xem đáp án'
      });
    });

    it('throws ApiError(status=409) when recordSessionAudioPlay exhausts quota', async () => {
      setAuthSession('student-jwt');
      globalThis.fetch = vi.fn().mockResolvedValue(
        jsonResponse(
          { error: { code: 'AUDIO_QUOTA_EXCEEDED', message: 'Bạn đã dùng hết 2 lượt nghe.' } },
          409
        )
      );

      await expect(recordSessionAudioPlay(900, 'group_10')).rejects.toMatchObject({
        name: 'ApiError',
        status: 409,
        code: 'AUDIO_QUOTA_EXCEEDED',
        message: 'Bạn đã dùng hết 2 lượt nghe.'
      });
    });
  });

  describe('admissions.ts', () => {
    it('normalizes both items/tier and legacy predictions/classification envelopes', async () => {
      setAuthSession('student-jwt');
      globalThis.fetch = vi
        .fn()
        .mockResolvedValueOnce(
          jsonResponse({
            success: true,
            data: {
              totalScore: '360',
              subjectCombo: 'A00',
              items: [
                {
                  id: 1,
                  universityCode: 'CTU',
                  universityName: 'ĐH Cần Thơ',
                  majorCode: '7480201',
                  majorName: 'Công nghệ thông tin',
                  subjectCombo: 'A00',
                  year: 2025,
                  cutoffScore: 330,
                  delta: 30,
                  tier: 'SAFE'
                }
              ]
            }
          })
        )
        .mockResolvedValueOnce(
          jsonResponse({
            success: true,
            data: {
              predictions: [
                {
                  benchmarkId: '22',
                  universityCode: 'UEH',
                  universityName: 'ĐH Kinh tế TP.HCM',
                  majorCode: '7340101',
                  majorName: 'Quản trị kinh doanh',
                  subjectCombo: 'A01',
                  cutoffScore: '365',
                  delta: '-5',
                  classification: 'FIT'
                },
                {
                  benchmarkId: '23',
                  universityCode: 'HCMUT',
                  universityName: 'ĐH Bách Khoa',
                  majorCode: '7480101',
                  majorName: 'Khoa học máy tính',
                  subjectCombo: 'A01',
                  cutoffScore: '405',
                  delta: '-45',
                  classification: 'RISK'
                }
              ]
            }
          })
        );

      const modern = await predictUniversityAdmission({ totalScore: 360, subjectCombo: 'A00' });
      expect(modern.totalScore).toBe(360);
      expect(modern.safeCount).toBe(1);
      expect(modern.fitCount).toBe(0);
      expect(modern.riskCount).toBe(0);
      expect(modern.items[0].tier).toBe('SAFE');

      const legacy = await predictUniversityAdmission({ totalScore: 360, subjectCombo: 'A01' });
      expect(legacy.totalScore).toBe(360);
      expect(legacy.subjectCombo).toBe('A01');
      expect(legacy.safeCount).toBe(0);
      expect(legacy.fitCount).toBe(1);
      expect(legacy.riskCount).toBe(1);
      expect(legacy.items[0]).toMatchObject({ id: 22, tier: 'FIT', cutoffScore: 365, delta: -5 });
      expect(legacy.items[1]).toMatchObject({ id: 23, tier: 'RISK', year: 2025 });
    });
  });

  describe('commerceMappers.ts', () => {
    it('maps package summary and detail with numeric coercion and nested exams', () => {
      const summary = mapPackageSummary({
        id: '5',
        code: 'PACK_A00',
        name: 'Gói A00',
        price: '199000',
        originalPrice: '299000',
        examCount: '10',
        durationDays: '60',
        aiDailyQuota: null
      });
      expect(summary).toMatchObject({
        id: 5,
        packageType: 'COMBO_PACK',
        price: 199000,
        originalPrice: 299000,
        examCount: 10,
        durationDays: 60,
        aiDailyQuota: null,
        isActive: true
      });

      const detail = mapPackageDetail({
        id: '5',
        code: 'PACK_A00',
        name: 'Gói A00',
        isActive: false,
        exams: [{ id: '101', title: 'Đề Toán 1', subjectId: '1', price: '49000' }]
      });
      expect(detail.isActive).toBe(false);
      expect(detail.exams).toEqual([
        {
          id: 101,
          examCode: 'VSAT_101',
          title: 'Đề Toán 1',
          subjectId: 1,
          difficulty: undefined,
          pricingType: undefined,
          price: 49000
        }
      ]);
    });

    it('maps payment orders, transactions, and user entitlements with legacy field fallbacks', () => {
      const order = mapPaymentOrder({
        id: '88',
        transactionCode: 'TX_88',
        amount: '99000',
        qrUrl: 'https://img.vietqr.io/qr88.png'
      });
      expect(order.transactionId).toBe(88);
      expect(order.orderCode).toBe('TX_88');
      expect(order.status).toBe('PENDING');
      expect(order.paymentMethod).toBe('VIETQR');
      expect(order.qrImageUrl).toBe('https://img.vietqr.io/qr88.png');
      expect(order.qrUrl).toBe('https://img.vietqr.io/qr88.png');

      const tx = mapTransaction({
        id: '90',
        transactionCode: 'TX_90',
        userId: '7',
        amount: '150000',
        receivedAmount: '150000',
        status: 'COMPLETED',
        packageId: '3'
      });
      expect(tx).toMatchObject({
        id: 90,
        userId: 7,
        transactionType: 'PACKAGE',
        amount: 150000,
        receivedAmount: 150000,
        status: 'COMPLETED',
        packageId: 3,
        examId: null
      });

      const entitlement = mapEntitlement({
        id: '12',
        userId: '7',
        examId: '44',
        examCode: 'VSAT_MATH_44',
        maxAttempts: '3',
        active: true
      });
      expect(entitlement).toMatchObject({
        id: 12,
        userId: 7,
        examId: 44,
        maxAttempts: 3,
        usedAttempts: 0,
        active: true,
        revokedAt: null
      });
    });
  });

  describe('session.ts & auth.ts concurrency coalescing', () => {
    it('coalesces concurrent 401 token refreshes into a single /auth/refresh HTTP call', async () => {
      setAuthSession('expired-jwt', 'valid-refresh', {
        id: 1,
        email: 'admin@vsat.vn',
        fullName: 'Admin',
        role: 'SUPER_ADMIN'
      });

      const refreshDeferred = createDeferred<Response>();
      let refreshCalls = 0;

      globalThis.fetch = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        if (url.endsWith('/auth/refresh')) {
          refreshCalls += 1;
          return refreshDeferred.promise;
        }
        const headers = (init?.headers ?? {}) as Record<string, string>;
        if (headers.Authorization === 'Bearer expired-jwt') {
          return jsonResponse({ message: 'Expired' }, 401);
        }
        return jsonResponse({ success: true, data: { ok: true } }, 200);
      });

      const req1 = authenticatedFetch('http://localhost:18080/api/v1/admin/exams');
      const req2 = authenticatedFetch('http://localhost:18080/api/v1/admin/users');
      const directRefresh = refreshSession();

      // Let both 401s reach refreshSession()
      await vi.waitFor(() => {
        expect(refreshCalls).toBe(1);
      });

      refreshDeferred.resolve(
        jsonResponse({
          success: true,
          data: {
            accessToken: 'coalesced-fresh-jwt',
            refreshToken: 'rotated-refresh'
          }
        })
      );

      const [res1, res2, refreshedToken] = await Promise.all([req1, req2, directRefresh]);
      expect(refreshCalls).toBe(1);
      expect(res1.status).toBe(200);
      expect(res2.status).toBe(200);
      expect(refreshedToken).toBe('coalesced-fresh-jwt');
      expect(getStoredToken()).toBe('coalesced-fresh-jwt');
      expect(getStoredRefreshToken()).toBe('rotated-refresh');
    });

    it('deduplicates concurrent loginWithCredentials requests for the same normalized email', async () => {
      const loginDeferred = createDeferred<Response>();
      let loginCalls = 0;

      globalThis.fetch = vi.fn(async () => {
        loginCalls += 1;
        if (loginCalls === 1) {
          return loginDeferred.promise;
        }
        return jsonResponse({
          success: true,
          data: {
            accessToken: 'second-jwt',
            user: { id: 2, email: 'student@vsat.vn', fullName: 'Học sinh', role: 'STUDENT' }
          }
        });
      });

      const first = loginWithCredentials('Student@VSAT.vn', 'Vsat2026!');
      const duplicate = loginWithCredentials('  student@vsat.vn ', 'Vsat2026!');
      expect(loginCalls).toBe(1);

      loginDeferred.resolve(
        jsonResponse({
          success: true,
          data: {
            accessToken: 'first-jwt',
            refreshToken: 'first-refresh',
            user: { id: 2, email: 'student@vsat.vn', fullName: 'Học sinh', role: 'STUDENT' }
          }
        })
      );

      const [r1, r2] = await Promise.all([first, duplicate]);
      expect(r1.ok).toBe(true);
      expect(r2.ok).toBe(true);
      expect(r1.user?.email).toBe('student@vsat.vn');
      expect(loginCalls).toBe(1);

      // Once settled, a subsequent login triggers a fresh HTTP request
      const third = await loginWithCredentials('student@vsat.vn', 'Vsat2026!');
      expect(third.ok).toBe(true);
      expect(loginCalls).toBe(2);
    });
  });
});
