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
| 21 | 2026-12-06 | Option (a) of `ingestion.md` (resolves O7): `vector_store` chunks are an index and may be physically removed when a document is superseded or removed; the `Document` row is only soft-deleted and audit keeps the cited chunk text. Chosen by the development team — product-owner confirmation pending. |

## Open questions

| #  | Topic          | Question                                                                                     |
|----|----------------|----------------------------------------------------------------------------------------------|
| O1 | Auth           | How is the username verified — JWT from the existing app/IdP, or the chatbot checks credentials itself? Where do roles (`KB_ADMIN`) come from? |
| O2 | Access control | Access levels list; source of an employee's department / access level; multi-department rule. |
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
