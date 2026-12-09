import { useMemo, useState } from 'react';
import { adminApi } from '../api/admin';
import { t } from '../i18n';
import { DocumentsTab } from './DocumentsTab';
import { HistoryTab } from './HistoryTab';

type Tab = 'documents' | 'history';

export function AdminScreen({ username, onLogout }: { username: string; onLogout: () => void }) {
  const api = useMemo(() => adminApi(username), [username]);
  const [tab, setTab] = useState<Tab>('documents');

  return (
    <div className="workspace">
      <header className="workspace__header">
        <h1>{t.admin.title}</h1>
        <nav className="tabs">
          <button className={tab === 'documents' ? 'tab tab--active' : 'tab'} onClick={() => setTab('documents')}>
            {t.admin.documentsTab}
          </button>
          <button className={tab === 'history' ? 'tab tab--active' : 'tab'} onClick={() => setTab('history')}>
            {t.admin.historyTab}
          </button>
        </nav>
        <span className="muted">{username}</span>
        <button className="button button--small button--secondary" onClick={onLogout}>
          {t.identity.logout}
        </button>
      </header>
      <div className="workspace__content">
        {tab === 'documents' ? <DocumentsTab api={api} /> : <HistoryTab api={api} onAddDocument={() => setTab('documents')} />}
      </div>
    </div>
  );
}
