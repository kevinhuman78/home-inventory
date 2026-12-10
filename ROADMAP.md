# BeforeTheLoss — Product Roadmap

**App name:** BeforeTheLoss (decided 8 Dec 2026, see §12)  
**Platform:** one codebase (Kotlin Multiplatform with Compose Multiplatform). **Android launches first; iOS waits until Android shows the market is there** (owner, 9 Dec 2026), with the code kept ready for it  
**Status:** Phase 0 and Phase 1 done; Phase 2 nearly done (see §7). iOS deferred (§6)  
**Last updated:** 9 December 2026: Android first, iOS deferred (§6–§8, §12). Revised after Phase 0 on 8 December: §4 (the cloud model now decides the category), §6, §7, §8, §9, §12 and Appendix B (32 categories).

## 1. The product in one paragraph

A phone-first home inventory app that lets someone walk through a room, photograph what's in it, and end up with a documented, valued, room-organised list of everything they own — good enough to hand to an insurance adjuster after a fire, flood, or burglary. The camera does the typing: it recognises what the object is, reads the label or serial plate where one exists, and asks only for the details that make sense for that kind of object. Rooms are the organising unit, so the user never has to say "this is in the living room" more than once.

### What actually makes it different

1.  **The room is the context, not a field.** Every competitor makes you pick a room per item. Here the room is chosen once and every photo taken in that session inherits it.
2.  **Category-aware forms.** A TV asks for screen size and serial number; a refrigerator asks for cubic feet and whether it came with the house. This is the difference between a list and a claim-grade record.
3.  **The output is an evidence package, not a spreadsheet.** Dated photos, receipts, serial numbers and replacement values, exportable as one document.

## 2. Assumptions I've made

Change any of these and the roadmap shifts; they're listed so you can push back on them now rather than in month three.

| Area | Assumption | If this is wrong |
| --- | --- | --- |
| Team | One full-time developer (you), or you plus a contractor | Effort estimates below assume full-time; double them for part-time |
| Account model | Household = one account. No multi-user sharing or sync between household members in v1 | Adds roughly 2–3 weeks (invites, permissions, conflict resolution) |
| Offline | Recording items must work with no signal. Photos are saved and queued; the cloud fills in categories when the phone is back online | If cloud-first is acceptable, you save ~1 week of sync work but lose the app in a basement |
| Backend | No custom server in v1 beyond a thin proxy for recognition calls. On-device database + optional managed sync/backup | A custom API adds 3–4 weeks plus ongoing ops |
| Money | Free tier with a cap; paid tier for cloud backup and larger inventories | Pure one-time purchase is weaker here because photo storage is an ongoing cost |
| Scope | Photos, values, rooms, export. No home-maintenance reminders, no warranty tracking, no receipts inbox in v1 | Each "while we're at it" is 1–2 weeks |

## 3. The core user journeys

These four journeys are the product. Everything in §7 exists to make them real, and every phase's exit criteria are stated in terms of them.

### Journey A — "Walk the room" (primary; the spine of the app)

This is the flow you described, and it is the one that decides whether the app is used or abandoned.

1.  First launch → **Create your first room** → pick from a preset grid (Living Room, Bedroom, Kitchen, Bathroom, Garage, Home Office, Storage) or type a name.
2.  A room checklist appears: **Living Room — 0 items**.
3.  Tap **Capture**. The camera opens in a continuous mode with a running counter: *"Living Room · item 4"*.
4.  Point at the sofa → shutter → the shot is filed and the app immediately returns to the viewfinder. **No form to fill in yet.**
5.  Repeat for the TV, coffee table, rug, lamp. The essence of this flow is that it never interrupts the walking and pointing.
6.  After the fifth item, a soft banner: *"9 photos ready to review"*. The user can keep shooting or tap **Review now**.
7.  Review is a swipeable card stack, one card per photo, each pre-filled from recognition: category, name, brand, model, serial, replacement value, condition. The card shows confidence dots next to each filled field.
8.  The user corrects what's wrong, taps **Confirm**, and the next card slides in. Unconfirmed items sit in a **Needs review** list, so nothing blocks progress.
9.  The room screen now shows a grid of items with a running total: **Living Room — 6 items — \$4,850**.
10. Next session, the room picker remembers: *"Continue Living Room?"* or **Switch room**.

**Design rules that make or break this flow**

- Item capture must average **under 5 seconds** per item, or the session collapses.
- The room is *never* asked for again inside a session — it's shown in the header, editable in one tap if the user walked into the next room mid-session.
- Photos are saved the instant the shutter fires. Nothing is lost if the app is killed.
- Recognition runs *after* the shot, never in front of it. No spinner between shots.
- The same session can import from the gallery, for the drawer of receipts and the photos people already have.

### Journey B — Add an item, then place it

For the item-first case: you remember the camera in the closet, or you're at the shop pricing a replacement.

1.  From the home screen or the **+** button → **New item**.
2.  Camera or gallery, or **Skip photo** and type a name.
3.  Recognition pre-fills; the user completes the form.
4.  The final screen in the flow ends with a **Room** picker — recently used rooms first, with the current room pre-selected.
5.  Save → the item appears in that room and in the **All items** list.

### Journey C — Create a room

1.  Rooms screen → **New room** → preset or custom name.
2.  Optional room photo (useful for the exported report and for identifying the room later).
3.  Room appears empty with a large **Capture** affordance.
4.  Rename, reorder, and archive are available; deletion requires confirmation if the room holds items.

### Journey D — Prove it (the moment the product justifies itself)

1.  Something happens. The user opens the app and taps **Claim package**.
2.  They choose scope: one room, several rooms, or the whole home.
3.  The app generates a PDF: cover page with date and address, totals by room, then per item a photo, description, serial number, replacement value, and any receipt.
4.  Options: **Save to device**, **Share**, or **Email**.
5.  This is also the flow that drives the app's best marketing moment — so it belongs in v1, not v2.

## 4. The recognition engine

This is the feature that makes the app worth building, and the one with the most ways to disappoint. The design below is deliberately conservative: it fills in what can be known, labels what can't, and never puts a wrong number in front of the user without asking.

**Revised after Phase 0 (8 Dec 2026).** The original plan made free on-device labelling decide the category and called the cloud only when it was unsure. Phase 0 measured that on 50 real items in the owner's home, and it does not hold up. ML Kit's general labels got the category right on 34% of items, and they were *confidently* wrong on 19 of 50, so "tier 1 first" scored 60%. The cloud model alone scored 89% of the items it answered. It cost about 2.5 cents per 100 items. The two tiers are now swapped: **the cloud model decides the category; the phone reads text and keeps capture working offline.** Full results: `docs/phase0-decision.md`.

### 4.1 Two tiers, not one model

| Tier | Where it runs | What it does | Marginal cost | When it runs |
| --- | --- | --- | --- | --- |
| **1 — On-device (Google ML Kit text recognition)** | Phone | Reads text: brand words, model and serial plates, receipts. Blur/exposure gate. Never decides the category | **\$0** | Always, on every photo, immediately after the shot |
| **2 — Cloud vision model (Claude Haiku 5.5)** | Through the app's own proxy | Decides the **category** from the catalogue's keys; reads brand, model, serial and condition; returns structured JSON | ≈ **\$0.25 per 1,000 images** (measured) | On every photo, when the device is online and the user allows it. Offline photos queue and are classified later |

**Why this split.** Category is the one thing the whole form depends on: a TV query must never get refrigerator fields. In Phase 0, ML Kit's 400-label model never returned "refrigerator", "washer", "dishwasher" or "oven". It labelled the room and the furniture around the item instead, and called speakers "Musical instrument". The cloud model got 42 of 47 right. It read a brand on 20 items and model numbers on 3, at a cost that makes rationing it pointless. On-device OCR stays because it is free, works in a basement and reads plates reliably (4 of 5 serial plates exactly). Cross-checking it against the cloud's reading catches the misreads (§4.3).

The old worry about a cloud call per photo was cost and a network round trip between shots. Cost turned out negligible, and recognition already runs after the shutter, not in front of it, so the round trip is never between shots. The remaining cost of this design is **privacy and offline**: photos leave the phone, and with no connection the category waits. That trade-off is open decision #2 in §12.

### 4.2 The pipeline, shot by shot

