import { act, fireEvent, render, renderHook, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ModalShell } from '../components/common/ModalShell';
import { useAsyncResource } from './useAsyncResource';
import { useDebouncedValue } from './useDebouncedValue';
import { useEscapeKey } from './useEscapeKey';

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

describe('Shared hooks & ModalShell primitive', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  describe('useDebouncedValue', () => {
    it('collapses rapid updates into the final value after delayMs and cleans up on unmount', () => {
      vi.useFakeTimers();
      const clearTimeoutSpy = vi.spyOn(window, 'clearTimeout');

      const { result, rerender, unmount } = renderHook(
        ({ value, delay }) => useDebouncedValue(value, delay),
        { initialProps: { value: 'a', delay: 250 } }
      );

      expect(result.current).toBe('a');

      rerender({ value: 'ab', delay: 250 });
      act(() => {
        vi.advanceTimersByTime(150);
      });
      expect(result.current).toBe('a');

      rerender({ value: 'abc', delay: 250 });
      act(() => {
        vi.advanceTimersByTime(150);
      });
      expect(result.current).toBe('a');

      act(() => {
        vi.advanceTimersByTime(100);
      });
      expect(result.current).toBe('abc');

      rerender({ value: 'abcd', delay: 250 });
      unmount();
      expect(clearTimeoutSpy).toHaveBeenCalled();

      act(() => {
        vi.advanceTimersByTime(300);
      });
    });
  });

  describe('useEscapeKey', () => {
    it('fires callback on Escape only when enabled, ignores other keys, and removes listener on unmount', () => {
      const onEscape = vi.fn();
      const removeSpy = vi.spyOn(window, 'removeEventListener');

      const { rerender, unmount } = renderHook(
        ({ enabled, handler }) => useEscapeKey(enabled, handler),
        { initialProps: { enabled: false, handler: onEscape } }
      );

      fireEvent.keyDown(window, { key: 'Escape' });
      expect(onEscape).not.toHaveBeenCalled();

      rerender({ enabled: true, handler: onEscape });
      fireEvent.keyDown(window, { key: 'Enter' });
      fireEvent.keyDown(window, { key: 'a' });
      expect(onEscape).not.toHaveBeenCalled();

      fireEvent.keyDown(window, { key: 'Escape' });
      expect(onEscape).toHaveBeenCalledTimes(1);

      const nextHandler = vi.fn();
      rerender({ enabled: true, handler: nextHandler });
      fireEvent.keyDown(window, { key: 'Escape' });
      expect(nextHandler).toHaveBeenCalledTimes(1);

      unmount();
      expect(removeSpy).toHaveBeenCalledWith('keydown', expect.any(Function));
      fireEvent.keyDown(window, { key: 'Escape' });
      expect(nextHandler).toHaveBeenCalledTimes(1);
    });
  });

  describe('useAsyncResource', () => {
    it('loads async data cleanly and sets user-facing error with optional resetOnError on failure', async () => {
      const fetcher = vi.fn().mockResolvedValueOnce(['Toán', 'Lý']).mockRejectedValueOnce(
        new Error('Mất kết nối DB')
      );

      const { result } = renderHook(() =>
        useAsyncResource(fetcher, [], {
          initialData: [] as string[],
          fallbackError: 'Lỗi mặc định',
          resetOnError: true
        })
      );

      expect(result.current.loading).toBe(true);
      await waitFor(() => {
        expect(result.current.loading).toBe(false);
      });
      expect(result.current.data).toEqual(['Toán', 'Lý']);
      expect(result.current.error).toBeNull();

      await act(async () => {
        await result.current.reload();
      });

      expect(result.current.loading).toBe(false);
      expect(result.current.data).toEqual([]);
      expect(result.current.error).toBe('Mất kết nối DB');
    });

    it('ignores stale out-of-order responses when dependencies change or after unmount', async () => {
      const firstRequest = createDeferred<string>();
      const secondRequest = createDeferred<string>();
      let callIndex = 0;

      const { result, rerender, unmount } = renderHook(
        ({ query }) =>
          useAsyncResource(
            () => {
              callIndex += 1;
              return callIndex === 1 ? firstRequest.promise : secondRequest.promise;
            },
            [query],
            { initialData: '' }
          ),
        { initialProps: { query: 'first' } }
      );

      // Flush deferred start for first request
      await act(async () => {
        await Promise.resolve();
      });
      expect(callIndex).toBe(1);

      rerender({ query: 'second' });
      await act(async () => {
        await Promise.resolve();
      });
      expect(callIndex).toBe(2);

      // Resolve newer request first, then resolve stale older request
      await act(async () => {
        secondRequest.resolve('fresh-result');
        await Promise.resolve();
      });
      await waitFor(() => {
        expect(result.current.data).toBe('fresh-result');
        expect(result.current.loading).toBe(false);
      });

      await act(async () => {
        firstRequest.resolve('stale-result');
        await Promise.resolve();
      });
      expect(result.current.data).toBe('fresh-result');

      // Trigger reload then unmount before resolution -> must not throw or update
      const afterUnmount = createDeferred<string>();
      const { result: unmountResult, unmount: unmountSecond } = renderHook(() =>
        useAsyncResource(() => afterUnmount.promise, [], { initialData: 'init' })
      );
      await act(async () => {
        await Promise.resolve();
      });
      unmountSecond();
      await act(async () => {
        afterUnmount.resolve('late-value');
        await Promise.resolve();
      });
      expect(unmountResult.current.data).toBe('init');
      unmount();
    });

    it('does not fetch and reports loading=false when enabled is false', async () => {
      const fetcher = vi.fn().mockResolvedValue('data');
      const { result } = renderHook(() =>
        useAsyncResource(fetcher, [], { enabled: false, initialData: 'idle' })
      );

      await act(async () => {
        await Promise.resolve();
      });

      expect(fetcher).not.toHaveBeenCalled();
      expect(result.current.loading).toBe(false);
      expect(result.current.error).toBeNull();
      expect(result.current.data).toBe('idle');
    });

    it('clears stale error immediately when enabled transitions from true to false', async () => {
      const nextRequest = createDeferred<string>();
      const fetcher = vi
        .fn<() => Promise<string>>()
        .mockRejectedValueOnce(new Error('Lỗi tải tài nguyên'))
        .mockImplementationOnce(() => nextRequest.promise);

      const { result, rerender } = renderHook(
        ({ enabled }) =>
          useAsyncResource(fetcher, [], {
            enabled,
            initialData: 'idle'
          }),
        { initialProps: { enabled: true } }
      );

      await waitFor(() => {
        expect(result.current.error).toBe('Lỗi tải tài nguyên');
        expect(result.current.loading).toBe(false);
      });

      rerender({ enabled: false });
      expect(result.current.error).toBeNull();
      expect(result.current.loading).toBe(false);

      // Re-enabling must NOT flash the previous stale error while the fresh request is pending
      rerender({ enabled: true });
      expect(result.current.error).toBeNull();

      await act(async () => {
        await Promise.resolve();
      });
      await act(async () => {
        nextRequest.resolve('fresh-data');
        await Promise.resolve();
      });
      await waitFor(() => {
        expect(result.current.data).toBe('fresh-data');
        expect(result.current.error).toBeNull();
        expect(result.current.loading).toBe(false);
      });
    });
  });

  describe('ModalShell', () => {
    it('renders div.fixed.inset-0 backdrop with accessible role=dialog and aria-modal=true', () => {
      const { container } = render(
        <ModalShell
          onClose={vi.fn()}
          ariaLabel="Tạo lịch thi mới"
          header={<h2>Tiêu đề modal</h2>}
          footer={<button type="button">Đóng</button>}
        >
          <p>Nội dung modal</p>
        </ModalShell>
      );

      const backdrop = container.querySelector('div.fixed.inset-0');
      expect(backdrop).not.toBeNull();

      const dialog = screen.getByRole('dialog', { name: 'Tạo lịch thi mới' });
      expect(dialog).toHaveAttribute('aria-modal', 'true');
      expect(screen.getByText('Tiêu đề modal')).toBeInTheDocument();
      expect(screen.getByText('Nội dung modal')).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Đóng' })).toBeInTheDocument();
    });

    it('renders nothing when isOpen is false', () => {
      const { container } = render(
        <ModalShell isOpen={false} onClose={vi.fn()}>
          <p>Ẩn</p>
        </ModalShell>
      );
      expect(container.firstChild).toBeNull();
    });

    it('closes on Escape and backdrop click, ignores clicks inside dialog panel, and respects disableClose', () => {
      const onClose = vi.fn();
      const { container, rerender } = render(
        <ModalShell onClose={onClose} ariaLabel="Modal test">
          <button type="button">Inside button</button>
        </ModalShell>
      );

      const backdrop = container.querySelector('div.fixed.inset-0') as HTMLElement;
      fireEvent.click(screen.getByRole('button', { name: 'Inside button' }));
      expect(onClose).not.toHaveBeenCalled();

      fireEvent.click(backdrop);
      expect(onClose).toHaveBeenCalledTimes(1);

      fireEvent.keyDown(window, { key: 'Escape' });
      expect(onClose).toHaveBeenCalledTimes(2);

      rerender(
        <ModalShell onClose={onClose} disableClose ariaLabel="Modal test">
          <button type="button">Inside button</button>
        </ModalShell>
      );
      fireEvent.click(backdrop);
      fireEvent.keyDown(window, { key: 'Escape' });
      expect(onClose).toHaveBeenCalledTimes(2);

      rerender(
        <ModalShell onClose={onClose} closeOnBackdropClick={false} ariaLabel="Modal test">
          <button type="button">Inside button</button>
        </ModalShell>
      );
      fireEvent.click(backdrop);
      expect(onClose).toHaveBeenCalledTimes(2);
      fireEvent.keyDown(window, { key: 'Escape' });
      expect(onClose).toHaveBeenCalledTimes(3);
    });
  });
});
