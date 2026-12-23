# Security

Banking context: follow the OWASP Top 10 for LLM Applications and the mandatory rules in `CLAUDE.md`.

## Authentication

- Callers: **customers** (bank application), **operators** and **admins** (bank staff).
- `OPEN` — how the identity is proven to the chatbot:
  - (a) the existing application / IdP issues a JWT and the chatbot validates it as an OAuth2 Resource Server
    (current assumption in `CLAUDE.md`, preferred: the chatbot never handles passwords), or
  - (b) the chatbot authenticates the username itself against the other application's database / LDAP.
  Until decided, code against the context records only, so the authentication mechanism can be swapped.
- `CustomerContext`, `OperatorContext`, `AdminContext` (core/security), all resolved in one place.
- **TEMPORARY (current code):** `HeaderIdentityResolver` takes the identity from the unverified `X-Customer-Id`,
  `X-Operator-Username` and `X-Admin-Username` headers. Anyone can impersonate anyone with them. Acceptable only for
  local development; **must be replaced (JWT, separate task) before any dev/uat/prod deployment**. Controllers
  receive the context records as method parameters, so only the resolver changes when real authentication arrives.

## Authorization

| Role       | Allowed                                                              |
|------------|----------------------------------------------------------------------|
| Customer   | Chat, own current conversation, feedback, rating                     |
| Operator   | `/api/v1/operator/**`: waiting conversations, own taken conversations |
| Admin      | `/api/v1/admin/**`: documents, chat history                          |

- A customer sees **only their own** conversations (check ownership on every `{id}` endpoint; return 404, not 403,
  for other people's ids). An operator sees waiting conversations and the ones they have taken; another operator's
  conversation is 404, a take that another operator won is 409.
- `OPEN` — the role source for operators and admins (JWT claim, AD group).

## Document-level access control

- **Changed 2026-12-08:** the chatbot serves customers only, so the knowledge base holds only documents meant for
  customers and retrieval searches every active document. Chunks still carry `department` and `accessLevel`, but
  they are not used for filtering. Admins must therefore never upload internal documents.
- Sources (document titles) are never returned to customers — not in the answer text (prompt rule), not in the
  customer API — only to operators and admins.

## Rate limiting & input limits

- **Max question length: 500 characters** (validated at the API; HTTP 400 `ProblemDetail`).
- **Max 5 in-flight questions per customer**: a 6th question sent while 5 are still being answered is rejected
  with HTTP 429 `ProblemDetail`. Counter keyed by customer id; must work across instances (`OPEN`: in-DB counter vs
  shared cache — Phase 1 may start with a single instance).
- Max context tokens: `chatbot.rag.max-context-tokens`.
- Voice input: max 5 MB per recording (HTTP 413) and **one transcription at a time per customer** (a second one: HTTP 429;
  in-memory counter, single instance, like the question limit).

## Guardrails

- **Input**: length check → PII masking → prompt-injection heuristics → off-topic check.
- **Output**: treat LLM output as untrusted; the UI must escape it. Never build SQL/URLs from it.
- User input and retrieved content stay in delimited sections of the prompt; never concatenated into the system
  prompt.

## PII

- Masked in user input before it reaches the LLM, the logs or the database: FIN/PIN, PAN (card numbers), IBAN,
  phone numbers, emails.
- Voice input: recordings are personal data. They are never stored (disk, database, logs): uploads stay in memory
  (`spring.servlet.multipart.file-size-threshold`) and the local STT container buffers them in a `tmpfs`. The recognized text
  is not logged either, only file size, duration and text length. It is returned unmasked to the same customer; masking
  happens as usual when they send it. `PiiMasker` does not recognize numbers spoken and written as words.
- `OPEN` — whether documents themselves can contain PII and must be masked at ingestion.

## Audit & retention

- Every Q&A is audited: customer id, timestamps, masked question, answer, model name, retrieved chunk ids, token
  usage, latency.
- Audit records are immutable and never hard-deleted. Soft-deleting a conversation does not touch its audit.
- `OPEN` — retention period (`chatbot.audit.retention-days`) required by the Central Bank / internal policy, and
  who may read audit logs. Note: "retention purge" must be reconciled with the *no hard delete* rule
  (archive vs. delete — see `decisions.md`).

## Model hosting

- LLM and embedding model run inside the bank perimeter (OpenAI-compatible endpoint: vLLM / Ollama).
- The speech-to-text model (Whisper) is self-hosted too; external speech services, including the browser's
  `SpeechRecognition` API (sends audio to the browser vendor), must not be used.
- `OPEN` — which models are officially approved by Information Security and whether GPU infrastructure exists.
