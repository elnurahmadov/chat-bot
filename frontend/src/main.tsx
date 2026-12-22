import { App as AntApp, ConfigProvider } from 'antd';
import azAZ from 'antd/locale/az_AZ';
import { lazy, Suspense, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { adminIdentity, customerId, operatorIdentity, setCustomerId } from './api/identity';
import { IdentityGate } from './components/IdentityGate';
import { CustomerChat } from './customer/CustomerChat';
import { t } from './i18n';
import { theme } from './theme';
import './styles.css';

// Loaded only on /operator and /admin: the customer chat (mobile WebView) does not download the staff screens.
const AdminScreen = lazy(() => import('./admin/AdminScreen').then((m) => ({ default: m.AdminScreen })));
const OperatorScreen = lazy(() => import('./operator/OperatorScreen').then((m) => ({ default: m.OperatorScreen })));

/**
 * Three screens of one application: / — customer chat (mobile WebView and site), /operator, /admin.
 */
function App() {
  const path = window.location.pathname.replace(/\/+$/, '');
  if (path.endsWith('/operator')) {
    return <StaffGate label={t.identity.operatorLabel} identity={operatorIdentity} screen="operator" />;
  }
  if (path.endsWith('/admin')) {
    return <StaffGate label={t.identity.adminLabel} identity={adminIdentity} screen="admin" />;
  }
  return <CustomerGate />;
}

function CustomerGate() {
  const [id, setId] = useState(customerId());
  return (
    <IdentityGate
      label={t.identity.customerLabel}
      value={id}
      onSubmit={(value) => {
        setCustomerId(value);
        setId(value);
      }}
    >
      {(value) => <CustomerChat customerId={value} />}
    </IdentityGate>
  );
}

interface StaffGateProps {
  label: string;
  identity: { get: () => string | null; set: (v: string) => void; clear: () => void };
  screen: 'operator' | 'admin';
}

function StaffGate({ label, identity, screen }: StaffGateProps) {
  const [username, setUsername] = useState(identity.get());
  const logout = () => {
    identity.clear();
    setUsername(null);
  };
  return (
    <IdentityGate
      label={label}
      value={username}
      onSubmit={(value) => {
        identity.set(value);
        setUsername(value);
      }}
    >
      {(value) => (
        <Suspense fallback={null}>
          {screen === 'operator' ? (
            <OperatorScreen username={value} onLogout={logout} />
          ) : (
            <AdminScreen username={value} onLogout={logout} />
          )}
        </Suspense>
      )}
    </IdentityGate>
  );
}

// No <StrictMode>: in development it mounts every screen twice, so each initial API request was sent twice.
// <AntApp> gives the screens the context-aware notification API (components/Toast.tsx).
createRoot(document.getElementById('root')!).render(
  <ConfigProvider locale={azAZ} theme={theme}>
    <AntApp className="app-root">
      <App />
    </AntApp>
  </ConfigProvider>,
);