1.  **Capture and quality gate.** Camera guide overlay plus a blur/exposure check. Blurry shots get a gentle *"hold steady — retake?"* before they're filed, because a blurry photo of a serial plate has zero claim value.
2.  **Tier 1 pass (on-device, immediate).** Text recognition over the photo: brand words, any model or serial plate in frame, receipt dates and prices.
3.  **Queue for tier 2.** Every photo enqueues a cloud job. Online, it runs straight away (median 1.7 s in Phase 0, behind the next shot). Offline, it waits; the review card shows the photo as *"category pending"* and the user can pick a category by hand from a quick list.
4.  **Tier 2 pass.** The photo, resized to about 1 MP, goes through the app's proxy to the cloud model. The model picks a category from the catalogue's keys and returns a fixed JSON schema for that category, so a TV query never returns refrigerator fields.
5.  **Merge and cross-check.** Text fields read by both tiers are compared. **When on-device OCR and the cloud agree on a serial or model number, pre-fill it; when they disagree, show both and ask the user to check the sticker.** In Phase 0, agreement was right every time and disagreement meant both were wrong. Fields only one tier read come in at lower confidence.
6.  **Present.** The review card shows the category, the pre-filled fields and confidence dots. The cloud's own "high/medium/low" maps onto the dots; "high" was right 32 of 35 times in Phase 0.
7.  **Confirm and learn.** Corrections are stored per category and field. They tune the prompt and the catalogue (synonyms, prompts, new categories) each release before any model change is even considered.

The synonym table and `LabelMatcher` stay: they map free text to categories for search, for the manual picker, and for OCR hits like a brand name on a plate. They no longer turn ML Kit image labels into a category.

### 4.3 What can realistically be filled in

Setting expectations here is the difference between a delightful app and a frustrating one. Phase 0 figures are from 50 items and 5 serial plates in one home.

| Field | Source | Reliability | Notes |
| --- | --- | --- | --- |
| Category (TV vs refrigerator) | Tier 2 cloud model | **High** — 89% in Phase 0 (ML Kit labels alone: 34%) | Expected confusions: washer vs dryer, and furniture neighbours (desk vs dresser). The label photo helps: 5 of 5 right from the sticker alone |
| Name | Cloud model | **Medium** | "Black leather sofa" — editable |
| Brand | Cloud model + plate OCR | **Medium–high** | Cloud read a brand on 20 of 50 items; OCR picks up brand words on the item itself |
| Model number | Plate OCR + cloud, cross-checked | **Low without a plate, high with one** | Never present a guess as fact |
| Serial number | Plate OCR + cloud, cross-checked | **High when the plate is in frame and both agree** | 4 of 5 exact in Phase 0; the miss (1↔7, "1SI"↔"151") was flagged by disagreement. The single highest-value field in the whole app for claims |
| Purchase date & price | Receipt OCR | **High** | Only when the user supplies a receipt |
| Replacement value | Category default × condition, or model's retail band | **Low–medium** | Always editable, always labelled *estimate* |
| Condition | Model | **Low** | Default *Good*, let the user downgrade |

**The product insight hiding in that table:** model-level identity can't be read off a photo of a laptop, but it can be read off the label on the underside. So for high-value categories (TV, appliances, laptop, camera, power tools, audio equipment, instruments) the app should *ask for a second photo of the label* as a natural part of the flow — *"Now the sticker on the back"*. That one extra second per expensive item is what turns the app from a nice list into something an adjuster will accept. Phase 0 showed it helps the category too.

### 4.4 Running cost

| Item | Figure |
| --- | --- |
| Tier 1 (ML Kit text recognition) | Free at any volume |
| Tier 2, measured in Phase 0 | **1,796 input + ~143 output tokens per photo** (≈ 1 MP JPEG plus the category list). On Claude Haiku 5.5 at \$0.10 / \$0.50 per million tokens that is **≈ \$0.25 per 1,000 photos** |
| A 300-item home, every photo through the cloud | **≈ \$0.08** (label photos roughly double the photo count for electronics and appliances: still well under \$0.20) |
| Original estimate (for comparison) | ~\$1.30 per 1,000 images on a cloud call for ≤20% of items. The measured cost is about five times lower per image, so the cloud now runs on every photo |

Two guardrails stay: a hard per-user monthly cap on tier 2 calls that degrades to *"category pending — pick it yourself"* when hit, and a resize-everything-to-1-MP rule before any image leaves the device. Larger images cost linearly more and don't improve category recognition. Prices are list prices as of December 2026; re-check them before launch.

### 4.5 Guardrails and trust

- **Never auto-commit.** Recognition fills a draft the user confirms. A wrong value silently saved is worse than an empty field.
- **Confidence dots, not percentages.** Three dots beside a field reads as "worth a check"; "73%" reads as a promise.
- **Offline is a first-class state.** On-device text results show immediately; the category is marked *pending* and filled in when a connection returns, or picked by the user.
- **One plain-language privacy toggle** for cloud recognition: *"Send photos to fill in categories automatically. Photos are never used to train models."* Whether it is **on or off by default** is open decision #2 (§12). Phase 0 made the trade-off sharper: with it off, the app can still read text but can't name the item. Tier 1 works with no account at all.
- **Corrections are the roadmap.** Log every field the user changes, per category. Fixing the five worst categories each release beats any amount of model work.

### 4.6 Category coverage plan

Build **32 category templates** before launch — they cover the overwhelming majority of dollar value in a typical home:

> TV · sofa · armchair · mattress · bed frame · dresser · dining table · dining chair · desk · bookshelf · rug · refrigerator · oven/range · microwave · dishwasher · washer · dryer · coffee machine · vacuum · laptop · desktop PC · monitor · tablet · phone · camera · games console · printer · power tool · **audio equipment** · bicycle · jewellery/watch · **musical instrument**

The two in bold were added after Phase 0. In the owner's 50-item test, 11 items (22%) fitted no category: four were home audio (speakers, a receiver), and the owner also had a piano, a guitar and an instrument amplifier.

Each template is: **label synonyms + field list + replacement-value defaults + whether to ask for a label photo**. Electricals and anything with a serial plate ask for the second photo; furniture doesn't. A custom **"Other"** category with just name, value and notes catches everything else and must never be a dead end. The machine-readable spec for all of them, versions and shipping rules included, is **Appendix B**.

## 5. Data model

The whole product hinges on one decision: **categories carry the form, not the item table.** An item is a thin record plus a typed attribute bag defined by its category template. That's what lets a TV and a refrigerator ask different questions without you shipping an app update per category.

### Core entities

| Entity | Key fields | Notes |
| --- | --- | --- |
| `rooms` | id, name, icon, cover_photo, sort_order, archived | Order is user-controlled; archiving beats deleting |
| `items` | id, room_id, category_key, name, description, brand, model, serial_number, quantity, condition, purchase_date, purchase_price, replacement_value, attributes_json, status, created_at, updated_at | `status` is `draft` (awaiting review) or `confirmed` |
| `item_photos` | id, item_id, storage_path, role, width, height, captured_at, sync_state | `role` ∈ front / label / receipt / detail — this is what makes the evidence package possible |
| `category_templates` | key, display_name, icon, label_synonyms, field_schema_json, default_value_band, asks_for_label | Ship as bundled data, updatable without a Play Store release |
| `field_values` | item_id, field_key, value, source | `source` ∈ user / ocr / estimate — exported reports must distinguish these |
| `corrections` | item_id, category_key, field_key, suggested, corrected, created_at | Recognition-improvement telemetry, local by default |
| `claim_exports` | id, scope_json, created_at, file_path | Lets the user re-share a report they already generated |

### Rules worth writing down now

1.  **Every value carries its source.** An exported claim that says "Replacement value: \$1,200 (your estimate)" is defensible; one that presents a model guess as fact is not.
2.  **Money is stored in integer minor units plus a currency code.** Never floats.
3.  **Room totals are computed, never stored.** They'd be stale within a day.
4.  **Photos are content-addressed** (hash-derived filenames) so re-adding the same photo doesn't double storage.
5.  **Deleting a room with items requires confirmation** and offers "move items to another room" first.
6.  **Everything is soft-deletable for 30 days.** Losing a home inventory to a mis-tap is an unforgivable bug.

## 6. Architecture and stack

One decision dominates the rest: **one codebase, shipping to both stores from the start.** Android and iOS are built together rather than Android first with a port bolted on later, and that changes more of this plan than any other choice in the document. All the logic — the data model, the category catalogue, value estimation, label matching, totals, export — is written once in Kotlin and runs on both platforms, and so are the screens, in Compose Multiplatform. The trade is real and worth naming: Compose on iOS is not UIKit, so the camera preview, share sheet, file pickers and store billing each need a thin per-platform implementation behind an interface, and you take on Compose's iOS maturity risk. In exchange there is no second UI to build, no second set of form bugs, and no 4–6 week port waiting at the end — and every form fix lands on both stores at once, forever.

