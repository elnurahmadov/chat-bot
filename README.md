# Bank Assistant Chatbot

AI assistant for bank customers. A customer opens the "Chatbot" section in the bank application (mobile WebView or
site) and asks questions in Azerbaijani about the bank's products, services and procedures — the
bot answers from the bank's own documents (the knowledge base). Questions the AI cannot answer are handed off to bank
**operators**; **admins** manage the documents and review the chat history.

> Knowledge Q&A only. No customer data, no access to core banking, no actions.

---

## How it works

The service uses **Retrieval-Augmented Generation (RAG)**:

1. **Ingestion** — documents (PDF, DOCX, HTML, Confluence/SharePoint pages) are parsed, split into chunks,
   converted to embeddings and stored in PostgreSQL (`pgvector`) together with metadata
   (department, version).
2. **Retrieval** — when a customer asks a question, the most relevant chunks of the active documents are found by
   vector similarity.
3. **Generation** — the LLM receives the question + retrieved chunks + conversation history and writes an answer
   using *only* that context. If the documents do not contain the answer, the LLM returns a marker and the
   conversation is handed off to an operator. If no document matches at all, a short LLM call classifies the
   question: not about the bank → fixed refusal; greeting / thanks → fixed polite reply; about the bank → operator.

A customer has one open conversation at a time. A conversation with the AI lasts 24 h; after the handoff it stays open
until the operator closes it or the customer does not answer the operator for 24 h.

```
┌──────────┐   JWT    ┌──────────────────────────── chatbot service ─────────────────────────────┐
│ Customer │ ───────> │ Controller → Guardrails → ChatClient (memory + RAG advisors) → Audit      │
│   (UI)   │ <─SSE─── │                                 │                    │                     │
└──────────┘          └─────────────────────────────────┼────────────────────┼─────────────────────┘
                                                        ▼                    ▼
                                         ┌────────────────────────┐  ┌──────────────────────┐
                                         │ PostgreSQL + pgvector  │  │ LLM + embedding model │
                                         │ (chunks, chats, audit) │  │ (self-hosted / private)│
                                         └────────────────────────┘  └──────────────────────┘
```

## Tech stack

