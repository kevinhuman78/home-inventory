# Phase 0 recognition spike

A throwaway Android app for the Phase 0 test in ROADMAP §7: does recognition work well enough to build the product around it? It is not part of BeforeTheLoss. Delete this module once Phase 0's written decision exists.

## What it does, per item

1. **Take photo** opens the phone's own camera app.
2. ML Kit runs on the phone: image labels and text recognition (bundled models, works offline).
3. The labels go through the **real** catalogue and `LabelMatcher` from `core`, giving the category the product would choose from tier 1 alone.
4. If the cloud switch is on and a key is entered, the same photo, resized to about 1 MP, is sent to the Claude Messages API, which picks a category from the catalogue keys and reads brand, model and serial if they're legible.
5. You pick what the item **really** is (and type the true serial for label photos).
6. **Save result** appends a row to `phase0.csv` and updates the running scores.

**Share log (CSV)** sends the file anywhere (email, Drive). The photos are kept next to it in `Android/data/app.homeinv.spike/files/phase0/`.

## Exit criteria it measures (ROADMAP §7)

| Criterion | Shown as |
|---|---|
| ≥ 80% of 50 items in the right category | "On-device right", plus "Cloud right" and "Either right" for the tier-2 comparison |
| OCR reads the serial plate on ≥ 90% of well-lit label photos | "Serial plates: on-device read x/y" (only rows where you typed a true serial) |
| Cost per 100 items | "Cloud tokens per item", input and output; multiply by the model's price |

## Running it

- **From Android Studio:** pick the `spike` run configuration and your phone, then Run.
- **From CI:** every push builds `phase0-spike-apk` (about 50 MB, mostly the bundled ML Kit models) as a downloadable artifact on the run's page; install it on the phone.

It installs as **BeforeTheLoss Phase 0** (`app.homeinv.spike`), alongside the real app.

## The API key

You type an Anthropic API key into the app. It is saved in the app's private storage on that phone, excluded from backups, and never in the repository or the APK. That is acceptable for a one-person test on your own phone and is **not** how the product works: in the real app the key stays on a server (ROADMAP §6). The model defaults to `claude-haiku-5-5` and can be changed on screen.

## Tips for a fair test

- Shoot the way a real user would: one item per photo, normal room light, no staging.
- Cover the spread: furniture, kitchen appliances, electronics, a few small valuables, and some things no category fits (they should come back as no match or "Something else").
- For appliances and electronics, take a second photo of the rating plate or sticker and type the true serial, to test the OCR target.
