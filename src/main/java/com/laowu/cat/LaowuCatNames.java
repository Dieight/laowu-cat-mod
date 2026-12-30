package com.laowu.cat;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.animal.feline.Cat;
import org.jetbrains.annotations.Nullable;

/**
 * Coat-aware default naming for Laowu cats so multiple unnamed cats are immediately distinguishable
 * across chat messages, Cat Nests, Expedition Diaries, and Unified Dispatch Boards, while always
 * honoring any player-applied Name Tag custom name in real time.
 */
public final class LaowuCatNames {
	public static final String COAT_KEY_PREFIX = "laowu.coat_name.";
	public static final String DEFAULT_KEY = "laowu.default_cat_name";

	private LaowuCatNames() {
	}

	/** Maps a vanilla CatVariant path (e.g. {@code "red"}, {@code "calico"}) to its coat-name translation key. */
	public static String coatKeyForVariantPath(@Nullable String variantPath) {
		if (variantPath == null || variantPath.isBlank()) {
			return DEFAULT_KEY;
		}
		return switch (variantPath) {
			case "red", "tabby", "calico", "black", "all_black", "white",
				"siamese", "british_shorthair", "persian", "ragdoll", "jellie" -> COAT_KEY_PREFIX + variantPath;
			default -> DEFAULT_KEY;
		};
	}

	public static String coatKeyForCat(Cat cat) {
		String path = cat.getVariant().unwrapKey()
			.map(key -> key.identifier().getPath())
			.orElse("");
		return coatKeyForVariantPath(path);
	}

	/** Returns the cat's custom Name Tag component if present, otherwise a coat-specific translatable default name. */
	public static Component displayComponent(Cat cat) {
		if (cat.hasCustomName()) {
			Component custom = cat.getCustomName();
			if (custom != null) {
				return custom;
			}
		}
		return Component.translatable(coatKeyForCat(cat));
	}

	/**
	 * Returns the canonical string persisted in Cat Nest / Dispatch Board sync entries:
	 * literal custom name when renamed with a Name Tag, or {@code laowu.coat_name.<variant>} key when unnamed
	 * so every client renders the coat name in its own language.
	 */
	public static String storedName(Cat cat) {
		if (cat.hasCustomName()) {
			Component custom = cat.getCustomName();
			if (custom != null && !custom.getString().isBlank()) {
				return custom.getString();
			}
		}
		return coatKeyForCat(cat);
	}

	/** Converts a stored name string (custom literal or coat translation key) back into a renderable Component. */
	public static Component renderComponent(@Nullable String stored) {
		if (stored == null || stored.isBlank()) {
			return Component.translatable(DEFAULT_KEY);
		}
		if (stored.startsWith(COAT_KEY_PREFIX) || DEFAULT_KEY.equals(stored)) {
			return Component.translatable(stored);
		}
		return Component.literal(stored);
	}

	/** Resolves a stored name string (custom literal or coat translation key) to localized display text. */
	public static String resolveDisplayString(@Nullable String stored) {
		return renderComponent(stored).getString();
	}
}
