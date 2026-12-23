import {
  AudioOutlined,
  CheckOutlined,
  CloseOutlined,
  CustomerServiceOutlined,
  PlusOutlined,
  RobotOutlined,
  SendOutlined,
} from '@ant-design/icons';
import { Alert, Button, Flex, Input, Spin, Typography } from 'antd';
import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent, type KeyboardEvent } from 'react';
import { customerApi } from '../api/customer';
import { ApiError, errorText } from '../api/http';
import type { ChatMessage, Conversation, CurrentConversation } from '../api/types';
import { useToast } from '../components/Toast';
import { usePolling } from '../hooks/usePolling';
import { recordingSupported, useVoiceRecorder } from '../hooks/useVoiceRecorder';
import { t } from '../i18n';
import { NegativeFeedbackPanel } from './NegativeFeedbackPanel';
import { RatingPanel } from './RatingPanel';

const POLL_MS = 5000;
const MAX_QUESTION_LENGTH = 500;

function closedText(conversation: Conversation): string {
  switch (conversation.closeReason) {
    case 'EXPIRED':
      return t.customer.expired;
    case 'RATED':
      return t.customer.ratedClosed;
    default:
      return t.customer.closed;
  }
}

/** Seconds as m:ss, e.g. 0:07. */
function recordingTime(seconds: number): string {
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;
}

/**
 * The customer's chat (mobile WebView and site). Opening the screen calls POST /conversations/current.
 */
