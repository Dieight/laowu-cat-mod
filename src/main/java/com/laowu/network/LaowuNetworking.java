package com.laowu.network;

import com.laowu.LaowuMod;
import com.laowu.expedition.ExpeditionTerrain;
import com.laowu.nest.CatNestBlockEntity;
import com.laowu.nest.CatNestSyncData;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public final class LaowuNetworking {
	public static final int ACTION_DISPATCH = 0;
	public static final int ACTION_RECALL = 1;
	public static final int ACTION_SELECT_TERRAIN = 2;

	public record NestActionPayload(BlockPos nestPos, int action, int terrainId) implements CustomPacketPayload {
		public static final Type<NestActionPayload> TYPE =
			new Type<>(Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "nest_action"));

		public static final StreamCodec<RegistryFriendlyByteBuf, NestActionPayload> STREAM_CODEC = new StreamCodec<>() {
			@Override
			public NestActionPayload decode(RegistryFriendlyByteBuf buf) {
				return new NestActionPayload(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt());
			}

			@Override
			public void encode(RegistryFriendlyByteBuf buf, NestActionPayload payload) {
				buf.writeBlockPos(payload.nestPos);
				buf.writeVarInt(payload.action);
				buf.writeVarInt(payload.terrainId);
			}
		};

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record NestSyncPayload(CatNestSyncData data) implements CustomPacketPayload {
		public static final Type<NestSyncPayload> TYPE =
			new Type<>(Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "nest_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, NestSyncPayload> STREAM_CODEC = new StreamCodec<>() {
			@Override
			public NestSyncPayload decode(RegistryFriendlyByteBuf buf) {
				return new NestSyncPayload(CatNestSyncData.STREAM_CODEC.decode(buf));
			}

			@Override
			public void encode(RegistryFriendlyByteBuf buf, NestSyncPayload payload) {
				CatNestSyncData.STREAM_CODEC.encode(buf, payload.data);
			}
		};

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	private LaowuNetworking() {
	}

	public static void registerPayloadsAndServerReceivers() {
		PayloadTypeRegistry.serverboundPlay().register(NestActionPayload.TYPE, NestActionPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(NestSyncPayload.TYPE, NestSyncPayload.STREAM_CODEC);

		ServerPlayNetworking.registerGlobalReceiver(NestActionPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				if (player.blockPosition().distSqr(payload.nestPos()) > 144.0) {
					return;
				}
				if (!(player.level().getBlockEntity(payload.nestPos()) instanceof CatNestBlockEntity nest)) {
					return;
				}
				switch (payload.action()) {
					case ACTION_SELECT_TERRAIN -> {
						nest.selectTerrain(payload.terrainId());
						syncNestToPlayer(player, nest.createSyncData());
					}
					case ACTION_DISPATCH -> nest.tryStartExpedition(player, ExpeditionTerrain.byId(payload.terrainId()));
					case ACTION_RECALL -> nest.recallEarly(player);
					default -> {
					}
				}
			});
		});
	}

	public static void syncNestToPlayer(ServerPlayer player, CatNestSyncData data) {
		if (ServerPlayNetworking.canSend(player, NestSyncPayload.TYPE)) {
			ServerPlayNetworking.send(player, new NestSyncPayload(data));
		}
	}
}
