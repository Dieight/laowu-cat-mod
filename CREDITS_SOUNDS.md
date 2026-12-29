# Sound Credits & Open Licensing (`laowu` v1.1.0)

All bundled sound assets in `src/main/resources/assets/laowu/sounds/` are **44.1 kHz mono OGG Vorbis** files derived either from verified **CC0 1.0 / Public Domain** real feline recordings on Wikimedia Commons or from original in-repo procedural foley synthesis, and remain 100% overridable via standard Minecraft resource packs.

| In-Mod Sound Path | Source Recording / Method | Author / Origin | License |
| --- | --- | --- | --- |
| `entity/laowu/cat_hiss_{1,2,3}.ogg` | [`File:Cat hissing - Zabuhailo.wav`](https://commons.wikimedia.org/wiki/File:Cat_hissing_-_Zabuhailo.wav) (trimmed & normalized bursts) | Zabuhailo (Wikimedia Commons) | **CC0 1.0 Universal** |
| `entity/laowu/cat_growl_{1,2}.ogg`<br>`entity/laowu/cat_duel_yowl_{1,2,3}.ogg`<br>`item/elder_whisper_{1,2,3}.ogg` | [`File:Meow of a Siamese cat - freemaster2.wav`](https://commons.wikimedia.org/wiki/File:Meow_of_a_Siamese_cat_-_freemaster2.wav) (pitch-contoured & echo-processed into deep growls, standoff yowls, and resonant "老吴~" summon calls) | freemaster2 (Wikimedia Commons) | **CC0 1.0 Universal** |
| `entity/laowu/cat_confused_{1,2}.ogg` | [`File:Gurren einer Katze.ogg`](https://commons.wikimedia.org/wiki/File:Gurren_einer_Katze.ogg) (sliced real feline chirp/trill peaks) | Mattes (Wikimedia Commons) | **Public Domain** |
| `entity/laowu/cat_return_purr.ogg`<br>`entity/laowu/cat_rest_purr_{1,2}.ogg` | [`File:Purring cat.oga`](https://commons.wikimedia.org/wiki/File:Purring_cat.oga) & [`File:Whiskers' purr.ogg`](https://commons.wikimedia.org/wiki/File:Whiskers%27_purr.ogg) | Mysid & Adam Cuerden (Wikimedia Commons) | **Public Domain** |
| `entity/laowu/cat_pounce_{1,2}.ogg` | Real CC0 hiss burst (`Zabuhailo.wav`) layered with synthesized lunge thump | Mixed CC0 + Laowu Mod | **CC0 1.0 / MIT** |
| `entity/laowu/cat_swipe_{1,2}.ogg`<br>`entity/laowu/cat_chew_{1,2}.ogg`<br>`entity/laowu/cat_pack_rustle.ogg` | Original procedural foley synthesis (paw whoosh, rhythmic jaw chomps, cloth pack rustle) | Laowu Cat Mod | **MIT / CC0** |

## Customizing with Your Own "老吴" Clips via Resource Pack
Drop replacement 44.1 kHz mono `.ogg` files into any resource pack matching:
- `assets/laowu/sounds/item/elder_whisper_1.ogg` (`_2.ogg`, `_3.ogg`)
- `assets/laowu/sounds/entity/laowu/cat_hiss_1.ogg` (`_2.ogg`, `_3.ogg`)
- `assets/laowu/sounds/entity/laowu/cat_duel_yowl_1.ogg` (`_2.ogg`, `_3.ogg`)
