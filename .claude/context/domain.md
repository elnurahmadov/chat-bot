# Domain

## Business goal

**Changed 2026-12-08:** the chatbot serves **bank customers**, not employees. A customer opens the "Chatbot" section at
the top of the bank application (mobile WebView or site), asks in natural language (Azerbaijani)
and gets a short answer **grounded in the bank's knowledge base**. Questions the AI cannot answer go to a bank
operator, who continues the conversation with the customer.

## Users

| Role            | Who                                              | What they do                                         |
|-----------------|--------------------------------------------------|------------------------------------------------------|
| Customer        | Bank customers in the bank application           | Ask questions, see the current conversation, "Yes / No" feedback, 1-5 star rating |
| Operator        | Bank operators                                   | Take handed-off conversations, reply, put back into the queue, close |
| Admin           | Admin user                                       | Uploads, new versions and removes documents; reviews the chat history (AI and operator answers) |
| Document owner  | Business analysts, architects                    | Responsible for document content and its currency; hand documents to the KB Admin |
| Feedback reviewer | HR team or other business teams                | Review feedback to improve answers / documents (`OPEN`: access channel) |

Expected load: **200–500 users** in Phase 1.

## Scope

**Phase 1 — in scope**
- Knowledge Q&A over manually uploaded internal documents (100–500 documents expected).
- Source citations in every answer.
- One open conversation per customer; it is opened (or created) when the customer opens the chat.
- Handoff to operators when the AI cannot answer; operator screen (queue, own conversations, reply, close).
- "Cavabım faydalı oldu mu? Bəli / Xeyr" feedback on AI answers; "Bəli" leads to a 1-5 star rating with an optional
  comment, which closes the conversation.
- A goodbye to the AI ("hələlik", "thanks, bye") closes the conversation at once (close reason `CUSTOMER_ENDED`) and
  offers the same star rating (`ratingRequested` in the chat response; the panel can be closed with X without rating).
- Voice input (first version): the customer records a question (max 60 s), it is turned into text in the question field,
  the customer checks it and sends it themselves. Answers stay written: no voice answers (TTS).
- Admin screen: documents and chat history with filters (handed off, questions the AI found no answer to — most
  asked first, "No" feedback, rating ≤ 2).
- Admin document management (upload, list, re-index, remove).
- Automatic removal of expired regulations from retrieval.

**Phase 1 — out of scope**
- Customer data, core banking access, any state-changing actions / tools.
- Automatic source connectors (Confluence, SharePoint, DMS) — later phase.
- OCR of scanned PDFs — no scanned documents exist yet.
- Working hours and holiday calendar of the operators.
- Real authentication (temporary identity headers until a separate task).

## Glossary

| Term             | Meaning                                                                          |
|------------------|----------------------------------------------------------------------------------|
| Document         | One source file (PDF, DOCX, HTML) with metadata; the unit that admins manage     |
| Chunk            | A piece of a document stored with its embedding in `vector_store`                |
| Conversation     | A thread of messages of one customer; at most one is open at a time              |
| Handoff          | Moving a conversation the AI cannot answer to the operators' queue               |
| Chat message     | One question or answer inside a conversation                                     |
| Source / citation| Reference to the document (title, section, link) that an answer was built from   |
| Effective date   | Date from which a document is valid                                              |
| Expiry date      | Date after which a document is no longer valid and must not be used in answers   |
| Golden dataset   | Curated question/answer set used for RAG quality evaluation                      |

## Domain entities (conceptual)

- **Document** — title, source, externalId, department, accessLevel, language (always `az`), version, effectiveDate,
  expiryDate, contentHash, status (`ACTIVE`, `EXPIRED`, `REMOVED`), uploadedBy, timestamps, soft-delete flag.
- **Conversation** — owner (customer id, column `customer_id`), title, status (`AI_ACTIVE`,
  `WAITING_OPERATOR`, `WITH_OPERATOR`, `CLOSED`), close reason (`RATED`, `EXPIRED`, `OPERATOR_CLOSED`,
  `CUSTOMER_INACTIVE`, `CUSTOMER_ENDED`), AI session end, operator, timestamps, soft-delete flag.
- **ChatMessage** — conversation, role (USER / ASSISTANT / OPERATOR / SYSTEM notice), content (customer text masked),
  operator username, retrieved chunk ids, model name, token usage, latency, timestamps.
- **ConversationRating** — 1-5 stars + optional masked comment; closes an open conversation (`RATED`). A conversation
  closed by the customer's goodbye (`CUSTOMER_ENDED`) can be rated once while it is visible and keeps its reason.
- **Feedback** — message, customer, rating (UP / DOWN), optional comment (PII-masked), timestamp. Implemented:
  `POST /api/v1/messages/{id}/feedback`, only on AI answers in the customer's own conversation while it is with the AI. One active
  row per answer (partial unique index); rating again soft-deletes the previous row, so the history is kept.
  KPI by SQL: `count(*) filter (where rating = 'UP') / count(*)` over active rows (`deleted = false`) per period.
- **AuditLog** — immutable record of every Q&A (see `security.md`).

## Business rules

**The system speaks only Azerbaijani** (2026-12-23): answers, fixed replies, errors, documents and screens.

1. **Soft delete only — hard delete is forbidden everywhere in the application.** Every business entity has a
   `deleted` flag (plus `deletedAt`, `deletedBy`). Customers cannot delete conversations; conversations deleted in
   the employee phase stay in the admin history. Repositories must filter out soft-deleted rows by default.
2. Answers are generated **only** from retrieved document content. No answer from general model knowledge.
3. **Questions not about the bank are not answered** (fixed refusal naming the topic, e.g. "Məzuniyyət pulu haqqında
   məlumatım yoxdur..."); greetings and thanks get fixed polite replies; a goodbye gets a fixed reply, closes the
   conversation (`CUSTOMER_ENDED`) and offers the rating; messages with only swearing or anger get a fixed apology (no
   handoff); questions about the bank the AI cannot answer go to an operator automatically (see `rag-pipeline.md`).
4. **Every answer carries a disclaimer** (in Azerbaijani), e.g. "This answer is generated automatically from internal
   documents. Please verify it against the cited source."
5. **Expired documents are excluded automatically**: once `expiryDate` has passed, the document stops being used
   in answers without manual action (see `ingestion.md`).
6. Questions longer than **500 characters** are rejected with a validation error.
7. A customer can have at most **5 questions in flight** (sent but not yet answered) at the same time.
8. **Conversation time rules** (checked on request, no cron): a conversation with the AI lasts 24 h from its
   creation; after the handoff it never expires; a waiting one is never closed automatically; a taken one is closed
   when the customer does not write for 24 h (configurable) after the operator's last reply. A closed conversation can
   be viewed for 24 h after closing; after that opening the chat starts a new conversation.
9. After the handoff all customer messages go to the operator only (a goodbye does not close the conversation then).
   "Bəli / Xeyr" and the rating exist only in the conversation with the AI.

## Success metrics (KPIs)

| KPI                       | Definition                                         | Target   |
|---------------------------|----------------------------------------------------|----------|
| Positive feedback ratio   | thumbs up / (thumbs up + thumbs down), per period  | `OPEN`   |

More KPIs will be added later (e.g. "I don't know" rate, usage per department, latency). Design the feedback and
audit tables so that these can be computed by SQL without schema changes.

## RAG quality

- The golden dataset is prepared by the **HR team**: **30 questions** for a start
  (`src/test/resources/eval/golden-qa.yaml`). Since the chatbot serves customers (2026-12-08), it must consist of
  customer questions about the bank's products and services.
