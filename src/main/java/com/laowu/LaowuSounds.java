package com.laowu;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class LaowuSounds {
	public static final SoundEvent CAT_HISS = register("entity.laowu.hiss");
	public static final SoundEvent CAT_GROWL = register("entity.laowu.growl");
	public static final SoundEvent CAT_SWIPE = register("entity.laowu.swipe");
	public static final SoundEvent CAT_POUNCE = register("entity.laowu.pounce");
	public static final SoundEvent CAT_PACK_RUSTLE = register("entity.laowu.pack_rustle");
	public static final SoundEvent CAT_RETURN_PURR = register("entity.laowu.return_purr");

	// v1.1.0: Elder Whisper ("老吴~"), confused chirp, duel yowl, chew-gum smacks, cozy nest rest purr
	public static final SoundEvent ELDER_WHISPER = register("item.laowu.elder_whisper");
	public static final SoundEvent CAT_CONFUSED = register("entity.laowu.confused");
	public static final SoundEvent CAT_CHEW = register("entity.laowu.chew");
	public static final SoundEvent CAT_DUEL_YOWL = register("entity.laowu.duel_yowl");
	public static final SoundEvent CAT_REST_PURR = register("entity.laowu.rest_purr");

	// v1.2.0: aggrieved whine ("委屈巴巴") & cute chirp/kitten trill ("可爱撒娇")
	public static final SoundEvent CAT_AGGRIEVED = register("entity.laowu.aggrieved");
	public static final SoundEvent CAT_CUTE = register("entity.laowu.cute");

	// v1.2.3: signature "老吴撼地掌" double-paw earth slam impact + fiery hiss
	public static final SoundEvent CAT_EARTH_SLAM = register("entity.laowu.earth_slam");

	private LaowuSounds() {
	}

	private static SoundEvent register(String path) {
		Identifier id = Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, path);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	public static void init() {
		// Trigger class loading to register sound events.
	}
}
