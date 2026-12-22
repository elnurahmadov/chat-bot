import { DeleteOutlined, DownloadOutlined, InboxOutlined, SyncOutlined, UploadOutlined } from '@ant-design/icons';
import { Button, Card, Col, Form, Input, Modal, Popconfirm, Row, Select, Space, Table, Tooltip, Typography, Upload } from 'antd';
import type { TableColumnsType, UploadFile } from 'antd';
import { useCallback, useEffect, useState } from 'react';
import type { adminApi, DocumentFields } from '../api/admin';
import { errorText } from '../api/http';
import type { DocumentInfo } from '../api/types';
import { formatTime } from '../components/format';
import { useToast } from '../components/Toast';
import { t } from '../i18n';

type AdminApi = ReturnType<typeof adminApi>;

const LANGUAGES = ['az', 'ru', 'en'];

/**
 * Lets the browser save the downloaded file under its original name. The file is fetched with the admin header, so a plain
 * link to the API cannot be used.
 */
function saveFile(content: Blob, fileName: string) {
  const url = URL.createObjectURL(content);
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  document.body.appendChild(link);
  link.click();
  link.remove();
  // Some browsers start the download only after the click handler returns
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

/**
 * Knowledge-base documents: upload, download of the original file, new version and removal.
 */
export function DocumentsTab({ api }: { api: AdminApi }) {
  const [documents, setDocuments] = useState<DocumentInfo[]>([]);
  const [loading, setLoading] = useState(true);
  const [versionFor, setVersionFor] = useState<DocumentInfo | null>(null);
  const [downloading, setDownloading] = useState<string | null>(null);
  const toast = useToast();

  const load = useCallback(async () => {
    try {
      setDocuments(await api.documents());
    } catch (e) {
      toast.error(errorText(e, t.common.error));
    } finally {
      setLoading(false);
    }
  }, [api, toast]);

  useEffect(() => {
    load();
  }, [load]);

  const upload = async (file: File, fields: DocumentFields) => {
    try {
      await api.upload(file, fields);
      toast.success(t.admin.uploaded);
      await load();
      return true;
    } catch (e) {
      toast.error(errorText(e, t.common.error));
      return false;
    }
  };

  const uploadVersion = async (file: File, fields: DocumentFields) => {
    if (!versionFor) {
      return false;
    }
    try {
      await api.uploadNewVersion(versionFor.id, file, fields);
      toast.success(t.admin.uploaded);
      setVersionFor(null);
      await load();
      return true;
    } catch (e) {
      toast.error(errorText(e, t.common.error));
      return false;
    }
  };

  const download = async (document: DocumentInfo) => {
    setDownloading(document.id);
    try {
      saveFile(await api.downloadFile(document.id), document.fileName);
    } catch (e) {
      toast.error(errorText(e, t.common.error));
    } finally {
      setDownloading(null);
    }
  };

  const remove = async (document: DocumentInfo) => {
    try {
      await api.remove(document.id);
      toast.success(t.admin.removed);
      await load();
    } catch (e) {
      toast.error(errorText(e, t.common.error));
    }
  };

  const columns: TableColumnsType<DocumentInfo> = [
    {
      title: t.admin.docTitle,
      key: 'title',
      render: (_, d) => (
        <>
          <div className="break-anywhere">{d.title}</div>
          <Typography.Text type="secondary" className="break-anywhere">
            {d.fileName}
          </Typography.Text>
        </>
      ),
    },
    { title: t.admin.language, dataIndex: 'language', width: 70 },
    { title: t.admin.department, dataIndex: 'department', width: 140 },
    { title: t.admin.uploadedBy, dataIndex: 'uploadedBy', width: 140 },
    { title: t.admin.lastUpdated, dataIndex: 'createdAt', width: 150, render: (value: string) => formatTime(value) },
    {
      title: t.admin.actions,
      key: 'actions',
      width: 380,
      render: (_, d) => (
        <Space wrap size={6}>
          <Tooltip title={d.fileAvailable ? undefined : t.admin.fileNotStored}>
            <Button
              size="small"
              icon={<DownloadOutlined />}
              onClick={() => download(d)}
              disabled={!d.fileAvailable}
              loading={downloading === d.id}
            >
              {t.admin.download}
            </Button>
          </Tooltip>
          <Button size="small" icon={<SyncOutlined />} onClick={() => setVersionFor(d)}>
            {t.admin.newVersion}
          </Button>
          <Popconfirm
            title={t.admin.confirmRemove(d.title)}
            okText={t.admin.remove}
            okButtonProps={{ danger: true }}
            cancelText={t.common.cancel}
            onConfirm={() => remove(d)}
          >
            <Button size="small" danger icon={<DeleteOutlined />}>
              {t.admin.remove}
            </Button>
          </Popconfirm>
        </Space>
      ),
    },
  ];

  return (
    <Space orientation="vertical" size={16} className="full-width">
      <Card title={t.admin.upload}>
        <DocumentForm submitText={t.admin.upload} isNew onSubmit={upload} />
      </Card>

      <Modal
        open={versionFor !== null}
        title={versionFor ? `${t.admin.newVersion}: ${versionFor.title}` : undefined}
        onCancel={() => setVersionFor(null)}
        footer={null}
        destroyOnHidden
        width={640}
      >
        <Typography.Paragraph type="secondary">{t.admin.keepEmptyNote}</Typography.Paragraph>
        <DocumentForm submitText={t.admin.uploadNewVersion} onSubmit={uploadVersion} onCancel={() => setVersionFor(null)} />
      </Modal>

      <Card styles={{ body: { padding: 0 } }}>
        <Table<DocumentInfo>
          rowKey="id"
          columns={columns}
          dataSource={documents}
          loading={loading}
          pagination={false}
          scroll={{ x: 1000 }}
          locale={{ emptyText: t.admin.noDocuments }}
        />
      </Card>
    </Space>
  );
}

interface FormProps {
  submitText: string;
  /** A new document (not a new version): the language is preselected. */
  isNew?: boolean;
  onSubmit: (file: File, fields: DocumentFields) => Promise<boolean>;
  onCancel?: () => void;
}

interface FormValues {
  title?: string;
  department?: string;
  language?: string;
}

/**
 * Upload form. For a new version empty fields are taken over from the old version by the backend.
 */
function DocumentForm({ submitText, isNew, onSubmit, onCancel }: FormProps) {
  const [form] = Form.useForm<FormValues>();
  const [files, setFiles] = useState<UploadFile[]>([]);
  const [sending, setSending] = useState(false);
  const file = files[0]?.originFileObj;

  const submit = async (values: FormValues) => {
    if (!file) {
      return;
    }
    setSending(true);
    const ok = await onSubmit(file, {
      title: values.title?.trim() ?? '',
      department: values.department?.trim() ?? '',
      language: values.language ?? '',
    });
    setSending(false);
    if (ok) {
      setFiles([]);
      form.resetFields();
    }
  };

  return (
    <Form form={form} layout="vertical" onFinish={submit} initialValues={{ language: isNew ? 'az' : undefined }}>
      <Form.Item label={t.admin.file} required>
        {/* beforeUpload returns false: the file is kept in the form and sent by onSubmit with the admin header */}
        <Upload.Dragger
          fileList={files}
          beforeUpload={() => false}
          onChange={({ fileList }) => setFiles(fileList.slice(-1))}
          maxCount={1}
        >
          <p className="ant-upload-drag-icon">
            <InboxOutlined />
          </p>
          <p className="ant-upload-text">{t.admin.chooseFile}</p>
        </Upload.Dragger>
      </Form.Item>
      <Row gutter={12}>
        <Col xs={24} md={10}>
          <Form.Item label={t.admin.docTitle} name="title">
            <Input maxLength={255} />
          </Form.Item>
        </Col>
        <Col xs={24} md={8}>
          <Form.Item label={t.admin.department} name="department">
            <Input maxLength={100} />
          </Form.Item>
        </Col>
        <Col xs={24} md={6}>
          <Form.Item label={t.admin.language} name="language">
            <Select
              allowClear={!isNew}
              placeholder="—"
              options={LANGUAGES.map((l) => ({ value: l, label: l }))}
            />
          </Form.Item>
        </Col>
      </Row>
      <Space>
        <Button type="primary" htmlType="submit" icon={<UploadOutlined />} disabled={!file} loading={sending}>
          {submitText}
        </Button>
        {onCancel && <Button onClick={onCancel}>{t.common.cancel}</Button>}
      </Space>
    </Form>
  );
}
