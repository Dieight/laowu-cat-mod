package com.laowu.network;

import com.laowu.LaowuMod;
import com.laowu.board.DispatchBoardBlockEntity;
import com.laowu.board.DispatchBoardSyncData;
import com.laowu.cat.LaowuCarryHandler;
import com.laowu.config.LaowuConfig;
import com.laowu.expedition.ExpeditionTerrain;
import com.laowu.nest.CatNestBlockEntity;
import com.laowu.nest.CatNestSyncData;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

public final class LaowuNetworking {
	public static final int ACTION_DISPATCH = 0;
	public static final int ACTION_RECALL = 1;
	public static final int ACTION_SELECT_TERRAIN = 2;

	public static final int BOARD_SCAN_NEARBY = 0;
	public static final int BOARD_REFRESH = 1;
	public static final int BOARD_REMOTE_TERRAIN = 2;
	public static final int BOARD_REMOTE_DISPATCH = 3;
	public static final int BOARD_REMOTE_RECALL = 4;
	public static final int BOARD_UNBIND_NEST = 5;
	public static final int BOARD_BATCH_DISPATCH = 6;
	public static final int BOARD_BATCH_RECALL = 7;

	public record NestActionPayload(BlockPos nestPos, int action, int terrainId, String expectedCatUuid) implements CustomPacketPayload {
		public static final Type<NestActionPayload> TYPE =
			new Type<>(Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "nest_action"));

		public NestActionPayload(BlockPos nestPos, int action, int terrainId) {
			this(nestPos, action, terrainId, "");
		}

