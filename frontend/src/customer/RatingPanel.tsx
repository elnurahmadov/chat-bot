import { CloseOutlined } from '@ant-design/icons';
import { Button, Card, Flex, Input, Rate, Typography } from 'antd';
import { useState } from 'react';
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

  const submit = async () => {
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
    <Card
      size="small"
      className="panel-card"
      title={<Typography.Text strong>{t.customer.ratingQuestion}</Typography.Text>}
      extra={onClose && <Button type="text" size="small" icon={<CloseOutlined />} aria-label={t.common.close} onClick={onClose} />}
    >
      <Flex vertical gap={12}>
        <Rate value={stars} onChange={setStars} tooltips={[1, 2, 3, 4, 5].map(t.customer.starLabel)} className="rating-stars" />
        <Input.TextArea
          value={comment}
          onChange={(e) => setComment(e.target.value)}
          placeholder={t.customer.ratingComment}
          maxLength={MAX_COMMENT_LENGTH}
          autoSize={{ minRows: 2, maxRows: 5 }}
        />
        <Button type="primary" block onClick={submit} disabled={stars === 0} loading={sending}>
          {t.common.send}
        </Button>
      </Flex>
    </Card>
  );
}
