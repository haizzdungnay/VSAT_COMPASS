import React, { useCallback, useEffect, useRef, useState } from 'react';
import { FeedbackContext, type ConfirmOptions, type ToastType } from './useFeedback';

interface ToastItem {
  id: number;
  type: ToastType;
  message: string;
}

interface PendingConfirm {
  options: ConfirmOptions;
  resolve: (confirmed: boolean) => void;
}

export const FeedbackProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [toasts, setToasts] = useState<ToastItem[]>([]);
  const [pendingConfirm, setPendingConfirm] = useState<PendingConfirm | null>(null);
  const nextToastIdRef = useRef(1);

  const dismissToast = useCallback((id: number) => {
    setToasts(prev => prev.filter(t => t.id !== id));
  }, []);

  const toast = useCallback((type: ToastType, message: string) => {
    const id = nextToastIdRef.current++;
    setToasts(prev => [...prev.slice(-4), { id, type, message }]);
    window.setTimeout(() => {
      setToasts(prev => prev.filter(t => t.id !== id));
    }, 4500);
  }, []);

  const confirm = useCallback((options: ConfirmOptions): Promise<boolean> => {
    return new Promise<boolean>((resolve) => {
      setPendingConfirm(prev => {
        if (prev) {
          prev.resolve(false);
        }
        return { options, resolve };
      });
    });
  }, []);

  const handleConfirmChoice = useCallback((choice: boolean) => {
    setPendingConfirm(prev => {
      if (prev) {
        prev.resolve(choice);
      }
      return null;
    });
  }, []);

  useEffect(() => {
    if (!pendingConfirm) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        handleConfirmChoice(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [pendingConfirm, handleConfirmChoice]);

  const toastStyles: Record<ToastType, { box: string; icon: string }> = {
    success: {
      box: 'bg-emerald-50 border-emerald-300 text-emerald-950',
      icon: 'check_circle'
    },
    error: {
      box: 'bg-rose-50 border-rose-300 text-rose-950',
      icon: 'error'
    },
    warning: {
      box: 'bg-amber-50 border-amber-300 text-amber-950',
      icon: 'warning'
    },
    info: {
      box: 'bg-sky-50 border-sky-300 text-sky-950',
      icon: 'info'
    }
  };

  return (
    <FeedbackContext.Provider value={{ toast, confirm }}>
      {children}

      {/* Toast Stack */}
      {toasts.length > 0 && (
        <div
          className="fixed bottom-4 right-4 z-[90] flex flex-col gap-2 max-w-sm w-[calc(100vw-2rem)] pointer-events-none"
          aria-live="polite"
        >
          {toasts.map(item => {
            const style = toastStyles[item.type];
            return (
              <div
                key={item.id}
                className={`pointer-events-auto rounded-xl border px-3.5 py-2.5 shadow-lg flex items-start gap-2.5 text-xs font-medium ${style.box}`}
              >
                <span className="material-symbols-outlined text-[18px] flex-shrink-0 mt-0.5">
                  {style.icon}
                </span>
                <span className="flex-1 leading-relaxed">{item.message}</span>
                <button
                  type="button"
                  onClick={() => dismissToast(item.id)}
                  className="opacity-70 hover:opacity-100 flex-shrink-0"
                  aria-label="Đóng thông báo"
                >
                  <span className="material-symbols-outlined text-[16px]">close</span>
                </button>
              </div>
            );
          })}
        </div>
      )}

      {/* Confirmation Modal */}
      {pendingConfirm && (
        <div
          className="fixed inset-0 z-[100] bg-black/50 flex items-center justify-center p-4"
          onClick={() => handleConfirmChoice(false)}
        >
          <div
            className="bg-surface-container-lowest rounded-2xl border border-outline-variant/40 shadow-xl max-w-md w-full p-6 space-y-4"
            onClick={(e) => e.stopPropagation()}
            role="dialog"
            aria-modal="true"
            aria-labelledby="feedback-confirm-title"
          >
            <div className="flex items-start gap-3">
              <div
                className={`w-10 h-10 rounded-xl flex items-center justify-center flex-shrink-0 ${
                  pendingConfirm.options.danger
                    ? 'bg-rose-100 text-rose-700'
                    : 'bg-primary/10 text-primary'
                }`}
              >
                <span className="material-symbols-outlined text-[22px]">
                  {pendingConfirm.options.danger ? 'warning' : 'help'}
                </span>
              </div>
              <div className="space-y-1">
                <h3 id="feedback-confirm-title" className="text-base font-bold text-on-surface">
                  {pendingConfirm.options.title}
                </h3>
                <p className="text-xs text-on-surface-variant leading-relaxed">
                  {pendingConfirm.options.message}
                </p>
              </div>
            </div>

            <div className="flex items-center justify-end gap-2.5 pt-2">
              <button
                type="button"
                onClick={() => handleConfirmChoice(false)}
                className="px-4 py-2 rounded-xl border border-outline-variant/40 text-xs font-semibold text-on-surface hover:bg-surface-container-high transition-colors"
              >
                {pendingConfirm.options.cancelText || 'Hủy'}
              </button>
              <button
                type="button"
                onClick={() => handleConfirmChoice(true)}
                className={`px-4 py-2 rounded-xl text-xs font-bold text-white transition-colors ${
                  pendingConfirm.options.danger
                    ? 'bg-rose-600 hover:bg-rose-700'
                    : 'bg-primary hover:bg-primary/90'
                }`}
              >
                {pendingConfirm.options.confirmText || 'Xác nhận'}
              </button>
            </div>
          </div>
        </div>
      )}
    </FeedbackContext.Provider>
  );
};
