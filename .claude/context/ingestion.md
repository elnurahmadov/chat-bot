# Ingestion

## Phase 1: manual upload only

Document owners (business analysts, architects) prepare documents; the **KB Admin uploads** them via
`POST /api/v1/admin/documents`. Automatic connectors (Confluence, SharePoint, DMS) are a later phase.

Expected volume: 100–500 documents. Formats: PDF (text-based — no scanned PDFs yet, no OCR), DOCX, HTML.

## Upload metadata

| Field           | Required | Notes                                                       |
|-----------------|----------|-------------------------------------------------------------|
| `title`         | yes      |                                                             |
| `department`    | yes      | Stored, not used for filtering                              |
| `accessLevel`   | yes      | Stored, not used (decision 30: every active document is used for customers; not shown in the admin screen) |
| `language`      | yes      | `az`, `ru`, `en`                                            |
| `version`       | yes      |                                                             |
| `effectiveDate` | yes      | Document is not used before this date                       |
| `expiryDate`    | no       | Document is removed from answers automatically after this date |
| `externalId`    | yes      | Together with `source` identifies the document (idempotency)|

## Pipeline

```
upload → Tika/PDF reader → cleaner → TokenTextSplitter (chunk-size, chunk-overlap)
       → metadata enricher (document metadata + section title + embeddingModel)
       → EmbeddingModel → VectorStore (vector_store table)
```

- Identity (Phase 1, manual upload): the admin names the document being replaced —
  `POST /api/v1/admin/documents/{id}/versions`. A file identical (SHA-256) to an active document is rejected (409).
  Planned for synced sources: automatic identity by `source + externalId`.
- New version of a document (implemented): in one transaction the new version is indexed (`version` + 1,
  `previous_version_id` → old row, missing metadata taken over from the old version), then the old version's
  `Document` row is soft-deleted with status `SUPERSEDED` and its chunks are removed from the index.
- Admin remove (implemented): `DELETE /api/v1/admin/documents/{id}` — soft delete, status `REMOVED`, chunks removed.

## Document lifecycle & automatic expiry

```
            upload                effectiveDate reached          expiryDate passed
  (new) ───────────> PENDING ─────────────────────────> ACTIVE ─────────────────────> EXPIRED
                                                          │
                                                          └── admin remove ──> REMOVED (soft delete)
```

- A daily ShedLock job (planned) moves documents to `ACTIVE` / `EXPIRED` based on the dates and takes
  expired chunks out of retrieval. **No manual action is needed** when a regulation loses force.
- Retrieval additionally filters on `status == 'ACTIVE'`, so an expired document is never used even if the job
  has not run yet. (`OPEN`: whether `PENDING` documents with a future `effectiveDate` should be retrievable.)

## Soft delete vs. vector chunks — decided: option (a) (decision 21, 2026-12-06)

The application forbids hard delete. Chunks in `vector_store` are *derived data* (an index). Options considered:

- **(a) Chosen:** `Document` rows are only soft-deleted; their chunks are physically removed from `vector_store`
  because they are an index, not a business record. To keep audit traceable, `chat_message_source` stores the
  cited chunk text (`chunk_content`) together with chunk id, document id and title.
- **(b)** Chunks are never removed; they get `status` metadata and the retriever filter excludes inactive ones.
  Simpler rule, but the index grows and every query pays for the filter.

Original files (since 2026-12-10): every uploaded file, including each new version, is stored as uploaded in
`document_file` (`bytea` in the same PostgreSQL database — single-database rule; up to 500 documents × 20 MB) and is
kept when the document is superseded or removed. Admins download the file of an active document with
`GET /api/v1/admin/documents/{id}/file`. Documents uploaded before that date have no stored file; only the chunks cited
in answers remain for them (in audit). Moving files to a DMS / object storage later is still possible.
