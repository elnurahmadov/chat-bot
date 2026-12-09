import { useState } from 'react';
import { createRoot } from 'react-dom/client';
import { AdminScreen } from './admin/AdminScreen';
import { adminIdentity, customerId, operatorIdentity, setCustomerId } from './api/identity';
import { IdentityGate } from './components/IdentityGate';
import { ToastProvider } from './components/Toast';
import { CustomerChat } from './customer/CustomerChat';
import { t } from './i18n';
import { OperatorScreen } from './operator/OperatorScreen';
import './styles.css';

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
      {(value) =>
        screen === 'operator' ? <OperatorScreen username={value} onLogout={logout} /> : <AdminScreen username={value} onLogout={logout} />
      }
    </IdentityGate>
  );
}

// No <StrictMode>: in development it mounts every screen twice, so each initial API request was sent twice.
createRoot(document.getElementById('root')!).render(
  <ToastProvider>
    <App />
  </ToastProvider>,
);
