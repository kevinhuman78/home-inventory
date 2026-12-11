# BeforeTheLoss (Home Inventory App) — project context

This file carries the history of the project from its first workspace (Freebuff thread "Home Inventory App Roadmap", 8 December 2026) so that any new session can pick it up without the original chat.

## The original brief (owner's words, condensed)

- A home inventory app: pictures, descriptions and values of everything in a home, so a fire, theft or flood claim has a complete list and proof.
- Take a picture → the app decodes as much as possible (it must tell a TV from a refrigerator so the form asks sensible questions) → the user fills in the rest.
- Rooms: pick a room once (e.g. Living Room), then photograph everything in it without tagging each item with the room.
- Also: create an item first, then place it in a room.
- Originally "Android only, Apple later". **Changed by the owner:** build for Android and iOS together now, from one codebase.

## Decisions made so far

| Decision | Outcome |
| --- | --- |
| Platforms | One codebase (Kotlin Multiplatform + Compose Multiplatform). **Android launches first; iOS waits until Android shows viability** (owner, 9 Dec 2026). Code stays iOS-ready: shared logic and screens in `core`/`shared`, Android-only code only in the platform shell, iOS stubs kept in step with `PlatformServices`, no Android-only libraries in common code. iOS work is its own phase at the end of ROADMAP §7; earlier exit criteria are met on Android alone |
| Module layout | `core/` (pure Kotlin), `shared/` (Compose UI), `androidApp/`, `iosApp/`, `spec/` — forced by AGP 9 |
| Category catalogue | 32 templates + `other` fallback, as data (`spec/category-templates.v1.json`, content 2026.12.2), shippable over the air. `audio_equipment` and `musical_instrument` added after Phase 0 (ROADMAP Appendix B updated to match) |
| Value bands | Placeholders only (`valueBandSource: placeholder-estimate-2026-12`); must be sourced before users see them |
| Catalogue validation | `spec/validate_catalog.py` (commit gate) + `CatalogValidator` in `core` (on-device), same rules |
| Toolchain pins | Kotlin 2.5.0, Gradle 9.8.1, AGP 9.4.1, Compose Multiplatform 1.13.0, compileSdk 37.2, targetSdk 36 |
| iOS targets | `iosArm64` + `iosSimulatorArm64` only (CMP 1.13 has no `iosX64`, so no Intel-Mac simulator) |
| First real user | **The owner** (8 Dec 2026). Phase 0's 50 test photos are shot in the owner's own home |
| App name | **BeforeTheLoss** (owner, 8 Dec 2026). Owner checked the app stores and the web the same day: available, no conflicts found (owner's search; a formal trademark-office search has not been recorded). Shown as the Android launcher label, the iOS display name and the home-screen title. Code identifiers are unchanged: package `homeinv.*`, applicationId / bundle id `app.homeinv`, repo `home-inventory` — the applicationId and bundle id become permanent at the first store upload, so settle them before Phase 5 |
| App icon | **Evidence Frame, navy + mint** (owner, 8 Dec 2026): white viewfinder brackets around a mint house with a door, on navy `#0F1E33` (mint `#3FB68B`). Picked from six concepts on the design canvas "BeforeTheLoss app icon concepts". All assets come from `design/icon/make_icons.py` (needs rsvg-convert + ImageMagick): iOS 1024 single-size AppIcon with dark and tinted appearances; Android adaptive icon (glyph at 70% to clear the safe zone) with a themed monochrome layer, plus legacy PNG mipmaps for API 24–25; a 512 px Play Store icon. Main app only — the Phase 0 spike keeps the default icon |
| Phase 0 result | **Decided, 8 Dec 2026 (owner approved)** — `docs/phase0-decision.md`. On-device category 17/50 (34%, target 80%: fails); Claude Haiku 5.5 42/47 answered (89%); ≈ $0.025 per 100 items. Decided: **Claude Haiku 5.5 is tier 2; the cloud decides the category, ML Kit is kept for text (brand/model/serial) and offline capture** — ROADMAP §4 rewritten to match (it originally had on-device labels decide and the cloud only when unsure); added Audio equipment and (owner's request) Musical instrument categories. Serial plates (5 photos): OCR 4/5 and Claude 4/5; where they agreed they were always right, where they disagreed both were wrong → rule: pre-fill a serial only when OCR and cloud agree, otherwise ask |
| Test devices | **Owner's standing instruction (11 Dec 2026):** the Android emulator lives on his Windows PC **hub1** (Android Studio, "Medium Phone API 37.0", repo copy at `C:\Users\kevin\ApkProjects\home-inventory`). Remember it, and when it would help, recommend what's needed to use it: hub1 on and awake, the Claude desktop app open there, the working chat linked to hub1 through it, Computer use turned on, and access to Android Studio and the emulator approved. Check it's reachable before relying on it (it was not linked on 11 Dec). Day-to-day testing is on his Galaxy S22 from APKs sent in chat |
| CI | GitHub Actions, four jobs: wrapper validation, Python catalogue gate, core tests + catalogCheck (no Android SDK), Android debug APK. A manual workflow, "Publish APKs to branch", force-pushes the debug APK to the `apk-builds` branch so Claude can fetch it with git and attach it in chat (Actions artifact downloads are blocked from Claude's workspace). iOS added later on a macOS runner |

## Still open (roadmap §12)

1. Business model: one-time Pro + backup subscription, or something else? **Deferred by the owner (8 Dec 2026). Remind him before Phase 5 starts** (onboarding and the backup nudge depend on it), or earlier if Phase 3's per-user cloud cap needs a free-tier limit.
2. Cloud-assist recognition on or off by default? (Now weightier: Phase 0 showed automatic categories are poor without the cloud.) **Deferred by the owner (8 Dec 2026). Remind him before Phase 3 starts**: Phase 3 builds the privacy toggle and its onboarding text.
3. Household sharing in v1? (Recommendation: no.)
4. Track purchase price and replacement value, or replacement only? (Assumed both.)
5. Document vault in v1? (Assumed out of scope.)
6. Personal tool or store product?
7. Final applicationId / iOS bundle id (currently `app.homeinv`) — permanent once uploaded to a store.

(Answered and removed from this list: Kotlin Multiplatform vs Android-first → one codebase; app name → BeforeTheLoss; first real user → the owner; tier-2 provider and which tier decides the category → Phase 0. ROADMAP §12 now lists these under "Decided".)

## Build state

| Check | Result |
| --- | --- |
| `:core:jvmTest` | **32 tests, 0 failures** on CI (8 Dec): 12 core + 10 database + 3 photo-store + 7 Phase 2 (photo quality, search) tests against real SQLite, incl. 20 items surviving a close/reopen. CI now prints each test |
| `:core:catalogCheck` | Passes on CI with catalogue 2026.12.2: 33 entries, 0 errors (run 48129738033, 8 Dec) |
| `python3 spec/validate_catalog.py` | Passes: 33 entries, 3 expected synonym warnings |
| Dependency resolution (shared + androidApp) | All resolve; material3 resolves to 1.9.0 (versioned separately) |
| `:androidApp:assembleDebug` | Passes: 12 MB debug APK against API 37.2 |
| Gradle wrapper | **Works:** Android Studio on hub1 synced and built through it with Gradle 9.8.1. `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.properties` (→ 9.8.1 bin). Generated offline with Gradle 8.14.3, so the jar is 8.14.3's (official, passes wrapper validation; runs any Gradle version). Re-run `./gradlew wrapper --gradle-version 9.8.1` once to refresh it. The jar is binary and is not stored in this project — it was delivered as a file in the chat |
| CI (`.github/workflows/ci.yml`) | **Green on first run**, 8 Dec 2026 (run 48049660969, `kevinhuman78/home-inventory`, private): wrapper validation, Python gate, core tests + catalogCheck (31 templates, 0 errors), Android debug APK (AGP fetched platform 37.2 on the runner). Actions then bumped to current majors (checkout v5, setup-java v5, setup-python v6, gradle/actions v5, upload-artifact v5) to clear Node 20 deprecation warnings; second run also green, one warning left for upload-artifact v5 (move to v6) |
| Phase 1 progress | **1a done** — SQLDelight 2.4.1 database in `core` (schema v1: room, item, field_value with source, item_photo, catalogue), `InventoryRepository` (soft delete + 30-day purge, room delete must move or confirm, catalogue installed only if newer and valid, keeps one previous). **1b done** — owner's phone test passed on 8 Dec (rooms and items stayed after a force-stop, v0.2.0). v0.2.1 numbers repeated room names (Bedroom, Bedroom 2…) at his request. Android opens the DB via AndroidSqliteDriver; shared UI does room add/rename/delete and item add/edit/delete by hand (category, replacement value, brand, serial, room, review status); system back walks screens; v0.2.0 debug APK sent in chat. Signed with a committed test-only key (`androidApp/debug-test.keystore`) so updates keep the inventory. DB calls are on the main thread for now (move before Phase 5's 500-item pass). iOS entry point wired to NativeSqliteDriver, unbuilt. **1c done** — owner's S22 test passed on 8 Dec (v0.3.0: photos upright, thumbnails shown, everything kept after a force-stop) — CameraX 1.7.0 viewfinder + shutter with runtime camera permission; "Capture items" keeps the camera open and turns each shot into a draft item in the room; item editor shows photos and adds front/label photos; photos stored by SHA-256 under app-private `photos/` with relative paths and an upright ~320 px thumbnail; a photo file is deleted only when no item uses it; 30-day purge runs at start-up. iOS: placeholder camera ("not available on iPhone yet"), AVFoundation + NSFileManager store still to write on a Mac. Not done in 1c: the blur/exposure gate (Phase 2/3), 1 MP display derivatives (thumbnails only so far) |
| Phase 2 progress | **2a done** — owner's S22 test passed on 8 Dec (v0.4.0, no issues found) — shared camera overlay (switch room mid-session, running count, "Review now"); dark/blurry check after each shot on the ~320 px thumbnail (brightness < 35 or Laplacian sharpness < 30 → "Retake / Keep it", scores shown while thresholds are calibrated); review card stack (large photo, name, category, value, brand, serial; Confirm / Later / Delete; swipe left = later, right = back); needs-review entry points on home, room and all-items; home "Continue capturing in <last room>" (derived from the last changed item, no schema change); New item from home (Journey B: save, then photograph); All items with search (name, brand, model, serial ignoring dashes, room, category) and a needs-review filter; photo captions in words. **2b:** gallery import built by CI (v0.4.1), not yet tried on a phone — system photo picker (up to 30, no storage permission); in a room each photo becomes a draft and the review stack opens; in an item, "Photo from gallery" / "Receipt from gallery"; originals stored unchanged (HEIC stays HEIC under a .jpg name — revisit for export in Phase 4); the photo's own taken-at date (EXIF) is kept as `captured_at`. Still to do: blur/dark threshold calibration (owner saw no false prompts), the 4-minute 15-item exit test. Session resume is covered by "Continue capturing in …"; room cover photo moved to Phase 4 (it is for the report). iOS: overlay is shared, camera still a placeholder |
| Running the app | **Launched on an emulator, 8 Dec 2026** — Android Studio on the owner's Windows PC (hub1), "Medium Phone API 37.0" emulator. Gradle 9.8.1 sync succeeded (Studio installed SDK Platform 37.2 itself), debug build + install in ~1.5 min. Rooms screen rendered with the catalogue loaded; opened Living Room, captured two stub items, confirmed one — counts updated correctly. The camera is still a stub |
| Phase 0 spike (`spike/`) | **Finished and removed from the repo** (8 Dec 2026; still in git history). Was run on the owner's Galaxy S22: 50 items logged (v0.0.2, installed from a debug APK sent in chat; v0.0.1 failed every cloud call with "cannot open photo", a resize bug). v0.0.3 raises the cloud reply limit from 300 to 1,024 tokens after 3 truncated replies; built and used for 5 serial-plate photos (no cloud failures). Signed with a committed test-only key (`spike/phase0-debug.keystore`) so updates install over each other. Throwaway app: camera → ML Kit labels + OCR → real `LabelMatcher` → optional Claude call → owner picks the true category → CSV + running scores. APK ~53 MB (bundled ML Kit models), artifact `phase0-spike-apk`. See `spike/README.md` |
| App icon assets | **Generated, not yet built into either app, not yet committed to the repo.** XML/JSON parse cleanly, the PNGs were checked by eye, and the generator re-runs pixel-identically. No Android or Xcode build has used them yet |
| iOS | Never built (needs macOS + Xcode) |

`ROADMAP.md` is now also in the repo (root), revised after Phase 0 on 8 Dec 2026.

**Source of truth is now the GitHub repo** `kevinhuman78/home-inventory` (private, branch `main`). The project docs here are a mirror; if they disagree, the repo wins. CI workflows are in the repo only, not mirrored here.

Note on file names in this project: docs written by Claude without a folder land under `claude/`, so the new files appear as `claude/gradlew`, `claude/gradlew.bat`, `claude/gradle__wrapper__gradle-wrapper.properties` and `claude/.github__workflows__ci.yml`. Their repo paths are `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.properties` and `.github/workflows/ci.yml`. The icon files follow the same rule (`claude/design__icon__make_icons.py` → `design/icon/make_icons.py`, and so on). The icon PNGs are binary and are not stored in this project — they were delivered in the chat as `BeforeTheLoss-app-icon.zip`, to unzip at the repo root.

## What happened, in order

1. Roadmap written (product, journeys, two-tier recognition engine, data model, phases, risks, business model).
2. The 30 category templates written as a concrete data spec (Appendix B).
3. Appendix B documented `labelPhotoPrompt`, `notes` and `hideFields`; value bands marked as placeholders; validator saved as `spec/validate_catalog.py`.
4. Owner asked to build for Android and iOS now. Project scaffolded as KMP + Compose; core compiled and run against the real catalogue. Two bugs fixed: multi-word synonym matching ("gold watch"), and malformed `showIf` now fails hard.
5. Real Gradle build: the single-module layout failed under AGP 9, so it was restructured into four modules. `catalogCheck` path bug fixed. Roadmap §6–§8 rewritten for the one-codebase plan (20 weeks to both stores).
6. Leftovers fixed: `.gitignore` asset path, README wording; dependency versions resolved against Google and Maven Central.
7. Android SDK installed without sudo; `assembleDebug` succeeded after removing `iosX64` and bumping compileSdk to 37.2.
8. Project moved to Claude (8 Dec). Gradle wrapper and CI workflow written; README updated (compileSdk sample fixed to 37.2, wrapper and CI sections, verified table marks CI as unrun). Nothing was built in this step — the workspace had no network access and only Gradle 8.14.3.
9. Repo assembled from the project docs into git (first commit), copied to `C:\Users\kevin\ApkProjects\home-inventory` on hub1, and run in Android Studio on an emulator — first launch ever. Fixed the iOS entry point import (`platform.UIKit.UIViewController`; the old `platform.UIKit.UI.ViewController` could not have compiled).
10. Pushed to GitHub (`kevinhuman78/home-inventory`, private); the first CI run passed all four jobs.
11. Owner named the app **BeforeTheLoss**; user-visible name updated on Android, iOS and the home screen. Owner confirmed the name is free on the app stores and the web.
12. Owner will be the first real user; Phase 0 is unblocked.
13. Phase 0 spike app written (`spike/` module, `app.homeinv.spike`); CI builds it. Cloud model for the comparison: Claude (`claude-haiku-5-5` by default), key typed in on the owner's phone only.
14. App icon chosen (Evidence Frame, navy + mint) and its assets generated: `design/icon/`, the Android `res/` icon files, the iOS `Assets.xcassets/AppIcon.appiconset`. `androidApp/src/main/AndroidManifest.xml` now sets `android:icon` / `android:roundIcon`; `iosApp/project.yml` sets `ASSETCATALOG_COMPILER_APPICON_NAME: AppIcon` (in the project docs; not yet in the repo).
15. Phase 0 run: owner photographed 50 items at home with the spike on his S22 (8 Dec, 12:32–13:01) and shared `phase0.csv` via Google Drive. Results and recommendation written to `docs/phase0-decision.md`.
16. Serial-plate follow-up: 5 sticker photos with v0.0.3. OCR and Claude each read 4/5 exactly; added to `docs/phase0-decision.md`.
17. Owner approved the Phase 0 decisions and asked for a Musical instrument category; `audio_equipment` and `musical_instrument` added to the catalogue (content 2026.12.2, validator passes). Laptop serial confirmed: UN431SIP23412011FE0700.
18. Phase 0 closed. The two refrigerator photos the cloud missed were not reviewed (Android hides the app's folder on the phone). `spike/` removed with its debug key, ML Kit versions and CI steps; ML Kit comes back in Phase 3 behind `OnDeviceRecogniser`.
19. ROADMAP revised for Phase 0 and added to the repo: title BeforeTheLoss; §4 rewritten (cloud model decides the category, ML Kit reads text and keeps capture offline, OCR-vs-cloud serial cross-check, measured cost); §6 stack rows; §7 Phase 0 marked done and Phase 3 re-scoped (new exit criterion: ≥ 80% categories right; serial plates measured on ≥ 20); §9 risks 1, 5, 8 updated and risk 10 (cloud provider dependency) added; §10 note on cloud recognition in the free tier; §12 split into Decided / Still open; Appendix B for 32 categories.
20. Owner deferred open decisions #1 (business model) and #2 (cloud default) with reminders: #2 before Phase 3, #1 before Phase 5. Phase 1 started: 1a database layer (CI green, 20 tests), 1b hand-entry UI on the database (built, APK v0.2.0 sent).
21. Owner tested v0.2.0 on his S22: data survived a force-stop (Phase 1's Android persistence check passed on a real phone). He asked for repeat rooms; v0.2.1 numbers them (Bedroom 2, Bedroom 3), keeping the existing spelling.
22. Owner asked about a landing page; decided it waits for Phase 5 onboarding (its content depends on deferred decisions #1/#2). Phase 1c built: CameraX capture and content-addressed photo storage on Android (v0.3.0); iOS camera is a placeholder.
23. Owner tested v0.3.0 on his S22: photos came out upright and survived a force-stop. Android half of Phase 1 done. Photo captions show the raw role ("front").
24. Owner shared an outside suggestion on insurance-grade export and asked for only the valuable, low-risk parts. ROADMAP updated: Phase 2 blur/brightness check at the shutter; Phase 3 label-photo readability check; Phase 4 adjuster .xlsx (not claimed XactContents-compatible — no published template found), sub-limit summary with user-entered limits (needs a firearms category), dated snapshot with a package fingerprint. Computed actual cash value stays post-v1 (needs sourced depreciation tables). Moving and probate products left for decision #1.
25. Phase 2a built (v0.4.0, CI green first time, 32 tests): capture session with room switching and a dark/blurry retake prompt, review card stack, needs-review queue, item-first add, all items with search.
26. Owner tested v0.4.0 on his S22: no issues found. Phase 2b: gallery import built (v0.4.1).
27. Owner decided: Android first; iOS only once the Android market shows viability, with the code kept ready for it. ROADMAP §6–§8 updated: exit criteria now on Android alone, iOS gathered into its own phase (~4 weeks), timeline 19 weeks to Google Play. Phase 1 is therefore done. Asked about legal/permission issues: none block development; Google Play photo-permission policy already met by the photo picker; consent before cloud photos must be settled with decision #2 before Phase 3; privacy policy, Data safety form, licence notices before beta.
28. Owner: the app feels "bulky", like work, everywhere. Diagnosis: all typing until recognition (Phase 3), plus admin-tool screens (stacks of equal buttons, form-style review card, to-do wording, small photos, debug numbers on the camera). Mockups made on a design canvas ("BeforeTheLoss lighter flow"): home as room tiles with the total and one camera button; room as a photo grid with one "3 new photos to check" line; a quiet camera (room tag, last shots, blurry prompt only when needed); a one-tap review card ("Looks right", Later, Confirm all) with a done screen. Navy #0F1E33 + mint #3FB68B from the icon, Inter. Not yet built into the app.

## Suggested next steps, in order

1. UI lightening pass, before Phase 3: owner reacts to the mockups on the design canvas "BeforeTheLoss lighter flow" (https://claude.ai/artifact/VKvUkMbtxkTW2ffeuuN1PK), then the app's home, room, camera and review screens are rebuilt to match. Gallery import (v0.4.1) and the 15-item exit test are then re-run on the lighter screens.
2. Phase 3 (recognition), after the owner settles decision #2 (cloud on/off by default), which decides the consent screen.
3. iOS: deferred to the iOS phase (needs a Mac), started when Android shows viability.

Smaller items:

- Commit the app icon files (unzip `BeforeTheLoss-app-icon.zip` at the repo root, and bring the icon lines in `AndroidManifest.xml` and `iosApp/project.yml` over from the project docs), rebuild on the emulator and confirm the launcher icon shows, including the themed icon on Android 13+.
- Android Studio offers an AGP upgrade past 9.4.1 — decline it unless the whole toolchain set moves together.
- Revisit targetSdk 36 vs compileSdk 37.2 before Play submission.
- Migrate the deprecated `compose.*` dependency accessors to explicit coordinates on the next Compose bump.
- Add a macOS CI job once iOS has built once by hand.
