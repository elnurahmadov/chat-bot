import type { ThemeConfig } from 'antd';

/** Ant Design theme of all three screens: the bank's blue as the primary color. */
export const theme: ThemeConfig = {
  token: {
    colorPrimary: '#0b5cad',
    colorSuccess: '#1e7d4f',
    colorError: '#c0392b',
    colorBgLayout: '#f4f6f8',
    borderRadius: 8,
    fontFamily: "system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif",
  },
  components: {
    Layout: {
      headerBg: '#ffffff',
      headerPadding: '0 20px',
      siderBg: '#ffffff',
    },
  },
};
