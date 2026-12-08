import type { MessageDetail } from '../api/types';
import { t } from '../i18n';
import { formatTime } from './format';

/**
 * A conversation as operators and admins see it: who wrote each message, AI sources, operator replies set apart.
 * Texts are rendered as plain text (React escapes them).
 */
export function MessageDetailList({ messages }: { messages: MessageDetail[] }) {
  if (messages.length === 0) {
    return <p className="muted center">{t.admin.noMessages}</p>;
  }
  return (
    <div className="detail-list">
      {messages.map((message) => (
        <div key={message.id} className={`detail detail--${message.role.toLowerCase()}`}>
          <div className="detail__meta">
            <span className="detail__role">
              {t.roles[message.role]}
              {message.operatorUsername ? ` · ${message.operatorUsername}` : ''}
            </span>
            <span className="muted">{formatTime(message.createdAt)}</span>
          </div>
          <div className="detail__content">{message.content}</div>
          {message.sources.length > 0 && (
            <div className="detail__sources">
              <span className="muted">{t.operator.sources}:</span>
              <ul>
                {message.sources.map((source, index) => (
                  <li key={`${source.documentId ?? index}`}>
                    {source.title ?? source.documentId}
                    {source.score != null && <span className="muted"> ({source.score.toFixed(2)})</span>}
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
      ))}
    </div>
  );
}
