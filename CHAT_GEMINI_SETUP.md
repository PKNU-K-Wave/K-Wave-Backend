# Optional Gemini catalog RAG (#111)

## What changes

Category browsing is not a literal title search. Starter prompts such as
`Show me K-POP groups` and `What should I watch first?` now retrieve catalog
recommendations. Existing genre, exclusion, mood, generation, title, OST, food,
recipe and trend routes remain the retrieval layer; the optional local semantic
index is still independent and does not require Gemini.

Gemini receives the current question, deterministic catalog answer and up to six
retrieved public cards. It improves their explanation, not the retrieval ranking.
This is retrieval-augmented generation over existing DB evidence, not a new vector
database. Card identifiers, links and order always come from the backend.
No provider call occurs without retrieved cards, or for a question requiring live
web verification. No search/embedding tool or automatic paid-provider fallback is
enabled by this integration. Missing data must not be presented as a verified fact.
Arbitrary questions, current facts, and unrecorded facts are not universally supported.

## Free tier and privacy

Checked 2026-11-24: Google's official pricing page lists free-tier text input/output
for `gemini-2.5-flash-lite`, subject to project/model quotas. This is not unlimited
or a production SLA. Availability and limits can change; check AI Studio before
enabling. The application cannot determine whether a supplied key belongs to a
free or paid project. Use a project without paid billing if charges must be avoided.

- Pricing: https://ai.google.dev/gemini-api/docs/pricing
- Keys: https://aistudio.google.com/api-keys
- Terms: https://ai.google.dev/gemini-api/terms

Free-tier prompts and responses may be used to improve Google products. Enable
only after accepting the service's data-processing terms and providing an
appropriate user notice. Questions can contain personal information: do not invite
users to submit it. This feature does not send JWTs, user IDs, email addresses,
favorites or chat history. It does send the question, which may itself contain
user-provided information, and public catalog evidence to Google.

## Server configuration

Disabled by default. Obtain a server key in Google AI Studio; do not send the key
in chat, commit it or put it in a VITE variable. Configure server secrets:

```dotenv
KWAVE_CHAT_GEMINI_ENABLED=true
GEMINI_API_KEY=<server-secret>
KWAVE_CHAT_GEMINI_MODEL=gemini-2.5-flash-lite
```

If the server already uses GEMINI_API_KEY for trend ingestion, the API project quota
is shared. Merely setting that key does not activate chat: the explicit enabled
flag is also required. No real API call or key activation was performed for this PR.

Limits: one concurrent generation, at most six attempts/minute per instance,
24,000-character evidence budget, 500 output tokens, 3-second connect and 8-second
read timeout. 429/5xx/network errors, missing/blocked/truncated/empty output and
disallowed links/HTML fall back to the already computed DB answer. There are no
provider retries. These are per-instance limits, not a project-wide quota guarantee.

## Validation

The two reported failures were reproduced on the deployed `/api/v1/chat` before
the fix. Regression coverage checks category browsing, group-vs-solo filtering,
watch/listen intent, exact subjects, genre exclusions, generation and mood.
Provider tests mock Gemini: disabled/missing-key/no-evidence behavior, bounded
request schema, throttling, HTTP 429, blocked/truncated responses and unsafe links.
Existing title/OST/recipe/trend/semantic retrieval tests remain authoritative.

After deployment, test both starter prompts, a romance movie without horror,
similar works from a detail card, an artist's members/songs, a dish recipe,
current trends, an unknown title and an unrelated question. Then validate Gemini
with a free-tier server project and the privacy notice. Local mocked tests do not
prove real provider quality, current project quotas or production DB behavior.