		public static final StreamCodec<RegistryFriendlyByteBuf, NestActionPayload> STREAM_CODEC = new StreamCodec<>() {
			@Override
			public NestActionPayload decode(RegistryFriendlyByteBuf buf) {
				return new NestActionPayload(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(40));
			}

			@Override
			public void encode(RegistryFriendlyByteBuf buf, NestActionPayload payload) {
				buf.writeBlockPos(payload.nestPos);
				buf.writeVarInt(payload.action);
				buf.writeVarInt(payload.terrainId);
				buf.writeUtf(payload.expectedCatUuid == null ? "" : payload.expectedCatUuid, 40);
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

	public record BoardActionPayload(BlockPos boardPos, BlockPos targetNestPos, int action, int value, String expectedCatUuid) implements CustomPacketPayload {
		public static final Type<BoardActionPayload> TYPE =
			new Type<>(Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "board_action"));

		public BoardActionPayload(BlockPos boardPos, BlockPos targetNestPos, int action, int value) {
			this(boardPos, targetNestPos, action, value, "");
		}

		public static final StreamCodec<RegistryFriendlyByteBuf, BoardActionPayload> STREAM_CODEC = new StreamCodec<>() {
			@Override
			public BoardActionPayload decode(RegistryFriendlyByteBuf buf) {
				return new BoardActionPayload(buf.readBlockPos(), buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(40));
			}

			@Override
			public void encode(RegistryFriendlyByteBuf buf, BoardActionPayload payload) {
				buf.writeBlockPos(payload.boardPos);
				buf.writeBlockPos(payload.targetNestPos);
				buf.writeVarInt(payload.action);
				buf.writeVarInt(payload.value);
				buf.writeUtf(payload.expectedCatUuid == null ? "" : payload.expectedCatUuid, 40);
			}
		};

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record BoardSyncPayload(DispatchBoardSyncData data) implements CustomPacketPayload {
		public static final Type<BoardSyncPayload> TYPE =
			new Type<>(Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "board_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, BoardSyncPayload> STREAM_CODEC = new StreamCodec<>() {
			@Override
			public BoardSyncPayload decode(RegistryFriendlyByteBuf buf) {
				return new BoardSyncPayload(DispatchBoardSyncData.STREAM_CODEC.decode(buf));
			}

			@Override
			public void encode(RegistryFriendlyByteBuf buf, BoardSyncPayload payload) {
				DispatchBoardSyncData.STREAM_CODEC.encode(buf, payload.data);
			}
		};

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record ThrowCarriedCatPayload(boolean gentleDrop, int targetEntityId) implements CustomPacketPayload {
		public static final Type<ThrowCarriedCatPayload> TYPE =
			new Type<>(Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "throw_carried_cat"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ThrowCarriedCatPayload> STREAM_CODEC = new StreamCodec<>() {
			@Override
			public ThrowCarriedCatPayload decode(RegistryFriendlyByteBuf buf) {
				return new ThrowCarriedCatPayload(buf.readBoolean(), buf.readVarInt());
			}

			@Override
			public void encode(RegistryFriendlyByteBuf buf, ThrowCarriedCatPayload payload) {
				buf.writeBoolean(payload.gentleDrop);
				buf.writeVarInt(payload.targetEntityId);
			}
		};

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** S2C push-animation trigger so both first-person and nearby third-person clients see the player's cat-toss arm push! */
	public record ThrowSwingPayload(int playerEntityId) implements CustomPacketPayload {
		public static final Type<ThrowSwingPayload> TYPE =
			new Type<>(Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "throw_swing"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ThrowSwingPayload> STREAM_CODEC = new StreamCodec<>() {
			@Override
			public ThrowSwingPayload decode(RegistryFriendlyByteBuf buf) {
				return new ThrowSwingPayload(buf.readVarInt());
			}

			@Override
			public void encode(RegistryFriendlyByteBuf buf, ThrowSwingPayload payload) {
				buf.writeVarInt(payload.playerEntityId);
			}
		};

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** S2C server-authoritative client render settings (synced on player join & on every server config change). */
	public record ClientConfigSyncPayload(boolean showOwnerTagOnWorldBoard) implements CustomPacketPayload {
		public static final Type<ClientConfigSyncPayload> TYPE =
			new Type<>(Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "client_config_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ClientConfigSyncPayload> STREAM_CODEC = new StreamCodec<>() {
			@Override
			public ClientConfigSyncPayload decode(RegistryFriendlyByteBuf buf) {
				return new ClientConfigSyncPayload(buf.readBoolean());
			}

			@Override
			public void encode(RegistryFriendlyByteBuf buf, ClientConfigSyncPayload payload) {
				buf.writeBoolean(payload.showOwnerTagOnWorldBoard);
			}
		};

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	@Nullable
	private static volatile MinecraftServer activeServer;

	private LaowuNetworking() {
	}

	public static void registerPayloadsAndServerReceivers() {
		PayloadTypeRegistry.serverboundPlay().register(NestActionPayload.TYPE, NestActionPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(NestSyncPayload.TYPE, NestSyncPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BoardActionPayload.TYPE, BoardActionPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BoardSyncPayload.TYPE, BoardSyncPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ThrowCarriedCatPayload.TYPE, ThrowCarriedCatPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ThrowSwingPayload.TYPE, ThrowSwingPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ClientConfigSyncPayload.TYPE, ClientConfigSyncPayload.STREAM_CODEC);

		ServerLifecycleEvents.SERVER_STARTED.register(server -> activeServer = server);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			if (activeServer == server) {
				activeServer = null;
			}
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
			sendClientConfigToPlayer(handler.player));
		LaowuConfig.addChangeListener(updated -> {
			MinecraftServer srv = activeServer;
			if (srv != null) {
				srv.execute(() -> broadcastClientConfig(srv, updated));
			}
		});

		ServerPlayNetworking.registerGlobalReceiver(ThrowCarriedCatPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				if (payload.gentleDrop()) {
					LaowuCarryHandler.putDownGently(player, player.blockPosition().below());
				} else {
					Entity target = payload.targetEntityId() >= 0 ? player.level().getEntity(payload.targetEntityId()) : null;
					LaowuCarryHandler.throwCarriedCat(player, target);
				}
			});
		});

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
						if (player.level() instanceof ServerLevel sl && !nest.isOwnedByOtherPlayer(sl, player.getUUID())) {
							nest.selectTerrain(payload.terrainId());
						}
						syncNestToPlayer(player, nest.createSyncData(player));
					}
					case ACTION_DISPATCH -> nest.tryStartExpedition(
						player, ExpeditionTerrain.byId(payload.terrainId()), parseOptionalUuid(payload.expectedCatUuid()));
					case ACTION_RECALL -> nest.recallEarly(player);
					default -> {
					}
				}
			});
		});

