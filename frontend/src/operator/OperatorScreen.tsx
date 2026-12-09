import { useCallback, useMemo, useState, type FormEvent } from 'react';
import { ApiError, errorText } from '../api/http';
import { operatorApi } from '../api/operator';
import type { MessageDetail, OperatorConversation } from '../api/types';
import { formatTime } from '../components/format';
import { MessageDetailList } from '../components/MessageDetailList';
import { useToast } from '../components/Toast';
import { usePolling } from '../hooks/usePolling';
import { t } from '../i18n';

// The queue and "my conversations" change rarely; the open conversation is refreshed more often.
const LISTS_POLL_MS = 15000;
const MESSAGES_POLL_MS = 5000;
const MAX_REPLY_LENGTH = 2000;

interface Selection {
  id: string;
  own: boolean;
}

/**
 * Operator screen: "Gözləyənlər" (queue) and "Söhbətlərim" on the left, the selected conversation on the right.
 */
export function OperatorScreen({ username, onLogout }: { username: string; onLogout: () => void }) {
  const api = useMemo(() => operatorApi(username), [username]);
  const [waiting, setWaiting] = useState<OperatorConversation[]>([]);
  const [mine, setMine] = useState<OperatorConversation[]>([]);
  const [selected, setSelected] = useState<Selection | null>(null);
  const [messages, setMessages] = useState<MessageDetail[]>([]);
  const [reply, setReply] = useState('');
  const [busy, setBusy] = useState(false);
  const toast = useToast();

  /** Leaves the selected conversation; the reason, if any, is shown as a short-lived notification. */
  const deselect = (text: string | null, kind: 'error' | 'success' = 'error') => {
    setSelected(null);
    setMessages([]);
    setReply('');
    if (text) {
      toast[kind](text);
    }
  };

  const loadLists = useCallback(async () => {
    try {
      const [w, m] = await Promise.all([api.waiting(), api.mine()]);
      setWaiting(w);
      setMine(m);
    } catch (e) {
      toast.error(errorText(e, t.common.error));
    }
  }, [api, toast]);

  const loadMessages = useCallback(async () => {
    if (!selected) {
      return;
    }
    try {
      setMessages(await api.messages(selected.id));
    } catch (e) {
      if (e instanceof ApiError && (e.status === 404 || e.status === 409)) {
        deselect(t.operator.notAvailable);
        loadLists();
      }
    }
  }, [api, selected, loadLists]);

  usePolling(loadLists, LISTS_POLL_MS);
  usePolling(loadMessages, MESSAGES_POLL_MS, selected !== null);

  const select = (conversation: OperatorConversation, own: boolean) => {
    setReply('');
    setMessages([]);
    setSelected({ id: conversation.id, own });
  };

  const run = async (action: () => Promise<void>) => {
    setBusy(true);
    try {
      await action();
    } finally {
      setBusy(false);
    }
  };

  const take = () =>
    run(async () => {
      if (!selected) {
        return;
      }
      try {
        await api.take(selected.id);
        setSelected({ id: selected.id, own: true });
        toast.success(t.operator.taken);
      } catch (e) {
        if (e instanceof ApiError && e.status === 409) {
          setWaiting((list) => list.filter((c) => c.id !== selected.id));
          deselect(t.operator.alreadyTaken);
        } else if (e instanceof ApiError && e.status === 404) {
          deselect(t.operator.notAvailable);
        } else {
          toast.error(errorText(e, t.common.error));
        }
      }
      await loadLists();
    });

  const release = () =>
    run(async () => {
      if (!selected) {
        return;
      }
      try {
        await api.release(selected.id);
        deselect(t.operator.released, 'success');
      } catch (e) {
        deselect(errorText(e, t.operator.notAvailable));
      }
      await loadLists();
    });

  const close = () =>
    run(async () => {
      if (!selected || !window.confirm(t.operator.confirmClose)) {
        return;
      }
      try {
        await api.close(selected.id);
        deselect(t.operator.closedNotice, 'success');
      } catch (e) {
        deselect(errorText(e, t.operator.notAvailable));
      }
      await loadLists();
    });

  const sendReply = (event: FormEvent) => {
    event.preventDefault();
    const text = reply.trim();
    if (!selected || !text) {
      return;
    }
    run(async () => {
      try {
        const message = await api.reply(selected.id, text);
        setMessages((list) => [...list, message]);
        setReply('');
      } catch (e) {
        if (e instanceof ApiError && e.status === 409) {
          deselect(t.operator.closedNotice);
          await loadLists();
        } else if (e instanceof ApiError && e.status === 404) {
          deselect(t.operator.notAvailable);
          await loadLists();
        } else {
          toast.error(errorText(e, t.common.error));
        }
      }
    });
  };

  const current = selected && (selected.own ? mine : waiting).find((c) => c.id === selected.id);

  return (
    <div className="workspace">
      <header className="workspace__header">
        <h1>{t.operator.title}</h1>
        <span className="muted">{username}</span>
        <button className="button button--small button--secondary" onClick={onLogout}>
          {t.identity.logout}
        </button>
      </header>

      <div className="workspace__body">
        <aside className="sidebar">
          <ConversationList
            title={t.operator.waiting}
            conversations={waiting}
            selectedId={selected?.id}
            onSelect={(c) => select(c, false)}
          />
          <ConversationList title={t.operator.mine} conversations={mine} selectedId={selected?.id} onSelect={(c) => select(c, true)} />
        </aside>

        <section className="panel">
          {!selected ? (
            <p className="muted center">{t.operator.selectConversation}</p>
          ) : (
            <>
              <div className="panel__toolbar">
                <div>
                  <strong>{current?.title ?? '—'}</strong>
                  <div className="muted">
                    {t.operator.customer}: {current?.customerId} · {t.operator.handedOffAt}: {formatTime(current?.handedOffAt)}
                  </div>
                </div>
                <div className="panel__actions">
                  {selected.own ? (
                    <>
                      <button className="button button--secondary" disabled={busy} onClick={release}>
                        <span aria-hidden="true">↩</span> {t.operator.release}
                      </button>
                      <button className="button button--danger" disabled={busy} onClick={close}>
                        <span aria-hidden="true">✕</span> {t.operator.closeConversation}
                      </button>
                    </>
                  ) : (
                    <button className="button button--primary" disabled={busy} onClick={take}>
                      <span aria-hidden="true">✋</span> {t.operator.take}
                    </button>
                  )}
                </div>
              </div>

              <div className="panel__messages">
                <MessageDetailList messages={messages} />
              </div>

              {selected.own && (
                <form className="chat__composer" onSubmit={sendReply}>
                  <textarea
                    value={reply}
                    onChange={(e) => setReply(e.target.value)}
                    placeholder={t.operator.replyPlaceholder}
                    maxLength={MAX_REPLY_LENGTH}
                    rows={2}
                  />
                  <button type="submit" className="button button--primary" disabled={busy || !reply.trim()}>
                    {t.common.send}
                  </button>
                </form>
              )}
            </>
          )}
        </section>
      </div>
    </div>
  );
}

interface ListProps {
  title: string;
  conversations: OperatorConversation[];
  selectedId: string | undefined;
  onSelect: (conversation: OperatorConversation) => void;
}

function ConversationList({ title, conversations, selectedId, onSelect }: ListProps) {
  return (
    <div className="sidebar__section">
      <h2>
        {title} <span className="badge">{conversations.length}</span>
      </h2>
      {conversations.length === 0 ? (
        <p className="muted">{t.operator.noConversations}</p>
      ) : (
        <ul className="list">
          {conversations.map((c) => (
            <li key={c.id}>
              <button className={c.id === selectedId ? 'list__item list__item--active' : 'list__item'} onClick={() => onSelect(c)}>
                <span className="list__title">{c.title ?? '—'}</span>
                <span className="muted">
                  {c.customerId} · {formatTime(c.handedOffAt)}
                </span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
