import React from 'react';
import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { clearAuthSession, setAuthSession } from '../../../services/api';
import { useCbtProctoring } from './useCbtProctoring';
import { useCbtSessionSync } from './useCbtSessionSync';
import { useCbtTimer } from './useCbtTimer';

class ControllableMockWorker {
  static instances: ControllableMockWorker[] = [];

  onmessage: ((e: MessageEvent) => void) | null = null;
  postMessage = vi.fn();
  terminate = vi.fn();

  constructor() {
    ControllableMockWorker.instances.push(this);
  }

  emitTick(): void {
    this.onmessage?.({ data: 'tick' } as MessageEvent);
  }
}

function createDeferred<T>(): {
  promise: Promise<T>;
  resolve: (value: T) => void;
  reject: (reason?: unknown) => void;
} {
  let resolveFn: (value: T) => void = () => {
    throw new Error('Deferred resolve not initialized');
  };
  let rejectFn: (reason?: unknown) => void = () => {
    throw new Error('Deferred reject not initialized');
  };
  const promise = new Promise<T>((resolve, reject) => {
    resolveFn = resolve;
    rejectFn = reject;
  });
  return { promise, resolve: resolveFn, reject: rejectFn };
}

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' }
  });
}

const StrictModeWrapper: React.FC<{ children: React.ReactNode }> = ({ children }) => (
  <React.StrictMode>{children}</React.StrictMode>
);

