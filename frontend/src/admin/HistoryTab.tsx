import { useCallback, useEffect, useState } from 'react';
import type { adminApi } from '../api/admin';
import { errorText } from '../api/http';
import type { AdminConversation, MessageDetail, Page } from '../api/types';
import { formatTime } from '../components/format';
import { MessageDetailList } from '../components/MessageDetailList';
import { t } from '../i18n';

type AdminApi = ReturnType<typeof adminApi>;

const PAGE_SIZE = 20;

/**
 * Chat history: every conversation (deleted ones too) and how the AI and the operators answered.
 */
export function HistoryTab({ api }: { api: AdminApi }) {
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<AdminConversation> | null>(null);
  const [selected, setSelected] = useState<AdminConversation | null>(null);
  const [messages, setMessages] = useState<MessageDetail[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      setData(await api.conversations(page, PAGE_SIZE));
    } catch (e) {
      setError(errorText(e, t.common.error));
    }
  }, [api, page]);

  useEffect(() => {
    load();
  }, [load]);

  const open = async (conversation: AdminConversation) => {
    setSelected(conversation);
    setMessages(null);
    try {
      setMessages(await api.messages(conversation.id));
    } catch (e) {
      setError(errorText(e, t.common.error));
    }
  };

  if (selected) {
    return (
      <div className="stack">
        <button className="button button--small" onClick={() => setSelected(null)}>
          ← {t.admin.back}
        </button>
        <div className="card">
          <strong>{selected.title ?? '—'}</strong>
          <div className="muted">
            {t.admin.customer}: {selected.customerId} · {t.status[selected.status]}
            {selected.closeReason ? ` (${t.closeReason[selected.closeReason]})` : ''}
            {selected.operatorUsername ? ` · ${t.admin.operator}: ${selected.operatorUsername}` : ''}
            {selected.deleted ? ` · ${t.admin.deleted}` : ''}
          </div>
        </div>
        {error && <div className="notice notice--error">{error}</div>}
        <div className="card">{messages === null ? <p className="muted">{t.common.loading}</p> : <MessageDetailList messages={messages} />}</div>
      </div>
    );
  }

  const totalPages = data?.page.totalPages ?? 0;

  return (
    <div className="stack">
      {error && <div className="notice notice--error">{error}</div>}
      <div className="card table-wrap">
        <table className="table table--clickable">
          <thead>
            <tr>
              <th>{t.admin.createdAt}</th>
              <th>{t.admin.customer}</th>
              <th>{t.admin.conversationTitle}</th>
              <th>{t.admin.status}</th>
              <th>{t.admin.operator}</th>
              <th>{t.admin.deleted}</th>
            </tr>
          </thead>
          <tbody>
            {data?.content.map((c) => (
              <tr key={c.id} onClick={() => open(c)}>
                <td>{formatTime(c.createdAt)}</td>
                <td>{c.customerId}</td>
                <td>{c.title ?? '—'}</td>
                <td>
                  {t.status[c.status]}
                  {c.closeReason && <div className="muted">{t.closeReason[c.closeReason]}</div>}
                </td>
                <td>{c.operatorUsername ?? ''}</td>
                <td>{c.deleted ? t.admin.yes : ''}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <div className="pager">
        <button className="button button--small" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
          {t.admin.previous}
        </button>
        <span className="muted">{t.admin.page(page + 1, totalPages)}</span>
        <button className="button button--small" disabled={page + 1 >= totalPages} onClick={() => setPage((p) => p + 1)}>
          {t.admin.next}
        </button>
      </div>
    </div>
  );
}