export function CustomerChat({ customerId }: { customerId: string }) {
  const api = useMemo(() => customerApi(customerId), [customerId]);
  const [data, setData] = useState<CurrentConversation | null>(null);
  const [pendingQuestion, setPendingQuestion] = useState<string | null>(null);
  const [question, setQuestion] = useState('');
  // Only a failed first load is shown in place of the chat; every other error is a short-lived notification
  const [loadError, setLoadError] = useState<string | null>(null);
  const [answeredFeedback, setAnsweredFeedback] = useState<Set<string>>(new Set());
  const [ratingOpen, setRatingOpen] = useState(false);
  /** The rating panel was opened by a goodbye: the conversation is closed, the panel can be closed with X. */
  const [goodbyeRating, setGoodbyeRating] = useState(false);
  /** Answer the customer said "Xeyr" to: the comment panel is open for it. */
  const [commentFor, setCommentFor] = useState<string | null>(null);
  /** A recording is being turned into text. */
  const [transcribing, setTranscribing] = useState(false);
  const bottom = useRef<HTMLDivElement>(null);
  const toast = useToast();

  const conversation = data?.conversation;
  const status = conversation?.status;
  const withOperators = status === 'WAITING_OPERATOR' || status === 'WITH_OPERATOR';

  const resetSession = () => {
    setAnsweredFeedback(new Set());
    setRatingOpen(false);
    setGoodbyeRating(false);
    setCommentFor(null);
  };

  const closeRating = () => {
    setRatingOpen(false);
    setGoodbyeRating(false);
  };

  const load = useCallback(async () => {
    try {
      setData(await api.openCurrent());
      setLoadError(null);
    } catch (e) {
      setLoadError(errorText(e, t.common.error));
    }
  }, [api]);

  /**
   * Reloads the conversation and its messages; if it can no longer be viewed, opens the current one.
   */
  const refresh = useCallback(async () => {
    if (!conversation) {
      return;
    }
    try {
      const [fresh, messages] = await Promise.all([api.get(conversation.id), api.messages(conversation.id)]);
      setData({ conversation: fresh, messages });
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) {
        resetSession();
        await load();
      }
    }
  }, [api, conversation, load]);

  useEffect(() => {
    load();
  }, [load]);

  // An operator answers: poll for the reply and for the end of the conversation
  usePolling(refresh, POLL_MS, withOperators && pendingQuestion === null);

  // The AI session ends at expiresAt: refresh then, so the "time is up" notice appears without user action
  useEffect(() => {
    if (status !== 'AI_ACTIVE' || !conversation) {
      return;
    }
    const delay = new Date(conversation.expiresAt).getTime() - Date.now() + 1000;
    const timer = window.setTimeout(refresh, Math.max(delay, 0));
    return () => window.clearTimeout(timer);
  }, [status, conversation, refresh]);

  useEffect(() => {
    bottom.current?.scrollIntoView({ behavior: 'smooth' });
  }, [data?.messages.length, pendingQuestion, ratingOpen, commentFor]);

  /** Puts the recognized text into the question field, after the text already there. It is never sent automatically. */
  const transcribe = async (audio: Blob) => {
    setTranscribing(true);
    try {
      const { text } = await api.transcribe(audio);
      setQuestion((previous) => (previous.trim() ? `${previous.trimEnd()} ${text}` : text).slice(0, MAX_QUESTION_LENGTH));
    } catch (e) {
      toast.error(errorText(e, t.common.error));
    } finally {
      setTranscribing(false);
    }
  };

  const voice = useVoiceRecorder(transcribe, (e) =>
    toast.error(e instanceof DOMException && e.name === 'NotAllowedError' ? t.customer.microphoneDenied : t.common.error),
  );
  const { cancel: cancelRecording } = voice;

  // The question field disappears with the end of the conversation, and the recording with it
  useEffect(() => {
    if (status === 'CLOSED') {
      cancelRecording();
    }
  }, [status, cancelRecording]);

  const send = async (event?: FormEvent) => {
    event?.preventDefault();
    const text = question.trim();
    if (!conversation || !text || pendingQuestion !== null || transcribing) {
      return;
    }
    setQuestion('');
    setPendingQuestion(text);
    let ratingRequested = false;
    try {
      ratingRequested = (await api.ask(conversation.id, text)).ratingRequested;
    } catch (e) {
      if (!(e instanceof ApiError && e.status === 409)) {
        toast.error(errorText(e, t.common.error));
        setQuestion(text);
      }
    } finally {
      await refresh();
      setPendingQuestion(null);
    }
    if (ratingRequested) {
      // The customer said goodbye: the conversation is closed now, offer the same star panel as after "Bəli"
      setCommentFor(null);
      setGoodbyeRating(true);
      setRatingOpen(true);
    }
  };

  const onKeyDown = (event: KeyboardEvent<HTMLTextAreaElement>) => {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      send();
    }
  };

  const giveFeedback = async (message: ChatMessage, helpful: boolean) => {
    try {
      await api.feedback(message.id, helpful ? 'UP' : 'DOWN');
      setAnsweredFeedback((previous) => new Set(previous).add(message.id));
      if (helpful) {
        setRatingOpen(true);
      } else {
        setCommentFor(message.id);
      }
    } catch (e) {
      toast.error(errorText(e, t.common.error));
      await refresh();
    }
  };

  /** Sends "No" again with the comment: the backend keeps the previous feedback in the history. */
  const commentNegative = async (comment: string) => {
    if (!commentFor) {
      return;
    }
    try {
      await api.feedback(commentFor, 'DOWN', comment);
      setCommentFor(null);
      toast.success(t.customer.thanks);
    } catch (e) {
      setCommentFor(null);
      toast.error(errorText(e, t.common.error));
      await refresh();
    }
  };

  const rate = async (stars: number, comment: string) => {
    if (!conversation) {
      return;
    }
    try {
      await api.rate(conversation.id, stars, comment);
      closeRating();
      toast.success(t.customer.thanks);
    } catch (e) {
      toast.error(errorText(e, t.common.error));
    }
    await refresh();
  };

  const startNew = async () => {
    resetSession();
    try {
      setData(await api.startNew());
    } catch (e) {
      if (e instanceof ApiError && e.status === 409) {
        await load();
      } else {
        toast.error(errorText(e, t.common.error));
      }
    }
  };

  if (!data || !conversation) {
    return (
      <div className="chat">
        <header className="chat__header">{t.customer.title}</header>
        <div className="chat__messages chat__messages--center">
          {loadError ? (
            <Alert type="error" showIcon title={loadError} />
          ) : (
            <Flex vertical align="center" gap={8}>
              <Spin />
              <Typography.Text type="secondary">{t.common.loading}</Typography.Text>
            </Flex>
          )}
        </div>
      </div>
    );
  }

  const canGiveFeedback = status === 'AI_ACTIVE' && !ratingOpen && commentFor === null;

  return (
    <div className="chat">
      <header className="chat__header">
        <RobotOutlined /> {t.customer.title}
      </header>

      <main className="chat__messages">
        {data.messages.length === 0 && status === 'AI_ACTIVE' && (
          <Typography.Paragraph type="secondary" className="center">
            {t.customer.empty}
          </Typography.Paragraph>
        )}

        {data.messages.map((message) => (
          <MessageView
            key={message.id}
            message={message}
            feedback={canGiveFeedback && message.role === 'ASSISTANT' && !answeredFeedback.has(message.id)}
            onFeedback={(helpful) => giveFeedback(message, helpful)}
          />
        ))}

        {pendingQuestion !== null && (
          <>
            <div className="bubble bubble--user">{pendingQuestion}</div>
            {status === 'AI_ACTIVE' && (
              <div className="bubble bubble--bot bubble--typing">
                <Spin size="small" /> {t.customer.thinking}
              </div>
            )}
          </>
        )}

        {commentFor !== null && status === 'AI_ACTIVE' && (
          <NegativeFeedbackPanel onSubmit={commentNegative} onSkip={() => setCommentFor(null)} />
        )}
        {ratingOpen && status === 'AI_ACTIVE' && <RatingPanel onSubmit={rate} />}
        {ratingOpen && goodbyeRating && status === 'CLOSED' && <RatingPanel onSubmit={rate} onClose={closeRating} />}
        <div ref={bottom} />
      </main>

      {status === 'CLOSED' ? (
        <footer className="chat__closed">
          <Typography.Paragraph>{closedText(conversation)}</Typography.Paragraph>
          <Button type="primary" size="large" block icon={<PlusOutlined />} onClick={startNew}>
            {t.customer.newConversation}
          </Button>
        </footer>
      ) : (
        <>
          {(voice.recording || transcribing) && (
            <Flex align="center" gap={8} className="chat__voice">
              {voice.recording ? (
                <>
                  <AudioOutlined />
                  <span>
                    {t.customer.listening} {recordingTime(voice.seconds)}
                  </span>
                  <Button size="small" onClick={voice.stop} aria-label={t.customer.stopRecording}>
                    ⏹
                  </Button>
                  <Button size="small" icon={<CloseOutlined />} onClick={voice.cancel} aria-label={t.common.cancel} />
                </>
              ) : (
                <>
                  <Spin size="small" /> {t.customer.transcribing}
                </>
              )}
            </Flex>
          )}
          <form className="chat__composer" onSubmit={send}>
            <Input.TextArea
              value={question}
              onChange={(e) => setQuestion(e.target.value)}
              onKeyDown={onKeyDown}
              placeholder={t.customer.placeholder}
              maxLength={MAX_QUESTION_LENGTH}
              autoSize={{ minRows: 1, maxRows: 5 }}
            />
            {recordingSupported && (
              <Button
                size="large"
                icon={<AudioOutlined />}
                onClick={voice.start}
                disabled={voice.recording || transcribing}
                aria-label={t.customer.record}
              />
            )}
            <Button
              type="primary"
              htmlType="submit"
              size="large"
              icon={<SendOutlined />}
              disabled={!question.trim() || pendingQuestion !== null || transcribing}
              aria-label={t.common.send}
            />
          </form>
        </>
      )}
    </div>
  );
}

