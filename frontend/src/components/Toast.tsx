import { App } from 'antd';
import { useMemo } from 'react';

type ToastKind = 'success' | 'error' | 'info';

/** How long a notification stays on the screen, in seconds. Errors stay longer so they can be read. */
const DURATION_S: Record<ToastKind, number> = {
  success: 4,
  info: 4,
  error: 7,
};

interface ToastApi {
  success: (text: string) => void;
  error: (text: string) => void;
  info: (text: string) => void;
}

/**
 * Short-lived notifications (Ant Design `notification`, from the `<App>` in main.tsx): each one appears in the corner of the
 * screen and disappears by itself after a while (or when closed; hovering pauses it). The same text shown again restarts its
 * timer instead of being duplicated: the text is the notification key.
 */
export function useToast(): ToastApi {
  const { notification } = App.useApp();
  return useMemo<ToastApi>(() => {
    const show = (kind: ToastKind, text: string) =>
      notification[kind]({
        key: `${kind}:${text}`,
        title: text,
        duration: DURATION_S[kind],
        pauseOnHover: true,
        placement: 'topRight',
        role: kind === 'error' ? 'alert' : 'status',
      });
    return {
      success: (text) => show('success', text),
      error: (text) => show('error', text),
      info: (text) => show('info', text),
    };
  }, [notification]);
}
