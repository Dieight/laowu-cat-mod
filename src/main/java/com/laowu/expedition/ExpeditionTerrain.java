package com.laowu.expedition;

/**
 * Six expedition terrains for tamed cats.
 * The four Overworld terrains directly mirror ConvertTable Frost v0.5's four biosphere landforms
 * (low / high / water / cave), while Nether and The End supply fuels & curios for vanilla and ConvertTable tables.
 */
public enum ExpeditionTerrain {
	LOWLAND(0, "lowland", "low", 2400, 0xFF5D9E49),
	HIGHLAND(1, "highland", "high", 3000, 0xFF7CA4C4),
	WATERSIDE(2, "waterside", "water", 2700, 0xFF3E8EB8),
	CAVERN(3, "cavern", "cave", 3300, 0xFF6B5D8E),
	NETHER(4, "nether", "", 3900, 0xFFC45238),
	THE_END(5, "the_end", "", 4500, 0xFF9C6AC4);

	private final int id;
	private final String key;
	private final String convertTableLandform;
	private final int baseDurationTicks;
	private final int accentColor;

	ExpeditionTerrain(int id, String key, String convertTableLandform, int baseDurationTicks, int accentColor) {
		this.id = id;
		this.key = key;
		this.convertTableLandform = convertTableLandform;
		this.baseDurationTicks = baseDurationTicks;
		this.accentColor = accentColor;
	}

	public int id() {
		return id;
	}

	public String key() {
		return key;
	}

	public String convertTableLandform() {
		return convertTableLandform;
	}

	public boolean hasConvertTableBiosphere() {
		return !convertTableLandform.isEmpty();
	}

	public int baseDurationTicks() {
		return baseDurationTicks;
	}

	public int accentColor() {
		return accentColor;
	}

	public String titleTranslationKey() {
		return "laowu.terrain." + key;
	}

	public String descTranslationKey() {
		return "laowu.terrain." + key + ".desc";
	}

	public static ExpeditionTerrain byId(int id) {
		for (ExpeditionTerrain terrain : values()) {
			if (terrain.id == id) {
				return terrain;
			}
		}
		return LOWLAND;
	}

	public static ExpeditionTerrain byKey(String key) {
		for (ExpeditionTerrain terrain : values()) {
			if (terrain.key.equals(key)) {
				return terrain;
			}
		}
		return LOWLAND;
	}
}
