import { useCallback, useEffect, useRef, useState } from 'react';

/** A recording stops by itself after this many seconds. */
const MAX_SECONDS = 60;

/** False in old browsers and on pages without HTTPS (except localhost), where the browser hides the microphone API. */
export const recordingSupported = typeof MediaRecorder !== 'undefined' && !!navigator.mediaDevices?.getUserMedia;

interface VoiceRecorder {
  recording: boolean;
  seconds: number;
  start: () => Promise<void>;
  /** Ends the recording and passes it to `onRecorded`. */
  stop: () => void;
  /** Ends the recording and drops it. */
  cancel: () => void;
}

/**
 * Records the customer's voice with the browser's MediaRecorder. The recording is dropped when the screen is closed.
 */
export function useVoiceRecorder(onRecorded: (audio: Blob) => void, onError: (error: unknown) => void): VoiceRecorder {
  const [recording, setRecording] = useState(false);
  const [seconds, setSeconds] = useState(0);
  const recorder = useRef<MediaRecorder | null>(null);
  const dropped = useRef(false);
  /** Changes on every start and cancel: a microphone permission given after a cancel is ignored. */
  const attempt = useRef(0);
  const starting = useRef(false);
  const callbacks = useRef({ onRecorded, onError });
  callbacks.current = { onRecorded, onError };

  const stop = useCallback(() => {
    if (recorder.current?.state === 'recording') {
      recorder.current.stop();
    }
  }, []);

  const cancel = useCallback(() => {
    attempt.current += 1;
    dropped.current = true;
    stop();
  }, [stop]);

  const start = useCallback(async () => {
    if (starting.current || recorder.current) {
      return;
    }
    starting.current = true;
    const current = ++attempt.current;
    let stream: MediaStream | undefined;
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      if (current !== attempt.current) {
        stream.getTracks().forEach((track) => track.stop());
        return;
      }
      const activeStream = stream;
      const media = new MediaRecorder(activeStream);
      const chunks: Blob[] = [];
      media.ondataavailable = (event) => chunks.push(event.data);
      media.onstop = () => {
        activeStream.getTracks().forEach((track) => track.stop());
        recorder.current = null;
        setRecording(false);
        if (!dropped.current) {
          callbacks.current.onRecorded(new Blob(chunks, { type: media.mimeType }));
        }
      };
      dropped.current = false;
      media.start();
      recorder.current = media;
      setSeconds(0);
      setRecording(true);
    } catch (e) {
      stream?.getTracks().forEach((track) => track.stop());
      callbacks.current.onError(e);
    } finally {
      starting.current = false;
    }
  }, []);

  useEffect(() => {
    if (!recording) {
      return;
    }
    const startedAt = Date.now();
    const timer = window.setInterval(() => {
      const elapsed = Math.floor((Date.now() - startedAt) / 1000);
      setSeconds(Math.min(elapsed, MAX_SECONDS));
      if (elapsed >= MAX_SECONDS) {
        stop();
      }
    }, 250);
    return () => window.clearInterval(timer);
  }, [recording, stop]);

  useEffect(() => cancel, [cancel]);

  return { recording, seconds, start, stop, cancel };
}