		ServerPlayNetworking.registerGlobalReceiver(BoardActionPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				if (player.blockPosition().distSqr(payload.boardPos()) > 144.0) {
					return;
				}
				if (!(player.level() instanceof ServerLevel serverLevel)
					|| !(serverLevel.getBlockEntity(payload.boardPos()) instanceof DispatchBoardBlockEntity board)) {
					return;
				}
				switch (payload.action()) {
					case BOARD_SCAN_NEARBY -> {
						board.scanAndBindNearbyNests(serverLevel, 32);
						board.refreshAndSync(serverLevel);
					}
					case BOARD_REFRESH -> board.refreshAndSync(serverLevel);
					case BOARD_REMOTE_TERRAIN -> board.remoteSelectTerrain(player, payload.targetNestPos(), payload.value());
					case BOARD_REMOTE_DISPATCH -> board.remoteDispatch(
						player, payload.targetNestPos(), payload.value(), parseOptionalUuid(payload.expectedCatUuid()));
					case BOARD_REMOTE_RECALL -> board.remoteRecall(player, payload.targetNestPos());
					case BOARD_UNBIND_NEST -> {
						board.unbindNest(payload.targetNestPos());
						board.refreshAndSync(serverLevel);
					}
					case BOARD_BATCH_DISPATCH -> board.batchDispatch(player);
					case BOARD_BATCH_RECALL -> board.batchRecall(player);
					default -> {
					}
				}
				syncBoardToPlayer(player, board.createSyncDataForPlayer(serverLevel, player));
			});
		});
	}

	public static void broadcastThrowSwing(ServerPlayer thrower) {
		if (!(thrower.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		ThrowSwingPayload payload = new ThrowSwingPayload(thrower.getId());
		for (ServerPlayer viewer : serverLevel.players()) {
			if (viewer == thrower || viewer.distanceToSqr(thrower) <= 4096.0) {
				if (ServerPlayNetworking.canSend(viewer, ThrowSwingPayload.TYPE)) {
					ServerPlayNetworking.send(viewer, payload);
				}
			}
		}
	}

	private static UUID parseOptionalUuid(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return UUID.fromString(raw);
		} catch (IllegalArgumentException ignored) {
			return new UUID(0L, 0L);
		}
	}

	public static void syncNestToPlayer(ServerPlayer player, CatNestSyncData data) {
		if (ServerPlayNetworking.canSend(player, NestSyncPayload.TYPE)) {
			ServerPlayNetworking.send(player, new NestSyncPayload(data));
		}
	}

	public static void syncBoardToPlayer(ServerPlayer player, DispatchBoardSyncData data) {
		if (ServerPlayNetworking.canSend(player, BoardSyncPayload.TYPE)) {
			ServerPlayNetworking.send(player, new BoardSyncPayload(data));
		}
	}

	public static void sendClientConfigToPlayer(ServerPlayer player) {
		sendClientConfigToPlayer(player, LaowuConfig.get());
	}

	public static void sendClientConfigToPlayer(ServerPlayer player, LaowuConfig.Values values) {
		if (ServerPlayNetworking.canSend(player, ClientConfigSyncPayload.TYPE)) {
			ServerPlayNetworking.send(player, new ClientConfigSyncPayload(values.showOwnerTagOnWorldBoard()));
		}
	}

	public static void broadcastClientConfig(@Nullable MinecraftServer server) {
		broadcastClientConfig(server, LaowuConfig.get());
	}

	public static void broadcastClientConfig(@Nullable MinecraftServer server, LaowuConfig.Values values) {
		if (server == null) {
			return;
		}
		ClientConfigSyncPayload payload = new ClientConfigSyncPayload(values.showOwnerTagOnWorldBoard());
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (ServerPlayNetworking.canSend(player, ClientConfigSyncPayload.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}
}
