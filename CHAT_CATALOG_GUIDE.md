# Free catalog chat guide

## Behavior

POST /api/v1/chat keeps its existing request/response shape and responseMode=catalog for database answers. No database migration, CSV changes or new production dependency is needed.

- CatalogIntent recognizes bounded EN/ZH/JA/Korean variants for video/movie/drama/song/artist, common genres, moods, negation and generations.
- CatalogChatService resolves a quoted/named work or the actual content/domain ID from the current card. A client-supplied title is never used as a fact. Ambiguous names return a clarification with matching cards.
- Facts use existing catalog DTOs: plot/biography, cast/roles, director, connected OST, group members, artist songs, artist/agency/generation, release/debut, genres/mood, episodes/seasons and stored rating. Missing fields are explicitly unavailable.
- Similar-video queries filter by stored genre codes, exclude the starting title and unwanted genres, and rank overlap in a bounded 24-record pool. Song similarity uses recorded genre/mood; artist similarity uses recorded generation or agency. Group/solo requests are respected. This is rule-based retrieval, not semantic embeddings or collaborative filtering.
- General recommendations use existing paged SQL queries and stored vote/listener order. Do not scan all video/song/artist tables for each message. Artist-song facts use the existing per-artist song API and display at most six.
- Deictic follow-ups can resolve a clearly named previous user message. The assistant's generated text is never treated as a trustworthy title. If no unique starting point exists, ask for one instead of guessing.
- Greetings/help/thanks avoid DB work. Filming locations, streaming availability and current external facts are not fabricated. Korean-only source text is identified.
- Known catalog questions return before any LLM call, even if an API key is configured. Unknown/general/web questions may use the existing optional provider only when OPENAI_API_KEY is present. With no key, the complete request remains free of LLM/web provider calls. Existing provider citations remain compatible.
- ChatQueryPolicy no longer lets a previous filming-location question poison a new recommendation/cast/director question.

## Limits

This is intentionally not a general-purpose LLM. Free-form reasoning, subjective opinions, endings/spoilers, unsupported facts, misspelled/ambiguous titles and current web information may need clarification or remain unavailable. Food/recipe knowledge is not added to the chat search index by this change. Similarity searches use a bounded candidate pool; they are not an exhaustive global relevance ranking. Multiple explicit video genres are checked on the retrieved pool.

## Verification and deployment

Java 17 regression run: 327 tests passed, including 76 chat tests. Unit/HTTP/provider and real H2 genre/mood/ID tests verify no paid provider calls for catalog questions. Broader search, recommendation, video, music, artist, timeline and trend tests passed separately from production MySQL/Flyway setup. This does not claim that every application test was run, a production deployment occurred, or a live paid-provider call succeeded.

After merging and deploying, try:
1. Open a film and ask: please recommend me some video like this.
2. Ask: Who directed this movie? / cast of this movie / tell me about this movie / show me its OST.
3. Without a card: recommend romance drama / recommend calm ballad songs.
4. Open an artist: members of this group / show me this artist's songs.
5. Without a starting card/name: recommend videos like this. Expect a clarification, not random titles.
6. Ask for unrecorded filming locations or streaming availability. Expect a clear limitation, not invented details.

The frontend also needs its small streaming-question guard deployed: the legacy filming-location fallback must not overwrite a streaming-availability response. K-Trend changes in the frontend workspace are unrelated and are not included in this backend PR.
