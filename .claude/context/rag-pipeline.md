# RAG Pipeline

## Flow

> **Current implementation (2026-12-16)** — see `CLAUDE.md` "Request Flow" for the authoritative version:
> retrieval searches every active document (no access-level filter); no chunks → `QuestionClassifier` (`classify-question-*.st`):
> labels checked in the order `ABUSIVE` → `GOODBYE` → `THANKS` → `SMALL_TALK` → `ABOUT_ASSISTANT` →
> `NOT_BANK_RELATED` → `BANK_RELATED` (a message with a question is never one of the first four):
> `ABUSIVE` → fixed apology `chat.abusive`, `GOODBYE` → `chat.goodbye` + the conversation is closed (`CUSTOMER_ENDED`,
> `ratingRequested` true), `THANKS` → `chat.thanks`, `SMALL_TALK` (greeting only) → `chat.small-talk`,
> `ABOUT_ASSISTANT` → `chat.about-assistant`, `NOT_BANK_RELATED` → fixed refusal naming the topic,
> `BANK_RELATED` → follow-up search (below) or handoff to operators;
> chunks → LLM answer, or `[[NO_ANSWER]]` → handoff. After the handoff the AI is no longer called in that
> conversation. The diagram below is the original design.
> **Follow-up search** (`chatbot.rag.include-previous-question`, default `true`): the new question alone is searched
> first; chunks → answer as usual. No chunks → classifier (with history). Only for `BANK_RELATED` (and the setting on)
> a second search runs on the customer's last question in the loaded history + a space + the new question, so
> "bəs məbləğ?" after "Nağd kredit müddəti nə qədərdir?" finds the cash-loan chunks; chunks → the model answers (its
> QUESTION is the new question alone, the history goes as messages), none or `[[NO_ANSWER]]` → handoff. Every other
> label gets its fixed reply without a second search, so "sağ olun" is not pulled towards the previous topic. Setting
> off (or no history question) → `BANK_RELATED` is handed off directly. When the new question alone already finds the
> chunks (e.g. "bəs məbləğ?" matches the cash-loan chunk), the answer model must resolve the follow-up from the history
> messages: `user-prompt.st` tells it so. Measured 2026-12-16 on the "Nağd kredit müddəti…" → "bəs məbləğ?" case:
> `qwen2.5:14b` 3/3 correct, `qwen2.5:7b` (local profile) 1/3. A follow-up rule in `system-prompt.st` made the 7b model
> worse (it answered [[NO_ANSWER]] even to full questions with history) and was not kept. The stored question is always the new one;
> the classifier's tokens are added to the answer's audit tokens. A simple stand-in for query rewriting (still not
> implemented).
> Classification (prompt knows only customers, no employee rules): not about the customer's banking → `NOT_BANK_RELATED`;
> so is the amount or date of the customer's own salary, vacation pay, bonus, award, advance or any other employer
> payment ("maaşım nə qədərdir?", "məzuniyyət pulum nə vaxt gələcək?"): only the employer knows it. A salary
> card or a payment that did not reach the account ("məzuniyyət pulum karta gəlməyib") stays `BANK_RELATED`.
> **Topic in the refusal**: for `NOT_BANK_RELATED` the classifier replies `NOT_BANK_RELATED | <topic>` (same call, no
> extra model call). `QuestionClassifier.topic` keeps the first line, letters / digits / spaces / `,.'%/-` only, trims
> punctuation, cuts to 60 characters (word boundary) and drops a topic without letters or containing a label; the reply
> is `chat.not-bank-related-topic` ("Məzuniyyət pulu haqqında məlumatım yoxdur. Mən yalnız bankın məhsul və xidmətləri
> ilə bağlı suallara cavab verə bilirəm."), or the general `chat.not-bank-related` when there is no usable topic. Every
> fixed reply and the topic are in Azerbaijani, also when the customer writes in another language; the classifier prompt
> says so, no language is passed to it.
> **Goodbye** (`GOODBYE`, only in an `AI_ACTIVE` conversation — after the handoff messages go to the operator and
> nothing changes): `ConversationService.saveAnswerAndEnd` stores `chat.goodbye` and closes the conversation in the
> same transaction (`CUSTOMER_ENDED`, `closed_at` = now, `closed_by` = customer id); the response has
> `ratingRequested: true` and the UI opens the star panel (closable with X). `POST /conversations/{id}/rating` accepts
> such a conversation once within `closed-view-duration` and keeps its close reason; the admin `LOW_RATING` filter
> counts these ratings too. A conversation that expired meanwhile stays `EXPIRED` and no rating is requested.
> `THANKS` ("sağ olun" without a goodbye) keeps the conversation open.
> **Rude messages**: only swearing / insults / anger, no bank question → `ABUSIVE` (checked first) →
> `chat.abusive` (calm apology), no handoff, the conversation stays open. A rude message with a bank question
> ("lənətə gəlmiş kartım yenə işləmir") is classified / answered as usual; `system-prompt.st` rule 10 tells the answer
> model to stay calm, may apologise briefly and never repeat the rude words.
> **Answer style** (`system-prompt.st` rule 6, `user-prompt.st`): complete polite sentences repeating the subject
> ("Nağd kredit üzrə məbləğ 500 AZN-dən 30 000 AZN-ə qədərdir."), optionally 1-2 sentences of directly related facts
> from the DOCUMENTS, 2-4 sentences or a short list in total, no greeting at the start of every answer. Rule 1
> (DOCUMENTS only) still applies to the added facts. Questions about the assistant itself ("what can you
> answer?") get the fixed reply `chat.about-assistant`, never a handoff: the classifier labels them `ABOUT_ASSISTANT`,
> and when documents matched the answer model replies `[[ABOUT_ASSISTANT]]` (`PromptTemplates.ABOUT_ASSISTANT_MARKER`).

```
question (≤ 500 chars)
  → InputGuard: length, in-flight limit (5), PII masking, prompt-injection heuristics
  → Off-topic check  ──(off-topic)──> fixed refusal, no LLM generation, still audited
  → ChatClient
      ├─ MessageChatMemoryAdvisor   (explicit conversationId, last N = chatbot.chat.memory.max-messages)
      ├─ RetrievalAugmentationAdvisor
      │    ├─ RewriteQueryTransformer / CompressionQueryTransformer (follow-up questions)
      │    ├─ VectorStoreDocumentRetriever
      │    │     topK                = chatbot.rag.top-k
      │    │     similarityThreshold = chatbot.rag.similarity-threshold
      │    │     filterExpression    = none (only active documents have chunks)
      │    └─ ContextualQueryAugmenter (allowEmptyContext = false → "no information" answer)
      └─ OutputGuard
  → append disclaimer + sources
  → persist message, retrieved chunk ids, token usage, latency, audit
```

## Voice input (speech to text)

A separate step before the pipeline: `POST /api/v1/speech/transcribe` → `SpeechToTextClient` → Whisper server → text in the
question field; the customer sends it like a typed question, so guards, retrieval and answers are unchanged.

- Local server: `stt` in `docker-compose.yml` (Speaches, faster-whisper, CPU, int8). Start and load the model once (volume
  `stt-models`): `docker compose up -d stt`, then `curl -X POST http://localhost:8000/v1/models/Systran/faster-whisper-medium`.
  Without the model the server answers 404 and the customer gets 503 `error.speech.unavailable`.
- The language is always sent as `az`: no detection.
- Model choice, measured 2026-12-23 on the CPU-only dev laptop (i5-1135G7, int8, 6 Azerbaijani FLEURS sentences, 63 s):
  `medium` 31% word / 8% character errors, about 2 s per second of speech; `small` 38% / 10%, about 0.45 s, and it changed a
  number ("80 km" → "60 km"). `medium` is the default because wrong numbers matter in a bank; `STT_MODEL` switches to `small`.
  A 60 s recording took 101 s with `medium`, hence `chatbot.speech.timeout: 180s`. Production needs a GPU.
- Known limitation of Whisper: a recording cut off in the middle of a sentence can end in a repeated phrase (both models).
  The customer corrects the text before sending.

## Behaviour rules

| Situation                                  | Behaviour                                                                   |
|--------------------------------------------|-----------------------------------------------------------------------------|
| Relevant context found                     | Answer from context only, always in Azerbaijani, with citations + disclaimer |
| Context does not contain the answer        | LLM replies `[[NO_ANSWER]]` → handoff to operators (SYSTEM notice to the customer) |
| No context, question about the bank        | Classifier → second search with the previous question (setting on) → answer, or handoff to operators |
| No context, not about the bank             | Fixed refusal naming the topic: "Məzuniyyət pulu haqqında məlumatım yoxdur. ..."; without a usable topic: "Bu sual bankla əlaqəli olmadığı üçün cavablandıra bilmirəm" |
| No context, only swearing / anger          | Fixed apology `chat.abusive`, no handoff, conversation stays open           |
| No context, greeting                       | Fixed polite reply `chat.small-talk`                                        |
| No context, thanks (no goodbye)            | Fixed reply `chat.thanks`, conversation stays open                          |
| No context, goodbye                        | Fixed reply `chat.goodbye`, conversation closed (`CUSTOMER_ENDED`), star rating offered |
| Prompt-injection attempt                   | Refuse; log the event (masked)                                              |

- **Off-topic detection** (`OPEN`: approach). Options: (a) a cheap LLM classification call with a dedicated
  prompt `prompts/topic-check.st`; (b) rely on the grounded system prompt + empty-context rule only. Recommended:
  (b) for Phase 1, plus an explicit instruction in the system prompt; add (a) if evaluation shows leaks.
- **Disclaimer** is appended by the service (from `messages_az.properties`), not generated by the LLM, so it is
  always present and consistent. In streaming it is sent with the final `sources` event.
- **Expired documents** never reach the prompt: the retriever filter includes `status == 'ACTIVE'` as a safety
  net even though expired chunks are also removed from the index (see `ingestion.md`).

## Prompts (`src/main/resources/prompts/`)

| File                    | Purpose                                                   |
|-------------------------|-----------------------------------------------------------|
| `system-prompt.st`      | Customer-facing role, grounding rules, `[[NO_ANSWER]]`, language rule, no document titles |
| `user-prompt.st`        | DOCUMENTS + QUESTION as delimited data, `[[NO_ANSWER]]` rule |
| `classify-question-system.st` / `-user.st` | Classify a question no document matched (history + message as data) |

Any prompt change → run `./gradlew ragEval`.

## Evaluation

- Golden dataset: 30 questions from the HR team (`src/test/resources/eval/golden-qa.yaml`).
- Metrics: Spring AI `RelevancyEvaluator`, `FactCheckingEvaluator`, retrieval hit rate (expected document in topK).
- Add off-topic and prompt-injection cases to the dataset so refusals are evaluated too.

## Sizing notes

- 100–500 documents ≈ tens of thousands of chunks at most: a single pgvector table with an HNSW index is enough.
- 200–500 users; the bottleneck is LLM inference throughput (GPU), not the database.
