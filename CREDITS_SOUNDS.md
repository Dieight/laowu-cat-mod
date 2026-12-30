# Sound Credits & Open Licensing (`laowu` v1.2.3)

All **62 bundled sound assets** in `src/main/resources/assets/laowu/sounds/` are **44.1 kHz mono OGG Vorbis** files (non-silent, normalized to `-1.5 dBFS`, smooth 15ms fades), and remain 100% overridable via standard Minecraft resource packs (e.g., `assets/laowu/sounds/item/elder_whisper_1.ogg`).

## 1. Upstream Sources & Provenance Notes

1. **Wikimedia Commons Public Domain / CC0 1.0 Recordings** (individual verified authors & file pages):
   - **`Heismark`** (Wikimedia Commons, Public Domain self-work):
     - [`File:Meow of a pleading cat.oga`](https://commons.wikimedia.org/wiki/File:Meow_of_a_pleading_cat.oga)
     - [`File:GettingOutImpatient.ogg`](https://commons.wikimedia.org/wiki/File:GettingOutImpatient.ogg)
   - **`Mattes`** (Wikimedia Commons, Public Domain):
     - [`File:Gurren einer Katze.ogg`](https://commons.wikimedia.org/wiki/File:Gurren_einer_Katze.ogg)
   - **`Mysid`** (Wikimedia Commons, Public Domain):
     - [`File:Purring cat.oga`](https://commons.wikimedia.org/wiki/File:Purring_cat.oga)
   - **`Adam Cuerden`** (Wikimedia Commons, Public Domain):
     - [`File:Whiskers' purr.ogg`](https://commons.wikimedia.org/wiki/File:Whiskers%27_purr.ogg)
   - **`Zabuhailo`** (Wikimedia Commons, CC0 1.0 Universal):
     - [`File:Cat hissing - Zabuhailo.wav`](https://commons.wikimedia.org/wiki/File:Cat_hissing_-_Zabuhailo.wav)
2. **Open-Source Community Mod Repository (Repo-Declared CC0 1.0 Universal)**:
   - Repository: [`FunctionHookTJU/old_wu_java-template-26.2`](https://github.com/FunctionHookTJU/old_wu_java-template-26.2)
   - Pinned Commit: **`347c5947ce299470d8ff72d1732c569f050741a2`** (`master`, `2026-12-15`)
   - Declared License: `LICENSE` (`CC0 1.0 Universal`); upstream README separately attributes third-party MIT file `dog_launch.ogg` (which is **NOT** included in `laowu`).
   - **Provenance Boundary Note**: While `FunctionHookTJU/old_wu_java-template-26.2@347c5947` publishes its `ha_*`, `laowu_*`, and `recovery_*` vocal clips under a repo-wide `CC0 1.0 Universal` license, the upstream repository does not individually list the original Bilibili/social-media video creator for each meme clip. Users requiring independently chain-of-title-audited commercial licensing can replace any clip via standard Minecraft resource pack override without code changes.
3. **Original Procedural Foley (`laowu` Mod, MIT / CC0 1.0)**:
   - Synthesized in-repo paw swipes (`cat_swipe_{1,2}.ogg`), cloth backpack rustle (`cat_pack_rustle.ogg`), lunge thump layer for `cat_pounce_{1,2}.ogg`, and double-paw ground-slam sub-bass/slap foley layer for `cat_earth_slam_{1..3}.ogg`.

## 2. Exact 1-to-1 Output-to-Source Mapping (All 62 OGG Files)

| # | In-Mod Output Path (`assets/laowu/sounds/...`) | Exact Upstream Source Path / Slice | Upstream Author / Origin | Declared License |
| --- | --- | --- | --- | --- |
| 1 | `entity/laowu/cat_hiss_1.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_4.ogg` (`0.00–2.40s`, pure hiss) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 2 | `entity/laowu/cat_hiss_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_6.ogg` (`0.00–2.40s`, pure hiss) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 3 | `entity/laowu/cat_hiss_3.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_7.ogg` (`0.00–2.40s`, pure hiss) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 4 | `entity/laowu/cat_hiss_4.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_8.ogg` (`0.00–1.50s`, pure hiss) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 5 | `entity/laowu/cat_hiss_5.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_1.ogg` (`1.30–2.35s`, hiss tail only) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 6 | `entity/laowu/cat_hiss_6.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_3.ogg` (`1.65–2.65s`, hiss tail only) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 7 | `entity/laowu/cat_growl_1.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_1_2.ogg` (`0.00–2.60s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 8 | `entity/laowu/cat_growl_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_1_4.ogg` (`0.00–2.60s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 9 | `entity/laowu/cat_growl_3.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_1_5.ogg` (`0.00–3.00s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 10 | `entity/laowu/cat_growl_4.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_3_5.ogg` (`0.00–2.90s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 11 | `item/elder_whisper_1.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_1.ogg` (`0.00–3.30s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 12 | `item/elder_whisper_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_2.ogg` (`0.00–2.60s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 13 | `item/elder_whisper_3.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_3.ogg` (`0.00–3.30s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 14 | `item/elder_whisper_4.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_5.ogg` (`0.00–3.30s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 15 | `item/elder_whisper_5.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_7.ogg` (`0.00–3.30s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 16 | `item/elder_whisper_6.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_8.ogg` (`0.00–3.30s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 17 | `item/elder_whisper_7.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_9.ogg` (`0.00–3.30s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 18 | `item/elder_whisper_8.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_1_1.ogg` (`0.00–2.90s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 19 | `item/elder_whisper_9.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_1_3.ogg` (`0.00–3.50s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 20 | `item/elder_whisper_10.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_3_1.ogg` (`0.00–3.50s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 21 | `entity/laowu/cat_duel_yowl_1.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_1_1.ogg` (`0.00–3.20s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 22 | `entity/laowu/cat_duel_yowl_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_1_2.ogg` (`0.00–3.20s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 23 | `entity/laowu/cat_duel_yowl_3.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_1_3.ogg` (`0.00–3.80s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 24 | `entity/laowu/cat_duel_yowl_4.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_1_4.ogg` (`0.00–3.15s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 25 | `entity/laowu/cat_duel_yowl_5.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_1_5.ogg` (`0.00–4.30s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 26 | `entity/laowu/cat_duel_yowl_6.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_3_1.ogg` (`0.00–4.20s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 27 | `entity/laowu/cat_duel_yowl_7.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_3_2.ogg` (`0.00–4.00s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 28 | `entity/laowu/cat_duel_yowl_8.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_3_4.ogg` (`0.00–4.30s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 29 | `entity/laowu/cat_duel_yowl_9.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_3_5.ogg` (`0.00–4.20s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 30 | `entity/laowu/cat_chew_1.ogg` | `src/main/resources/assets/old_wu_java/sounds/recovery_1.ogg` (`0.00–3.60s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 31 | `entity/laowu/cat_chew_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/recovery_2.ogg` (`2.80–7.20s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 32 | `entity/laowu/cat_aggrieved_1.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_2.ogg` (`0.00–2.50s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 33 | `entity/laowu/cat_aggrieved_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_4.ogg` (`0.00–2.60s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 34 | `entity/laowu/cat_aggrieved_3.ogg` | `File:Meow of a pleading cat.oga` (`0.00–2.20s`) | **Heismark** (Wikimedia Commons) | Public Domain |
| 35 | `entity/laowu/cat_confused_1.ogg` | `File:Gurren einer Katze.ogg` (trill segment) | **Mattes** (Wikimedia Commons) | Public Domain |
| 36 | `entity/laowu/cat_confused_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_6.ogg` (`0.00–2.30s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 37 | `entity/laowu/cat_confused_3.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_3.ogg` (`0.00–1.50s`, pitch `1.18×`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 38 | `entity/laowu/cat_cute_1.ogg` | `File:GettingOutImpatient.ogg` (`0.00–1.40s`, pitch `1.12×`) | **Heismark** (Wikimedia Commons) | Public Domain |
| 39 | `entity/laowu/cat_cute_2.ogg` | `File:GettingOutImpatient.ogg` (`2.00–3.60s`, pitch `1.22×`) | **Heismark** (Wikimedia Commons) | Public Domain |
| 40 | `entity/laowu/cat_cute_3.ogg` | `File:Gurren einer Katze.ogg` (via `cat_confused_1.ogg`, pitch `1.28×`) | **Mattes** (Wikimedia Commons) | Public Domain |
| 41 | `entity/laowu/cat_return_purr.ogg` | `File:Purring cat.oga` | **Mysid** (Wikimedia Commons) | Public Domain |
| 42 | `entity/laowu/cat_rest_purr_1.ogg` | `File:Purring cat.oga` (looped soft segment) | **Mysid** (Wikimedia Commons) | Public Domain |
| 43 | `entity/laowu/cat_rest_purr_2.ogg` | `File:Whiskers' purr.ogg` | **Adam Cuerden** (Wikimedia Commons) | Public Domain |
| 44 | `entity/laowu/cat_pounce_1.ogg` | `File:Cat hissing - Zabuhailo.wav` + original lunge thump | **Zabuhailo** + Laowu Mod | CC0 1.0 / MIT |
| 45 | `entity/laowu/cat_pounce_2.ogg` | `File:Cat hissing - Zabuhailo.wav` + original lunge thump | **Zabuhailo** + Laowu Mod | CC0 1.0 / MIT |
| 46 | `entity/laowu/cat_swipe_1.ogg` | Original procedural paw-swipe foley | Laowu Cat Mod | MIT / CC0 1.0 |
| 47 | `entity/laowu/cat_swipe_2.ogg` | Original procedural paw-swipe foley | Laowu Cat Mod | MIT / CC0 1.0 |
| 48 | `entity/laowu/cat_pack_rustle.ogg` | Original procedural cloth-pack rustle foley | Laowu Cat Mod | MIT / CC0 1.0 |
| 49 | `item/elder_whisper_11.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_phone_3_1.ogg` (`0.00–4.10s`, pitch `1.02×`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 50 | `item/elder_whisper_12.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_phone_1_3.ogg` (`0.00–4.10s`, pitch `1.03×`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 51 | `item/elder_whisper_13.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_phone_1_1.ogg` (`0.00–3.35s`, pitch `1.02×`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 52 | `item/elder_whisper_14.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_phone_2_5.ogg` (`0.00–3.10s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 53 | `entity/laowu/cat_confused_4.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_phone_2_1.ogg` (`0.00–2.20s`, pitch `1.04×`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 54 | `entity/laowu/cat_duel_yowl_10.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_phone_3_1.ogg` (`0.00–4.30s`, pitch `0.97×`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 55 | `entity/laowu/cat_duel_yowl_11.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_phone_1_3.ogg` (`0.00–4.20s`, pitch `0.97×`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 56 | `entity/laowu/cat_duel_yowl_12.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_3_3.ogg` (`0.00–2.80s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 57 | `entity/laowu/cat_duel_yowl_13.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_3_3.ogg` (`2.80–5.65s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 58 | `entity/laowu/cat_duel_yowl_14.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_3_3.ogg` (`5.65–8.85s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 59 | `entity/laowu/cat_duel_yowl_15.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_3_3.ogg` (`8.85–12.10s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 60 | `entity/laowu/cat_earth_slam_1.ogg` | Original earth-pound foley + `laowu_phone_1_1.ogg` (`3.40–4.75s` burst hiss) | Laowu Mod + `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | MIT / CC0 1.0 |
| 61 | `entity/laowu/cat_earth_slam_2.ogg` | Original earth-pound foley + `ha_4.ogg` (`0.05–0.95s` burst hiss) | Laowu Mod + `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | MIT / CC0 1.0 |
| 62 | `entity/laowu/cat_earth_slam_3.ogg` | Original earth-pound foley + `ha_6.ogg` (`0.05–0.95s` burst hiss) | Laowu Mod + `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | MIT / CC0 1.0 |
