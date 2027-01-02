package com.laowu;

import com.laowu.cat.LaowuTemperament;
import com.laowu.config.LaowuConfig;
import com.laowu.expedition.ExpeditionDataManager;
import com.laowu.expedition.ExpeditionDiaryBuilder;
import com.laowu.expedition.ExpeditionLootGenerator;
import com.laowu.expedition.ExpeditionTerrain;
import com.laowu.expedition.FoodBonusRegistry;
import com.laowu.expedition.FoodEffect;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LaowuConfigTest {

	@BeforeAll
	static void bootstrapRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@AfterEach
	void restoreCleanState() {
		LaowuConfig.setActiveForTest(LaowuConfig.Values.DEFAULTS);
		ExpeditionDataManager.resetToBundledDefaults();
	}

	@Test
	void configPersistsClampsAndHotUpdatesCleanly(@TempDir Path tmpDir) throws Exception {
		Path cfgFile = tmpDir.resolve("laowu.json");
		LaowuConfig.Values initial = LaowuConfig.loadFromPath(cfgFile);
		assertEquals(LaowuConfig.Values.DEFAULTS, initial);
		assertTrue(Files.isRegularFile(cfgFile));

		// Extreme out-of-range values must clamp cleanly on setOption & persist to disk
		assertTrue(LaowuConfig.setOption("hissCooldownMultiplier", "0.01").isEmpty());
		assertEquals(0.25F, LaowuConfig.get().hissCooldownMultiplier(), 0.0001F);

		assertTrue(LaowuConfig.setOption("expeditionDurationMultiplier", "99.0").isEmpty());
		assertEquals(4.0F, LaowuConfig.get().expeditionDurationMultiplier(), 0.0001F);

		assertTrue(LaowuConfig.setOption("enableBystanderReactions", "false").isEmpty());
		assertFalse(LaowuConfig.get().enableBystanderReactions());

		// Reloading from disk recovers clamped persisted values identically
		LaowuConfig.Values reloaded = LaowuConfig.loadFromPath(cfgFile);
		assertEquals(0.25F, reloaded.hissCooldownMultiplier(), 0.0001F);
		assertEquals(4.0F, reloaded.expeditionDurationMultiplier(), 0.0001F);
		assertFalse(reloaded.enableBystanderReactions());

		// Live scaling impacts LaowuTemperament & FoodEffect immediately
		int cdFast = LaowuTemperament.hissCooldownTicks(50);
		LaowuConfig.setActiveForTest(LaowuConfig.Values.DEFAULTS);
		int cdDefault = LaowuTemperament.hissCooldownTicks(50);
		assertTrue(cdFast < cdDefault, "0.25x hissCooldownMultiplier must shorten hiss cooldown");

		// Unknown key or invalid boolean reports helpful error message
		Optional<String> badKey = LaowuConfig.setOption("nonExistentKey", "1.0");
		assertTrue(badKey.isPresent() && badKey.get().contains("hissCooldownMultiplier"));
		assertTrue(LaowuConfig.setOption("enablePettingSoothe", "maybe").isPresent());

		// Malformed JSON safely recovers to defaults without crashing
		Files.writeString(cfgFile, "{ broken json !!!", StandardCharsets.UTF_8);
		assertEquals(LaowuConfig.Values.DEFAULTS, LaowuConfig.loadFromPath(cfgFile));
	}

	@Test
	void datapackFoodBonusesOverrideExactItemsAndLoadDefaultConventionTags() {
		ExpeditionDataManager.resetToBundledDefaults();
		// Bundled default_tags.json loads >= 6 Fabric convention food tag rules
		assertTrue(ExpeditionDataManager.current().foodTagOverrides().size() >= 6,
			"Expected >= 6 bundled tag food bonus rules");

		// Built-in laowu:catnip_treat resolves cleanly as deeply soothing expedition ration
		FoodEffect catnip = FoodBonusRegistry.lookupById("laowu:catnip_treat");
		assertNotNull(catnip);
		assertEquals(-10, catnip.laowuDelta());
		assertEquals(1, catnip.bonusRolls());

		// Datapack exact override takes precedence over built-in/generic bread & skips malformed entries cleanly
		String customFoodJson = """
			{
			  "entries": [
			    {
			      "item": "minecraft:bread",
			      "duration_multiplier": 0.65,
			      "bonus_rolls": 2,
			      "rare_chance_bonus": 0.33,
			      "laowu_delta": -7,
			      "favored_terrain": "nether",
			      "favored_extra_rare_bonus": 0.15,
			      "flavor_key": "laowu.food.golden",
			      "provoke_food": true
			    },
			    {
			      "item": "INVALID ITEM ID !!!",
			      "duration_multiplier": 0.5
			    }
			  ]
			}
			""";
		Identifier overrideId = Identifier.fromNamespaceAndPath("custom_food_pack", "laowu_expeditions/food_bonuses/custom.json");
		Resource fakeRes = new Resource(null, () -> new ByteArrayInputStream(customFoodJson.getBytes(StandardCharsets.UTF_8)));
		ResourceManager mockRm = new ResourceManager() {
			@Override
			public Set<String> getNamespaces() {
				return Set.of("custom_food_pack");
			}

			@Override
			public List<Resource> getResourceStack(Identifier id) {
				return overrideId.equals(id) ? List.of(fakeRes) : List.of();
			}

			@Override
			public Map<Identifier, Resource> listResources(String path, Selector filter) {
				return ("laowu_expeditions".equals(path) && filter.isIncluded(overrideId))
					? Map.of(overrideId, fakeRes)
					: Map.of();
			}

			@Override
			public Map<Identifier, List<Resource>> listResourceStacks(String path, Selector filter) {
				return ("laowu_expeditions".equals(path) && filter.isIncluded(overrideId))
					? Map.of(overrideId, List.of(fakeRes))
					: Map.of();
			}

			@Override
			public Stream<PackResources> listPacks() {
				return Stream.empty();
			}

			@Override
			public Optional<Resource> getResource(Identifier id) {
				return overrideId.equals(id) ? Optional.of(fakeRes) : Optional.empty();
			}
		};

		ExpeditionDataManager.reloadFromResourceManager(mockRm);
		FoodEffect bread = FoodBonusRegistry.lookupById("minecraft:bread");
		assertNotNull(bread);
		assertEquals(0.65F, bread.durationMultiplier(), 0.0001F);
		assertEquals(2, bread.bonusRolls());
		assertEquals(0.33F, bread.rareChanceBonus(), 0.0001F);
		assertEquals(ExpeditionTerrain.NETHER, bread.favoredTerrain());
		assertTrue(bread.provokeFood());
	}

	@Test
	void diaryBuilderCreatesTranslatableComponentsWithDuelRecordAndI18nEvents() {
		List<Component> pages = ExpeditionDiaryBuilder.buildPages(
			"laowu.coat_name.red",
			68,
			ExpeditionTerrain.LOWLAND,
			"Catnip Fish Treat",
			List.of("laowu.diary.event.food_catnip", "laowu.diary.event.mid_xm|laowu.terrain.lowland", "laowu.diary.event.ct_curio"),
			List.of(Component.literal("• Emerald ×2")),
			true,
			3,
			1,
			"laowu.coat_name.calico"
		);
		assertEquals(2, pages.size());
		Component p1 = pages.get(0);
		Component p2 = pages.get(1);

		// Both pages must be composed of TranslatableContents nodes so every client renders in its own locale!
		assertTrue(containsTranslationKey(p1, "laowu.diary.page1.header"));
		assertTrue(containsTranslationKey(p1, "laowu.diary.page1.record_rival"));
		assertTrue(containsTranslationKey(p1, "laowu.diary.event.food_catnip"));
		assertTrue(containsTranslationKey(p1, "laowu.diary.event.mid_xm"));
		assertTrue(containsTranslationKey(p2, "laowu.diary.page2.header"));
		assertTrue(containsTranslationKey(p2, "laowu.diary.page2.ct_curio"));

		// Event renderer handles plain keys, piped arg keys, and legacy literal strings cleanly
		Component piped = ExpeditionDiaryBuilder.renderEventComponent("laowu.diary.event.gentle_xm|laowu.terrain.highland");
		assertTrue(piped.getContents() instanceof TranslatableContents tc && "laowu.diary.event.gentle_xm".equals(tc.getKey()));
		assertEquals("Custom raw note", ExpeditionDiaryBuilder.renderEventComponent("Custom raw note").getString());
	}

	private static boolean containsTranslationKey(Component comp, String targetKey) {
		if (comp.getContents() instanceof TranslatableContents tc) {
			if (targetKey.equals(tc.getKey())) {
				return true;
			}
			for (Object arg : tc.getArgs()) {
				if (arg instanceof Component ac && containsTranslationKey(ac, targetKey)) {
					return true;
				}
			}
		}
		for (Component sib : comp.getSiblings()) {
			if (containsTranslationKey(sib, targetKey)) {
				return true;
			}
		}
		return false;
	}
}
