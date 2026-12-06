# Bank Assistant Chatbot

Internal AI assistant for bank employees. Ask questions in Azerbaijani, Russian or English about the bank's
products, tariffs, procedures, internal regulations and systems — the bot answers from the bank's own documents
and shows the sources it used.

> **Phase 1:** employees only, knowledge Q&A only. No customer data, no access to core banking, no actions.

---

## How it works

The service uses **Retrieval-Augmented Generation (RAG)**:

1. **Ingestion** — documents (PDF, DOCX, HTML, Confluence/SharePoint pages) are parsed, split into chunks,
   converted to embeddings and stored in PostgreSQL (`pgvector`) together with metadata
   (department, access level, language, version).
2. **Retrieval** — when an employee asks a question, the most relevant chunks are found by vector similarity,
   filtered by what that employee is allowed to see.
3. **Generation** — the LLM receives the question + retrieved chunks + conversation history and writes an answer
   using *only* that context, with citations. If nothing relevant is found, it says so instead of guessing.

```
┌──────────┐   JWT    ┌──────────────────────────── chatbot service ─────────────────────────────┐
│ Employee │ ───────> │ Controller → Guardrails → ChatClient (memory + RAG advisors) → Audit      │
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

# 3. Run the application (Liquibase migrations run on startup)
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
| `EMBEDDING_DIMENSIONS` | Vector size (must match Liquibase changeset)  | `1024`                                      |
| `JWT_ISSUER_URI`       | Identity provider issuer                      | `https://sso.bank.az/realms/employees`      |

## API (v1)

| Method   | Path                                       | Description                                  |
|----------|--------------------------------------------|----------------------------------------------|
| `POST`   | `/api/v1/chat`                             | Ask a question, get a full answer + sources  |
| `POST`   | `/api/v1/chat/stream`                      | Same, streamed as Server-Sent Events         |
| `GET`    | `/api/v1/conversations`                    | List the current employee's conversations    |
| `GET`    | `/api/v1/conversations/{id}/messages`      | Messages of a conversation                   |
| `DELETE` | `/api/v1/conversations/{id}`               | Delete a conversation                        |
| `POST`   | `/api/v1/messages/{id}/feedback`           | Thumbs up/down + optional comment            |
| `POST`   | `/api/v1/admin/documents`                  | Upload & index a document (`KB_ADMIN` role)  |
| `GET`    | `/api/v1/admin/documents`                  | List active documents                        |
| `POST`   | `/api/v1/admin/documents/{id}/versions`    | Upload a new version (replaces the old one)  |
| `POST`   | `/api/v1/admin/documents/{id}/reindex`     | Re-index a document                          |
| `DELETE` | `/api/v1/admin/documents/{id}`             | Remove a document (soft delete, chunks leave the index) |

Example:

```bash
curl -X POST http://localhost:8080/chatbot/api/v1/chat \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"conversationId": null, "question": "Kredit kartı üzrə güzəşt müddəti neçə gündür?"}'
```

```json
{
  "conversationId": "7f1c...",
  "messageId": "a92e...",
  "answer": "Kredit kartları üzrə güzəşt müddəti 45 gündür ...",
  "sources": [
    { "documentId": "...", "title": "Kart məhsulları üzrə tariflər", "section": "3.2", "url": "..." }
  ]
}
```

Interactive API docs (generated from the controllers): `http://localhost:8080/chatbot/swagger-ui.html`.
A Postman collection with every endpoint is in `postman/chatbot.postman_collection.json`.

## Adding knowledge

- **Manually:** upload via `POST /api/v1/admin/documents` with metadata (`department`, `accessLevel`, `language`,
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

- Corporate SSO only; every request carries the employee's identity and access level.
- Retrieval is filtered by document access level / department.
- PII (FIN, card numbers, IBAN, phone, email) is masked before reaching the model or logs.
- Models run inside the bank's perimeter — no data is sent to public AI services.
- All questions and answers are audited; retention is configurable.
- Guardrails follow the OWASP Top 10 for LLM Applications (prompt injection, data disclosure, excessive agency).

## Roadmap

- [ ] Phase 1 — employee knowledge Q&A (RAG, citations, feedback, admin upload)
- [ ] Hybrid search (vector + full-text) and re-ranking
- [ ] Source connectors (Confluence, SharePoint, DMS)
- [ ] Analytics dashboard: unanswered questions, feedback, usage per department
- [ ] Phase 2 — read-only tools (e.g. live tariffs, branch info) with strict authorization
- [ ] Phase 3 — evaluate customer-facing use (separate security & compliance review)

## Project docs

- `CLAUDE.md` — guidance for AI coding assistants working in this repo
- `.claude/context/` — domain, RAG pipeline, security and ingestion notes
