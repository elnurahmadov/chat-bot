import { ArrowLeftOutlined, PlusOutlined } from '@ant-design/icons';
import { Badge, Button, Card, Descriptions, Divider, Rate, Segmented, Space, Spin, Table, Tag, Typography } from 'antd';
import type { DescriptionsProps, TableColumnsType, TablePaginationConfig } from 'antd';
import { useCallback, useEffect, useState } from 'react';
import type { adminApi } from '../api/admin';
import { errorText } from '../api/http';
import type {
  AdminConversation,
  AdminConversationFilter,
  AdminFilterCounts,
  AdminMessage,
  ConversationStatus,
  Page,
  UnansweredQuestion,
} from '../api/types';
import { formatTime } from '../components/format';
import { MessageDetailList } from '../components/MessageDetailList';
import { useToast } from '../components/Toast';
import { t } from '../i18n';

type AdminApi = ReturnType<typeof adminApi>;

/** The conversation filters of the backend, plus the list of questions the AI found no answer to. */
type Filter = AdminConversationFilter | 'UNANSWERED' | 'ALL';

const PAGE_SIZE = 20;

const FILTERS: { filter: Exclude<Filter, 'ALL'>; count: (counts: AdminFilterCounts) => number }[] = [
  { filter: 'HANDED_OFF', count: (c) => c.handedOff },
  { filter: 'UNANSWERED', count: (c) => c.unansweredQuestions },
  { filter: 'NEGATIVE_FEEDBACK', count: (c) => c.negativeFeedback },
  { filter: 'LOW_RATING', count: (c) => c.lowRating },
];

const STATUS_COLOR: Record<ConversationStatus, string> = {
  AI_ACTIVE: 'blue',
  WAITING_OPERATOR: 'gold',
  WITH_OPERATOR: 'orange',
  CLOSED: 'default',
};

/**
 * Chat history: every conversation (deleted ones too) and how the AI and the operators answered, with filters.
 */
export function HistoryTab({ api, onAddDocument }: { api: AdminApi; onAddDocument: () => void }) {
  const [filter, setFilter] = useState<Filter>('ALL');
  const [counts, setCounts] = useState<AdminFilterCounts | null>(null);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [conversations, setConversations] = useState<Page<AdminConversation> | null>(null);
  const [questions, setQuestions] = useState<Page<UnansweredQuestion> | null>(null);
  const [selected, setSelected] = useState<AdminConversation | null>(null);
  const [messages, setMessages] = useState<AdminMessage[] | null>(null);
  const toast = useToast();

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setCounts(await api.filterCounts());
      if (filter === 'UNANSWERED') {
        setQuestions(await api.unansweredQuestions(page, PAGE_SIZE));
      } else {
        setConversations(await api.conversations(page, PAGE_SIZE, filter === 'ALL' ? null : filter));
      }
    } catch (e) {
      toast.error(errorText(e, t.common.error));
    } finally {
      setLoading(false);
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
    return <ConversationDetail conversation={selected} messages={messages} onBack={() => setSelected(null)} />;
  }

  const current = filter === 'UNANSWERED' ? questions : conversations;
  const pagination: TablePaginationConfig = {
    current: page + 1,
    pageSize: PAGE_SIZE,
    total: current?.page.totalElements ?? 0,
    showSizeChanger: false,
    onChange: (next) => setPage(next - 1),
  };

  const questionColumns: TableColumnsType<UnansweredQuestion> = [
    { title: t.admin.question, dataIndex: 'question', render: (value: string) => <span className="break-anywhere">{value}</span> },
    { title: '', dataIndex: 'timesAsked', width: 160, render: (n: number) => <Tag>{t.admin.timesAsked(n)}</Tag> },
    { title: t.admin.lastAsked, dataIndex: 'lastAskedAt', width: 150, render: (value: string) => formatTime(value) },
    {
      title: t.admin.actions,
      key: 'actions',
      width: 180,
      render: () => (
        <Button size="small" type="primary" icon={<PlusOutlined />} onClick={onAddDocument}>
          {t.admin.addDocument}
        </Button>
      ),
    },
  ];

  const conversationColumns: TableColumnsType<AdminConversation> = [
    { title: t.admin.createdAt, dataIndex: 'createdAt', width: 150, render: (value: string) => formatTime(value) },
    { title: t.admin.customer, dataIndex: 'customerId', width: 140 },
    { title: t.admin.conversationTitle, dataIndex: 'title', render: (value: string | null) => value ?? '—' },
    {
      title: t.admin.status,
      key: 'status',
      width: 190,
      render: (_, c) => (
        <>
          <Tag color={STATUS_COLOR[c.status]}>{t.status[c.status]}</Tag>
          {c.closeReason && <div className="secondary-line">{t.closeReason[c.closeReason]}</div>}
        </>
      ),
    },
    { title: t.admin.operator, dataIndex: 'operatorUsername', width: 140 },
    {
      title: t.admin.deleted,
      dataIndex: 'deleted',
      width: 90,
      render: (deleted: boolean) => (deleted ? <Tag color="red">{t.admin.yes}</Tag> : null),
    },
  ];

  return (
    <Space orientation="vertical" size={16} className="full-width">
      <Segmented<Filter>
        value={filter}
        onChange={choose}
        options={[
          { value: 'ALL', label: t.admin.filters.all },
          ...FILTERS.map((f) => ({
            value: f.filter,
            label: (
              <Space size={6}>
                {t.admin.filters[f.filter]}
                {counts && <Badge count={f.count(counts)} showZero overflowCount={9999} color={filter === f.filter ? '#0b5cad' : '#8c8c8c'} />}
              </Space>
            ),
          })),
        ]}
      />

      <Card styles={{ body: { padding: 0 } }}>
        {filter === 'UNANSWERED' ? (
          <Table<UnansweredQuestion>
            rowKey={(q) => `${q.question}-${q.lastAskedAt}`}
            columns={questionColumns}
            dataSource={questions?.content ?? []}
            loading={loading}
            pagination={pagination}
            scroll={{ x: 800 }}
            locale={{ emptyText: t.admin.noQuestions }}
          />
        ) : (
          <Table<AdminConversation>
            rowKey="id"
            columns={conversationColumns}
            dataSource={conversations?.content ?? []}
            loading={loading}
            pagination={pagination}
            scroll={{ x: 900 }}
            rowClassName="clickable-row"
            onRow={(c) => ({ onClick: () => open(c) })}
            locale={{ emptyText: t.admin.noConversations }}
          />
        )}
      </Card>
    </Space>
  );
}

