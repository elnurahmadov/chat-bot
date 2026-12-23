import { Button, Card, Flex, Input, Typography } from 'antd';
import { useState } from 'react';
import { t } from '../i18n';

const MAX_COMMENT_LENGTH = 1000;

/**
 * Shown after "Xeyr": the "No" is already stored, the customer may add why the answer did not help or skip.
 */
export function NegativeFeedbackPanel({ onSubmit, onSkip }: { onSubmit: (comment: string) => Promise<void>; onSkip: () => void }) {
  const [comment, setComment] = useState('');
  const [sending, setSending] = useState(false);

  const submit = async () => {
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
    <Card size="small" className="panel-card" title={<Typography.Text strong>{t.customer.negativeQuestion}</Typography.Text>}>
      <Flex vertical gap={12}>
        <Input.TextArea
          value={comment}
          onChange={(e) => setComment(e.target.value)}
          placeholder={t.customer.negativeComment}
          maxLength={MAX_COMMENT_LENGTH}
          autoSize={{ minRows: 2, maxRows: 5 }}
          autoFocus
        />
        <Flex justify="flex-end" gap={8}>
          <Button onClick={onSkip} disabled={sending}>
            {t.customer.skip}
          </Button>
          <Button type="primary" onClick={submit} disabled={!comment.trim()} loading={sending}>
            {t.common.send}
          </Button>
        </Flex>
      </Flex>
    </Card>
  );
}
