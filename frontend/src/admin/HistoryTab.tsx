import { useCallback, useEffect, useState } from 'react';
import type { adminApi } from '../api/admin';
import { errorText } from '../api/http';
import type {
  AdminConversation,
  AdminConversationFilter,
  AdminFilterCounts,
  AdminMessage,
  Page,
  UnansweredQuestion,
} from '../api/types';
import { formatTime } from '../components/format';
import { MessageDetailList } from '../components/MessageDetailList';
import { useToast } from '../components/Toast';
import { t } from '../i18n';

type AdminApi = ReturnType<typeof adminApi>;

/** The conversation filters of the backend, plus the list of questions the AI found no answer to. */
type Filter = AdminConversationFilter | 'UNANSWERED' | null;

const PAGE_SIZE = 20;

const FILTERS: { filter: Exclude<Filter, null>; count: (counts: AdminFilterCounts) => number }[] = [
  { filter: 'HANDED_OFF', count: (c) => c.handedOff },
  { filter: 'UNANSWERED', count: (c) => c.unansweredQuestions },
  { filter: 'NEGATIVE_FEEDBACK', count: (c) => c.negativeFeedback },
  { filter: 'LOW_RATING', count: (c) => c.lowRating },
];

/**
 * Chat history: every conversation (deleted ones too) and how the AI and the operators answered, with filters.
 */
export function HistoryTab({ api, onAddDocument }: { api: AdminApi; onAddDocument: () => void }) {
  const [filter, setFilter] = useState<Filter>(null);
  const [counts, setCounts] = useState<AdminFilterCounts | null>(null);
  const [page, setPage] = useState(0);
  const [conversations, setConversations] = useState<Page<AdminConversation> | null>(null);
  const [questions, setQuestions] = useState<Page<UnansweredQuestion> | null>(null);
  const [selected, setSelected] = useState<AdminConversation | null>(null);
  const [messages, setMessages] = useState<AdminMessage[] | null>(null);
  const toast = useToast();

  const load = useCallback(async () => {
    try {
      setCounts(await api.filterCounts());
      if (filter === 'UNANSWERED') {
        setQuestions(await api.unansweredQuestions(page, PAGE_SIZE));
      } else {
        setConversations(await api.conversations(page, PAGE_SIZE, filter));
      }
    } catch (e) {
      toast.error(errorText(e, t.common.error));
    }
  }, [api, filter, page, toast]);

  useEffect(() => {
    load();
  }, [load]);

  const choose = (next: Filter) => {
    setFilter(next);
    setPage(0);
    setConversations(null);
    setQuestions(null);
  };

  const open = async (conversation: AdminConversation) => {
    setSelected(conversation);
    setMessages(null);
    try {
      setMessages(await api.messages(conversation.id));
    } catch (e) {
      toast.error(errorText(e, t.common.error));
    }
  };

  if (selected) {
    return (
      <div className="stack">
        <button className="button button--small button--secondary button--back" onClick={() => setSelected(null)}>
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
        <div className="card">
          {messages === null ? <p className="muted">{t.common.loading}</p> : <MessageDetailList messages={messages} />}
          {selected.ratingStars != null && (
            <div className="rating-summary">
              <div>
                <strong>{t.admin.rating}: </strong>
                <span className="rating-summary__stars" aria-label={`${selected.ratingStars} / 5`}>
                  {'★'.repeat(selected.ratingStars)}
                  {'☆'.repeat(5 - selected.ratingStars)}
                </span>{' '}
                <span className="muted">({selected.ratingStars} / 5)</span>
              </div>
              {selected.ratingComment && (
                <div className="rating-summary__comment">
                  <strong>{t.admin.ratingComment}: </strong>
                  {selected.ratingComment}
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    );
  }

  const totalPages = (filter === 'UNANSWERED' ? questions?.page.totalPages : conversations?.page.totalPages) ?? 0;

  return (
    <div className="stack">
      <div className="filters">
        <button className={filter === null ? 'chip chip--active' : 'chip'} onClick={() => choose(null)}>
          {t.admin.filters.all}
        </button>
        {FILTERS.map((f) => (
          <button key={f.filter} className={filter === f.filter ? 'chip chip--active' : 'chip'} onClick={() => choose(f.filter)}>
            {t.admin.filters[f.filter]}
            {counts && <span className="chip__count">{f.count(counts)}</span>}
          </button>
        ))}
      </div>


      {filter === 'UNANSWERED' ? (
        <div className="card table-wrap">
          {questions?.content.length === 0 ? (
            <p className="muted">{t.admin.noQuestions}</p>
          ) : (
            <table className="table">
              <thead>
                <tr>
                  <th>{t.admin.question}</th>
                  <th></th>
                  <th>{t.admin.lastAsked}</th>
                  <th>{t.admin.actions}</th>
                </tr>
              </thead>
              <tbody>
                {questions?.content.map((q) => (
                  <tr key={`${q.question}-${q.lastAskedAt}`}>
                    <td>{q.question}</td>
                    <td className="nowrap">{t.admin.timesAsked(q.timesAsked)}</td>
                    <td>{formatTime(q.lastAskedAt)}</td>
                    <td>
                      <div className="table__actions">
                        <button className="button button--small button--primary" onClick={onAddDocument}>
                          <span aria-hidden="true">＋</span> {t.admin.addDocument}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      ) : (
        <div className="card table-wrap">
          {conversations?.content.length === 0 ? (
            <p className="muted">{t.admin.noConversations}</p>
          ) : (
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
                {conversations?.content.map((c) => (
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
          )}
        </div>
      )}

      <div className="pager">
        <button className="button button--small button--secondary" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
          {t.admin.previous}
        </button>
        <span className="muted">{t.admin.page(page + 1, totalPages)}</span>
        <button className="button button--small button--secondary" disabled={page + 1 >= totalPages} onClick={() => setPage((p) => p + 1)}>
          {t.admin.next}
        </button>
      </div>
    </div>
  );
}
