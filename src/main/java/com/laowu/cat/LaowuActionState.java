package com.laowu.cat;

public enum LaowuActionState {
	IDLE(0, 0),
	HISS(1, 28),
	POUNCE(2, 16),
	SWIPE_LEFT(3, 10),
	SWIPE_RIGHT(4, 10),
	DEPARTING(5, 40);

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
		return this == POUNCE || this == SWIPE_LEFT || this == SWIPE_RIGHT;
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