interface MessageViewProps {
  message: ChatMessage;
  feedback: boolean;
  onFeedback: (helpful: boolean) => void;
}

/**
 * Message texts are rendered as plain text (React escapes them): model and operator output is untrusted.
 */
function MessageView({ message, feedback, onFeedback }: MessageViewProps) {
  switch (message.role) {
    case 'USER':
      return <div className="bubble bubble--user">{message.content}</div>;
    case 'SYSTEM':
      return <Alert className="notice" type="info" title={message.content} />;
    case 'OPERATOR':
      return (
        <div className="bubble bubble--operator">
          <span className="bubble__author">
            <CustomerServiceOutlined /> {t.customer.operator}
          </span>
          {message.content}
        </div>
      );
    case 'ASSISTANT':
      return (
        <div className="bubble bubble--bot">
          {message.content}
          <span className="bubble__disclaimer">{t.customer.disclaimer}</span>
          {feedback && (
            <Flex wrap align="center" gap={6} className="feedback">
              <span>{t.customer.helpful}</span>
              <Button size="small" color="green" variant="outlined" icon={<CheckOutlined />} onClick={() => onFeedback(true)}>
                {t.customer.yes}
              </Button>
              <Button size="small" color="danger" variant="outlined" icon={<CloseOutlined />} onClick={() => onFeedback(false)}>
                {t.customer.no}
              </Button>
            </Flex>
          )}
        </div>
      );
  }
}
