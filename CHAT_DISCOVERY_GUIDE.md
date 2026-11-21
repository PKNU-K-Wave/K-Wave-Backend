# Grounded discovery and optional local semantic retrieval

## What changes without an API key

- Existing factual video/song/artist/OST routes remain first-class database answers. A named subject/card is not replaced by a semantic guess.
- Recommendations show recorded genres/moods and short source descriptions instead of pretending to know subjective qualities. A generic request without a content category asks a clarifying question.
- Food context IDs resolve authoritative food metadata; a recipe context uses its separate recipeId. Ingredients, taste, eating instructions and linked recipes are read through existing services. Multiple linked recipes ask the user to choose rather than silently selecting one. Recipe text is explicitly identified as Korean and sourced to MFDS.
- A newly named dish overrides an old food-card context. An unresolved newly named dish asks for clarification rather than repeating the old dish. Greetings do not repeat a recipe, and an explicit switch to movies/music/artists leaves food context for that request.
- Food name lookup covers a cached, bounded 1,000-item snapshot per requested language (five-minute TTL). Unknown food requests ask for a dish/card rather than inventing ingredients. This is not global semantic food search.
- Dietary filtering requires explicit stored boolean labels; unknown labels are not safe matches. Vegetarian is not treated as vegan. This is not an allergy/medical safety assessment; recipes and real restaurants may differ.
- Trend answers use only stored public ACTIVE/PAST items and saved Apple Music/Netflix TV charts. They explicitly state weekly/stored, not live. Source URLs are HTTP(S), credential-free, with Unicode-safe citation offsets. No collectors, candidate/admin endpoints or third-party searches are invoked by chat.
- Frontend supports food/recipe card navigation, recipe context, and expansion beyond the initial three suggestions. Its existing source citation renderer is reused.

## Optional meaning-based retrieval (no external inference billing)

This is retrieval + extractive/template answers, **not a general-purpose generative LLM and not full generative RAG**. The local embedding model produces vectors, not prose. The application never installs/downloads models automatically. An operator must review model licensing and check CPU/RAM/latency on the deployment host first.

1. Install and run Ollama on the **backend host**, loopback only. Download a multilingual embedding model, for example `ollama pull embeddinggemma` after reviewing its model terms. A developer laptop's localhost is not the production server's localhost.
2. Build a public-catalog index away from request handling:

   ```sh
   python3 scripts/build_chat_index.py --api https://kwavepknu.me --model embeddinggemma --languages en zh ja --output /srv/kwave/chat-index.jsonl
   python3 scripts/test_chat_index.py
   ```

   Python 3.10+ standard library only. It reads paginated videos, songs and artists, embeds descriptions/metadata in local batches of 16, validates model and dimensions, and atomically replaces the index only after success. Public API offset limits are respected: both ends of large collections are read, deduplicated and checked against totalElements. If complete coverage is impossible or imports change counts, the build fails instead of publishing a silently truncated index. Run during a quiet import window. This is a rebuild, not incremental indexing; large collections take time and host resources.
3. Merge the following into the existing server configuration; do not replace application.yml or commit credentials:

   ```yaml
   chat:
     semantic:
       enabled: true
       index-path: /srv/kwave/chat-index.jsonl
       model: embeddinggemma
       port: 11434
       min-similarity: 0.60
   ```

   Restart the backend after rebuilding the index. A model change requires a complete rebuild. The JSONL header records model, dimension and build date. The reader caps file size at 256 MiB and documents at 100,000; actual memory use is higher than file size. Measure before enabling on a small host. A future database/vector-store index can replace this bounded initial implementation without changing the chat API.
4. Run a multilingual evaluation set before enabling for public traffic: exact facts, semantic adjectives, exclusion constraints, ambiguous titles, missing IDs and unrelated questions. Tune the threshold from measured relevant/irrelevant pairs; 0.60 is a starting configuration, not a measured quality guarantee.

Retrieval hard-filters type/domain, recorded genre/exclusions, song genre/mood, generation and group/solo constraints **before** vector ranking. Candidates must pass the cosine threshold; ranking blends 85% similarity and 15% lexical overlap. At most twelve candidates are revalidated against current DB DTOs and six returned. Query vectors are cached in memory for ten minutes (maximum 128); model calls have two concurrent slots, 500ms connect/2s read timeouts and a 30-second failure cooldown. Only `127.0.0.1:<configured-port>/api/embed` is allowed; user text cannot select an endpoint. Model outage, missing/invalid index or stale IDs falls back to the existing catalog/clarification route.

## Remaining limitations

- Semantic recommendations currently apply to unanchored video/song/artist recommendations with a known category. Exact factual and named/contextual similarity questions retain the existing SQL routes. Food/recipe and trends use the structured services, not embeddings.
- Search scores are not factual proof of mood, quality or popularity. Answers quote current catalog descriptions and expose actual tags rather than inventing explanations.
- An embedding model cannot answer facts absent from the source data or produce GPT-like reasoning. No generative model, web-search account, paid API credit or production host modification is included. Existing optional OpenAI behavior for other unresolved questions is unchanged.
- No production deployment or real-model retrieval-quality benchmark is implied by unit tests. Local HTTP embedding tests validate the API contract using deterministic test vectors, not the quality of a downloaded model.
- No schema migrations, collector/admin API changes or new production Java dependencies. Existing JWT/auth paths are untouched.

## Deployment smoke checks

1. Ask a romance-film question: only films with the correct genres, never songs named after an adjective.
2. Ask only `recommend something`: clarify category rather than assume a video.
3. From a food card ask `ingredients of this food`, then `how do I cook this?`; choose a linked recipe and reopen its detail.
4. Ask `what is trending in Korea?` and `trending songs now`; inspect saved dates and source links. Historical/genre-specific charts must not be fabricated.
5. With a verified local index/model enabled, ask about a description-specific theme; confirm relevant results in EN/ZH/JA. Stop Ollama and repeat: DB browsing/chat must continue without an external provider call.

## Verification snapshot (November 19, 2026)

- Java 17 focused regression suite: 373 tests, zero failures/errors, including real H2 catalog queries and local HTTP embedding-contract tests.
- Frontend: build, ESLint and 52 unit tests pass. Browser checks cover Explore/page input, the nested recipe picker, two-tab K-Trend scrolling, and six chat-card expansion/recipe context at mobile/desktop sizes.
- Python index-builder unit tests: four pass. No real embedding model was installed, no production semantic index was built, and no production deployment is claimed. Browser chat tests use explicit response fixtures for the new contract, with live recipe-detail hydration.

