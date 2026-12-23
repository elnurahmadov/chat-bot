import { CloseCircleOutlined, RollbackOutlined, SendOutlined, UserAddOutlined } from '@ant-design/icons';
import { Badge, Button, Card, Empty, Flex, Input, Layout, Popconfirm, Space, Typography } from 'antd';
import { useCallback, useMemo, useState, type FormEvent } from 'react';
import { ApiError, errorText } from '../api/http';
import { operatorApi } from '../api/operator';
import type { MessageDetail, OperatorConversation } from '../api/types';
import { formatTime } from '../components/format';
import { MessageDetailList } from '../components/MessageDetailList';
import { useToast } from '../components/Toast';
import { WorkspaceHeader } from '../components/WorkspaceHeader';
import { usePolling } from '../hooks/usePolling';
import { t } from '../i18n';

// The queue and "my conversations" change rarely; the open conversation is refreshed more often.
const LISTS_POLL_MS = 15000;
const MESSAGES_POLL_MS = 5000;
const MAX_REPLY_LENGTH = 2000;

interface Selection {
  id: string;
  own: boolean;
}

/**
 * Operator screen: "Gözləyənlər" (queue) and "Söhbətlərim" on the left, the selected conversation on the right.
 */
export function OperatorScreen({ username, onLogout }: { username: string; onLogout: () => void }) {
  const api = useMemo(() => operatorApi(username), [username]);
  const [waiting, setWaiting] = useState<OperatorConversation[]>([]);
  const [mine, setMine] = useState<OperatorConversation[]>([]);
  const [selected, setSelected] = useState<Selection | null>(null);
  const [messages, setMessages] = useState<MessageDetail[]>([]);
  const [reply, setReply] = useState('');
  const [busy, setBusy] = useState(false);
  const toast = useToast();

  /** Leaves the selected conversation; the reason, if any, is shown as a short-lived notification. */
  const deselect = (text: string | null, kind: 'error' | 'success' = 'error') => {
    setSelected(null);
    setMessages([]);
    setReply('');
    if (text) {
      toast[kind](text);
    }
  };

  const loadLists = useCallback(async () => {
    try {
      const [w, m] = await Promise.all([api.waiting(), api.mine()]);
      setWaiting(w);
      setMine(m);
    } catch (e) {
      toast.error(errorText(e, t.common.error));
    }
  }, [api, toast]);

  const loadMessages = useCallback(async () => {
    if (!selected) {
      return;
    }
    try {
      setMessages(await api.messages(selected.id));
    } catch (e) {
      if (e instanceof ApiError && (e.status === 404 || e.status === 409)) {
        deselect(t.operator.notAvailable);
        loadLists();
      }
    }
  }, [api, selected, loadLists]);

  usePolling(loadLists, LISTS_POLL_MS);
  usePolling(loadMessages, MESSAGES_POLL_MS, selected !== null);

  const select = (conversation: OperatorConversation, own: boolean) => {
    setReply('');
    setMessages([]);
    setSelected({ id: conversation.id, own });
  };

  const run = async (action: () => Promise<void>) => {
    setBusy(true);
    try {
      await action();
    } finally {
      setBusy(false);
    }
  };

  const take = () =>
    run(async () => {
      if (!selected) {
        return;
      }
      try {
        await api.take(selected.id);
        setSelected({ id: selected.id, own: true });
        toast.success(t.operator.taken);
      } catch (e) {
        if (e instanceof ApiError && e.status === 409) {
          setWaiting((list) => list.filter((c) => c.id !== selected.id));
          deselect(t.operator.alreadyTaken);
        } else if (e instanceof ApiError && e.status === 404) {
          deselect(t.operator.notAvailable);
        } else {
          toast.error(errorText(e, t.common.error));
        }
      }
      await loadLists();
    });

  const release = () =>
    run(async () => {
      if (!selected) {
        return;
      }
      try {
        await api.release(selected.id);
        deselect(t.operator.released, 'success');
      } catch (e) {
        deselect(errorText(e, t.operator.notAvailable));
      }
      await loadLists();
    });

  const close = () =>
    run(async () => {
      if (!selected) {
        return;
      }
      try {
        await api.close(selected.id);
        deselect(t.operator.closedNotice, 'success');
      } catch (e) {
        deselect(errorText(e, t.operator.notAvailable));
      }
      await loadLists();
    });

  const sendReply = (event: FormEvent) => {
    event.preventDefault();
    const text = reply.trim();
    if (!selected || !text) {
      return;
    }
    run(async () => {
      try {
        const message = await api.reply(selected.id, text);
        setMessages((list) => [...list, message]);
        setReply('');
      } catch (e) {
        if (e instanceof ApiError && e.status === 409) {
          deselect(t.operator.closedNotice);
          await loadLists();
        } else if (e instanceof ApiError && e.status === 404) {
          deselect(t.operator.notAvailable);
          await loadLists();
        } else {
          toast.error(errorText(e, t.common.error));
        }
      }
    });
  };

  const current = selected && (selected.own ? mine : waiting).find((c) => c.id === selected.id);

  return (
    <Layout className="workspace">
      <WorkspaceHeader title={t.operator.title} username={username} onLogout={onLogout} />

      <Layout className="workspace__body">
        <Layout.Sider width={320} className="sidebar" theme="light">
          <ConversationList
            title={t.operator.waiting}
            conversations={waiting}
            selectedId={selected?.id}
            onSelect={(c) => select(c, false)}
          />
          <ConversationList title={t.operator.mine} conversations={mine} selectedId={selected?.id} onSelect={(c) => select(c, true)} />
        </Layout.Sider>

        <Layout.Content className="panel">
          {!selected ? (
            <Empty className="panel__empty" description={t.operator.selectConversation} />
          ) : (
            <>
              <Card size="small">
                <Flex justify="space-between" align="flex-start" gap={12} wrap>
                  <div>
                    <Typography.Text strong>{current?.title ?? '—'}</Typography.Text>
                    <div className="secondary-line">
                      {t.operator.customer}: {current?.customerId} · {t.operator.handedOffAt}: {formatTime(current?.handedOffAt)}
                    </div>
                  </div>
                  <Space wrap>
                    {selected.own ? (
                      <>
                        <Button icon={<RollbackOutlined />} disabled={busy} onClick={release}>
                          {t.operator.release}
                        </Button>
                        <Popconfirm
                          title={t.operator.confirmClose}
                          okText={t.operator.closeConversation}
                          okButtonProps={{ danger: true }}
                          cancelText={t.common.cancel}
                          onConfirm={close}
                        >
                          <Button danger type="primary" icon={<CloseCircleOutlined />} disabled={busy}>
                            {t.operator.closeConversation}
                          </Button>
                        </Popconfirm>
                      </>
                    ) : (
                      <Button type="primary" icon={<UserAddOutlined />} loading={busy} onClick={take}>
                        {t.operator.take}
                      </Button>
                    )}
                  </Space>
                </Flex>
              </Card>

              <div className="panel__messages">
                <MessageDetailList messages={messages} />
              </div>

              {selected.own && (
                <form className="panel__composer" onSubmit={sendReply}>
                  <Input.TextArea
                    value={reply}
                    onChange={(e) => setReply(e.target.value)}
                    placeholder={t.operator.replyPlaceholder}
                    maxLength={MAX_REPLY_LENGTH}
                    autoSize={{ minRows: 2, maxRows: 6 }}
                  />
                  <Button type="primary" htmlType="submit" icon={<SendOutlined />} loading={busy} disabled={!reply.trim()}>
                    {t.common.send}
                  </Button>
                </form>
              )}
            </>
          )}
        </Layout.Content>
      </Layout>
    </Layout>
  );
}

interface ListProps {
  title: string;
  conversations: OperatorConversation[];
  selectedId: string | undefined;
  onSelect: (conversation: OperatorConversation) => void;
}

function ConversationList({ title, conversations, selectedId, onSelect }: ListProps) {
  return (
    <div className="sidebar__section">
      <Typography.Title level={5}>
        <Space>
          {title}
          <Badge count={conversations.length} showZero color={conversations.length > 0 ? '#0b5cad' : '#bfbfbf'} />
        </Space>
      </Typography.Title>
      {conversations.length === 0 ? (
        <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={t.operator.noConversations} />
      ) : (
        <Flex vertical gap={6}>
          {conversations.map((c) => (
            <Card
              key={c.id}
              size="small"
              hoverable
              className={c.id === selectedId ? 'conversation-card conversation-card--active' : 'conversation-card'}
              onClick={() => onSelect(c)}
            >
              <Typography.Text ellipsis className="conversation-card__title">
                {c.title ?? '—'}
              </Typography.Text>
              <div className="secondary-line">
                {c.customerId} · {formatTime(c.handedOffAt)}
              </div>
            </Card>
          ))}
        </Flex>
      )}
    </div>
  );
}
