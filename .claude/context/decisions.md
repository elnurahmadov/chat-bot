# Decisions & Open Questions

## Decision log (confirmed by the product owner)

| #  | Date       | Decision                                                                                   |
|----|------------|--------------------------------------------------------------------------------------------|
| 1  | 2026-12-04 | Base package is `az.ingress`.                                                              |
| 2  | 2026-12-04 | Soft delete only, everywhere in the application. Hard delete is not allowed.               |
| 3  | 2026-12-04 | Primary users: branch employees searching internal documents and researching internal matters. |
| 4  | 2026-12-04 | Phase 1 KPI: positive feedback ratio. More KPIs will follow.                               |
| 5  | 2026-12-04 | Expected users: 200–500.                                                                   |
| 6  | 2026-12-04 | Knowledge base: 100–500 documents, manual upload by an admin in Phase 1.                  |
| 7  | 2026-12-04 | Document owners: business analysts and architects; the admin uploads.                     |
| 8  | 2026-12-04 | Expired regulations are removed from answers automatically.                               |
| 9  | 2026-12-04 | No scanned PDFs for now → no OCR in Phase 1.                                               |
| 10 | 2026-12-04 | Employees log in with their existing username (exists in another app and its DB).         |
| 11 | 2026-12-04 | Off-topic questions are not answered.                                                     |
| 12 | 2026-12-04 | Every answer carries a disclaimer.                                                         |
| 13 | 2026-12-04 | Max 5 in-flight (unanswered) questions per employee; max question length 500 characters.  |
| 14 | 2026-12-04 | UI is a separate web app built by the front-end team on top of the chatbot API.           |
| 15 | 2026-12-04 | Feedback is stored in the DB; reviewed by the HR team or other teams.                     |
| 16 | 2026-12-04 | Golden dataset: questions provided by the HR team, 30 to start.                           |
| 17 | 2026-12-04 | No target date yet; Phase 1 is expected to take a few months.                             |
| 18 | 2026-12-04 | APIs are code-first `@RestController`s; no OpenAPI spec file / code generation.           |
| 19 | 2026-12-04 | Local models: `qwen2.5:14b` (chat) and `bge-m3` (embeddings, 1024 dims) via Ollama.        |
| 20 | 2026-12-04 | Local development uses `qwen2.5:7b` (faster on CPU) with keep-alive 24h; 14b stays the default elsewhere. |
| 22 | 2026-12-08 | The chatbot serves **bank customers** (bank application, "Chatbot" section), not employees. Supersedes decisions 3 and 10. |
| 23 | 2026-12-08 | ~~Customers get answers only from `PUBLIC` documents.~~ Superseded by 30. |
| 24 | 2026-12-08 | Identity: temporary headers `X-Customer-Id`, `X-Operator-Username`, `X-Admin-Username`, read in one place; JWT is a separate task. ~~Column `employee_username` is not renamed.~~ Superseded by 32. |
| 25 | 2026-12-08 | One open conversation per customer; opening the chat returns it or creates one. AI conversation: 24 h from creation. After the handoff: no expiry; closed by the operator or after 24 h (configurable) without a customer message after the operator's last reply; a waiting conversation is never closed automatically. Closed conversations are viewable 24 h after closing. Time rules on request, no cron. |
| 26 | 2026-12-08 | Handoff: no document → LLM classification (not about the bank → refusal, greeting → polite reply, about the bank → operator); documents without the answer → LLM marker `[[NO_ANSWER]]` → operator. Automatic, the customer is not asked. After the handoff all questions go to the operator only. |
| 27 | 2026-12-08 | Operators: queue "Gözləyənlər" + "Söhbətlərim"; take (first wins, others 409), release back to the queue, reply, close. Polling, no push. |
| 28 | 2026-12-08 | "Bəli / Xeyr" + 1-5 star rating only in the conversation with the AI; "Xeyr" only stores negative feedback; the rating closes the conversation. Sources are not shown to customers. |
| 29 | 2026-12-08 | Frontend in `frontend/` (React + Vite): customer chat (WebView + site), operator and admin screens; Azerbaijani texts in one file. Customer list / delete conversation APIs removed. |
| 30 | 2026-12-08 | No access levels: the chatbot is for customers only, customers get answers from every active document. `accessLevel` is kept in the schema and chunk metadata but not used; the admin screen no longer shows it (nor version and chunk count; "Yüklənib" → "Son yenilənmə"). Versioning keeps working in the backend. |
| 31 | 2026-12-08 | Admin chat history filters with counts: handed off; questions the AI found no answer to (separate endpoint, grouped by text ignoring case, spaces and trailing punctuation, most asked first; not-bank and greetings excluded); "No" feedback; rating ≤ 2. The unanswered question is linked from the reply stored for it (`chat_message.unanswered_question_id`), messages stay append-only. |
| 32 | 2026-12-10 | The owner columns `conversation.employee_username` and `feedback.employee_username` are renamed to `customer_id` (Liquibase `20261210-02`, data kept); entities use `customerId`. No "employee" naming is left in code or schema. Supersedes the last sentence of 24. |
| 33 | 2026-12-10 | Prompts mention customers only: the classifier rules about bank employees' internal matters (business trips, staff salaries, HR) are removed. A bank question without documents goes to the operator, an unrelated one is refused, except greetings / questions about the assistant (fixed replies) and the amount or date of the customer's own salary (refused: only the employer knows it). |
| 34 | 2026-12-16 | (1) Follow-ups: the new question alone is searched first; without chunks it is classified, and only a `BANK_RELATED` question is searched again with the customer's previous question + the new one (`chatbot.rag.include-previous-question`, default true; off → direct handoff). Fixed-reply labels never trigger the second search ("sağ olun"). The model still gets the new question alone; no extra model call. (2) Answers in complete sentences repeating the subject, 2-4 sentences, related facts only from the DOCUMENTS. (3) New classifier label `ABUSIVE` (only swearing / anger, no bank question) → fixed apology `chat.abusive`, no handoff; rude messages with a bank question are handled as usual, the answer model stays calm. (4) Vacation pay, bonus, award, advance and other employer payments (amount / date) are `NOT_BANK_RELATED` like the salary; the refusal names the topic returned by the classifier in the same call (`NOT_BANK_RELATED \| topic`, cleaned, ≤ 60 characters), written in the language of the reply template (request locale, `chat.reply-language`), otherwise the general refusal. |
| 35 | 2026-12-16 | New classifier labels, checked in the order ABUSIVE → GOODBYE → THANKS → SMALL_TALK → ABOUT_ASSISTANT → NOT_BANK_RELATED → BANK_RELATED (a message with a question is never one of the first four). `THANKS` (thanks only) → `chat.thanks`, conversation stays open; `SMALL_TALK` is greetings only. `GOODBYE` (only in an AI conversation) → `chat.goodbye` and the conversation is closed at once: new close reason `CUSTOMER_ENDED` (Liquibase `20261216-01`), closed by the customer; `ChatAnswerResponse.ratingRequested` = true and the UI opens the star panel (closable with X, not reopened after a reload). Such a conversation can be rated once within `closed-view-duration` and keeps its close reason (otherwise 409 "closed"); counted by the `LOW_RATING` filter. No separate customer "close" endpoint. Extends 28 (the rating closes only an open conversation). |
| 36 | 2026-12-23 | The system speaks only Azerbaijani: AI answers (also to questions in another language), fixed replies, errors, topic of the refusal, documents (`language` = `az`, no longer an input) and screens. `Accept-Language` is ignored. Russian / English messages and prompt examples removed. Supersedes the language parts of 34. |
| 37 | 2026-12-23 | Voice input, first version: recording (max 60 s, 5 MB) → self-hosted Whisper → text in the question field, sent only by the customer. No TTS. Audio is never stored, audio and text are never logged. Model: `faster-whisper-medium` on Speaches (CPU, int8), language always `az`. |
| 21 | 2026-12-06 | Option (a) of `ingestion.md` (resolves O7): `vector_store` chunks are an index and may be physically removed when a document is superseded or removed; the `Document` row is only soft-deleted and audit keeps the cited chunk text. Chosen by the development team — product-owner confirmation pending. |

