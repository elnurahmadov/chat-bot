# Domain

## Business goal

Bank branch employees spend a lot of time searching internal documents (regulations, procedures, product and
tariff descriptions, HR policies) and researching internal bank matters. The Bank Assistant Chatbot lets them ask
a question in natural language (Azerbaijani, Russian or English) and get a short answer **grounded in the bank's
own documents**, with links to the sources.

## Users

| Role            | Who                                              | What they do                                         |
|-----------------|--------------------------------------------------|------------------------------------------------------|
| Employee        | Bank employees, primarily **branch staff**       | Ask questions, view own history, give feedback       |
| KB Admin        | Admin user (`KB_ADMIN` role)                     | Uploads, re-indexes and removes documents            |
| Document owner  | Business analysts, architects                    | Responsible for document content and its currency; hand documents to the KB Admin |
| Feedback reviewer | HR team or other business teams                | Review feedback to improve answers / documents (`OPEN`: access channel) |

Expected load: **200–500 users** in Phase 1.

## Scope

**Phase 1 — in scope**
- Knowledge Q&A over manually uploaded internal documents (100–500 documents expected).
- Source citations in every answer.
- Conversation history per employee (soft-deletable by the employee).
- Thumbs up / down feedback with an optional comment, stored in the database.
- Admin document management (upload, list, re-index, remove).
- Automatic removal of expired regulations from retrieval.

**Phase 1 — out of scope**
- Customer data, core banking access, any state-changing actions / tools.
- Automatic source connectors (Confluence, SharePoint, DMS) — later phase.
- OCR of scanned PDFs — no scanned documents exist yet.
- The web UI itself — built by the front-end team as a separate application that consumes the chatbot REST/SSE API.

## Glossary

| Term             | Meaning                                                                          |
|------------------|----------------------------------------------------------------------------------|
| Document         | One source file (PDF, DOCX, HTML) with metadata; the unit that admins manage     |
| Chunk            | A piece of a document stored with its embedding in `vector_store`                |
| Conversation     | A thread of messages of one employee                                             |
| Chat message     | One question or answer inside a conversation                                     |
| Source / citation| Reference to the document (title, section, link) that an answer was built from   |
| Effective date   | Date from which a document is valid                                              |
| Expiry date      | Date after which a document is no longer valid and must not be used in answers   |
| Golden dataset   | Curated question/answer set used for RAG quality evaluation                      |

## Domain entities (conceptual)

- **Document** — title, source, externalId, department, accessLevel, language, version, effectiveDate,
  expiryDate, contentHash, status (`ACTIVE`, `EXPIRED`, `REMOVED`), uploadedBy, timestamps, soft-delete flag.
- **Conversation** — owner (employee username), title, timestamps, soft-delete flag.
- **ChatMessage** — conversation, role (USER / ASSISTANT), masked content, retrieved chunk ids, model name,
  token usage, latency, timestamps.
- **Feedback** — message, employee, rating (UP / DOWN), optional comment (PII-masked), timestamp. Implemented:
  `POST /api/v1/messages/{id}/feedback`, only on assistant answers in the employee's own conversations. One active
  row per answer (partial unique index); rating again soft-deletes the previous row, so the history is kept.
  KPI by SQL: `count(*) filter (where rating = 'UP') / count(*)` over active rows (`deleted = false`) per period.
- **AuditLog** — immutable record of every Q&A (see `security.md`).

## Business rules

1. **Soft delete only — hard delete is forbidden everywhere in the application.** Every business entity has a
   `deleted` flag (plus `deletedAt`, `deletedBy`). Deleting a conversation hides it from the employee; the data and
   its audit trail remain. Repositories must filter out soft-deleted rows by default.
2. Answers are generated **only** from retrieved document content. No answer from general model knowledge.
3. **Off-topic questions are not answered.** Questions unrelated to the bank's internal matters get a fixed,
   localized refusal message (see `rag-pipeline.md`).
4. **Every answer carries a disclaimer** (localized), e.g. "This answer is generated automatically from internal
   documents. Please verify it against the cited source."
5. **Expired documents are excluded automatically**: once `expiryDate` has passed, the document stops being used
   in answers without manual action (see `ingestion.md`).
6. Questions longer than **500 characters** are rejected with a validation error.
7. An employee can have at most **5 questions in flight** (sent but not yet answered) at the same time.

## Success metrics (KPIs)

| KPI                       | Definition                                         | Target   |
|---------------------------|----------------------------------------------------|----------|
| Positive feedback ratio   | thumbs up / (thumbs up + thumbs down), per period  | `OPEN`   |

More KPIs will be added later (e.g. "I don't know" rate, usage per department, latency). Design the feedback and
audit tables so that these can be computed by SQL without schema changes.

## RAG quality

- The golden dataset is prepared by the **HR team**: **30 questions** for a start
  (`src/test/resources/eval/golden-qa.yaml`). This suggests HR documents are the first knowledge domain.
