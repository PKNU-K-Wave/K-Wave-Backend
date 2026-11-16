# K-POP generation and OST filters

## Deploy contract

This change adds:
- GET /api/v1/artists?generation=4세대 (optional; omitted means all artists)
- GET /api/v1/artists/filters -> data: {generation:true,generations:[actual distinct stored values]}
- GET /api/v1/songs?ostOnly=true (optional boolean, default false)
- GET /api/v1/songs/filters -> data: {ostOnly:true}

Existing genre, mood, sorting, language and page/size options remain supported. OST combines with genre AND mood before counting and paging. The frontend discovers the filters endpoints; no new environment setting is needed. After deploying this backend, refresh the current local frontend to display the controls. The public frontend also needs its prepared client changes deployed separately.

Generation uses existing artist.generation classification, including classified solo idols; it is not guessed from group status or debut year. Blank/null generation values do not match a selected generation. The options endpoint reads actual stored values.

OST uses existing OST_OF relations in the video-to-song direction, matching VideoOstRepository and OstCsvImportService. EXISTS prevents duplicate tracks if multiple videos reference one song. No schema migration, CSV modification or new production dependency is required.

## Validation

Twenty-eight targeted controller, repository, artist/song query and timeline tests passed on Java 17 after integrating develop commit 5070ed7 (timeline PR #89). Coverage includes existing mood-filter regressions, combined genre+mood+OST, generation with debut year, inclusive release-year boundaries and OST with release year. H2 is test-only and is used for real Criteria query/count execution.

The timeline's debutedIn/releasedInYear specifications, service methods, year counts and tests are preserved alongside the generation/OST filters. The integration commit merges develop into this branch without rewriting its history.

The pre-existing full application context and API documentation context tests require a suitable MySQL/Flyway environment; they previously failed when MySQL-specific migrations ran on H2. This PR does not claim that the production login or deployment has been verified.

## Operator smoke test

1. Deploy the merged backend commit with the existing server configuration.
2. Confirm both /filters endpoints return the capability fields shown above.
3. Query generation=4세대 and verify every result has that stored classification and correct page totals.
4. Query ostOnly=true, with and without genre/mood, and check existing OST_OF data; the presence of OST in a title alone must not determine inclusion.
5. Refresh local/public frontend after its matching build is available. Do not enable dummy client filters against an old backend.
