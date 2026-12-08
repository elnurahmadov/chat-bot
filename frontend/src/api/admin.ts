import { request } from './http';
import { ADMIN_HEADER } from './identity';
import type { AdminConversation, DocumentInfo, MessageDetail, Page } from './types';

export interface DocumentFields {
  title?: string;
  department?: string;
  accessLevel?: string;
  language?: string;
}

function documentForm(file: File, fields: DocumentFields): FormData {
  const form = new FormData();
  form.append('file', file);
  for (const [key, value] of Object.entries(fields)) {
    if (value) {
      form.append(key, value);
    }
  }
  return form;
}

/**
 * Admin API: the existing document management endpoints and the chat history.
 */
export function adminApi(username: string) {
  const headers = { [ADMIN_HEADER]: username };
  return {
    documents: () => request<DocumentInfo[]>('/admin/documents', { headers }),
    upload: (file: File, fields: DocumentFields) =>
      request<DocumentInfo>('/admin/documents', { method: 'POST', headers, form: documentForm(file, fields) }),
    uploadNewVersion: (id: string, file: File, fields: DocumentFields) =>
      request<DocumentInfo>(`/admin/documents/${id}/versions`, { method: 'POST', headers, form: documentForm(file, fields) }),
    remove: (id: string) => request<void>(`/admin/documents/${id}`, { method: 'DELETE', headers }),
    conversations: (page: number, size: number) =>
      request<Page<AdminConversation>>(`/admin/conversations?page=${page}&size=${size}`, { headers }),
    messages: (id: string) => request<MessageDetail[]>(`/admin/conversations/${id}/messages`, { headers }),
  };
}
