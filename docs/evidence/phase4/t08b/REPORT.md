# T08B · Server feature modules report

## Implementation
- Flyway V5 (`V5__create_feature_modules.sql`): moment, music, game, album, album_photo (FK RESTRICT to album), project, profile (single row seed). V1–V4 untouched.
- Modules under `server/src/main/java/com/personalsite/blog/{moment,music,game,album,project,profile}` with public GET `/api/v1/{moments,music,games,albums,photos,projects}` (+ `/{id}`), admin `/api/v1/admin/{...}` GET list/GET id/POST 201/PUT 200/DELETE 204; profile public GET `/api/v1/profile`, admin GET/PUT `/api/v1/admin/profile`.
- Validation in `common/web/JsonFields.java` + per-module validators: unknown fields rejected, text limits (titles/artist/album 150, descriptions/review/intro 5000, caption 500, techStack ≤30 dedup 1–40, HTTPS ≤500 no credentials, local media URL exact form), enums, one-decimal rating/hours, steamAppId digits, moment text/images at least one non-empty, music audioUrl/externalUrl at least one.
- Media reference protection: `FeatureMediaReferenceChecker` (implements existing `MediaReferenceChecker` extension point) checks exact scalar columns plus JSON_CONTAINS for moment images/project techStack; all feature writers lock referenced media rows via `MediaReferenceGuard.lockAndRequireExisting` in the shared lock order; photo create/update takes `album` FOR SHARE then media row FOR UPDATE and reads width/height from media; album delete takes album FOR UPDATE, rejects with 409 RESOURCE_IN_USE when photos exist.
- Errors: added `RESOURCE_NOT_FOUND` (404) and `RESOURCE_IN_USE` (409) with zh/en/ja messages; media protected by features still returns existing 409 `MEDIA_IN_USE`.
- OpenAPI annotations on all controllers; schemas MomentView, MusicView, GameView, AlbumView, PhotoView, ProjectView, ProfileView.
- Sorting: admin/public collections sortOrder asc, createdAt desc, id desc; moments public timeline sortOrder is by publishedAt desc, id desc (first publish time kept on later edits/unpublish/republish).

## Commands and results
- `mvn -f server/pom.xml -o verify` → exit 0, BUILD SUCCESS, 155 tests, 0 failures/errors, 2 skipped (pre-existing Windows symlink privilege tests in LocalStorageServiceTest). Log: `docs/evidence/phase4/t08b/summary.txt`.
- New tests: FeaturePublicIntegrationTest (4), FeatureAdminIntegrationTest (4), FeatureMediaIntegrationTest (3), FeatureOpenApiIntegrationTest (2), FeatureRestartIntegrationTest (1). Updated migration-count assertions in MigrationRestartIntegrationTest and SettingsRestartIntegrationTest from V1–V4 to V1–V5.

## Not verified / notes
- `music.audioUrl` accepts absolute HTTPS URLs (spec: 合法音源和外链只接受绝对 HTTPS). Admin UI text mentions local media address for audio; backend contract per FEATURES accepts HTTPS only. No backend fetching; no test audio binaries committed.
- No git commit was made (Coordinator maintains Git per task instructions).
- Existing 8080 process was not restarted; live browser verification belongs to T08I.

## Review follow-up: profile intro media protection
- Change: `ProfileService.validate` now adds `MediaUrls.extractKeys(intro)` to the media key set locked via `MediaReferenceGuard.lockAndRequireExisting` (same parser and lock order as articles: profile row `FOR UPDATE` first, then media rows by ascending primary id). `FeatureMediaReferenceChecker` checks `profile.intro` via `FeatureMediaReferenceMapper.selectProfileIntro()` + `MediaUrls.extractKeys`, so embedded local media URLs protect the media on delete.
- Lock order audit: profile save locks profile row then media rows (ascending id); media delete locks its media row first, then plain-reads profile inside `countReferences`/`selectProfileIntro` (consistent snapshot, no shared lock), so no cycle is possible.
- Tests: `FeatureProfileMediaIntegrationTest` (5): intro-only reference -> delete 409 MEDIA_IN_USE, metadata/payload intact; removing reference -> delete 204 + 404; missing local key (alone and mixed with a valid key) -> 400 VALIDATION_ERROR with profile unchanged and valid media still deletable; profile-save-wins vs media-delete-wins lock races; 5-round barrier race with no dangling reference.
- `FeatureIntegrationSupport` cleanup now also deletes image-only moments created by its own test uploads (matched via this run's `namePrefix` media keys).
- Commands: `mvn -o test -Dtest=FeatureProfileMediaIntegrationTest` -> 5/5 pass; `mvn -f server/pom.xml -o verify` -> exit 0, 160 tests, 0 failures/errors, 2 pre-existing symlink skips (`docs/evidence/phase3/t08b/mvn-verify-profile-intro.log`).
- DB after run: feature tables contain no T08B rows; profile singleton restored to empty defaults; no t07m test media rows; the single remaining album row belongs to another worker and was not touched. No service restarted.
