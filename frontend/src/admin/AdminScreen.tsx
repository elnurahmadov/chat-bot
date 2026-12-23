import { FileTextOutlined, HistoryOutlined } from '@ant-design/icons';
import { Layout, Tabs } from 'antd';
import { useMemo, useState } from 'react';
import { adminApi } from '../api/admin';
import { WorkspaceHeader } from '../components/WorkspaceHeader';
import { t } from '../i18n';
import { DocumentsTab } from './DocumentsTab';
import { HistoryTab } from './HistoryTab';

type Tab = 'documents' | 'history';

export function AdminScreen({ username, onLogout }: { username: string; onLogout: () => void }) {
  const api = useMemo(() => adminApi(username), [username]);
  const [tab, setTab] = useState<Tab>('documents');

  return (
    <Layout className="workspace">
      <WorkspaceHeader title={t.admin.title} username={username} onLogout={onLogout} />
      <Layout.Content className="workspace__content">
        <Tabs
          activeKey={tab}
          onChange={(key) => setTab(key as Tab)}
          destroyOnHidden
          items={[
            {
              key: 'documents',
              label: t.admin.documentsTab,
              icon: <FileTextOutlined />,
              children: <DocumentsTab api={api} />,
            },
            {
              key: 'history',
              label: t.admin.historyTab,
              icon: <HistoryOutlined />,
              children: <HistoryTab api={api} onAddDocument={() => setTab('documents')} />,
            },
          ]}
        />
      </Layout.Content>
    </Layout>
  );
}