**Revised 9 Dec 2026 — Android first, iOS kept ready.** The owner will launch on Google Play only, and build for iOS once the Android app shows there is a market. The one-codebase structure stays exactly as described, because it is what keeps iOS cheap later. Until then, three rules hold:

1. **Everything that can be shared stays in `core` and `shared`.** New logic and screens go in common code; Android-only code is limited to the platform shell (`androidApp`, `PlatformServices`), the same seams iOS will fill.
2. **The iOS stubs keep pace.** Every change to the `PlatformServices` contract gets a matching placeholder in `iosMain`, so the iOS side is never more than "write the real implementations" away.
3. **No Android-only dependencies in common code.** A library goes into `commonMain` only if it supports iOS too; otherwise it sits behind an interface.

What is deferred is the iOS work itself — the AVFoundation camera, the iOS photo store and PDF renderer, the privacy manifest, simulator and device testing, App Store Connect — gathered into the **iOS phase** at the end of §7. Phase exit criteria below are now met on Android alone.

| Module | What lives there | Toolchain it needs |
| --- | --- | --- |
| `core/` | Pure Kotlin: model, `Money`, catalogue parsing/resolution/validation, `ValueEstimator`, `LabelMatcher`, recognition contracts, totals. No Compose, no Android, no iOS. | A JDK — builds and tests on any machine, including CI |
| `shared/` | The Compose UI for both platforms, catalogue installation, the iOS `UIViewController` entry point. | Android SDK (Android library target) and macOS + Xcode (iOS framework) |
| `androidApp/` | `MainActivity`, manifest, assets — deliberately thin. | Android SDK |
| `iosApp/` | SwiftUI host, Xcode project, bundled catalogue — deliberately thin. | macOS + Xcode |
| `spec/` | The catalogue JSON and its two validators. | Python 3 for the commit gate; JVM for the Kotlin gate |

**The module split is not stylistic — AGP 9 requires it.** `com.android.application` can no longer be applied to a module that also applies the Kotlin Multiplatform plugin, and `com.android.library` was replaced for KMP modules by `com.android.kotlin.multiplatform.library`. That is why the Android entry point is its own module and why the shared module uses the `android { }` block inside `kotlin { }`. Getting this wrong is the first build failure anyone will hit; it was hit here.

| Layer | Choice | Why |
| --- | --- | --- |
| UI | Compose Multiplatform 1.13, Material 3 | One screen set for both stores; the review card stack is the most UI-heavy part of the app and now gets built once |
| Shared logic | Kotlin Multiplatform (Kotlin 2.5) | The catalogue, the estimator and the totals are the parts that must never diverge between platforms |
| Android entry point | `com.android.application` in its own module | AGP 9 forbids it on a KMP module |
| Shared Android target | `com.android.kotlin.multiplatform.library` | AGP 9's KMP replacement for `com.android.library` |
| iOS entry point | SwiftUI host embedding a Compose `UIViewController` | Thin, and the escape hatch if Compose misbehaves on a screen |
| Camera | CameraX on Android, AVFoundation on iOS, behind the shared `ImageRef` contract | The one genuinely per-platform piece of the capture flow |
| Local database | SQLDelight in `core` | One schema and one migration story for both platforms |
| On-device text | ML Kit text recognition behind `OnDeviceRecogniser` | Free, offline, and ships for both Android and iOS. Image labelling is not used for the category (Phase 0) |
| Cloud recognition | Thin client → your serverless proxy → **Claude Haiku 5.5** | Decides the category and reads fields (Phase 0). The API key never ships inside either app |
| Export | Layout and content in `core`, PDF rendering per platform | One claim package, two renderers, identical numbers |
| CI | `:core:jvmTest` + `:core:catalogCheck` + `spec/validate_catalog.py` + Android debug build | The parts that must be green before anything is built for a device |

### The one architectural rule that saves you later

**Put recognition behind an interface and a queue, never inline in a ViewModel.** Every photo enqueues a job; the job produces a `Suggestion` record; the review screen renders suggestions. This single abstraction lets you mock recognition in tests, replay a golden set of 200 photos after every prompt or catalogue change, swap providers without touching UI, show on-device text results instantly while the cloud finishes in the background, and hold jobs while the phone is offline. It is also the only way Phase 0's accuracy numbers stay comparable to Phase 3's.

## 7. The roadmap, phase by phase

Estimates assume one full-time developer. Each phase ends in something demonstrable, and each exit criterion is a measurable statement — if you can't tell whether a phase is done, the criterion is wrong.

### Phase 0 — De-risk the recognition (done, 8 Dec 2026)

**Goal:** find out whether category recognition is good enough *before* building an app around it.

**What was built:** a throwaway Android app (since removed from the repo; in git history). It used the phone's camera, ML Kit labels and text recognition, the real catalogue and `LabelMatcher`, and one Claude call per photo. The owner photographed 50 items in his own home, then 5 serial plates, and logged the true category and serial for each.

**Result against the exit criteria:**

| Criterion | Result |
| --- | --- |
| ≥ 80% of 50 items in the right category | **Met by the cloud model** (Claude Haiku 5.5, 42 of 47 answered = 89%). **Not met on-device** (ML Kit labels, 34%) |
| OCR reads the serial plate on ≥ 90% of well-lit label photos | 4 of 5 (80%), too few to call. Cross-checking OCR against the cloud caught the miss |
| One-page decision on the tier-2 provider, cost per 100 items, top categories | `docs/phase0-decision.md`: Claude Haiku 5.5, ≈ \$0.025 per 100 items, cloud decides the category, two new categories |

**What it changed:** §4 above. The product is still viable, and the recognition design is now cloud-first for the category.

### Phase 1 — Foundation (3 weeks, done)

**Goal:** a trustworthy place to keep data, out of one set of code that iOS can reuse later — with the module layout in §6 established and building before any feature work starts.

**Build:** the four modules wired and building; SQLDelight schema and first migrations in `core`; shared navigation; room CRUD; manual item CRUD; the catalogue loaded, validated and seeded from the bundled file; camera capture behind `ImageRef` on both platforms (CameraX and AVFoundation); image storage and derivatives; and CI running `:core:jvmTest`, `:core:catalogCheck` and the Python catalogue gate on every push.

**Exit criteria:** create a room, add 20 items by hand, force-kill the app, reopen it — everything exactly where it was, on an Android device. No recognition yet. (The iOS-simulator half moved to the iOS phase.)

### Phase 2 — The walk-the-room loop (3 weeks)

**Goal:** the flow that defines the product, built once in shared code so iOS gets it for free later.

**Build:** continuous capture mode with an explicit session; room inheritance; the draft queue; the swipeable review card stack; the needs-review list; item-first add with a room picker; per-room and whole-home totals; search and the all-items list; a blur and brightness check right after the shutter, so a bad photo is retaken while the item is still in front of you (pixel statistics only, no recognition). Everything here is Compose, so it is written on one platform and true on the other — the first place the one-codebase plan pays for itself.

**Exit criteria:** photograph and confirm a 15-item living room **in under 4 minutes, typing the room zero times**, on an Android device. This is the go/no-go milestone; if it does not feel fast here, fix it before adding recognition.

### Phase 3 — Recognition (3 weeks)

