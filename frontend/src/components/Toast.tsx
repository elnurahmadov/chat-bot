import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { t } from '../i18n';

type ToastKind = 'success' | 'error' | 'info';

interface ToastItem {
  id: number;
  kind: ToastKind;
  text: string;
}

/** How long a notification stays on the screen. Errors stay longer so they can be read. */
const DURATION_MS: Record<ToastKind, number> = {
  success: 4000,
  info: 4000,
  error: 7000,
};

interface ToastApi {
  success: (text: string) => void;
  error: (text: string) => void;
  info: (text: string) => void;
}

const ToastContext = createContext<ToastApi | null>(null);

/**
 * Short-lived notifications: each one appears in the corner of the screen and disappears by itself after a while
 * (or when its close button is pressed). The same text shown again restarts its timer instead of being duplicated.
 */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<ToastItem[]>([]);
  const timers = useRef(new Map<number, number>());
  const nextId = useRef(1);
  // Mirrors `toasts` so show() can find a duplicate without a side effect inside a state updater
  const shown = useRef<ToastItem[]>([]);

  const dismiss = useCallback((id: number) => {
    window.clearTimeout(timers.current.get(id));
    timers.current.delete(id);
    shown.current = shown.current.filter((toast) => toast.id !== id);
    setToasts(shown.current);
  }, []);

  const schedule = useCallback(
    (id: number, kind: ToastKind) => {
      window.clearTimeout(timers.current.get(id));
      timers.current.set(
        id,
        window.setTimeout(() => dismiss(id), DURATION_MS[kind]),
      );
    },
    [dismiss],
  );

  const show = useCallback(
    (kind: ToastKind, text: string) => {
      const same = shown.current.find((toast) => toast.kind === kind && toast.text === text);
      if (same) {
        schedule(same.id, kind);
        return;
      }
      const id = nextId.current++;
      shown.current = [...shown.current, { id, kind, text }];
      setToasts(shown.current);
      schedule(id, kind);
    },
    [schedule],
  );

  useEffect(() => {
    const map = timers.current;
    return () => map.forEach((timer) => window.clearTimeout(timer));
  }, []);

  const api = useMemo<ToastApi>(
    () => ({
      success: (text) => show('success', text),
      error: (text) => show('error', text),
      info: (text) => show('info', text),
    }),
    [show],
  );

  return (
    <ToastContext.Provider value={api}>
      {children}
      <div className="toasts" aria-live="polite">
        {toasts.map((toast) => (
          <div
            key={toast.id}
            className={`toast toast--${toast.kind}`}
            role={toast.kind === 'error' ? 'alert' : 'status'}
            onMouseEnter={() => window.clearTimeout(timers.current.get(toast.id))}
            onMouseLeave={() => schedule(toast.id, toast.kind)}
          >
            <span className="toast__icon" aria-hidden="true">
              {toast.kind === 'success' ? '✓' : toast.kind === 'error' ? '!' : 'i'}
            </span>
            <span className="toast__text">{toast.text}</span>
            <button type="button" className="toast__close" aria-label={t.common.close} onClick={() => dismiss(toast.id)}>
              ×
            </button>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  );
}

export function useToast(): ToastApi {
  const api = useContext(ToastContext);
  if (!api) {
    throw new Error('useToast must be used inside <ToastProvider>');
  }
  return api;
}
