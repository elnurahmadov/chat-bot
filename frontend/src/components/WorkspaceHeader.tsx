import { LogoutOutlined, UserOutlined } from '@ant-design/icons';
import { Button, Layout, Space, Typography } from 'antd';
import { t } from '../i18n';

/** Top bar of the operator and admin screens: screen title, the signed-in user and "Çıxış". */
export function WorkspaceHeader({ title, username, onLogout }: { title: string; username: string; onLogout: () => void }) {
  return (
    <Layout.Header className="workspace__header">
      <Typography.Title level={4} className="workspace__title">
        {title}
      </Typography.Title>
      <Space size="middle">
        <Typography.Text type="secondary">
          <UserOutlined /> {username}
        </Typography.Text>
        <Button icon={<LogoutOutlined />} onClick={onLogout}>
          {t.identity.logout}
        </Button>
      </Space>
    </Layout.Header>
  );
}
