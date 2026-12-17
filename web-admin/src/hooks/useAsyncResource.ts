import {
  useCallback,
  useEffect,
  useRef,
  useState,
  type Dispatch,
  type SetStateAction
} from 'react';
import { getErrorMessage } from '../utils/formatters';

export interface UseAsyncResourceOptions<T> {
  initialData?: T;
  enabled?: boolean;
  fallbackError?: string;
  resetOnError?: boolean;
}

export interface UseAsyncResourceResult<T> {
  data: T;
  loading: boolean;
  error: string | null;
  reload: () => Promise<void>;
  setData: Dispatch<SetStateAction<T>>;
}

export function useAsyncResource<T>(
  fetcher: () => Promise<T>,
  deps: readonly unknown[],
  options: UseAsyncResourceOptions<T> & { initialData: T }
): UseAsyncResourceResult<T>;

export function useAsyncResource<T>(
  fetcher: () => Promise<T>,
  deps: readonly unknown[],
  options?: UseAsyncResourceOptions<T>
): UseAsyncResourceResult<T | undefined>;

/**
 * Loads an async resource whenever `deps` change or `reload()` is called.
 * Tracks cancellation, request sequence, and mount state so stale promises
 * never overwrite fresh state after unmount or dependency updates.
 */
export function useAsyncResource<T>(
  fetcher: () => Promise<T>,
  deps: readonly unknown[],
  options?: UseAsyncResourceOptions<T>
): UseAsyncResourceResult<T | undefined> {
  const enabled = options?.enabled ?? true;
  const fallbackError = options?.fallbackError ?? 'Không thể tải dữ liệu từ máy chủ.';
  const resetOnError = options?.resetOnError ?? false;

  const [data, setData] = useState<T | undefined>(options?.initialData);
  const [loading, setLoading] = useState<boolean>(enabled);
  const [error, setError] = useState<string | null>(null);
  const [prevEnabled, setPrevEnabled] = useState<boolean>(enabled);

  if (prevEnabled !== enabled) {
    setPrevEnabled(enabled);
    if (!enabled) {
      setLoading(false);
      setError(null);
    }
  }

  const fetcherRef = useRef(fetcher);
  const fallbackErrorRef = useRef(fallbackError);
  const initialDataRef = useRef(options?.initialData);
  const resetOnErrorRef = useRef(resetOnError);
  const requestIdRef = useRef(0);
  const mountedRef = useRef(true);
  const prevConfigRef = useRef<{ enabled: boolean; deps: readonly unknown[] } | null>(null);

  useEffect(() => {
    fetcherRef.current = fetcher;
    fallbackErrorRef.current = fallbackError;
    resetOnErrorRef.current = resetOnError;
  });

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      requestIdRef.current += 1;
      prevConfigRef.current = null;
    };
  }, []);

  const runFetch = useCallback(async (deferStart: boolean) => {
    const requestId = ++requestIdRef.current;
    if (deferStart) {
      await Promise.resolve();
      if (!mountedRef.current || requestId !== requestIdRef.current) {
        return;
      }
    }
    setLoading(true);
    setError(null);
    try {
      const result = await fetcherRef.current();
      if (!mountedRef.current || requestId !== requestIdRef.current) {
        return;
      }
      setData(result);
      setError(null);
    } catch (err: unknown) {
      if (!mountedRef.current || requestId !== requestIdRef.current) {
        return;
      }
      if (resetOnErrorRef.current) {
        setData(initialDataRef.current);
      }
      setError(getErrorMessage(err, fallbackErrorRef.current));
    } finally {
      if (mountedRef.current && requestId === requestIdRef.current) {
        setLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    const prev = prevConfigRef.current;
    const depsChanged =
      prev === null ||
      prev.enabled !== enabled ||
      prev.deps.length !== deps.length ||
      deps.some((dep, index) => !Object.is(dep, prev.deps[index]));

    if (!depsChanged) {
      return;
    }

    prevConfigRef.current = { enabled, deps: [...deps] };

    if (!enabled) {
      requestIdRef.current += 1;
      return;
    }

    void runFetch(true);
  });

  const reload = useCallback(() => runFetch(false), [runFetch]);

  return {
    data,
    loading: enabled ? loading : false,
    error: enabled ? error : null,
    reload,
    setData
  };
}
