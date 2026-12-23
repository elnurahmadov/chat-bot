export type ConversationStatus = 'AI_ACTIVE' | 'WAITING_OPERATOR' | 'WITH_OPERATOR' | 'CLOSED';
export type CloseReason = 'RATED' | 'EXPIRED' | 'OPERATOR_CLOSED' | 'CUSTOMER_INACTIVE' | 'CUSTOMER_ENDED';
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
  /** The customer said goodbye: the conversation is closed (CUSTOMER_ENDED), offer the star rating. */
  ratingRequested: boolean;
}

/** Text recognized in a recording; the customer checks it before sending. */
export interface SpeechTranscription {
  text: string;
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
  ratingStars: number | null;
  ratingComment: string | null;
}

export type AdminConversationFilter = 'HANDED_OFF' | 'NEGATIVE_FEEDBACK' | 'LOW_RATING';

export interface AdminFilterCounts {
  handedOff: number;
  unansweredQuestions: number;
  negativeFeedback: number;
  lowRating: number;
}

export interface UnansweredQuestion {
  question: string;
  timesAsked: number;
  lastAskedAt: string;
}

/** A message in the admin chat history, with the marks used by the history filters. */
export interface AdminMessage extends MessageDetail {
  unansweredByAi: boolean;
  negativeFeedback: boolean;
  negativeFeedbackComment: string | null;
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
  status: 'ACTIVE' | 'SUPERSEDED' | 'REMOVED';
  chunkCount: number;
  embeddingModel: string;
  uploadedBy: string;
  version: number;
  previousVersionId: string | null;
  createdAt: string;
  /** False for documents uploaded before the original files were stored. */
  fileAvailable: boolean;
}
