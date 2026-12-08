# Phase 0 decision: recognition (BeforeTheLoss)

**Test:** 50 items photographed by the owner in his own home, 8 Dec 2026, 12:32–13:01, Galaxy S22, spike app v0.0.2. One photo per item; the owner chose the true category for each. Source data: `phase0.csv` (owner's Google Drive).
**Serial-plate follow-up:** 5 sticker/rating-plate photos with the true serial typed in, 8 Dec 2026, 13:12–13:17, spike v0.0.3.
**Status:** **decided** — the owner approved all three recommendations on 8 Dec 2026 and added a fourth (a Musical instrument category).

## Results against the exit criteria (ROADMAP §7)

| Criterion | Target | Result | Verdict |
|---|---|---|---|
| Right category, on-device (ML Kit labels + our synonym table) | ≥ 80% | **17 / 50 (34%)**, counting "no match" as right when the item really was "Something else" | **Fails, badly** |
| Right category, cloud (Claude Haiku 5.5) | — | **42 / 47 answered (89%)**; 42 / 50 (84%) counting 3 failed calls | **Passes** |
| Right by either | — | 44 / 50 (88%) | — |
| Serial plate read by on-device OCR | ≥ 90% | **4 / 5** exact (80%); Claude also 4 / 5. Both misread the laptop, and disagreed with each other | **Too few photos to call; promising** |
| Cost per 100 items | stated | **≈ $0.025** (1,796 input + 143 output tokens per item at $0.10 / $0.50 per million) | Negligible |

The 3 failed cloud calls were a spike bug, not the model: the reply limit (300 tokens) cut the JSON off. The other "reply had no text" case is likely the same cause.

## What the data says

**ML Kit's general labels can't name household items.** On this set it never returned a label such as refrigerator, washer, dishwasher or oven. Instead it returned room-level words ("Room", "Wall", "Tile") and the furniture *around* the item ("Chair", "Desk", "Drawer"). Speakers and electronics often came back as "Musical instrument" or even "Jeans". It got 0 of 5 refrigerators and 0 of the 11 kitchen and laundry appliances.

**Worse, it is confidently wrong.** In 19 of 50 photos it produced a real category that was wrong: a fridge as a phone, a desk as an armchair, a microwave as a TV. A "tier 1 first, cloud only when unsure" policy, which ROADMAP §4.2 assumes, scores **30 / 50 (60%)** on this data. That is worse than the cloud alone, because tier 1 rarely *says* it is unsure.

**The cloud model is good and cheap.** Its "high" confidence answers were right 32 of 35 times. The misses were a dresser called "other", a desk called a dresser, a front-load dryer called a washer (an expected pair), and two refrigerators called an oven and a vacuum with high confidence. The two refrigerator misses are the ones to look at in the photos. It also read a brand on 20 items and model numbers on 3 (Peavey Basic 40, Ryobi P523, Onkyo TX-NR545). At Haiku 5.5's list price a 300-item home costs about **$0.08** in total. ROADMAP §4.4 budgeted about five times that per image ($1.30 per 1,000 images; measured ≈ $0.25), so cost no longer argues for keeping the cloud to a minority of items.

**On-device text reading is still useful.** OCR picked up brand words from the item itself (INSIGNIA, SAMSUNG, MAYTAG). It is worth keeping for brand, model and serial numbers, just not for the category.

**Speed:** on-device recognition took a median of 0.7 s; the cloud took a median of 1.7 s (90% under 2.3 s, two outliers at 7 s and 20 s). Both are fine, because recognition runs after the shutter, not in front of it.

**The catalogue has a gap.** 11 of 50 items (22%) fitted no category. Four of them were **audio equipment**: an amplifier, Klipsch and Sonos speakers, and an Onkyo receiver. The rest were one-offs (a cooler, a fire pit). The most frequent real categories in this home were dresser (6), refrigerator (5) and TV (3), then sofa, armchair, bed frame, desktop PC and power tool (2 each).

## Serial plates (follow-up, 5 photos)

| Item | Typed by owner | On-device OCR read | Claude read |
|---|---|---|---|
| Whirlpool refrigerator | UX2406452 | ✓ | ✓ (+ model WZF34X20DW01) |
| Maytag refrigerator | 50361969JG | ✓ | ✓ (+ model ASD2625KEW) |
| Samsung TV | 06LD3CFJ900371V | ✓ | ✓ (+ model UN40MU6300F) |
| VEVOR air conditioner | 260530765650033 | ✓ | ✓ (+ model OL-BA015E-9.5HD) |
| Acer laptop | UN431SIP23412011FE0700 (owner re-checked the sticker; first typed with a Z) | ✗ UN43**7**SIP23412011FE0700 | ✗ UN43**151P**23412011FE0700 |

On the laptop, OCR read a 1 as a 7, and Claude turned "1SI" into "151": the classic serial-plate confusions. Even the owner's first typed value had a Z for a 2. Where OCR and Claude **agreed** (4 times), they were right every time; where they **disagreed** (once), both were wrong. That suggests a simple product rule: **when the on-device reading and the cloud reading agree, pre-fill the serial; when they disagree, show both and ask the user to check the sticker.** That is the "never present a guess as fact" rule from ROADMAP §4.3, applied.

From the sticker photo alone, Claude also got the **category** right 5 of 5 times (both refrigerators included), and ML Kit 0 of 5. The roadmap's "now photograph the sticker" step helps the category as well as the serial. Replies ran up to 395 tokens, which confirms the old 300-token limit was the cause of the earlier failures.

Five photos are too few to prove a 90% rate. They are enough to show OCR is the right tool for serials, and Phase 3 should keep measuring it on real use.

## Decisions (approved by the owner, 8 Dec 2026)

1. **Tier-2 provider: Claude Haiku 5.5.** It meets the bar on its own. (Gemini was not tested; there is no need unless price or terms change.)
2. **Turn the two tiers around:** the cloud model decides the category; on-device ML Kit is used for text (brand, model, serial) and offline capture. With no connection, the photo is saved and the category is filled in when the phone is back online, or the user picks it from a quick list. This touches open decision #2 (cloud assist on or off by default): if it is off, automatic categories will be poor, so onboarding should explain the trade-off plainly. Photos still go only through the app's own server, never with a key in the app.
3. **Add an "Audio equipment" category** (speakers, soundbars, receivers, turntables) to the catalogue, with a label photo and serial number like the other electronics.
4. **Added by the owner: a "Musical instrument" category.** The test included a piano, a guitar and an instrument amplifier. Instrument amplifiers go here; home stereo gear goes under Audio equipment.

Both new categories are in the catalogue as content version 2026.12.2 (`audio_equipment`, `musical_instrument`; 32 categories plus the fallback). The validator passes. Their value bands are placeholders, like the rest. `musical_instrument` deliberately does not claim ML Kit's "Musical instrument" label, which in this test fired on speakers, laptops and furniture.

## Closing Phase 0

- ~~Reply limit~~: raised to 1,024 tokens in v0.0.3; no failures in the follow-up.
- ~~Serial-plate test~~: done with 5 photos (above); laptop serial confirmed by the owner.
- Two refrigerator photos the cloud got wrong: **not reviewed**. Android hides the app's photo folder on the owner's phone. Worth watching for in Phase 3.
- ~~Delete `spike/`~~: removed 8 Dec 2026 with its debug key; it stays in git history.

**Phase 0 is closed.**
