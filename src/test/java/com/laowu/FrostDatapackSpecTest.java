package com.laowu;

import com.laowu.expedition.ConvertTableCompat;
import com.laowu.expedition.ExpeditionDataManager;
import com.laowu.expedition.ExpeditionTerrain;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrostDatapackSpecTest {

	@BeforeAll
	static void bootstrapRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@AfterEach
	void restoreDefaults() {
		ExpeditionDataManager.resetToBundledDefaults();
	}

	@Test
	void bundledFrostJsonMatchesAll57BiomesAndSlateFamiliesFromC0bd756c() {
		ExpeditionDataManager.resetToBundledDefaults();
		ExpeditionDataManager.FrostConfig frost = ConvertTableCompat.config();

		assertEquals(25, frost.biomesFor(ExpeditionTerrain.LOWLAND).size());
		assertEquals(10, frost.biomesFor(ExpeditionTerrain.HIGHLAND).size());
		assertEquals(17, frost.biomesFor(ExpeditionTerrain.WATERSIDE).size());
		assertEquals(5, frost.biomesFor(ExpeditionTerrain.CAVERN).size());
		assertEquals(0, frost.biomesFor(ExpeditionTerrain.NETHER).size());
		assertEquals(0, frost.biomesFor(ExpeditionTerrain.THE_END).size());

		// Previously missing biome/catalyst/slate families now present and exact
		assertTrue(ConvertTableCompat.catalystsFor(ExpeditionTerrain.LOWLAND).contains("minecraft:cactus"));
		assertTrue(ConvertTableCompat.catalystsFor(ExpeditionTerrain.HIGHLAND).contains("minecraft:fern"));
		assertTrue(ConvertTableCompat.catalystsFor(ExpeditionTerrain.WATERSIDE).contains("minecraft:andesite"));
		assertTrue(ConvertTableCompat.catalystsFor(ExpeditionTerrain.CAVERN).contains("minecraft:water_bucket"));

		assertEquals(Set.of(
			"convert_table:boughbound_reverie",
			"convert_table:unbroken_cognizance",
			"convert_table:unwrought_facet"
		), Set.copyOf(ConvertTableCompat.slatesFor(ExpeditionTerrain.LOWLAND)));

		assertEquals(Set.of(
			"convert_table:boughbound_reverie",
			"convert_table:unbroken_cognizance",
			"convert_table:unwrought_facet"
		), Set.copyOf(ConvertTableCompat.slatesFor(ExpeditionTerrain.HIGHLAND)));

		assertEquals(Set.of(
			"convert_table:stillwater_palimpsest",
			"convert_table:unwrought_facet"
		), Set.copyOf(ConvertTableCompat.slatesFor(ExpeditionTerrain.WATERSIDE)));

		assertEquals(Set.of(
			"convert_table:stillwater_palimpsest",
			"convert_table:unwrought_facet"
		), Set.copyOf(ConvertTableCompat.slatesFor(ExpeditionTerrain.CAVERN)));
	}

	@Test
	void fixedSeedSamplingDrawsEveryConfiguredSlateFamilyAndHonorsCatalystKeepsakes() {
		ExpeditionDataManager.resetToBundledDefaults();

		for (ExpeditionTerrain terrain : new ExpeditionTerrain[]{
			ExpeditionTerrain.LOWLAND, ExpeditionTerrain.HIGHLAND,
			ExpeditionTerrain.WATERSIDE, ExpeditionTerrain.CAVERN
		}) {
			RandomSource rng = RandomSource.create(20261229L + terrain.id());
			Set<String> drawn = new HashSet<>();
			for (int i = 0; i < 1500; i++) {
				ConvertTableCompat.selectSlateIdForTerrain(terrain, "", rng).ifPresent(drawn::add);
			}
			assertEquals(Set.copyOf(ConvertTableCompat.slatesFor(terrain)), drawn,
				"All Frost slate families must be reachable for " + terrain);
		}

		// Catalyst keepsake targets the exact biome's slate family
		RandomSource rng = RandomSource.create(99L);
		assertEquals(Optional.of("convert_table:unwrought_facet"),
			ConvertTableCompat.selectSlateIdForTerrain(ExpeditionTerrain.LOWLAND, "minecraft:cactus", rng));
		assertEquals(Optional.of("convert_table:boughbound_reverie"),
			ConvertTableCompat.selectSlateIdForTerrain(ExpeditionTerrain.HIGHLAND, "minecraft:fern", rng));
		assertEquals(Optional.of("convert_table:unwrought_facet"),
			ConvertTableCompat.selectSlateIdForTerrain(ExpeditionTerrain.WATERSIDE, "minecraft:andesite", rng));
		assertEquals(Optional.of("convert_table:unwrought_facet"),
			ConvertTableCompat.selectSlateIdForTerrain(ExpeditionTerrain.CAVERN, "minecraft:water_bucket", rng));
	}

	@Test
	void datapackReloadOverridesTakeEffectImmediatelyAndSkipInvalidItemsCleanly() {
		String customFrostJson = """
			{
			  "schema_version": 1,
			  "min_rare_bonus_for_curio": 0.10,
			  "max_slate_chance": 0.15,
			  "slates": {
			    "rock": "convert_table:unwrought_facet"
			  },
			  "biomes_by_terrain": {
			    "lowland": [
			      { "biome": "minecraft:desert", "pool": "dryland", "catalyst": "minecraft:beacon", "slate": "rock" }
			    ]
			  }
			}
			""";

		Identifier overrideId = Identifier.fromNamespaceAndPath("custom_pack", "laowu_expeditions/convert_table_frost.json");
		Resource fakeRes = new Resource(null, () -> new ByteArrayInputStream(customFrostJson.getBytes(StandardCharsets.UTF_8)));
		ResourceManager mockRm = new ResourceManager() {
			@Override
			public Set<String> getNamespaces() {
				return Set.of("custom_pack");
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

		assertEquals(List.of("minecraft:beacon"), ConvertTableCompat.catalystsFor(ExpeditionTerrain.LOWLAND));
		assertEquals(List.of("convert_table:unwrought_facet"), ConvertTableCompat.slatesFor(ExpeditionTerrain.LOWLAND));
		assertEquals(0.15F, ConvertTableCompat.computeSlateChance(ExpeditionTerrain.LOWLAND, 0.50F, 100, true), 0.0001F);
		// Unavailable item IDs gracefully return empty
		assertTrue(ConvertTableCompat.resolveItem("laowu:nonexistent_item_xyz").isEmpty());
		assertFalse(ConvertTableCompat.isConvertTableLoaded());
	}
}
