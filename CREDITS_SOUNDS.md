# Sound Credits & Open Licensing (`laowu` v1.2.0)

All **39 bundled sound assets** in `src/main/resources/assets/laowu/sounds/` are **44.1 kHz mono OGG Vorbis** files (non-silent, normalized to `-1.5 dBFS`), and remain 100% overridable via standard Minecraft resource packs (e.g., `assets/laowu/sounds/item/elder_whisper_1.ogg`).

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
   - Synthesized in-repo paw swipes (`cat_swipe_{1,2}.ogg`), cloth backpack rustle (`cat_pack_rustle.ogg`), and lunge thump layer for `cat_pounce_{1,2}.ogg`.

## 2. Exact 1-to-1 Output-to-Source Mapping (All 39 OGG Files)

| # | In-Mod Output Path (`assets/laowu/sounds/...`) | Exact Upstream Source Path / Slice | Upstream Author / Origin | Declared License |
| --- | --- | --- | --- | --- |
| 1 | `entity/laowu/cat_hiss_1.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_1.ogg` (`0.0–2.8s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 2 | `entity/laowu/cat_hiss_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_3.ogg` (`0.0–2.8s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 3 | `entity/laowu/cat_hiss_3.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_4.ogg` (`0.0–2.8s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 4 | `entity/laowu/cat_hiss_4.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_5.ogg` (`0.0–2.8s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 5 | `entity/laowu/cat_hiss_5.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_6.ogg` (`0.0–2.8s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 6 | `entity/laowu/cat_hiss_6.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_7.ogg` (`0.0–2.8s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 7 | `entity/laowu/cat_growl_1.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_2.ogg` (`0.0–2.2s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 8 | `entity/laowu/cat_growl_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_5.ogg` (`0.0–2.0s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 9 | `entity/laowu/cat_growl_3.ogg` | `src/main/resources/assets/old_wu_java/sounds/ha_8.ogg` (`0.0–1.5s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 10 | `item/elder_whisper_1.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_1.ogg` (`0.0–3.3s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 11 | `item/elder_whisper_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_3.ogg` (`0.0–3.3s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 12 | `item/elder_whisper_3.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_5.ogg` (`0.0–3.3s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 13 | `item/elder_whisper_4.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_7.ogg` (`0.0–3.3s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 14 | `item/elder_whisper_5.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_8.ogg` (`0.0–3.3s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 15 | `item/elder_whisper_6.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_9.ogg` (`0.0–3.3s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 16 | `entity/laowu/cat_duel_yowl_1.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_1_1.ogg` (`0.0–3.6s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 17 | `entity/laowu/cat_duel_yowl_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_1_3.ogg` (`0.0–3.6s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 18 | `entity/laowu/cat_duel_yowl_3.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_3_1.ogg` (`0.0–4.2s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 19 | `entity/laowu/cat_duel_yowl_4.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_3_2.ogg` (`0.0–4.0s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 20 | `entity/laowu/cat_duel_yowl_5.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_3_4.ogg` (`0.0–4.3s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 21 | `entity/laowu/cat_chew_1.ogg` | `src/main/resources/assets/old_wu_java/sounds/recovery_1.ogg` (`0.0–3.6s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 22 | `entity/laowu/cat_chew_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/recovery_2.ogg` (`2.8–7.2s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 23 | `entity/laowu/cat_aggrieved_1.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_2.ogg` (`0.0–2.5s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 24 | `entity/laowu/cat_aggrieved_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_4.ogg` (`0.0–2.6s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 25 | `entity/laowu/cat_aggrieved_3.ogg` | `File:Meow of a pleading cat.oga` (`0.0–2.2s`) | **Heismark** (Wikimedia Commons) | Public Domain |
| 26 | `entity/laowu/cat_confused_1.ogg` | `File:Gurren einer Katze.ogg` (trill segment) | **Mattes** (Wikimedia Commons) | Public Domain |
| 27 | `entity/laowu/cat_confused_2.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_6.ogg` (`0.0–2.3s`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 28 | `entity/laowu/cat_confused_3.ogg` | `src/main/resources/assets/old_wu_java/sounds/laowu_2_3.ogg` (`0.0–1.5s`, pitch `1.18×`) | `FunctionHookTJU/old_wu_java-template-26.2@347c5947` | CC0 1.0 (repo) |
| 29 | `entity/laowu/cat_cute_1.ogg` | `File:GettingOutImpatient.ogg` (`0.0–1.4s`, pitch `1.12×`) | **Heismark** (Wikimedia Commons) | Public Domain |
| 30 | `entity/laowu/cat_cute_2.ogg` | `File:GettingOutImpatient.ogg` (`2.0–3.6s`, pitch `1.22×`) | **Heismark** (Wikimedia Commons) | Public Domain |
| 31 | `entity/laowu/cat_cute_3.ogg` | `File:Gurren einer Katze.ogg` (via `cat_confused_1.ogg`, pitch `1.28×`) | **Mattes** (Wikimedia Commons) | Public Domain |
| 32 | `entity/laowu/cat_return_purr.ogg` | `File:Purring cat.oga` | **Mysid** (Wikimedia Commons) | Public Domain |
| 33 | `entity/laowu/cat_rest_purr_1.ogg` | `File:Purring cat.oga` (looped soft segment) | **Mysid** (Wikimedia Commons) | Public Domain |
| 34 | `entity/laowu/cat_rest_purr_2.ogg` | `File:Whiskers' purr.ogg` | **Adam Cuerden** (Wikimedia Commons) | Public Domain |
| 35 | `entity/laowu/cat_pounce_1.ogg` | `File:Cat hissing - Zabuhailo.wav` + original lunge thump | **Zabuhailo** + Laowu Mod | CC0 1.0 / MIT |
| 36 | `entity/laowu/cat_pounce_2.ogg` | `File:Cat hissing - Zabuhailo.wav` + original lunge thump | **Zabuhailo** + Laowu Mod | CC0 1.0 / MIT |
| 37 | `entity/laowu/cat_swipe_1.ogg` | Original procedural paw-swipe foley | Laowu Cat Mod | MIT / CC0 1.0 |
| 38 | `entity/laowu/cat_swipe_2.ogg` | Original procedural paw-swipe foley | Laowu Cat Mod | MIT / CC0 1.0 |
| 39 | `entity/laowu/cat_pack_rustle.ogg` | Original procedural cloth-pack rustle foley | Laowu Cat Mod | MIT / CC0 1.0 |
