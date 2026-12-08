# Phase 0 decision: recognition (BeforeTheLoss)

**Test:** 50 items photographed by the owner in his own home, 8 Dec 2026, 12:32–13:01, Galaxy S22, spike app v0.0.2. One photo per item; the owner chose the true category for each. Source data: `phase0.csv` (owner's Google Drive).
**Status:** recommendation, awaiting the owner's sign-off on the three decisions at the end.

## Results against the exit criteria (ROADMAP §7)

| Criterion | Target | Result | Verdict |
|---|---|---|---|
| Right category, on-device (ML Kit labels + our synonym table) | ≥ 80% | **17 / 50 (34%)**, counting "no match" as right when the item really was "Something else" | **Fails, badly** |
| Right category, cloud (Claude Haiku 5.5) | — | **42 / 47 answered (89%)**; 42 / 50 (84%) counting 3 failed calls | **Passes** |
| Right by either | — | 44 / 50 (88%) | — |
| Serial plate read by on-device OCR | ≥ 90% | **Not measured**: no label photos were logged | **Open** |
| Cost per 100 items | stated | **≈ $0.025** (1,796 input + 143 output tokens per item at $0.10 / $0.50 per million) | Negligible |

The 3 failed cloud calls were a spike bug, not the model: the reply limit (300 tokens) cut the JSON off. The other "reply had no text" case is likely the same cause.

## What the data says

**ML Kit's general labels can't name household items.** On this set it never returned a label such as refrigerator, washer, dishwasher or oven. Instead it returned room-level words ("Room", "Wall", "Tile") and the furniture *around* the item ("Chair", "Desk", "Drawer"). Speakers and electronics often came back as "Musical instrument" or even "Jeans". It got 0 of 5 refrigerators and 0 of the 11 kitchen and laundry appliances.

**Worse, it is confidently wrong.** In 19 of 50 photos it produced a real category that was wrong: a fridge as a phone, a desk as an armchair, a microwave as a TV. A "tier 1 first, cloud only when unsure" policy, which ROADMAP §4.2 assumes, scores **30 / 50 (60%)** on this data. That is worse than the cloud alone, because tier 1 rarely *says* it is unsure.

**The cloud model is good and cheap.** Its "high" confidence answers were right 32 of 35 times. The misses were a dresser called "other", a desk called a dresser, a front-load dryer called a washer (an expected pair), and two refrigerators called an oven and a vacuum with high confidence. The two refrigerator misses are the ones to look at in the photos. It also read a brand on 20 items and model numbers on 3 (Peavey Basic 40, Ryobi P523, Onkyo TX-NR545). At Haiku 5.5's list price a 300-item home costs about **$0.08** in total. ROADMAP §4.4 budgeted about five times that per image ($1.30 per 1,000 images; measured ≈ $0.25), so cost no longer argues for keeping the cloud to a minority of items.

**On-device text reading is still useful.** OCR picked up brand words from the item itself (INSIGNIA, SAMSUNG, MAYTAG). It is worth keeping for brand, model and serial numbers, just not for the category.

**Speed:** on-device recognition took a median of 0.7 s; the cloud took a median of 1.7 s (90% under 2.3 s, two outliers at 7 s and 20 s). Both are fine, because recognition runs after the shutter, not in front of it.

**The catalogue has a gap.** 11 of 50 items (22%) fitted no category. Four of them were **audio equipment**: an amplifier, Klipsch and Sonos speakers, and an Onkyo receiver. The rest were one-offs (a cooler, a fire pit). The most frequent real categories in this home were dresser (6), refrigerator (5) and TV (3), then sofa, armchair, bed frame, desktop PC and power tool (2 each).

## Recommendation: three decisions for the owner

1. **Tier-2 provider: Claude Haiku 5.5.** It meets the bar on its own. (Gemini was not tested; there is no need unless price or terms change.)
2. **Turn the two tiers around:** the cloud model decides the category; on-device ML Kit is used for text (brand, model, serial) and offline capture. With no connection, the photo is saved and the category is filled in when the phone is back online, or the user picks it from a quick list. This touches open decision #2 (cloud assist on or off by default): if it is off, automatic categories will be poor, so onboarding should explain the trade-off plainly. Photos still go only through the app's own server, never with a key in the app.
3. **Add an "Audio equipment" category** (speakers, soundbars, receivers, amplifiers, turntables) to the catalogue, with a label photo and serial number like the other electronics.

## Before Phase 0 is closed

- Reply limit raised from 300 to 1,024 tokens in spike v0.0.3, so failed calls don't count against the model in the serial test.
- **Run the serial-plate test:** about 10 label or sticker photos of appliances and electronics, with the true serial typed in. This is the one exit criterion not measured yet.
- Look at the two refrigerator photos the cloud got wrong, to tell whether it was the photo (a close-up, or the inside) or the model.
- Then delete `spike/` (and its debug key), as planned.
