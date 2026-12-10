import { useCallback, useEffect, useState, type FormEvent } from 'react';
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
  const [versionFor, setVersionFor] = useState<DocumentInfo | null>(null);
  const [downloading, setDownloading] = useState<string | null>(null);
  const toast = useToast();

  const load = useCallback(async () => {
    try {
      setDocuments(await api.documents());
    } catch (e) {
      toast.error(errorText(e, t.common.error));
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
    if (!window.confirm(t.admin.confirmRemove(document.title))) {
      return;
    }
    try {
      await api.remove(document.id);
      toast.success(t.admin.removed);
      await load();
    } catch (e) {
      toast.error(errorText(e, t.common.error));
    }
  };

  return (
    <div className="stack">
      <DocumentForm title={t.admin.upload} submitText={t.admin.upload} isNew onSubmit={upload} />

      {versionFor && (
        <DocumentForm
          title={`${t.admin.newVersion}: ${versionFor.title}`}
          submitText={t.admin.uploadNewVersion}
          note={t.admin.keepEmptyNote}
          onSubmit={uploadVersion}
          onCancel={() => setVersionFor(null)}
        />
      )}

      <div className="card table-wrap">
        {documents.length === 0 ? (
          <p className="muted">{t.admin.noDocuments}</p>
        ) : (
          <table className="table documents-table">
            <colgroup>
              <col />
              <col className="documents-table__language" />
              <col className="documents-table__department" />
              <col className="documents-table__uploaded-by" />
              <col className="documents-table__updated" />
              <col className="documents-table__actions" />
            </colgroup>
            <thead>
              <tr>
                <th>{t.admin.docTitle}</th>
                <th>{t.admin.language}</th>
                <th>{t.admin.department}</th>
                <th>{t.admin.uploadedBy}</th>
                <th>{t.admin.lastUpdated}</th>
                <th className="documents-table__actions-cell">{t.admin.actions}</th>
              </tr>
            </thead>
            <tbody>
              {documents.map((d) => (
                <tr key={d.id}>
                  <td>
                    {d.title}
                    <div className="muted">{d.fileName}</div>
                  </td>
                  <td>{d.language}</td>
                  <td>{d.department}</td>
                  <td>{d.uploadedBy}</td>
                  <td>{formatTime(d.createdAt)}</td>
                  <td className="documents-table__actions-cell">
                    <div className="table__actions">
                      <button
                        className="button button--small button--secondary"
                        onClick={() => download(d)}
                        disabled={!d.fileAvailable || downloading === d.id}
                        title={d.fileAvailable ? undefined : t.admin.fileNotStored}
                      >
                        <span aria-hidden="true">⬇</span> {downloading === d.id ? t.common.loading : t.admin.download}
                      </button>
                      <button className="button button--small button--secondary" onClick={() => setVersionFor(d)}>
                        <span aria-hidden="true">⟳</span> {t.admin.newVersion}
                      </button>
                      <button className="button button--small button--danger" onClick={() => remove(d)}>
                        <span aria-hidden="true">🗑</span> {t.admin.remove}
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
}

interface FormProps {
  title: string;
  submitText: string;
  note?: string;
  /** A new document (not a new version): the language is preselected. */
  isNew?: boolean;
  onSubmit: (file: File, fields: DocumentFields) => Promise<boolean>;
  onCancel?: () => void;
}

/**
 * Upload form. For a new version empty fields are taken over from the old version by the backend.
 */
function DocumentForm({ title, submitText, note, isNew, onSubmit, onCancel }: FormProps) {
  const [file, setFile] = useState<File | null>(null);
  const [docTitle, setDocTitle] = useState('');
  const [department, setDepartment] = useState('');
  const [language, setLanguage] = useState(isNew ? 'az' : '');
  const [sending, setSending] = useState(false);
  const [formKey, setFormKey] = useState(0);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!file) {
      return;
    }
    setSending(true);
    const ok = await onSubmit(file, { title: docTitle.trim(), department: department.trim(), language });
    setSending(false);
    if (ok) {
      setFile(null);
      setDocTitle('');
      setDepartment('');
      setFormKey((k) => k + 1);
    }
  };

  return (
    <form className="card form" onSubmit={submit} key={formKey}>
      <h2>{title}</h2>
      {note && <p className="muted">{note}</p>}
      <div className="form__grid">
        <label>
          {t.admin.file}
          <input type="file" onChange={(e) => setFile(e.target.files?.[0] ?? null)} required />
        </label>
        <label>
          {t.admin.docTitle}
          <input value={docTitle} onChange={(e) => setDocTitle(e.target.value)} maxLength={255} />
        </label>
        <label>
          {t.admin.department}
          <input value={department} onChange={(e) => setDepartment(e.target.value)} maxLength={100} />
        </label>
        <label>
          {t.admin.language}
          <select value={language} onChange={(e) => setLanguage(e.target.value)}>
            {!isNew && <option value="">—</option>}
            {LANGUAGES.map((l) => (
              <option key={l} value={l}>
                {l}
              </option>
            ))}
          </select>
        </label>
      </div>
      <div className="form__actions">
        <button type="submit" className="button button--primary" disabled={!file || sending}>
          {sending ? t.common.loading : submitText}
        </button>
        {onCancel && (
          <button type="button" className="button button--secondary" onClick={onCancel}>
            {t.common.cancel}
          </button>
        )}
      </div>
    </form>
  );
}
