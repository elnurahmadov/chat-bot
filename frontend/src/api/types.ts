export type ConversationStatus = 'AI_ACTIVE' | 'WAITING_OPERATOR' | 'WITH_OPERATOR' | 'CLOSED';
export type CloseReason = 'RATED' | 'EXPIRED' | 'OPERATOR_CLOSED' | 'CUSTOMER_INACTIVE';
export type MessageRole = 'USER' | 'ASSISTANT' | 'OPERATOR' | 'SYSTEM';

export interface Conversation {
  id: string;
  title: string | null;
  status: ConversationStatus;
  closeReason: CloseReason | null;
  createdAt: string;
  updatedAt: string;
  expiresAt: string;
  closedAt: string | null;
}

export interface ChatMessage {
  id: string;
  role: MessageRole;
  content: string;
  createdAt: string;
}

export interface CurrentConversation {
  conversation: Conversation;
  messages: ChatMessage[];
}

export interface ChatAnswer {
  conversationId: string;
  conversationStatus: ConversationStatus;
  messageId: string | null;
  role: MessageRole | null;
  answer: string | null;
  disclaimer: string | null;
}

export interface Source {
  documentId: string | null;
  title: string | null;
  score: number | null;
}

export interface MessageDetail {
  id: string;
  role: MessageRole;
  content: string;
  operatorUsername: string | null;
  sources: Source[];
  createdAt: string;
}

export interface OperatorConversation {
  id: string;
  customerId: string;
  title: string | null;
  status: ConversationStatus;
  operatorUsername: string | null;
  createdAt: string;
  handedOffAt: string | null;
  lastCustomerMessageAt: string | null;
  lastOperatorReplyAt: string | null;
}

export interface AdminConversation {
  id: string;
  customerId: string;
  title: string | null;
  status: ConversationStatus;
  closeReason: CloseReason | null;
  operatorUsername: string | null;
  createdAt: string;
  handedOffAt: string | null;
  closedAt: string | null;
  deleted: boolean;
}

export interface Page<T> {
  content: T[];
  page: { size: number; number: number; totalElements: number; totalPages: number };
}

export interface DocumentInfo {
  id: string;
  title: string;
  fileName: string;
  contentType: string | null;
  department: string | null;
  accessLevel: string;
  language: string | null;
  status: 'ACTIVE' | 'SUPERSEDED' | 'REMOVED';
  chunkCount: number;
  embeddingModel: string;
  uploadedBy: string;
  version: number;
  previousVersionId: string | null;
  createdAt: string;
}
