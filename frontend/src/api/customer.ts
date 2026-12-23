import { request } from './http';
import { CUSTOMER_HEADER } from './identity';
import type { ChatAnswer, ChatMessage, Conversation, CurrentConversation, SpeechTranscription } from './types';

/**
 * API of the customer chat screen.
 */
export function customerApi(customerId: string) {
  const headers = { [CUSTOMER_HEADER]: customerId };
  return {
    openCurrent: () => request<CurrentConversation>('/conversations/current', { method: 'POST', headers }),
    startNew: () => request<CurrentConversation>('/conversations/new', { method: 'POST', headers }),
    get: (id: string) => request<Conversation>(`/conversations/${id}`, { headers }),
    messages: (id: string) => request<ChatMessage[]>(`/conversations/${id}/messages`, { headers }),
    ask: (conversationId: string, question: string) =>
      request<ChatAnswer>('/chat', { method: 'POST', headers, json: { conversationId, question } }),
    transcribe: (audio: Blob) => {
      const form = new FormData();
      form.append('audio', audio, 'recording');
      return request<SpeechTranscription>('/speech/transcribe', { method: 'POST', headers, form });
    },
    feedback: (messageId: string, rating: 'UP' | 'DOWN', comment?: string) =>
      request<unknown>(`/messages/${messageId}/feedback`, {
        method: 'POST',
        headers,
        json: { rating, comment: comment?.trim() || null },
      }),
    rate: (conversationId: string, stars: number, comment: string) =>
      request<unknown>(`/conversations/${conversationId}/rating`, {
        method: 'POST',
        headers,
        json: { stars, comment: comment.trim() || null },
      }),
  };
}
