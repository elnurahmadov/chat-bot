import { Empty, Tag, Typography } from 'antd';
import type { MessageDetail, MessageRole } from '../api/types';
import { t } from '../i18n';
import { formatTime } from './format';

/** Marks only the admin chat history sends; the operator screen has none. */
type MarkedMessage = MessageDetail & { unansweredByAi?: boolean; negativeFeedback?: boolean; negativeFeedbackComment?: string | null };

const ROLE_COLOR: Record<MessageRole, string> = {
  USER: 'blue',
  ASSISTANT: 'default',
  OPERATOR: 'orange',
  SYSTEM: 'default',
};

/**
 * A conversation as operators and admins see it: who wrote each message, AI sources, operator replies set apart.
 * In the admin history the question the AI found no answer to is framed yellow, an answer marked "No" red.
 * Texts are rendered as plain text (React escapes them).
 */
export function MessageDetailList({ messages }: { messages: MarkedMessage[] }) {
  if (messages.length === 0) {
    return <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={t.admin.noMessages} />;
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
              <span>
                <Tag color={ROLE_COLOR[message.role]}>{t.roles[message.role]}</Tag>
                {message.operatorUsername && <Typography.Text type="secondary">{message.operatorUsername}</Typography.Text>}
              </span>
              <Typography.Text type="secondary" className="detail__time">
                {formatTime(message.createdAt)}
              </Typography.Text>
            </div>
            {(message.unansweredByAi || message.negativeFeedback) && (
              <div className="detail__marks">
                {message.unansweredByAi && <Tag color="gold">{t.admin.unansweredMark}</Tag>}
                {message.negativeFeedback && <Tag color="red">{t.admin.negativeMark}</Tag>}
              </div>
            )}
            <div className="detail__content">{message.content}</div>
            {message.negativeFeedbackComment && (
              <div className="detail__feedback-comment">
                <Typography.Text type="danger" strong>
                  {t.admin.negativeComment}:
                </Typography.Text>{' '}
                {message.negativeFeedbackComment}
              </div>
            )}
            {message.sources.length > 0 && (
              <div className="detail__sources">
                <Typography.Text type="secondary">{t.operator.sources}:</Typography.Text>
                <ul>
                  {message.sources.map((source, index) => (
                    <li key={`${source.documentId ?? index}`}>
                      {source.title ?? source.documentId}
                      {source.score != null && <Typography.Text type="secondary"> ({source.score.toFixed(2)})</Typography.Text>}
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
