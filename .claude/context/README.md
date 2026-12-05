# Context Files — Index

Background knowledge for AI coding assistants and new team members. Read the relevant file **before** exploring
the codebase or designing a change. `CLAUDE.md` holds the rules; these files hold the *why* and the business detail.

| File                   | Contents                                                                    |
|------------------------|-----------------------------------------------------------------------------|
| `domain.md`            | Business goal, users, scope, glossary, domain entities, business rules, KPIs |
| `security.md`          | Authentication, access control, guardrails, rate limiting, audit, PII       |
| `rag-pipeline.md`      | Retrieval & generation: advisors, prompts, off-topic handling, disclaimer   |
| `ingestion.md`         | Document lifecycle: upload, chunking, versioning, automatic expiry          |
| `decisions.md`         | Decision log (confirmed by the product owner) and open questions            |

Status: **DRAFT** — created 2026-12-04 from the first product-owner Q&A session. Items marked `OPEN` are not yet
decided; do not implement them on assumptions without checking `decisions.md`.