**Goal:** the camera does the typing. (Android only now, so the extra week once allowed for ML Kit's iOS bindings moves to the iOS phase.)

**Build:** the cloud proxy and the Claude Haiku 5.5 call with per-category JSON schemas (the category decision); on-device text recognition for brand, model, serial and receipt dates; the OCR-vs-cloud cross-check for serial and model numbers; the offline queue with *"category pending"* and later classification; the 32 catalogue templates driving the forms; confidence indicators; correction logging; the label-photo prompt for high-value categories; a readability check on label photos (if on-device text recognition finds no text on a serial plate, ask for a retake before the camera closes, so a useless serial photo is never discovered at claim time); the per-user monthly cap; and value-band estimates.

**Exit criteria:** at least 80% of categories right and at least 70% of fields pre-filled on a fresh 30-item room, on Android; serial plates read correctly on at least 90% of well-lit label photos, measured on at least 20; zero values committed without user confirmation; measured cost per full inventory within budget; and a catalogue change proven to reach installed apps without an app release.

### Phase 4 — Evidence and export (2–3 weeks)

**Goal:** turn the list into something that survives an insurance conversation.

**Build:** multiple photos per item with roles (front, label, receipt, detail); receipt capture; the claim-package PDF, laid out from shared data and rendered per platform; an **adjuster spreadsheet (.xlsx)**, one row per item: room, description, brand, model, serial, quantity, purchase date, price paid, replacement cost, age, condition, receipt yes/no — adjusters work in Excel, and Xactware's XactContents imports policyholder inventories from Excel, but no published column template was found (Dec 2026), so call it adjuster-friendly, not XactContents-compatible, until a real import confirms it; CSV export; a **sub-limit summary** — category totals against the policy's special limits (the user enters their own limits; New York's regulator lists typical theft limits of \$1,500 for jewelry and watches and \$2,500 each for silverware and guns as examples), phrased as "above your limit — ask your agent about scheduling", never as advice; a firearms category is needed for it; a **dated snapshot** — every export carries its creation time and a SHA-256 fingerprint of the package, and the backup prompt suggests emailing it to yourself as outside proof the items existed before the loss; share and save; and the encrypted backup archive with its restore flow. The backup prompt after the first completed room is not optional polish — it is the feature that keeps the inventory alive when the phone it lives on does not.

**Exit criteria:** a generated PDF is legible on a desktop without the app; the spreadsheet opens in Excel and Google Sheets with one row per item and the same totals as the PDF; restoring a backup on a wiped phone reproduces the inventory exactly, photos included.

### Phase 5 — Harden and closed beta (3 weeks)

**Build:** onboarding, empty states, performance work with a 500-item inventory on a low-end Android phone, accessibility pass, dark theme, the Play Console listing and Data safety form, the privacy policy, crash reporting, and a closed beta with 10–20 real households on Android.

**Exit criteria:** two weeks of beta with zero data-loss reports; median capture-to-confirm under 5 seconds on mid-range Android hardware; shipping in Play closed testing.

### Phase 6 — Launch on Google Play (1–2 weeks)

**Exit criteria:** production on Google Play; crash-free sessions above 99%; a working support inbox and in-app feedback path; and the claim package tried by at least three beta users who used it for a real claim.

### iOS phase — when Android shows viability (about 4 weeks)

**Trigger:** the owner's call, once the Android app shows there is a market (what counts as "viable" is part of open decision #1).

**Build:** a Mac with Xcode; the AVFoundation camera and the iOS photo store behind the existing `PlatformServices` contract; the iOS PDF renderer; ML Kit's iOS text recognition; the camera purpose string and the privacy manifest; App Store privacy labels; the App Store Connect listing; TestFlight beta; a macOS CI job.

**Exit criteria:** every earlier phase's exit criterion repeated on an iPhone (data survives a force-quit; a 15-item room in under 4 minutes; recognition within the Phase 3 targets; the same report as Android with identical totals); then App Store approval. App Store review is the long pole — budget one rejection for metadata, not for code.

### Where this plan stands today

Phase 0 is done (above). Phase 1 is done on Android: the on-device database, rooms and items, and CameraX capture with photo storage all passed on the owner's Galaxy S22, including surviving a force-stop (v0.3.0). CI runs 32 core tests, both catalogue gates and an Android debug build on every push. It has not been built for iOS, which needs a Mac, and iOS is now deferred to its own phase (§6). Phase 2's capture session, review stack, search and gallery import are built; the 2a screens passed on the phone, and gallery import and the 15-item exit test are next (the README has the exact verified/unverified split).

## 8. Timeline at a glance

| Phase | Weeks | Cumulative | Milestone you can show someone |
| --- | --- | --- | --- |
| 0 — Recognition spike | 2 | 2 | **Done**: a report proving the idea works, with the cloud model deciding the category |
| 1 — Foundation | 3 | 5 | **Done**: rooms and items that survive a crash |
| 2 — Walk-the-room | 3 | 8 | A 15-item room in 4 minutes, built once |
| 3 — Recognition | 3 | 11 | Forms that fill themselves |
| 4 — Evidence & export | 3 | 14 | A PDF you'd send an insurer |
| 5 — Harden & beta | 3 | 17 | 20 households in Play closed testing |
| 6 — Launch | 2 | **19** | Live on Google Play |
| iOS phase | ~4 | later | On the App Store — when Android shows viability |

Roughly **4.5 months to Google Play**, for one full-time developer; part-time, double it. The iOS phase follows only when Android justifies it. Because the logic and screens are already shared, it is about four weeks of platform work and testing, not a rewrite — that is what keeping the one-codebase structure buys.

**If you only have eight weeks:** stop after Phase 2 and add a bare-bones CSV/PDF export. That ships a genuinely useful manual inventory app — rooms, photos, values, export — to Google Play, and recognition becomes the version 1.1 update that gets you your press. This is a legitimate product, not a compromise, and it gets real users into the review flow that tells you what to build next.

## 9. Risks and what to do about them

| \# | Risk | Likelihood | Impact | Mitigation |
| --- | --- | --- | --- | --- |
| 1 | **Recognised-item accuracy falls short** of the promise in marketing copy | Low–medium (was Medium; Phase 0: 89% with the cloud model) | High | Cloud model decides the category; the label photo; the OCR-vs-cloud cross-check for serials; an always-available "Other" category; marketing copy that says *"pre-fills what it can"* rather than *"knows what everything is"* |
| 2 | **The inventory dies with the phone.** A fire takes the phone, and the app that was meant to prove what you owned is gone | Medium | **Catastrophic** | Onboarding states it plainly: *an inventory that lives only on your phone doesn't survive the fire.* Nudge a backup after the first room is completed; encrypted archive the user can put in Drive; auto-backup once a cloud account exists |
| 3 | **Insurers don't accept app output** as proof on its own | Medium | Medium | Date-stamped original photos, receipts as first-class evidence, serial numbers, and a cover page with the user's own declaration of accuracy. Never claim legal sufficiency in the app |
| 4 | **Storage growth.** 2,000 photos at 3 MB is 6 GB on a mid-range phone | High | Medium | Content-addressed dedupe, 1 MP display derivatives, optional "optimised photo" mode that keeps a 2 MP original, per-room storage indicator |
| 5 | **Cloud AI cost overruns** from one power user | Low | Low | Hard monthly cap per user; measured cost is ≈ \$0.08 per 300-item home; all calls through your proxy |
| 6 | **Capture quality on cheap phones in bad light** — the photos that matter most are taken in dim garages | High | Medium | Test on three devices including a sub-\$200 one, torch toggle, blur gate, and a *"photo not clear enough to read the label"* message instead of a silently wrong OCR result |
| 7 | **Scope creep** — multi-user sync, warranty tracking, maintenance reminders, a document vault | **Very high** | High | §2 is the contract. Nothing ships in v1 that isn't Journey A, B, C or D. Park every idea in §11 |
| 8 | **Privacy exposure** — home interiors, serial numbers, sometimes people in frame. Higher now that every photo can go to the cloud | Medium | High | Cloud recognition explicitly opted in or clearly explained (§12 #2), photos only through your own proxy, no training on user photos, a one-tap delete-everything, a real privacy policy before beta |
| 9 | **Abandonment** — most people start an inventory and never finish it | **High** | **High** | Design for partial completion: every room is independently exportable and independently valuable. Show completion per room, allow resuming a session exactly where it stopped, and celebrate a finished room rather than a finished home |
| 10 | **Cloud provider dependency** — a price change, outage or model retirement breaks categories | Low–medium | Medium | Recognition behind an interface (§6); offline path already handles "no cloud"; replay the golden photo set before switching model or provider |

**The two that actually decide whether this product works** are \#9 and \#2. Recognition gets all the attention, but a half-finished inventory that is safely backed up is useful, and a complete inventory that burns with the house is not. If you only internalise two things from this document, make them those.

## 10. Business model

The awkward truth: home inventory is bought once, in a moment of anxiety, but storing photos costs money every month forever. That mismatch drives the recommendation.

| Tier | What's included | Price |
| --- | --- | --- |
| **Free** | Up to ~50 items, unlimited rooms, on-device text reading, full claim-package export, local backup file | \$0 |
| **Pro (one-time)** | Unlimited items, cloud-assist recognition, priority recognition updates | ~\$20–30 once |
| **Backup (subscription)** | Automatic off-device backup and cross-device restore, ~\$1.50–3/month or bundled into an annual Pro | Recurring, because the cost is recurring |

Three notes on this: **never watermark or cripple the exported claim package** — charging someone for the document that proves their house contents is the kind of move that gets an app one-starred into oblivion; the free tier exporting cleanly is what makes people recommend it. **Don't make backup optional-feeling** — it's the highest-value thing you sell, and it's also the honest thing to sell, since it's the only tier with a real ongoing cost. And **decide this before Phase 5**, because the onboarding and the backup nudge both depend on it.

**Phase 0 note:** cloud recognition now decides the category, and it costs about 8 cents per home. Keeping it out of the free tier would make the free app much worse for almost no saving. Consider including it, capped, in the free tier.

## 11. After v1 — the backlog, roughly in order

1.  **Video walkthrough mode** — one continuous video per room, with stills extracted. Fastest possible way to cover a whole house, and video with a timestamp is strong evidence.
2.  **Barcode and QR scanning** — scan a model number or barcode to pull specs and a price with near-zero error. Thematically perfect: the item tells you what it is.
3.  **Household sharing** — two people inventorying one home, with per-room assignment and conflict-free merge. The most requested feature after v1, and the most expensive: 2–3 weeks plus sync complexity.
4.  **Annual revaluation reminder** — *"Prices have moved. Review 12 high-value items?"* Turns a one-time purchase into a recurring relationship, and is the natural home for a subscription.
5.  **Depreciation view** — show purchase price, current depreciated value (actual cash value) and replacement value side by side. Adjusters think in these three numbers. Not in v1: a computed value needs sourced depreciation tables, and an invented one is exactly what gets challenged. Until then the exports carry the inputs an adjuster uses (price paid, purchase date, age, condition, replacement cost), and any later estimate is marked as an estimate.
6.  **Moving mode** — box labels with QR codes, room-to-room mapping, and a "what's still at the old house" list.
7.  **Adjuster web view** — a read-only link the user can send to an insurer instead of a PDF attachment, with per-item photos at full resolution.
8.  **Import from elsewhere** — CSV or a well-known competitor's export, to remove the switching cost.

## 12. Decisions

### Decided

| Question | Decision |
| --- | --- |
| Kotlin Multiplatform from day one, or Android first? | **One codebase from day one** (§6) |
| Which store first? | **Google Play only; iOS once Android shows viability**, with the code kept iOS-ready (owner, 9 Dec 2026; §6) |
| What's the app called? | **BeforeTheLoss** (8 Dec 2026). The owner checked the app stores and the web: available |
| Who is the first real user? | **The owner**; Phase 0's photos were taken in his home |
| Tier-2 provider | **Claude Haiku 5.5**, through the app's own proxy (Phase 0) |
| Which tier decides the category? | **The cloud model**; on-device ML Kit reads text and keeps capture working offline (Phase 0) |
| New categories | **Audio equipment** and **Musical instrument** (Phase 0; the second at the owner's request) |

### Still open

These change the plan materially. Everything else in this document is filled in with a defensible default you can override.

1.  **Business model** — one-time Pro plus a backup subscription as sketched in §10, or something else? This determines onboarding, and whether cloud recognition is in the free tier.
2.  **Is cloud recognition on or off by default** at onboarding? Off is more private; on is a much better first impression. After Phase 0, "off" means the app reads text but can't name items, so if it is off, onboarding must say what the user gives up.
3.  **Does v1 need two people sharing one household's inventory?** My recommendation is no — it's the single biggest scope increase available.
4.  **Track both purchase price and replacement value,** or only replacement value? I've assumed both; the app is for claims, and adjusters use both.
5.  **Items only, or a document vault too** (deeds, passports, policies, warranties)? Vault is out of v1 scope as written — confirm that's right.
6.  **Personal tool or a store product?** A personal tool can skip the store, the privacy policy ordering, and the monetisation entirely, and ship in half the time.
7.  **Final app identifier** (Android applicationId / iOS bundle id, currently `app.homeinv`). Permanent once uploaded to a store; settle before Phase 5.

## Appendix — sources for the technical claims

- ML Kit on-device vision APIs (image labelling, object detection, text recognition, subject segmentation): [developers.google.com/ml-kit](https://developers.google.com/ml-kit) — free, runs on-device, requires Android API level 21+; models can be bundled in the APK or downloaded via Google Play Services.
- ML Kit image labelling with the default model: [Label images with ML Kit on Android](https://developers.google.com/ml-kit/vision/image-labeling/android) — 400+ labels. Measured in Phase 0 as unsuitable for deciding the category (`docs/phase0-decision.md`).
- ML Kit text recognition (serial plates, receipts): [Recognize text in images with ML Kit on Android](https://developers.google.com/ml-kit/vision/text-recognition/v2/android) — bundled vs. unbundled trade-offs.
- Claude Haiku 5.5 pricing: [platform.claude.com pricing](https://platform.claude.com/docs/en/about-claude/pricing) — \$0.10 per million input tokens and \$0.50 per million output tokens for prompts up to 100K tokens. Per-photo token counts are Phase 0 measurements.
- Vision-model image tokenisation: [Claude vision docs](https://platform.claude.com/docs/en/build-with-claude/vision) (patch-based tokens).

*Figures are current as of December 2026 and are vendor-published list prices; re-check before launch.*

## Appendix B — Category template data spec (v1.0)

Section 4.6 named the 32 categories. This is the actual data behind them: one JSON document, bundled in the app's assets, seeded into the `category_templates` table on first launch, and replaceable over the air without a Play Store release. The machine-readable copy lives at **`spec/category-templates.v1.json`** in the project and is the source of truth; the tables below are its human-readable rendering. Current content version: **2026.12.2** (the two post–Phase 0 categories).

**The one rule that makes this work:** a category is *data*, not a class. Adding "treadmill" or fixing a synonym is a catalogue edit, not a build. Only the *field type system* (`schemaVersion`) ever needs an app update.

### B.1 Envelope

JSON

    {
      "schemaVersion": "1.0.0",
      "contentVersion": "2026.12.2",
      "currency": "USD",
      "valueBandSource": "placeholder-estimate-2026-12",
      "conditionFactors": { "new": 1.15, "good": 1.0, "fair": 0.8, "poor": 0.55 },
      "profileExtends": { "furniture": ["base"], "appliance": ["base"], "electronics": ["base"], "valuable": ["base"] },
      "profiles": { "base": [ … ], "furniture": [ … ], "appliance": [ … ], "electronics": [ … ], "valuable": [ … ] },
      "templates": [ … 32 entries, plus the `other` fallback … ],
      "fallbackKey": "other"
    }

| Field | Meaning |
| --- | --- |
| `schemaVersion` | Shape of the field system. Bumping the **major** requires an app update; minor/patch are forward-compatible |
| `contentVersion` | The catalogue contents. Any bump ships over the air to every installed app |
| `currency` | One currency per catalogue (v1 is single-currency; multi-currency is a schema change) |
| `valueBandSource` | Where the value bands came from. Currently `placeholder-estimate-2026-12`: they are **not** sourced prices, and must not reach a user until B.6's sourcing step is done |
| `conditionFactors` | Multipliers applied to the median value band — see B.6 |
| `profileExtends` | Which profile inherits from which. All four extend `base`, so every template gets `replacement_value`, `condition` and `purchase_price` exactly once |
| `profiles` | Shared field sets that templates inherit, so `brand`/`serial` are defined once, not 32 times |
| `templates` | The 32 categories. Each has `key`, `displayName`, `group`, `labelSynonyms`, `labelPriority`, `asksForLabelPhoto`, `extends`, `hideFields`, `valueBand`, `fields`, optional `notes` |
| `fallbackKey` | The template used when nothing matches. Must always resolve |

`key` is the primary key every item row points at. **It is immutable.** A rename ships as a new key plus `"deprecated": true, "replacedBy": "new_key"`, and the old one keeps rendering saved items for at least two content versions.

`group` is presentation only — which section of the "what is this?" picker it appears in. Which *fields* it gets is decided by `extends` alone. The two are independent on purpose: a category can be filed where people will look for it without inheriting fields that don't apply to it.

### B.2 Field types

| `type` | JSON payload | Stored as | UI control | Used for |
| --- | --- | --- | --- | --- |
| `text` | string | TEXT (≤120 chars) | Single-line input | Brand, model number |
| `longtext` | string | TEXT (≤600) | Multi-line | Description |
| `int` | number | INTEGER | Stepper / numeric keypad | Quantity, drawers, wattage |
| `decimal` | number, `scale` (default 2) | INTEGER × 10^scale | Decimal keypad | Carat weight |
| `money` | number | INTEGER **minor units** + catalogue currency | Currency keypad | Purchase and replacement value |
| `date` | `YYYY-MM-DD` | TEXT (ISO 8601) | Date picker | Purchase and appraisal dates |
| `bool` | true/false | INTEGER 0/1 | Switch | Smart TV, cordless, insured |
| `choice` | string, one of `choices[]` | TEXT (stable slug) | Chips / radio list | Fuel type, mattress size |
| `size` | `{value, unit}` | INTEGER × 10 + unit | Number + unit toggle | Dimensions, capacity, storage |
| `serial` | string | TEXT, uppercased, dashes preserved | Input with OCR fill + camera button | Serial numbers, frame numbers |

`size` units, and only these: `in`, `cm`, `cu_ft`, `l`, `GB`, `ct`, `m`, `W`, `V`, `Hz`. A `size` field declares one canonical unit and stores the value in it; the UI may display the alternate (`in` ↔ `cm`, `cu_ft` ↔ `l`) but the stored value never changes.

Choice slugs are stable identifiers (`french_door`), never display strings — the label comes from a localisation table, so the catalogue needs no translation per language.

### B.3 Field properties

| Property | Default | Meaning |
| --- | --- | --- |
| `key` | required | Stable snake_case identifier, unique within the resolved template |
| `label` | required | Display label |
| `type` | required | One of B.2 |
| `unit` | — | Required for `size`/`int` where a unit applies |
| `required` | `false` | Shows the field as compulsory in review. **Never blocks saving a draft** |
| `prefill` | `none` | `ocr` (tier 1 text recognition, cross-checked with tier 2 for serial and model), `model` (the tier 2 cloud model), `estimate` (computed default + condition factor), `none` |
| `choices` | — | Required for `choice`; ordered as shown |
| `default` | — | Value applied when the user adds nothing |
| `min` / `max` | — | Numeric bounds; out-of-range is a review warning, not a hard error |
| `maxLength` | type default | Character limit |
| `order` | — | Ascending sort within the resolved template. Profiles use 10–199, template-specific fields 200+ |
| `showIf` | — | Conditional visibility, e.g. `stone != none`, `kind == watch` |
| `export` | `false` | Appears in the claim-package PDF |
| `help` | — | One-line hint shown under the field |

`showIf` accepts exactly `<fieldKey> <op> <slug>` where `op` is `==`, `!=` or `in`. It is deliberately not an expression language: a tiny fixed grammar can't be exploited by a remotely-fetched catalogue, and it's trivial to evaluate on device.

**Template-level properties**

Every entry in `templates[]` carries these alongside its `fields`. They control matching, presentation and inheritance — never the stored data.

| Property | Required | Meaning |
| --- | --- | --- |
| `key` | yes | Immutable identifier; items reference it. Renaming means a new key plus `deprecated` + `replacedBy` |
| `displayName` | yes | Label in the picker and on the review card |
| `group` | yes | Presentation section only — `furniture`, `appliance`, `electronics`, `valuable`, `other`. No effect on which fields resolve |
| `labelSynonyms` | yes | Lower-case strings matched against free text after normalisation: label OCR, search, the manual picker. (Since Phase 0 they are no longer matched against ML Kit image labels to decide the category.) Empty only for the fallback |
| `labelPriority` | yes | `0`–`100`. Highest wins when two templates claim the same label; `0` means never matched automatically |
| `asksForLabelPhoto` | yes | Whether Journey A inserts a second, close-up label shot for this category. True only where something is genuinely readable |
| `labelPhotoPrompt` | when `asksForLabelPhoto` is true | The exact sentence shown above the viewfinder for that second shot — *"The sticker on the back panel"*, *"The law tag on the end of the mattress"*. Keep it physical and specific: it is the difference between a readable serial and a photo of a shadow. Required and checked by the validator whenever `asksForLabelPhoto` is true |
| `extends` | yes | Profile names to inherit, in order (B.4) |
| `hideFields` | no | Profile field keys dropped after resolution. Subtractive only and applied last, so it cannot resurrect a hidden field. An entry naming a field no profile provides is flagged by the validator as a probable typo |
| `valueBand` | yes | `{low, median, high}` in the catalogue currency — **placeholder estimates, see B.6** |
| `fields` | yes | Template-specific fields; a field sharing a `key` with a profile field overrides it |
| `notes` | no | Author-facing guidance for the next person editing the catalogue: why the template exists, what evidence to ask for, which choice covers which real-world case (the mattress law tag, why power tools don't inherit `installation`). **Never shown to the user, never exported**, and ignored by resolution — documentation that travels with the data instead of living in a wiki |
| `deprecated`, `replacedBy` | no | Retire a template without orphaning items that point at it |

### B.4 Shared profiles

The bulk of every form is inherited. Profiles are chained through `profileExtends` — `furniture`, `appliance`, `electronics` and `valuable` each extend `base` — so `replacement_value`, `condition` and `purchase_price` reach every form exactly once instead of being redefined 32 times. A template resolves as: its profile chain depth-first, then `extends` in order, then its own `fields`, then `hideFields` removes what it doesn't want. Later wins on a duplicate key. Every resolved template therefore contains `replacement_value`, which the exports and room totals depend on.

JSON

    "base": [
      {"key":"description","label":"Description","type":"longtext","order":10,"prefill":"model","maxLength":600},
      {"key":"purchase_date","label":"Purchase date","type":"date","order":20,"prefill":"ocr"},
      {"key":"purchase_price","label":"Purchase price","type":"money","order":30,"prefill":"ocr"},
      {"key":"replacement_value","label":"Replacement value","type":"money","order":40,"required":true,"prefill":"estimate","export":true},
      {"key":"condition","label":"Condition","type":"choice","choices":["new","good","fair","poor"],"default":"good","order":50,"prefill":"model"},
      {"key":"quantity","label":"Quantity","type":"int","default":1,"min":1,"order":60}
    ],
    "furniture": [
      {"key":"brand","label":"Brand","type":"text","order":100,"prefill":"model","export":true},
      {"key":"material","label":"Material","type":"choice","choices":["wood","metal","leather","fabric","glass","composite","wicker","other"],"order":110,"prefill":"model"},
      {"key":"colour","label":"Colour","type":"text","order":120,"prefill":"model"},
      {"key":"width","label":"Width","type":"size","unit":"in","order":130},
      {"key":"length","label":"Length","type":"size","unit":"in","order":140},
      {"key":"height","label":"Height","type":"size","unit":"in","order":150}
    ],
    "appliance": [
      {"key":"brand","label":"Brand","type":"text","order":100,"required":true,"prefill":"model","export":true},
      {"key":"model_number","label":"Model number","type":"text","order":110,"prefill":"ocr","export":true},
      {"key":"serial_number","label":"Serial number","type":"serial","order":120,"prefill":"ocr","export":true},
      {"key":"colour","label":"Finish / colour","type":"text","order":130,"prefill":"model"},
      {"key":"power_watts","label":"Power rating","type":"int","unit":"W","order":140,"prefill":"model"},
      {"key":"installation","label":"Installation","type":"choice","choices":["freestanding","built_in","hardwired"],"default":"freestanding","order":150},
      {"key":"came_with_home","label":"Came with the home","type":"bool","default":false,"order":160,"help":"Excluded from claim totals if checked"}
    ],
    "electronics": [
      {"key":"brand","label":"Brand","type":"text","order":100,"required":true,"prefill":"model","export":true},
      {"key":"model_number","label":"Model number","type":"text","order":110,"prefill":"ocr","export":true},
      {"key":"serial_number","label":"Serial number","type":"serial","order":120,"prefill":"ocr","export":true},
      {"key":"colour","label":"Colour","type":"text","order":130,"prefill":"model"},
      {"key":"accessories","label":"Included accessories","type":"text","order":300,"help":"Remotes, cables, cases, chargers"}
    ],
    "valuable": [
      {"key":"brand","label":"Maker / brand","type":"text","order":100,"prefill":"model","export":true},
      {"key":"appraised_value","label":"Appraised value","type":"money","order":170,"export":true},
      {"key":"appraisal_date","label":"Appraisal date","type":"date","order":180},
      {"key":"certificate_ref","label":"Certificate / appraisal reference","type":"text","order":190,"prefill":"ocr","export":true},
      {"key":"insured","label":"Separately insured","type":"bool","default":false,"order":200}
    ]

### B.5 The 32 templates

Notation in the **own fields** column: `key:type(unit)` followed by `req` (required), `d…` (default), `ocr`/`model`/`est` (prefill source), `choice(a/b/c)` (allowed values), `[if …]` (showIf), `exp` (appears in the PDF). Fields without a prefill token don't get filled automatically.

Value bands are `low / median / high` in USD, replacement rather than depreciated. **They are placeholders, not researched prices** — order-of-magnitude numbers that exist so the estimator, the tests and the review UI can work end to end. No source, survey or date supports any individual figure, and none of them belongs in front of a user until B.6's sourcing step is done.

#### Furniture — `extends: ["furniture"]`

| Key | Display | Label synonyms | Label photo | Band (USD) | Own fields |
| --- | --- | --- | --- | --- | --- |
| `sofa` | Sofa | couch, sofa, settee, loveseat, sectional | – | 300 / 900 / 3,000 | `seats:int d3` · `sleeper:bool dfalse` · `modular:bool dfalse` |
| `armchair` | Armchair | armchair, recliner, easy chair, lounge chair, chair | – | 150 / 450 / 1,600 | `seats:int d1` · `recliner:bool dfalse` |
| `mattress` | Mattress | mattress, box spring, bed | **yes** | 250 / 800 / 3,000 | `mattress_size:choice(twin/twin_xl/full/queen/king/cal_king) req` · `mattress_type:choice(innerspring/memory_foam/hybrid/latex)` · `thickness:size(in)` · `law_tag_number:text ocr exp` |
| `bed_frame` | Bed frame | bed frame, bedstead, headboard, bunk bed, bed | – | 200 / 600 / 2,500 | `bed_size:choice(twin/full/queen/king/cal_king) req` · `headboard_included:bool dtrue` |
| `dresser` | Dresser | dresser, chest of drawers, sideboard, vanity, drawers | – | 150 / 450 / 1,500 | `drawers:int` · `dresser_type:choice(dresser/chest/sideboard/vanity)` |
| `dining_table` | Table | dining table, kitchen table, table, coffee table, console table | – | 200 / 700 / 3,000 | `table_type:choice(dining/coffee/console/side) d dining req` · `seating_capacity:int` · `extendable:bool dfalse` |
| `dining_chair` | Chair | dining chair, chair, stool, bench | – | 40 / 120 / 400 | `chair_type:choice(dining/stool/bench) d dining` · `upholstered:bool dfalse` |
| `desk` | Desk | desk, computer desk, writing desk, workstation | – | 100 / 350 / 1,500 | `desk_type:choice(computer/writing/standing/corner)` · `has_hutch:bool dfalse` |
| `bookshelf` | Bookshelf | bookshelf, bookcase, shelving, shelf unit, cabinet | – | 60 / 220 / 900 | `shelves:int` · `shelf_type:choice(bookcase/cabinet/cube_unit/wall_mounted)` |
| `rug` | Rug | rug, carpet, area rug, mat, floor covering | – | 80 / 350 / 2,500 | `rug_size:choice(2x3/3x5/5x8/8x10/9x12/runner/custom)` · `pile_material:choice(wool/synthetic/cotton/jute/silk)` · `handmade:bool dfalse` |

#### Appliances — `extends: ["appliance"]` (power tools excepted, see below)

| Key | Display | Label synonyms | Label photo | Band (USD) | Own fields |
| --- | --- | --- | --- | --- | --- |
| `refrigerator` | Refrigerator | refrigerator, fridge, freezer, icebox | **yes** | 700 / 1,800 / 6,000 | `fridge_type:choice(top_freezer/bottom_freezer/side_by_side/french_door/upright_freezer/chest_freezer) req` · `capacity:size(cu_ft)` · `water_dispenser:bool dfalse` |
| `oven_range` | Oven / range | oven, stove, range, cooker, cooktop, hob | **yes** | 500 / 1,200 / 5,000 | `fuel:choice(gas/electric/induction/dual_fuel) req` · `burners:int` · `oven_capacity:size(cu_ft)` |
| `microwave` | Microwave | microwave, microwave oven | **yes** | 70 / 200 / 700 | `microwave_type:choice(countertop/over_range/built_in)` · `wattage:int(W)` |
| `dishwasher` | Dishwasher | dishwasher, dish washer | **yes** | 500 / 900 / 2,200 | `dishwasher_type:choice(built_in/portable/drawer)` · `place_settings:int` |
| `washer` | Washing machine | washing machine, washer, laundry machine | **yes** | 500 / 950 / 2,500 | `washer_type:choice(front_load/top_load/stacked)` · `capacity:size(cu_ft)` |
| `dryer` | Dryer | dryer, clothes dryer, tumble dryer | **yes** | 450 / 900 / 2,200 | `dryer_type:choice(electric/gas/heat_pump)` · `capacity:size(cu_ft)` |
| `coffee_machine` | Coffee machine | coffee maker, coffee machine, espresso machine, pod machine | **yes** | 60 / 300 / 2,000 | `coffee_type:choice(drip/espresso/pod/single_serve/grinder)` |
| `vacuum` | Vacuum | vacuum cleaner, vacuum, hoover, robot vacuum | **yes** | 80 / 300 / 900 | `vacuum_type:choice(upright/canister/stick/robot/handheld)` · `cordless:bool dfalse` · hides `installation` |

#### Electronics and tools — `extends: ["electronics"]`

| Key | Display | Label synonyms | Label photo | Band (USD) | Own fields |
| --- | --- | --- | --- | --- | --- |
| `tv` | Television | television, tv, flat screen, smart tv, oled, led tv, display device | **yes** | 180 / 500 / 1,800 | `screen_size:size(in) req model` · `display_type:choice(oled/qled/led/lcd/plasma) model` · `resolution:choice(720p/1080p/4k/8k) model` · `refresh_rate:int(Hz)` · `smart_tv:bool dtrue` · `mount_included:bool dfalse` |
| `laptop` | Laptop | laptop, notebook computer, macbook, computer | **yes** | 400 / 1,000 / 3,000 | `screen_size:size(in)` · `storage:size(GB)` · `ram:size(GB)` · `processor:text model` · `gpu:text` |
| `desktop_pc` | Desktop PC | desktop computer, personal computer, tower, computer, pc | **yes** | 500 / 1,200 / 3,500 | `form_factor:choice(desktop/mini/tower/all_in_one)` · `storage:size(GB)` · `ram:size(GB)` · `gpu:text` |
| `monitor` | Monitor | monitor, computer monitor, display, screen | **yes** | 120 / 300 / 1,200 | `screen_size:size(in) req` · `resolution:choice(1080p/1440p/4k) model` · `panel:choice(ips/va/tn/oled)` · `refresh_rate:int(Hz)` |
| `tablet` | Tablet | tablet, tablet computer, ipad, e-reader | **yes** | 200 / 500 / 1,400 | `screen_size:size(in)` · `storage:size(GB)` · `cellular:bool dfalse` · `stylus_included:bool dfalse` |
| `phone` | Phone | smartphone, mobile phone, cell phone, telephone | **yes** | 250 / 800 / 1,500 | `storage:size(GB)` · `imei:text ocr exp` · `carrier:text` |
| `camera` | Camera | camera, digital camera, dslr, mirrorless camera, camcorder | **yes** | 300 / 1,200 / 5,000 | `camera_type:choice(dslr/mirrorless/point_and_shoot/action/camcorder)` · `lens_included:text` · `shutter_count:int` · `extends electronics + valuable` |
| `games_console` | Games console | game console, video game console, playstation, xbox, nintendo switch | **yes** | 200 / 450 / 700 | `console_generation:text model` · `storage:size(GB)` · `controllers:int d1` |
| `printer` | Printer | printer, inkjet printer, laser printer, scanner | **yes** | 80 / 250 / 900 | `printer_type:choice(inkjet/laser/all_in_one/photo)` · `colour_capable:bool dtrue` |
| `power_tool` | Power tool | drill, power drill, saw, sander, grinder, power tool | **yes** | 80 / 250 / 800 | `tool_type:choice(drill/saw/sander/grinder/multi_tool/other) req` · `voltage:int(V)` · `battery_included:bool dtrue` · `case_included:bool dtrue` · hides `accessories` · `extends electronics` |
| `audio_equipment` | Audio equipment | speaker, loudspeaker, bookshelf speaker, smart speaker, soundbar, sound bar, subwoofer, receiver, av receiver, stereo, stereo amplifier, turntable, record player, headphones | **yes** | 50 / 300 / 2,000 | `audio_type:choice(speaker/soundbar/subwoofer/receiver/amplifier/turntable/headphones/other) req model` · `wireless:bool dfalse` · `power_watts:int(W)` · `pieces:int d1` — *added after Phase 0* |

#### Valuables — `extends: ["valuable"]`

| Key | Display | Label synonyms | Label photo | Band (USD) | Own fields |
| --- | --- | --- | --- | --- | --- |
| `musical_instrument` | Musical instrument | piano, digital piano, upright piano, grand piano, electronic keyboard, synthesizer, guitar, acoustic guitar, electric guitar, bass guitar, ukulele, violin, cello, drum, drum kit, drum set, saxophone, trumpet, flute, amplifier, guitar amplifier, bass amplifier | **yes** | 100 / 700 / 5,000 | `instrument_type:choice(piano/digital_piano/keyboard/guitar/bass_guitar/amplifier/drums/strings/woodwind/brass/other) req model` · `model_number:text ocr exp` · `serial_number:serial ocr exp` · `case_included:bool dfalse` — *added after Phase 0 at the owner's request* |
| `bicycle` | Bicycle | bicycle, bike, mountain bike, road bike, e-bike | **yes** | 200 / 700 / 5,000 | `bike_type:choice(road/mountain/hybrid/e_bike/kids/cruiser)` · `frame_size:size(in)` · `frame_number:serial ocr exp` · `lock_included:bool dfalse` |
| `jewellery` | Jewellery and watches | jewellery, jewelry, ring, necklace, bracelet, earrings, watch, wristwatch | – | 100 / 800 / 8,000 | `kind:choice(ring/necklace/bracelet/earrings/watch/brooch) req` · `metal:choice(gold/white_gold/rose_gold/platinum/silver/steel/other)` · `stone:choice(none/diamond/sapphire/ruby/emerald/other)` · `carat_weight:decimal(ct,d2) [if stone != none]` · `watch_movement:choice(quartz/automatic/manual) [if kind == watch]` · `watch_water_resistance:int(m) [if kind == watch]` |

#### Fallback — `extends: ["base"]`

| Key | Display | Label synonyms | Label photo | Band (USD) | Own fields |
| --- | --- | --- | --- | --- | --- |
| `other` | Something else | *(never matched by label; user-chosen)* | – | 0 / 50 / 500 | `category_hint:text` — free text the user types to describe the thing |

So the bundled file holds **33 entries**: the 32 categories plus `other`, which must always resolve and must never be a dead end. Deliberate refinements to the original list: **jewellery and watches share one template** with `showIf` conditionals rather than two near-identical ones; **`table` covers coffee and console tables** through a `table_type` choice, since a user photographing a coffee table should never have to guess which category you invented for it; and, after Phase 0, **instrument amplifiers belong to `musical_instrument`** while home stereo gear belongs to `audio_equipment`. `musical_instrument` deliberately does not claim ML Kit's "Musical instrument" label, which in Phase 0 fired on speakers, laptops and furniture.

### B.6 Replacement-value defaults

Auto (Plain text)

    default = clamp(round(valueBand.median × conditionFactors[condition]), valueBand.low, valueBand.high)

Rules that keep this defensible:

- The result is always written with `source: "estimate"`, and the UI labels it *Suggested — edit or confirm*. It is never presented as an appraisal.
- A user-entered value always wins and flips `source` to `user`; re-estimation never overwrites a user value.
- Items with `came_with_home: true` are excluded from claim totals by default (they're usually the landlord's or the fixtures' problem) but still listed.
- **The bands in this document and in `spec/category-templates.v1.json` are placeholders, not sourced prices.** They were written as scaffolding — so the estimator, the tests and the review screen could be built — and no retailer, survey or date stands behind any individual number. Before a suggested value is ever shown to a real user, each band needs a figure someone can defend: a cited retail source with the date it was checked, or the user's own entry. The catalogue records the status in `valueBandSource` so it is visible in the data and not just in this prose; change that string when real sourcing lands.
- Once sourced, bands are reviewed **in the catalogue, quarterly** — that's what `contentVersion` is for. A new phone launch changes a band, not a build.

### B.7 Label matching and collisions

Since Phase 0 the cloud model returns a category key directly, so label matching is no longer how a photo gets its category. It is still how free text becomes a category: OCR words from a plate, the search box, and the manual picker's type-ahead.

Normalisation → exact synonym match → fuzzy match (edit distance ≤ 2 on labels of 6+ characters) → the winner is the highest `labelPriority`; ties fall through to the cloud model, and a genuinely ambiguous result asks the user rather than guessing.

| Ambiguous label | Claimed by | Resolution |
| --- | --- | --- |
| `display device`, `screen` | `tv` (90), `monitor` (85) | `tv` wins; if the OCR finds a computer-brand string, ask "TV or computer monitor?" |
| `computer` | `laptop` (90), `desktop_pc` (85) | `laptop`; screen size in the photo breaks the tie |
| `chair` | `armchair` (70), `dining_chair` (60) | `armchair` |
| `bed` | `bed_frame` (70), `mattress` (65) | `bed_frame`; mattress asks about the law tag anyway |
| `table` | `dining_table` (75) | Only claimant — `table_type` disambiguates inside the form |
| `amplifier` | `musical_instrument` (75) | Only claimant; home stereo amplifiers are claimed as `stereo amplifier` by `audio_equipment` |

Every photo that ends up in `other` gets logged to `unknown_labels` with the photo's thumbnail and whatever the cloud model called it. That list is the catalogue's growth queue: when "treadmill" appears 40 times, it becomes the next template in a content update. Phase 0 is how `audio_equipment` got in.

### B.8 Shipping it without an app release

1.  **Bundle.** `spec/category-templates.v1.json` ships in `assets/` and is seeded into `category_templates` on first launch. The app is fully functional offline and offline on day one — the network is never required to render a form.
2.  **Fetch.** `GET /catalog?v=<contentVersion>` through the same proxy the recognition calls already use. Compare `contentVersion`; ignore anything not newer.
3.  **Gate.** If `schemaVersion`'s major doesn't match the app's, keep the bundled catalogue and ignore the payload. Never half-apply a catalogue.
4.  **Validate.** Every field type, unit, choice list and `showIf` target is checked on device before install. Failed validation → keep the current catalogue, log, and report to your crash/telemetry sink.
5.  **Install atomically**, keep exactly one previous version for rollback, and never mutate saved items: field values live in `items.attributes_json`, so a template edit cannot corrupt an existing inventory.
6.  **Preserve the unknown.** On load, field keys the current template doesn't define are shown under *Other details* and are exported. A catalogue regression must never silently delete a user's serial number.
7.  **Budget.** Keep the file under 60 KB minified — trivial to bundle, trivial to fetch on a bad connection. (It is about 31 KB formatted at 2026.12.2.)

The cloud model's prompt lists the catalogue's keys and display names, so a new category reaches recognition in the same content update — no app release and no proxy change.

### B.9 Rules for whoever edits the catalogue next

1.  `key` is immutable; renaming is a new key plus `deprecated` + `replacedBy`.
2.  Every resolved template must contain `replacement_value` — exports, room totals and the claim package all depend on it.
3.  Adding a **field** is a content update. Adding a **type** or a `showIf` operator is a schema update, and needs an app release.
4.  Never repurpose an existing key for a different meaning; items already hold the old meaning.
5.  Deprecate a template for two content versions before removing it, and keep rendering its saved items meanwhile.
6.  `export: true` decides what reaches the claim PDF. Free text is only exported when explicitly flagged.
7.  Changing a synonym, a choice slug or a value band is safe and instant. Changing a type (say `text` → `choice`) needs a migration path, since stored values won't match the new choices — prefer a new key.

### B.10 Checking a catalogue change

The validator lives at **`spec/validate_catalog.py`** — standard library only, so it runs anywhere Python 3 does:

Shell

    python3 spec/validate_catalog.py spec/category-templates.v1.json
    python3 spec/validate_catalog.py --strict   # warnings also fail

It exits non-zero on anything that would break the app at load time or corrupt data later:

- unknown profile names in `extends`/`profileExtends`, and inheritance cycles
- `hideFields` entries that no profile provides (a silent no-op, usually a typo)
- unknown field types, `size` without a valid unit, `decimal` without a `scale`, unknown units
- `choice` fields with no list, duplicate choice slugs, or a `default` outside its choices
- `showIf` clauses that are malformed, point at a missing field, or compare to a value that isn't one of the target's choices
- duplicate template keys, duplicate field keys within a resolved template, duplicate `order` values
- value bands that aren't numeric, negative, or ordered `low ≤ median ≤ high`
- any template that resolves without `replacement_value`, `condition` or `quantity`
- `asksForLabelPhoto` with no `labelPhotoPrompt`, or with nothing that resolves `prefill: "ocr"`
- a synonym claimed by two templates at the same priority, which can never resolve

Warnings (a synonym claimed at *different* priorities, a prompt on a template that doesn't ask for a label photo) print but don't fail, because they're decisions rather than bugs — `--strict` is there for CI when you want them enforced.

It also prints a header line on every run whenever `valueBandSource` still says `placeholder`, so a placeholder band cannot quietly become a shipped price. Run it before every catalogue commit; the file is small enough that a failure is always a typo, never a mystery.
