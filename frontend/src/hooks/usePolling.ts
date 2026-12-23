import { useEffect, useRef } from 'react';

/**
 * Calls `callback` every `intervalMs` while `enabled` (and once right away). The latest callback is always used.
 */
export function usePolling(callback: () => void, intervalMs: number, enabled = true) {
  const saved = useRef(callback);
  useEffect(() => {
    saved.current = callback;
  }, [callback]);

  useEffect(() => {
    if (!enabled) {
      return;
    }
    saved.current();
    const timer = window.setInterval(() => saved.current(), intervalMs);
    return () => window.clearInterval(timer);
  }, [intervalMs, enabled]);
}