## Open questions

| #  | Topic          | Question                                                                                     |
|----|----------------|----------------------------------------------------------------------------------------------|
| O1 | Auth           | Real authentication of customers (bank application), operators and admins (JWT — separate task); where operator / admin roles come from. |
| O2 | Access control | Closed (decision 30): no access levels, the chatbot is for customers only. |
| O3 | Answers        | Whom does the "no information" answer refer to — one helpdesk or a per-topic department?     |
| O4 | Audit          | Retention period (Central Bank / internal policy); who may read audit logs; archive instead of purge (no hard delete)? |
| O5 | PII            | Can documents contain PII that must be masked at ingestion?                                  |
| O6 | Models         | Which LLM / embedding models are approved by Information Security; GPU availability.         |
| O8 | Feedback       | How do HR / other teams access feedback — API + role, DB report, or later analytics dashboard? |
| O9 | KPI            | Target value for the positive feedback ratio.                                                |
| O10| Lifecycle      | Are documents with a future `effectiveDate` retrievable before that date?                    |
| O11| Rate limit     | Is "5 in-flight questions" the correct reading, or also a per-minute / per-day cap?          |
| O12| Documents      | New-version and delete APIs are implemented (decision 21). Still open: re-index API (e.g. after an embedding model change). |
| O13| Infrastructure | Local CPU-only test (i5, no GPU): `qwen2.5:14b` ≈ 2 min per answer. Production needs a GPU server or a smaller model — sizing for 200–500 users. |
