# K-Wave integration

Based on develop `04ba8c3963cd9661e75ddbf0ec4e4b33dbf9314b`.

## Run against the existing database

Use Java 17. Set these environment variables in the backend process:

- `DB_URL`: MySQL JDBC URL, e.g. `jdbc:mysql://localhost:3306/kwave`
- `DB_USERNAME`, `DB_PASSWORD`: existing database credentials
- `PORT`: optional, default 8080
- `KWAVE_ALLOWED_ORIGINS`: comma-separated frontend origins; localhost/127.0.0.1 on ports 3000/5173 by default
- `OPENAI_API_KEY`: optional, backend only
- `OPENAI_MODEL`: optional, defaults to the existing integration's `gpt-5-mini`

From `K-wave`, run `./gradlew bootRun` (Windows: `.\gradlew.bat bootRun`).
The configuration validates the schema; it does not create, replace, or import data.
Set frontend `VITE_API_BASE_URL=http://localhost:8080`, then restart `yarn dev`.
AWS is not required for local integration. A reachable MySQL server with the project's schema and collected data is required.

## Changes

- Video ordering adds contentId as a stable tie-breaker for scrolling through equal ratings/dates.
- `GET /api/v1/recommendations/tags?categories=movie,drama`: tags derived from actual candidate records.
- Selected recommendation tags require a candidate-tag match. No results stays empty.
- Recommendation normalization preserves Unicode letters and digits.
- `POST /api/v1/chat`: message, language (en/zh/ja), optional context and up to six recent conversation turns.
- Context fields match the frontend: contentType (movie/drama/song/idol), contentId, domainId, title. Canonical facts are fetched by ID; the client title is not trusted as evidence.
- Chat searches titles through SearchService, derives category/genre preferences, and retrieves context details through existing services.
- With an API key, Responses API interprets the query and answers from retrieved facts. Without a key or if the provider fails, responseMode is catalog and no conversational answer is fabricated.
- Provider calls have connect/read timeouts. User messages are limited to 800 characters. History is bounded.
- CORS POST is enabled specifically for chat. Invalid arguments return HTTP 400.

## Verify

Run `./gradlew test --tests '*SearchServiceTest' --tests '*RecommendationServiceTest' --tests '*ChatServiceTest' --tests '*ChatControllerTest'`.
These service tests mock persistence; they do not validate SQL against MySQL.
In the Codex Windows sandbox, Gradle's compile task hit a cache-file AccessDeniedException. Java 17 direct compilation with the same resolved dependency set and a JUnit Platform launcher ran the selected service tests successfully; a standard Gradle build should still be run in the normal developer/CI environment.
With the real database, verify search -> detail -> actor -> filmography, filtered video pages without duplicate IDs, Group/Solo/genre recommendations, and chat in all three languages.

Current limits: recommendation candidate selection still scans the selected domains. Larger catalogs should move scoring and tag aggregation into bounded database queries. LLM-free interpretation is keyword-based. An LLM cannot answer facts absent from the retrieved records. Anonymous public LLM deployment still needs a gateway rate limit and usage budget.

Responses API reference: https://developers.openai.com/api/docs/guides/text
