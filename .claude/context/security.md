# Security

Banking context: follow the OWASP Top 10 for LLM Applications and the mandatory rules in `CLAUDE.md`.

## Authentication

- Employees log in with their **existing username**. Usernames already exist in another bank application and its
  database.
- `OPEN` — how the identity is proven to the chatbot:
  - (a) the existing application / IdP issues a JWT and the chatbot validates it as an OAuth2 Resource Server
    (current assumption in `CLAUDE.md`, preferred: the chatbot never handles passwords), or
  - (b) the chatbot authenticates the username itself against the other application's database / LDAP.
  Until decided, code against `EmployeeContext` only, so the authentication mechanism can be swapped.
- `EmployeeContext` (core/security): `username`, `department`, `roles`, `accessLevel`.
- **TEMPORARY (current code):** `HeaderEmployeeContextResolver` takes the username from the unverified
  `X-Employee-Username` header. Anyone can impersonate anyone with it. It is acceptable only for local development
  and **must be replaced before any dev/uat/prod deployment**. Controllers receive `EmployeeContext` as a method
  parameter, so only the resolver changes when real authentication arrives.

## Authorization

| Role       | Allowed                                                              |
|------------|----------------------------------------------------------------------|
| `EMPLOYEE` | Chat, own conversations, own feedback                                |
| `KB_ADMIN` | Everything of `EMPLOYEE` + `/api/v1/admin/documents/**`               |

- An employee sees **only their own** conversations and messages (check ownership on every `{id}` endpoint;
  return 404, not 403, for other people's ids).
- `OPEN` — the role source (JWT claim, the other application's DB, AD group) and the reviewer role for feedback.

## Document-level access control

- Every chunk carries `department` and `accessLevel`. Retrieval always applies a filter built from
  `EmployeeContext`. Never bypass it — not in tests helpers, not in admin paths used for answering.
- `OPEN` — the list of access levels, where an employee's department / access level comes from, and the rule for
  employees belonging to several departments. Until decided, use a single default level for all Phase 1 documents
  but keep the filter in place.

## Rate limiting & input limits

- **Max question length: 500 characters** (validated at the API; HTTP 400 `ProblemDetail`).
- **Max 5 in-flight questions per employee**: a 6th question sent while 5 are still being answered is rejected
  with HTTP 429 `ProblemDetail`. Counter keyed by username; must work across instances (`OPEN`: in-DB counter vs
  shared cache — Phase 1 may start with a single instance).
- Max context tokens: `chatbot.rag.max-context-tokens`.

## Guardrails

- **Input**: length check → PII masking → prompt-injection heuristics → off-topic check.
- **Output**: treat LLM output as untrusted; the UI must escape it. Never build SQL/URLs from it.
- User input and retrieved content stay in delimited sections of the prompt; never concatenated into the system
  prompt.

## PII

- Masked in user input before it reaches the LLM, the logs or the database: FIN/PIN, PAN (card numbers), IBAN,
  phone numbers, emails.
- `OPEN` — whether documents themselves can contain PII and must be masked at ingestion.

## Audit & retention

- Every Q&A is audited: username, timestamps, masked question, answer, model name, retrieved chunk ids, token
  usage, latency.
- Audit records are immutable and never hard-deleted. Soft-deleting a conversation does not touch its audit.
- `OPEN` — retention period (`chatbot.audit.retention-days`) required by the Central Bank / internal policy, and
  who may read audit logs. Note: "retention purge" must be reconciled with the *no hard delete* rule
  (archive vs. delete — see `decisions.md`).

## Model hosting

- LLM and embedding model run inside the bank perimeter (OpenAI-compatible endpoint: vLLM / Ollama).
- `OPEN` — which models are officially approved by Information Security and whether GPU infrastructure exists.
