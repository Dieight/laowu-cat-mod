package com.laowu.nest;

import net.minecraft.util.StringRepresentable;

public enum CatNestState implements StringRepresentable {
	IDLE("idle"),
	AWAY("away"),
	READY("ready");

	private final String name;

	CatNestState(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