interface DetailProps {
  conversation: AdminConversation;
  messages: AdminMessage[] | null;
  onBack: () => void;
}

function ConversationDetail({ conversation, messages, onBack }: DetailProps) {
  const items: DescriptionsProps['items'] = [
    { key: 'customer', label: t.admin.customer, children: conversation.customerId },
    {
      key: 'status',
      label: t.admin.status,
      children: (
        <>
          <Tag color={STATUS_COLOR[conversation.status]}>{t.status[conversation.status]}</Tag>
          {conversation.closeReason && t.closeReason[conversation.closeReason]}
        </>
      ),
    },
    { key: 'createdAt', label: t.admin.createdAt, children: formatTime(conversation.createdAt) },
  ];
  if (conversation.operatorUsername) {
    items.push({ key: 'operator', label: t.admin.operator, children: conversation.operatorUsername });
  }
  if (conversation.deleted) {
    items.push({ key: 'deleted', label: t.admin.deleted, children: <Tag color="red">{t.admin.yes}</Tag> });
  }

  return (
    <Space orientation="vertical" size={16} className="full-width">
      <Button icon={<ArrowLeftOutlined />} onClick={onBack}>
        {t.admin.back}
      </Button>
      <Card title={conversation.title ?? '—'}>
        <Descriptions size="small" column={{ xs: 1, md: 3 }} items={items} />
      </Card>
      <Card>
        {messages === null ? (
          <div className="center">
            <Spin />
          </div>
        ) : (
          <MessageDetailList messages={messages} />
        )}
        {conversation.ratingStars != null && (
          <>
            <Divider />
            <Space orientation="vertical" size={4}>
              <Space>
                <Typography.Text strong>{t.admin.rating}:</Typography.Text>
                <Rate disabled value={conversation.ratingStars} />
                <Typography.Text type="secondary">({conversation.ratingStars} / 5)</Typography.Text>
              </Space>
              {conversation.ratingComment && (
                <div className="pre-wrap">
                  <Typography.Text strong>{t.admin.ratingComment}: </Typography.Text>
                  {conversation.ratingComment}
                </div>
              )}
            </Space>
          </>
        )}
      </Card>
    </Space>
  );
}
