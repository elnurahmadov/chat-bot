import { useCallback, useEffect, useState, type FormEvent } from 'react';
import type { adminApi, DocumentFields } from '../api/admin';
import { errorText } from '../api/http';
import type { DocumentInfo } from '../api/types';
import { formatTime } from '../components/format';
import { t } from '../i18n';

type AdminApi = ReturnType<typeof adminApi>;

const ACCESS_LEVELS = ['PUBLIC', 'INTERNAL'];
const LANGUAGES = ['az', 'ru', 'en'];

/**
 * Knowledge-base documents: upload, new version and removal through the existing admin document API.
 */
export function DocumentsTab({ api }: { api: AdminApi }) {
  const [documents, setDocuments] = useState<DocumentInfo[]>([]);
  const [message, setMessage] = useState<{ text: string; error: boolean } | null>(null);
  const [versionFor, setVersionFor] = useState<DocumentInfo | null>(null);

  const load = useCallback(async () => {
    try {
      setDocuments(await api.documents());
    } catch (e) {
      setMessage({ text: errorText(e, t.common.error), error: true });
    }
  }, [api]);

  useEffect(() => {
    load();
  }, [load]);

  const upload = async (file: File, fields: DocumentFields) => {
    try {
      await api.upload(file, fields);
      setMessage({ text: t.admin.uploaded, error: false });
      await load();
      return true;
    } catch (e) {
      setMessage({ text: errorText(e, t.common.error), error: true });
      return false;
    }
  };

  const uploadVersion = async (file: File, fields: DocumentFields) => {
    if (!versionFor) {
      return false;
    }
    try {
      await api.uploadNewVersion(versionFor.id, file, fields);
      setMessage({ text: t.admin.uploaded, error: false });
      setVersionFor(null);
      await load();
      return true;
    } catch (e) {
      setMessage({ text: errorText(e, t.common.error), error: true });
      return false;
    }
  };

  const remove = async (document: DocumentInfo) => {
    if (!window.confirm(t.admin.confirmRemove(document.title))) {
      return;
    }
    try {
      await api.remove(document.id);
      setMessage({ text: t.admin.removed, error: false });
      await load();
    } catch (e) {
      setMessage({ text: errorText(e, t.common.error), error: true });
    }
  };

  return (
    <div className="stack">
      {message && <div className={message.error ? 'notice notice--error' : 'notice notice--success'}>{message.text}</div>}

      <DocumentForm title={t.admin.upload} submitText={t.admin.upload} requireAccessLevel onSubmit={upload} />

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
          <table className="table">
            <thead>
              <tr>
                <th>{t.admin.docTitle}</th>
                <th>{t.admin.version}</th>
                <th>{t.admin.accessLevel}</th>
                <th>{t.admin.language}</th>
                <th>{t.admin.department}</th>
                <th>{t.admin.chunks}</th>
                <th>{t.admin.uploadedBy}</th>
                <th>{t.admin.uploadedAt}</th>
                <th>{t.admin.actions}</th>
              </tr>
            </thead>
            <tbody>
              {documents.map((d) => (
                <tr key={d.id}>
                  <td>
                    {d.title}
                    <div className="muted">{d.fileName}</div>
                  </td>
                  <td>{d.version}</td>
                  <td>
                    <span className={d.accessLevel === 'PUBLIC' ? 'badge badge--public' : 'badge'}>{d.accessLevel}</span>
                  </td>
                  <td>{d.language}</td>
                  <td>{d.department}</td>
                  <td>{d.chunkCount}</td>
                  <td>{d.uploadedBy}</td>
                  <td>{formatTime(d.createdAt)}</td>
                  <td className="table__actions">
                    <button className="button button--small" onClick={() => setVersionFor(d)}>
                      {t.admin.newVersion}
                    </button>
                    <button className="button button--small button--danger" onClick={() => remove(d)}>
                      {t.admin.remove}
                    </button>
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
  requireAccessLevel?: boolean;
  onSubmit: (file: File, fields: DocumentFields) => Promise<boolean>;
  onCancel?: () => void;
}

/**
 * Upload form. For a new version empty fields are taken over from the old version by the backend.
 */
function DocumentForm({ title, submitText, note, requireAccessLevel, onSubmit, onCancel }: FormProps) {
  const [file, setFile] = useState<File | null>(null);
  const [docTitle, setDocTitle] = useState('');
  const [department, setDepartment] = useState('');
  const [accessLevel, setAccessLevel] = useState(requireAccessLevel ? 'PUBLIC' : '');
  const [language, setLanguage] = useState(requireAccessLevel ? 'az' : '');
  const [sending, setSending] = useState(false);
  const [formKey, setFormKey] = useState(0);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!file) {
      return;
    }
    setSending(true);
    const ok = await onSubmit(file, { title: docTitle.trim(), department: department.trim(), accessLevel, language });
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
          {t.admin.accessLevel}
          <select value={accessLevel} onChange={(e) => setAccessLevel(e.target.value)}>
            {!requireAccessLevel && <option value="">—</option>}
            {ACCESS_LEVELS.map((level) => (
              <option key={level} value={level}>
                {t.admin.accessLevels[level]}
              </option>
            ))}
          </select>
        </label>
        <label>
          {t.admin.language}
          <select value={language} onChange={(e) => setLanguage(e.target.value)}>
            {!requireAccessLevel && <option value="">—</option>}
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
          <button type="button" className="button" onClick={onCancel}>
            {t.common.cancel}
          </button>
        )}
      </div>
    </form>
  );
}
