# Ingestion

## Phase 1: manual upload only

Document owners (business analysts, architects) prepare documents; the **KB Admin uploads** them via
`POST /api/v1/admin/documents`. Automatic connectors (Confluence, SharePoint, DMS) are a later phase.

Expected volume: 100–500 documents. Formats: PDF (text-based — no scanned PDFs yet, no OCR), DOCX, HTML.

## Upload metadata

| Field           | Required | Notes                                                       |
|-----------------|----------|-------------------------------------------------------------|
| `title`         | yes      |                                                             |
| `department`    | yes      | Used by the access filter                                   |
| `accessLevel`   | yes      | Used by the access filter (`OPEN`: allowed values)          |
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

- Identity: `source + externalId`. A SHA-256 content hash decides whether re-embedding is needed.
- New version of a document: the old version's `Document` row is marked superseded (soft), its chunks are
  removed from the index, chunks of the new version are added.

## Document lifecycle & automatic expiry

```
            upload                effectiveDate reached          expiryDate passed
  (new) ───────────> PENDING ─────────────────────────> ACTIVE ─────────────────────> EXPIRED
                                                          │
                                                          └── admin remove ──> REMOVED (soft delete)
```

- A daily ShedLock job (`entrypoint/cron`) moves documents to `ACTIVE` / `EXPIRED` based on the dates and takes
  expired chunks out of retrieval. **No manual action is needed** when a regulation loses force.
- Retrieval additionally filters on `status == 'ACTIVE'`, so an expired document is never used even if the job
  has not run yet. (`OPEN`: whether `PENDING` documents with a future `effectiveDate` should be retrievable.)

## Soft delete vs. vector chunks — `OPEN`

The application forbids hard delete. Chunks in `vector_store` are *derived data* (rebuildable from the stored
document). Two options:

- **(a) Recommended:** `Document` rows are only soft-deleted; their chunks may be physically removed from
  `vector_store` because they are an index, not a business record. To keep audit traceable, the audit record
  stores a snapshot of the cited chunk content / document title + version, not just chunk ids.
- **(b)** Chunks are never removed; they get `status` metadata and the retriever filter excludes inactive ones.
  Simpler rule, but the index grows and every query pays for the filter.

`CLAUDE.md` and `README.md` currently say "old chunks are deleted" / "remove a document and its chunks" — update
them once this is decided.
