import { useEffect, useRef, useState } from 'react';
import type { StudentSessionInfo } from '../../../types/student-cbt';
import { computeRemainingSeconds } from '../../../utils/cbt';

const WORKER_BLOB_CODE = `
  let timer = null;
  self.onmessage = function(e) {
    if (e.data === 'start') {
      if (timer) clearInterval(timer);
      timer = setInterval(function() {
        self.postMessage('tick');
      }, 1000);
    } else if (e.data === 'stop') {
      if (timer) clearInterval(timer);
      timer = null;
    }
  };
`;

export function useCbtTimer(
  session: Pick<StudentSessionInfo, 'startedAt' | 'deadlineAt'>,
  durationMinutes: number,
  onTimeExpired: () => void,
  isSubmitting = false
): number {
  const [remainingSeconds, setRemainingSeconds] = useState<number>(() =>
    computeRemainingSeconds(session, durationMinutes)
  );
  const workerRef = useRef<Worker | null>(null);
  const expiredRef = useRef<boolean>(false);
  const autoSubmitTimeoutRef = useRef<number | null>(null);
  const onTimeExpiredRef = useRef<() => void>(onTimeExpired);
  const isSubmittingRef = useRef<boolean>(isSubmitting);

  useEffect(() => {
    onTimeExpiredRef.current = onTimeExpired;
    isSubmittingRef.current = isSubmitting;
  });

  useEffect(() => {
    const blob = new Blob([WORKER_BLOB_CODE], { type: 'application/javascript' });
    const workerUrl = URL.createObjectURL(blob);
    const worker = new Worker(workerUrl);
    workerRef.current = worker;

    worker.onmessage = (e: MessageEvent) => {
      if (e.data === 'tick') {
        setRemainingSeconds((prev) => (prev <= 1 ? 0 : prev - 1));
      }
    };

    worker.postMessage('start');

    return () => {
      worker.postMessage('stop');
      worker.terminate();
      if (workerRef.current === worker) {
        workerRef.current = null;
      }
      URL.revokeObjectURL(workerUrl);
    };
  }, []);

  useEffect(() => {
    if (remainingSeconds > 0) {
      return;
    }

    workerRef.current?.postMessage('stop');

    if (expiredRef.current || isSubmittingRef.current) {
      return;
    }

    autoSubmitTimeoutRef.current = window.setTimeout(() => {
      autoSubmitTimeoutRef.current = null;
      if (expiredRef.current || isSubmittingRef.current) {
        return;
      }
      expiredRef.current = true;
      onTimeExpiredRef.current();
    }, 0);

    return () => {
      if (autoSubmitTimeoutRef.current !== null) {
        window.clearTimeout(autoSubmitTimeoutRef.current);
        autoSubmitTimeoutRef.current = null;
      }
    };
  }, [remainingSeconds]);

  return remainingSeconds;
}
