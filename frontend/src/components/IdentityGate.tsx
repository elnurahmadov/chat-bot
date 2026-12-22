import { LoginOutlined } from '@ant-design/icons';
import { Button, Card, Form, Input, Typography } from 'antd';
import { useState, type ReactNode } from 'react';
import { t } from '../i18n';

interface Props {
  label: string;
  value: string | null;
  onSubmit: (value: string) => void;
  children: (value: string) => ReactNode;
}

/**
 * TEMPORARY: asks for the identity sent in the temporary header until real authentication is integrated.
 */
export function IdentityGate({ label, value, onSubmit, children }: Props) {
  const [input, setInput] = useState('');

  if (value) {
    return <>{children(value)}</>;
  }

  const submit = () => {
    const trimmed = input.trim();
    if (trimmed) {
      onSubmit(trimmed);
    }
  };

  return (
    <div className="identity">
      <Card title={t.identity.title} className="identity__card">
        <Form layout="vertical" onFinish={submit} requiredMark={false}>
          <Form.Item label={label}>
            <Input value={input} onChange={(e) => setInput(e.target.value)} maxLength={100} autoFocus />
          </Form.Item>
          <Button type="primary" htmlType="submit" block icon={<LoginOutlined />} disabled={!input.trim()}>
            {t.identity.submit}
          </Button>
        </Form>
        <Typography.Paragraph type="secondary" className="identity__note">
          {t.identity.note}
        </Typography.Paragraph>
      </Card>
    </div>
  );
}