- Java 21, Spring Boot 4.2, Spring AI 2.1
- PostgreSQL 17 + pgvector, Spring Data JPA, Liquibase
- Spring Security (OAuth2 / JWT from the bank's identity provider)
- MapStruct, Lombok, ShedLock, Micrometer / OpenTelemetry
- JUnit 5, Testcontainers
- Gradle (Groovy DSL) with a version catalog
- LLM & embeddings: any OpenAI-compatible endpoint (vLLM, Ollama) — configured, not hard-coded

## Getting started

### Prerequisites

- JDK 21
- Docker + Docker Compose
- (local) Ollama, or access to the bank's internal model endpoint

### Run locally

```bash
# 1. Start PostgreSQL (with pgvector) and Ollama
docker compose up -d postgres ollama

# 2. Pull models (example — use the models approved by the bank)
docker compose exec ollama ollama pull bge-m3          # multilingual embeddings
docker compose exec ollama ollama pull qwen2.5:14b     # chat model

# 3. Voice input: start the speech-to-text server and download the Whisper model (once, ~1.5 GB, kept in a volume)
docker compose up -d stt
curl -X POST http://localhost:8000/v1/models/Systran/faster-whisper-medium   # PowerShell: curl.exe
curl http://localhost:8000/v1/models                                         # the model must be listed

# 4. Run the application (Liquibase migrations run on startup)
./gradlew bootRun --args='--spring.profiles.active=local'
```

Build an executable jar:

```bash
./gradlew build
java -jar build/libs/chatbot-*.jar --spring.profiles.active=local
```

The service starts on `http://localhost:8080/chatbot`. Swagger UI: `http://localhost:8080/chatbot/swagger-ui.html`.

### Environment variables

| Variable               | Description                                   | Example                                     |
|------------------------|-----------------------------------------------|---------------------------------------------|
| `DB_URL`               | JDBC URL                                      | `jdbc:postgresql://localhost:5432/chatbot`  |
| `DB_USERNAME`          | DB user                                       | `chatbot`                                   |
| `DB_PASSWORD`          | DB password                                   | —                                           |
| `LLM_BASE_URL`         | OpenAI-compatible chat endpoint               | `http://localhost:11434`                    |
| `LLM_API_KEY`          | API key (if the endpoint needs one)           | —                                           |
| `LLM_CHAT_MODEL`       | Chat model name                               | `qwen2.5:14b`                               |
| `LLM_EMBEDDING_MODEL`  | Embedding model name                          | `bge-m3`                                    |
| `STT_BASE_URL`         | Self-hosted speech-to-text server, without `/v1` | `http://localhost:8000`                  |
| `STT_MODEL`            | Whisper model name                            | `Systran/faster-whisper-medium`             |
| `EMBEDDING_DIMENSIONS` | Vector size (must match Liquibase changeset)  | `1024`                                      |
| `JWT_ISSUER_URI`       | Identity provider issuer                      | `https://sso.bank.az/realms/customers`      |

## API (v1)

Until authentication is integrated the caller is identified by temporary headers: `X-Customer-Id`,
`X-Operator-Username`, `X-Admin-Username`.

| Method   | Path                                               | Who      | Description                                         |
|----------|----------------------------------------------------|----------|-----------------------------------------------------|
| `POST`   | `/api/v1/conversations/current`                    | customer | Open the chat: current conversation + messages      |
| `POST`   | `/api/v1/conversations/new`                        | customer | Start a new conversation (409 while one is open)    |
| `GET`    | `/api/v1/conversations/{id}`                       | customer | Conversation status (polling)                       |
| `GET`    | `/api/v1/conversations/{id}/messages`              | customer | Messages, incl. operator replies                    |
| `POST`   | `/api/v1/conversations/{id}/rating`                | customer | 1-5 stars + comment; closes the conversation        |
| `POST`   | `/api/v1/chat`                                     | customer | Ask a question in the open conversation             |
| `POST`   | `/api/v1/speech/transcribe`                        | customer | Voice input: recording → text (does not send it)    |
| `POST`   | `/api/v1/messages/{id}/feedback`                   | customer | "Was my answer helpful? Yes / No"                   |
| `GET`    | `/api/v1/operator/conversations/waiting`           | operator | Queue: handed-off conversations nobody has taken    |
| `GET`    | `/api/v1/operator/conversations/mine`              | operator | Conversations taken by the operator                 |
| `GET`    | `/api/v1/operator/conversations/{id}/messages`     | operator | Whole conversation (AI part included) with sources  |
| `POST`   | `/api/v1/operator/conversations/{id}/take`         | operator | Take (409 if another operator was first)            |
| `POST`   | `/api/v1/operator/conversations/{id}/release`      | operator | Put back into the queue                             |
| `POST`   | `/api/v1/operator/conversations/{id}/messages`     | operator | Reply to the customer                               |
| `POST`   | `/api/v1/operator/conversations/{id}/close`        | operator | Close the conversation                              |
| `POST`   | `/api/v1/admin/documents`                          | admin    | Upload & index a document                           |
| `GET`    | `/api/v1/admin/documents`                          | admin    | List active documents                               |
| `POST`   | `/api/v1/admin/documents/{id}/versions`            | admin    | Upload a new version (replaces the old one)         |
| `DELETE` | `/api/v1/admin/documents/{id}`                     | admin    | Remove a document (soft delete, chunks leave the index) |
| `GET`    | `/api/v1/admin/conversations`                      | admin    | Chat history, paged (deleted conversations included); `filter=HANDED_OFF\|NEGATIVE_FEEDBACK\|LOW_RATING` |
| `GET`    | `/api/v1/admin/conversations/filter-counts`        | admin    | Numbers shown next to the history filters           |
| `GET`    | `/api/v1/admin/conversations/unanswered-questions` | admin    | Questions the AI found no answer to, most asked first |
| `GET`    | `/api/v1/admin/conversations/{id}/messages`        | admin    | Messages with sources, operator names and filter marks |

Interactive API docs (generated from the controllers): `http://localhost:8080/chatbot/swagger-ui.html`.
A Postman collection with every endpoint is in `postman/chatbot.postman_collection.json`.

## Frontend

`frontend/` — React + Vite + TypeScript, three screens of one app: `/` customer chat (responsive, for the mobile
WebView and the site; the bank application passes `?customerId=...`), `/operator`, `/admin`. All texts are in
`frontend/src/i18n/az.ts` (the system speaks only Azerbaijani).

```bash
cd frontend
npm install
npm run dev      # http://localhost:5173 — proxies /chatbot to the backend on :8080
npm run build    # type check + production build (dist/)
```

### Voice input

The customer records a question (max 60 s), the self-hosted Whisper server turns it into text, the customer checks the text and
sends it. Browsers allow the microphone only on HTTPS and on `localhost`. Recordings are not stored and never leave the bank.
`chatbot.speech.enabled: false` switches the endpoint off (404).

## Adding knowledge

- **Manually:** upload via `POST /api/v1/admin/documents` with metadata (`department`, `accessLevel`,
  `effectiveDate`).
- **Automatically:** a scheduled job re-syncs configured sources (Confluence / SharePoint / shared folders) and
  re-embeds only documents whose content hash changed.

Tips for good answers: keep documents current (remove outdated versions), prefer text over scanned images,
and use clear headings — chunks keep their section title as context.

## Testing

```bash
./gradlew test              # unit tests
./gradlew integrationTest   # integration tests with Testcontainers (Docker required)
./gradlew ragEval           # answer-quality evaluation on the golden Q&A set
```

## Security

- Identity: temporary headers (`HeaderIdentityResolver`) until real authentication (JWT) is integrated.
- The knowledge base is for customers: every active document may be used in answers, but document titles and
  sources are never returned to customers (only to operators and admins).
- PII (FIN, card numbers, IBAN, phone, email) is masked before reaching the model or logs.
- Models run inside the bank's perimeter — no data is sent to public AI services.
- All questions and answers are audited; retention is configurable.
- Guardrails follow the OWASP Top 10 for LLM Applications (prompt injection, data disclosure, excessive agency).

## Roadmap

- [x] Customer chat with handoff to operators, operator and admin screens
- [ ] Real authentication (JWT) for customers, operators and admins
- [ ] Hybrid search (vector + full-text) and re-ranking
- [ ] Source connectors (Confluence, SharePoint, DMS)
- [ ] Analytics dashboard: unanswered questions, feedback, usage per department
- [ ] Phase 2 — read-only tools (e.g. live tariffs, branch info) with strict authorization

## Project docs

- `CLAUDE.md` — guidance for AI coding assistants working in this repo
- `.claude/context/` — domain, RAG pipeline, security and ingestion notes
