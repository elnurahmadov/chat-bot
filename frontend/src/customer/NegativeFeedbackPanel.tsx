import { useState, type FormEvent } from 'react';
import { t } from '../i18n';

const MAX_COMMENT_LENGTH = 1000;

/**
 * Shown after "Xeyr": the "No" is already stored, the customer may add why the answer did not help or skip.
 */
export function NegativeFeedbackPanel({ onSubmit, onSkip }: { onSubmit: (comment: string) => Promise<void>; onSkip: () => void }) {
  const [comment, setComment] = useState('');
  const [sending, setSending] = useState(false);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!comment.trim()) {
      return;
    }
    setSending(true);
    try {
      await onSubmit(comment);
    } finally {
      setSending(false);
    }
  };

  return (
    <form className="card rating" onSubmit={submit}>
      <p className="rating__question">{t.customer.negativeQuestion}</p>
      <textarea
        value={comment}
        onChange={(e) => setComment(e.target.value)}
        placeholder={t.customer.negativeComment}
        maxLength={MAX_COMMENT_LENGTH}
        rows={2}
        autoFocus
      />
      <div className="rating__actions">
        <button type="button" className="button button--secondary" onClick={onSkip} disabled={sending}>
          {t.customer.skip}
        </button>
        <button type="submit" className="button button--primary" disabled={!comment.trim() || sending}>
          {t.common.send}
        </button>
      </div>
    </form>
  );
}
