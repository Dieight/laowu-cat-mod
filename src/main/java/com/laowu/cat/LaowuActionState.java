package com.laowu.cat;

import net.minecraft.util.RandomSource;

/**
 * Synchronized expressive feline action states rendered by our independent hierarchical adult & baby rigs.
 * IDs 0..5 preserve v1.0.0 compatibility; IDs 6..13 power v1.1.0; IDs 14..15 add v1.2.0 extended standoff
 * (tilted head + averted sidelong gaze + long yowl) and player-carried struggling pose.
 */
public enum LaowuActionState {
	IDLE(0, 0),
	HISS(1, 28),
	POUNCE(2, 16),
	SWIPE_LEFT(3, 10),
	SWIPE_RIGHT(4, 10),
	DEPARTING(5, 40),
	CONFUSED(6, 60),
	CHEW_GUM(7, 42),
	ENTRY_CRAB_HOP(8, 22),
	ENTRY_SPRING_VAULT(9, 20),
	ENTRY_LOW_DASH(10, 18),
	ENTRY_REAR_STRUT(11, 24),
	FLEE(12, 44),
	NEST_REST(13, 80),
	STANDOFF(14, 160),
	CARRIED(15, 40),
	EARTH_SLAM(16, 26),
	CHASE_SPRINT(17, 30),
	VICTORY_GROOM(18, 36);

	private static final LaowuActionState[] DUEL_ENTRIES = new LaowuActionState[]{
		ENTRY_CRAB_HOP,
		ENTRY_SPRING_VAULT,
		ENTRY_LOW_DASH,
		ENTRY_REAR_STRUT
	};

	private final int id;
	private final int defaultDurationTicks;

	LaowuActionState(int id, int defaultDurationTicks) {
		this.id = id;
		this.defaultDurationTicks = defaultDurationTicks;
	}

	public int id() {
		return id;
	}

	public int defaultDurationTicks() {
		return defaultDurationTicks;
	}

	public boolean isCombatAction() {
		return this == POUNCE || this == SWIPE_LEFT || this == SWIPE_RIGHT || this == EARTH_SLAM || isDuelEntry();
	}

	public boolean isDuelEntry() {
		return this == ENTRY_CRAB_HOP
			|| this == ENTRY_SPRING_VAULT
			|| this == ENTRY_LOW_DASH
			|| this == ENTRY_REAR_STRUT;
	}

	public boolean isAggressiveStance() {
		return this == HISS || this == CHEW_GUM || this == STANDOFF || this == CHASE_SPRINT || isCombatAction();
	}

	public static LaowuActionState randomDuelEntry(RandomSource random) {
		return DUEL_ENTRIES[random.nextInt(DUEL_ENTRIES.length)];
	}

	public static LaowuActionState byId(int id) {
		for (LaowuActionState state : values()) {
			if (state.id == id) {
				return state;
			}
		}
		return IDLE;
	}
}
