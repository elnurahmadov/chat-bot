import type { MessageDetail } from '../api/types';
import { t } from '../i18n';
import { formatTime } from './format';

/** Marks only the admin chat history sends; the operator screen has none. */
type MarkedMessage = MessageDetail & { unansweredByAi?: boolean; negativeFeedback?: boolean; negativeFeedbackComment?: string | null };

/**
 * A conversation as operators and admins see it: who wrote each message, AI sources, operator replies set apart.
 * In the admin history the question the AI found no answer to is framed yellow, an answer marked "No" red.
 * Texts are rendered as plain text (React escapes them).
 */
export function MessageDetailList({ messages }: { messages: MarkedMessage[] }) {
  if (messages.length === 0) {
    return <p className="muted center">{t.admin.noMessages}</p>;
  }
  return (
    <div className="detail-list">
      {messages.map((message) => {
        const classes = [
          'detail',
          `detail--${message.role.toLowerCase()}`,
          message.unansweredByAi ? 'detail--unanswered' : '',
          message.negativeFeedback ? 'detail--negative' : '',
        ];
        return (
          <div key={message.id} className={classes.filter(Boolean).join(' ')}>
            <div className="detail__meta">
              <span className="detail__role">
                {t.roles[message.role]}
                {message.operatorUsername ? ` · ${message.operatorUsername}` : ''}
              </span>
              <span className="muted">{formatTime(message.createdAt)}</span>
            </div>
            {message.unansweredByAi && <div className="detail__mark detail__mark--unanswered">{t.admin.unansweredMark}</div>}
            {message.negativeFeedback && <div className="detail__mark detail__mark--negative">{t.admin.negativeMark}</div>}
            <div className="detail__content">{message.content}</div>
            {message.negativeFeedbackComment && (
              <div className="detail__feedback-comment">
                <span className="detail__mark--negative">{t.admin.negativeComment}:</span> {message.negativeFeedbackComment}
              </div>
            )}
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
        );
      })}
    </div>
  );
}
