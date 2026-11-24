# Ask K-Wave: Catalog, General Knowledge and Web Sources

The existing POST /api/v1/chat request stays unchanged. Responses keep answer,
suggestions and responseMode, and add citations (url, title, startIndex, endIndex).
The new web mode means the answer includes actual provider citation annotations.
Offsets use Unicode code points; the frontend renders them as clickable references.

## Server Configuration

Set OPENAI_API_KEY only on the backend. OPENAI_MODEL remains gpt-5-mini by default;
use a Responses API model supporting web_search. KWAVE_CHAT_WEB_SEARCH_ENABLED
defaults to true and can be set to false to disable the tool. Keys are environment
variables (or placeholders in the ignored application.yml), never frontend variables.
Deploy the PR and restart the backend before testing the new behavior.

General culture explanations may use model knowledge. Current title facts use DB
details first. Locations, addresses and current information require web verification.
Search is required for detected location/current questions and their short follow-ups;
these return an unavailable answer when the key, tool or citations are missing.
For other questions the model can choose search if a specific fact is absent from DB.
Only actual catalog records become content cards. A fictional story setting is not
treated as a verified filming location.

Web search and model tokens are billed to the server's OpenAI project. The request
allows at most two tool calls, bounds output tokens, and retains store=false.
The API sends only its bounded history and retrieved evidence; application/provider
errors log only the exception class. No keys or user questions are printed in logs.
The backend has a 25-second read timeout per provider request; the frontend allows
65 seconds for intent and answer calls together.

## Validation

Run ./gradlew test --tests '*Chat*' --tests '*OpenAiChatClientTest' on the latest checkout.
Mock HTTP tests cover general answers, required search, citations, unsafe links,
missing keys, disabled search, and provider failures without paid external calls.
The scoped changes were compiled directly with Java 17 and the existing resolved
Spring/JUnit dependency set, with 34 service/client/controller regression tests passing.
The full latest Gradle build and live paid model/search calls remain deployment checks.

After deployment, ask 'Why do Koreans use honorifics?' (general knowledge), ask about
a current title's cast (DB evidence), then 'Where was this filmed?' (web references).
Follow a reference and check it supports the exact work/location. Check EN/ZH/JA.
Without provider access, no filming address should be invented.

Official reference: https://developers.openai.com/api/docs/guides/tools-web-search

## Optional Gemini DB-grounded generation (#111)

See [CHAT_GEMINI_SETUP.md](CHAT_GEMINI_SETUP.md) for the independently disabled
Gemini integration, free-tier limits, privacy requirements and bounded DB fallback.
GEMINI_API_KEY alone does not enable chatbot generation. This route does not enable
web search, does not generate catalog card IDs and does not replace retrieval rules.


