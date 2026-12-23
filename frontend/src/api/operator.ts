import { request } from './http';
import { OPERATOR_HEADER } from './identity';
import type { MessageDetail, OperatorConversation } from './types';

export function operatorApi(username: string) {
  const headers = { [OPERATOR_HEADER]: username };
  const base = '/operator/conversations';
  return {
    waiting: () => request<OperatorConversation[]>(`${base}/waiting`, { headers }),
    mine: () => request<OperatorConversation[]>(`${base}/mine`, { headers }),
    messages: (id: string) => request<MessageDetail[]>(`${base}/${id}/messages`, { headers }),
    take: (id: string) => request<OperatorConversation>(`${base}/${id}/take`, { method: 'POST', headers }),
    release: (id: string) => request<OperatorConversation>(`${base}/${id}/release`, { method: 'POST', headers }),
    reply: (id: string, content: string) =>
      request<MessageDetail>(`${base}/${id}/messages`, { method: 'POST', headers, json: { content } }),
    close: (id: string) => request<OperatorConversation>(`${base}/${id}/close`, { method: 'POST', headers }),
  };
}
