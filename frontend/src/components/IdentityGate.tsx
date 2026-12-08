import { useState, type FormEvent, type ReactNode } from 'react';
import { t } from '../i18n';

interface Props {
  label: string;
  value: string | null;
  onSubmit: (value: string) => void;
  children: (value: string) => ReactNode;
}

/**
 * TEMPORARY: asks for the identity sent in the temporary header until real authentication is integrated.
 */
export function IdentityGate({ label, value, onSubmit, children }: Props) {
  const [input, setInput] = useState('');

  if (value) {
    return <>{children(value)}</>;
  }

  const submit = (event: FormEvent) => {
    event.preventDefault();
    const trimmed = input.trim();
    if (trimmed) {
      onSubmit(trimmed);
    }
  };

  return (
    <div className="identity">
      <form className="card identity__form" onSubmit={submit}>
        <h2>{t.identity.title}</h2>
        <label>
          {label}
          <input value={input} onChange={(e) => setInput(e.target.value)} maxLength={100} autoFocus />
        </label>
        <button type="submit" className="button button--primary" disabled={!input.trim()}>
          {t.identity.submit}
        </button>
        <p className="muted">{t.identity.note}</p>
      </form>
    </div>
  );
}
