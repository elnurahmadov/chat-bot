import { useState, type FormEvent } from 'react';
import { t } from '../i18n';

const MAX_COMMENT_LENGTH = 1000;

interface RatingPanelProps {
  onSubmit: (stars: number, comment: string) => Promise<void>;
  /** Shows an X button that closes the panel without a rating (the panel offered after a goodbye). */
  onClose?: () => void;
}

/**
 * "Cavablarımdan razı qaldınızmı?": 1-5 stars and an optional comment.
 */
export function RatingPanel({ onSubmit, onClose }: RatingPanelProps) {
  const [stars, setStars] = useState(0);
  const [comment, setComment] = useState('');
  const [sending, setSending] = useState(false);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (stars === 0) {
      return;
    }
    setSending(true);
    try {
      await onSubmit(stars, comment);
    } finally {
      setSending(false);
    }
  };

  return (
    <form className="card rating" onSubmit={submit}>
      {onClose && (
        <button type="button" className="rating__close" aria-label={t.common.close} onClick={onClose}>
          ✕
        </button>
      )}
      <p className="rating__question">{t.customer.ratingQuestion}</p>
      <div className="rating__stars" role="radiogroup">
        {[1, 2, 3, 4, 5].map((n) => (
          <button
            key={n}
            type="button"
            role="radio"
            aria-checked={stars === n}
            aria-label={t.customer.starLabel(n)}
            className={n <= stars ? 'star star--on' : 'star'}
            onClick={() => setStars(n)}
          >
            ★
          </button>
        ))}
      </div>
      <textarea
        value={comment}
        onChange={(e) => setComment(e.target.value)}
        placeholder={t.customer.ratingComment}
        maxLength={MAX_COMMENT_LENGTH}
        rows={2}
      />
      <button type="submit" className="button button--primary" disabled={stars === 0 || sending}>
        {t.common.send}
      </button>
    </form>
  );
}