describe('CBT Workspace Hooks (Timer, Proctoring, Session Sync)', () => {
  const originalFetch = globalThis.fetch;
  const originalWorker = globalThis.Worker;
  const originalCreateObjectURL = URL.createObjectURL;
  const originalRevokeObjectURL = URL.revokeObjectURL;

  beforeEach(() => {
    ControllableMockWorker.instances = [];
    setAuthSession('student-jwt');
    localStorage.clear();
    sessionStorage.clear();
    globalThis.Worker = ControllableMockWorker as unknown as typeof Worker;
    URL.createObjectURL = vi.fn(() => 'blob:mock-cbt-worker');
    URL.revokeObjectURL = vi.fn();
  });

  afterEach(() => {
    vi.useRealTimers();
    globalThis.fetch = originalFetch;
    globalThis.Worker = originalWorker;
    URL.createObjectURL = originalCreateObjectURL;
    URL.revokeObjectURL = originalRevokeObjectURL;
    clearAuthSession();
    localStorage.clear();
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  describe('useCbtTimer', () => {
    it('runs cleanly under React.StrictMode, stops the worker, and fires onTimeExpired exactly once when countdown hits 0', () => {
      vi.useFakeTimers();
      const baseNow = new Date('2026-06-01T10:00:00.000Z');
      vi.setSystemTime(baseNow);

      const onTimeExpired = vi.fn();
      const session = {
        startedAt: baseNow.toISOString(),
        deadlineAt: new Date(baseNow.getTime() + 2000).toISOString()
      };

      const { result } = renderHook(
        () => useCbtTimer(session, 60, onTimeExpired),
        { wrapper: StrictModeWrapper }
      );

      expect(result.current).toBe(2);
      const activeWorker = ControllableMockWorker.instances[ControllableMockWorker.instances.length - 1];
      expect(activeWorker).toBeDefined();

      act(() => {
        activeWorker.emitTick();
      });
      expect(result.current).toBe(1);
      expect(onTimeExpired).not.toHaveBeenCalled();

      act(() => {
        activeWorker.emitTick();
      });
      expect(result.current).toBe(0);
      expect(activeWorker.postMessage).toHaveBeenCalledWith('stop');
      expect(onTimeExpired).not.toHaveBeenCalled();

      act(() => {
        vi.advanceTimersByTime(10);
      });
      expect(onTimeExpired).toHaveBeenCalledTimes(1);

      // Extra stray worker ticks must NOT trigger onTimeExpired again
      act(() => {
        activeWorker.emitTick();
        vi.advanceTimersByTime(10);
      });
      expect(onTimeExpired).toHaveBeenCalledTimes(1);
    });

    it('fires onTimeExpired exactly once under React.StrictMode even when initial deadline has already elapsed', () => {
      vi.useFakeTimers();
      const baseNow = new Date('2026-06-01T10:00:00.000Z');
      vi.setSystemTime(baseNow);

      const onTimeExpired = vi.fn();
      const expiredSession = {
        startedAt: new Date(baseNow.getTime() - 60_000).toISOString(),
        deadlineAt: new Date(baseNow.getTime() - 1000).toISOString()
      };

      renderHook(() => useCbtTimer(expiredSession, 60, onTimeExpired), {
        wrapper: StrictModeWrapper
      });

      expect(onTimeExpired).not.toHaveBeenCalled();

      act(() => {
        vi.advanceTimersByTime(10);
      });
      expect(onTimeExpired).toHaveBeenCalledTimes(1);
    });

    it('cancels the scheduled auto-submit timeout cleanly if unmounted before firing', () => {
      vi.useFakeTimers();
      const baseNow = new Date('2026-06-01T10:00:00.000Z');
      vi.setSystemTime(baseNow);

      const onTimeExpired = vi.fn();
      const session = {
        startedAt: baseNow.toISOString(),
        deadlineAt: new Date(baseNow.getTime() + 1000).toISOString()
      };

      const { unmount } = renderHook(() => useCbtTimer(session, 60, onTimeExpired), {
        wrapper: StrictModeWrapper
      });

      const activeWorker = ControllableMockWorker.instances[ControllableMockWorker.instances.length - 1];
      act(() => {
        activeWorker.emitTick();
      });

      // Unmount before setTimeout(..., 0) executes
      unmount();

      act(() => {
        vi.advanceTimersByTime(50);
      });
      expect(onTimeExpired).not.toHaveBeenCalled();
    });
  });

  describe('useCbtProctoring', () => {
    it('tracks 1st/2nd blur & visibility violations and triggers auto-submit once after 3rd violation (1200ms)', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2026-06-01T10:00:00.000Z'));

      const onAutoSubmit = vi.fn();
      const fetchMock = vi.fn().mockImplementation(async () =>
        jsonResponse({ success: true, data: { violationCount: 1, autoSubmitted: false } })
      );
      globalThis.fetch = fetchMock;

      const { result } = renderHook(() =>
        useCbtProctoring({
          sessionId: 801,
          isProctoring: true,
          onAutoSubmit
        })
      );

      // 1st violation: window blur
      await act(async () => {
        window.dispatchEvent(new Event('blur'));
        await Promise.resolve();
      });
      expect(result.current.violationCount).toBe(1);
      expect(result.current.warningModal?.isOpen).toBe(true);
      expect(result.current.warningModal?.count).toBe(1);
      expect(onAutoSubmit).not.toHaveBeenCalled();

      // Advance past 2500ms debounce, 2nd violation: tab hidden
      act(() => {
        vi.advanceTimersByTime(3000);
      });
      Object.defineProperty(document, 'hidden', { configurable: true, value: true });
      await act(async () => {
        document.dispatchEvent(new Event('visibilitychange'));
        await Promise.resolve();
      });
      Object.defineProperty(document, 'hidden', { configurable: true, value: false });
      expect(result.current.violationCount).toBe(2);
      expect(onAutoSubmit).not.toHaveBeenCalled();

      // Advance past 2500ms debounce, 3rd violation: blur -> schedules 1200ms auto-submit
      act(() => {
        vi.advanceTimersByTime(3000);
      });
      await act(async () => {
        window.dispatchEvent(new Event('blur'));
        await Promise.resolve();
      });
      expect(result.current.violationCount).toBe(3);

      act(() => {
        vi.advanceTimersByTime(1199);
      });
      expect(onAutoSubmit).not.toHaveBeenCalled();

      act(() => {
        vi.advanceTimersByTime(1);
      });
      expect(onAutoSubmit).toHaveBeenCalledTimes(1);

      // Subsequent 4th violation must NOT invoke onAutoSubmit a second time
      act(() => {
        vi.advanceTimersByTime(3000);
      });
      await act(async () => {
        window.dispatchEvent(new Event('blur'));
        await Promise.resolve();
      });
      act(() => {
        vi.advanceTimersByTime(2000);
      });
      expect(onAutoSubmit).toHaveBeenCalledTimes(1);
    });

    it('does NOT call onAutoSubmit if unmounted while reportSessionViolation is still in flight', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2026-06-01T10:00:00.000Z'));

      const onAutoSubmit = vi.fn();
      const pendingReport = createDeferred<Response>();
      globalThis.fetch = vi.fn(() => pendingReport.promise);

      const { unmount } = renderHook(() =>
        useCbtProctoring({
          sessionId: 802,
          isProctoring: true,
          onAutoSubmit
        })
      );

      act(() => {
        window.dispatchEvent(new Event('blur'));
      });

      // Unmount while violation HTTP call is still pending
      unmount();

      await act(async () => {
        pendingReport.resolve(
          jsonResponse({ success: true, data: { violationCount: 3, autoSubmitted: true } })
        );
        await Promise.resolve();
      });

      act(() => {
        vi.advanceTimersByTime(5000);
      });
      expect(onAutoSubmit).not.toHaveBeenCalled();
    });

    it('does NOT call onAutoSubmit if unmounted after timeout is scheduled but before 1200ms elapses', async () => {
      vi.useFakeTimers();
      vi.setSystemTime(new Date('2026-06-01T10:00:00.000Z'));

      const onAutoSubmit = vi.fn();
      globalThis.fetch = vi.fn(async () =>
        jsonResponse({ success: true, data: { violationCount: 3, autoSubmitted: true } })
      );

      const { unmount } = renderHook(() =>
        useCbtProctoring({
          sessionId: 803,
          isProctoring: true,
          onAutoSubmit
        })
      );

      await act(async () => {
        window.dispatchEvent(new Event('blur'));
        await Promise.resolve();
      });

      // Timeout is scheduled for 1200ms; unmount at 600ms
      act(() => {
        vi.advanceTimersByTime(600);
      });
      unmount();

      act(() => {
        vi.advanceTimersByTime(2000);
      });
      expect(onAutoSubmit).not.toHaveBeenCalled();
    });
  });

  describe('useCbtSessionSync', () => {
    it('preserves rapid same-tick True/False toggles and bookmark mutations without clobbering', async () => {
      const savedPayloads: Array<Record<string, unknown>> = [];

      globalThis.fetch = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        if (url.endsWith('/sessions/901/answers') && (!init?.method || init.method === 'GET')) {
          return jsonResponse({
            success: true,
            data: [{ questionId: 500, selectedOptionId: 99, bookmarked: false }]
          });
        }
        if (url.endsWith('/sessions/901/audio-plays')) {
          return jsonResponse({ success: true, data: {} });
        }
        if (url.endsWith('/sessions/901/answers') && init?.method === 'POST') {
          if (typeof init.body === 'string') {
            savedPayloads.push(JSON.parse(init.body) as Record<string, unknown>);
          }
          return jsonResponse({ success: true, data: {} });
        }
        return jsonResponse({ success: true, data: {} });
      });

      const { result } = renderHook(() => useCbtSessionSync(901, 501));

      await waitFor(() => {
        expect(result.current.answers[500]?.selectedOptionId).toBe(99);
      });

      // Fire 3 mutations synchronously in the exact same tick before any re-render!
      act(() => {
        result.current.handleToggleTrueFalse('a', true);
        result.current.handleToggleTrueFalse('b', false);
        result.current.handleToggleBookmark();
      });

      expect(result.current.answers[501]?.answerPayload).toEqual({ a: true, b: false });
      expect(result.current.answers[501]?.bookmarked).toBe(true);
      // Concurrent answer for another question MUST also remain intact
      expect(result.current.answers[500]?.selectedOptionId).toBe(99);

      await waitFor(() => {
        expect(savedPayloads.length).toBeGreaterThanOrEqual(3);
      });
      const lastPayload = savedPayloads[savedPayloads.length - 1];
      expect(lastPayload.questionId).toBe(501);
      expect(lastPayload.answerPayload).toEqual({ a: true, b: false });
      expect(lastPayload.bookmarked).toBe(true);
    });

    it('preserves rapid same-tick option selection, matching change, and bookmark toggle', async () => {
      globalThis.fetch = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        if (url.endsWith('/sessions/902/answers') && (!init?.method || init.method === 'GET')) {
          return jsonResponse({ success: true, data: [] });
        }
        if (url.endsWith('/sessions/902/audio-plays')) {
          return jsonResponse({ success: true, data: {} });
        }
        return jsonResponse({ success: true, data: {} });
      });

      const { result, rerender } = renderHook(
        ({ qId }) => useCbtSessionSync(902, qId),
        { initialProps: { qId: 601 } }
      );

      act(() => {
        result.current.handleSelectOption(42);
        result.current.handleToggleBookmark();
      });

      expect(result.current.answers[601]?.selectedOptionId).toBe(42);
      expect(result.current.answers[601]?.bookmarked).toBe(true);

      rerender({ qId: 602 });

      act(() => {
        result.current.handleMatchingChange({ '1': 'A', '2': 'B' });
        result.current.handleToggleBookmark();
      });

      expect(result.current.answers[602]?.answerPayload).toEqual({ '1': 'A', '2': 'B' });
      expect(result.current.answers[602]?.bookmarked).toBe(true);
      expect(result.current.answers[601]?.selectedOptionId).toBe(42);
      expect(result.current.answers[601]?.bookmarked).toBe(true);
    });
  });
});
