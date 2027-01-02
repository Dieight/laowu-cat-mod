package com.laowu.test;

import com.laowu.board.DispatchBoardSyncData;
import com.laowu.network.LaowuNetworking;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.impl.menu.Networking;
import net.fabricmc.fabric.impl.networking.CommonRegisterPayload;
import net.fabricmc.fabric.impl.networking.CommonVersionPayload;
import net.fabricmc.fabric.impl.networking.RegistrationPayload;
import net.fabricmc.fabric.impl.registry.sync.SyncCompletePayload;
import net.fabricmc.fabric.impl.registry.sync.packet.RegistrySyncPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.ServerConnectionDetails;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.ModListPayload;
import net.minecraft.network.protocol.configuration.ClientConfigurationPacketListener;
import net.minecraft.network.protocol.configuration.ClientboundFinishConfigurationPacket;
import net.minecraft.network.protocol.configuration.ClientboundSelectKnownPacks;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.configuration.ServerboundFinishConfigurationPacket;
import net.minecraft.network.protocol.configuration.ServerboundSelectKnownPacks;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.game.ServerGamePacketListener;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.login.ClientLoginPacketListener;
import net.minecraft.network.protocol.login.ClientboundCustomQueryPacket;
import net.minecraft.network.protocol.login.ClientboundLoginDisconnectPacket;
import net.minecraft.network.protocol.login.ClientboundLoginFinishedPacket;
import net.minecraft.network.protocol.login.ClientboundSetupCompressionPacket;
import net.minecraft.network.protocol.login.ConnectionOptionsPacket;
import net.minecraft.network.protocol.login.ServerboundCustomQueryAnswerPacket;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.network.protocol.login.ServerboundLoginAcknowledgedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Independent headless Minecraft 26.4.1 TCP protocol client used alongside the real graphics client
 * in {@link LaowuClientGameTest} so two completely separate TCP network connections interact with
 * the same real {@link net.minecraft.server.dedicated.DedicatedServer} concurrently!
 */
public final class TestProtocolPlayerClient implements AutoCloseable {
	public record ChatRecord(String text, boolean overlay) {
	}

	private static final Set<Identifier> PLAY_CHANNELS = Set.of(
		Networking.OPEN_ID,
		LaowuNetworking.NestSyncPayload.TYPE.id(),
		LaowuNetworking.BoardSyncPayload.TYPE.id(),
		LaowuNetworking.ThrowSwingPayload.TYPE.id(),
		LaowuNetworking.ClientConfigSyncPayload.TYPE.id()
	);

	private final Connection connection;
	private final CompletableFuture<Void> playReady = new CompletableFuture<>();
	private final AtomicInteger actionSequence = new AtomicInteger(1);
	private final List<LaowuNetworking.ClientConfigSyncPayload> configSyncs = new CopyOnWriteArrayList<>();
	private final List<LaowuNetworking.BoardSyncPayload> boardSyncs = new CopyOnWriteArrayList<>();
	private final List<LaowuNetworking.NestSyncPayload> nestSyncs = new CopyOnWriteArrayList<>();
	private final List<LaowuNetworking.ThrowSwingPayload> throwSwings = new CopyOnWriteArrayList<>();
	private final List<ChatRecord> chats = new CopyOnWriteArrayList<>();
	private volatile int pendingCompressionThreshold = -1;
	private volatile int lastOpenContainerId = -1;
	private volatile String disconnectReason;

	private TestProtocolPlayerClient(
		int port,
		String username,
		UUID uuid,
		RegistryAccess serverRegistryAccess
	) {
		InetSocketAddress address = new InetSocketAddress("127.0.0.1", port);
		this.connection = Connection.connectToServer(address, EventLoopGroupHolder.remote(false), null);

		ClientGamePacketListener playListener = createPlayProxy();
		ClientConfigurationPacketListener configListener = createConfigProxy(serverRegistryAccess, playListener);
		ClientLoginPacketListener loginListener = createLoginProxy(configListener);

		this.connection.initiateServerboundPlayConnection(ServerConnectionDetails.plain(address), loginListener);
		this.connection.send(new ServerboundHelloPacket(username, uuid));
	}

	public static TestProtocolPlayerClient connect(
		net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext context,
		int port,
		String username,
		UUID uuid,
		RegistryAccess serverRegistryAccess
	) {
		TestProtocolPlayerClient client = new TestProtocolPlayerClient(port, username, uuid, serverRegistryAccess);
		// IMPORTANT: Fabric ClientGameTest freezes the DedicatedServer thread while the Test thread runs!
		// Must pump context.waitTicks(1) so the server actually ticks and processes Login -> Configuration -> Play!
		for (int i = 0; i < 160; i++) {
			client.connection.tick();
			if (client.playReady.isDone()) {
				break;
			}
			context.waitTicks(1);
		}
		if (!client.playReady.isDone()) {
			String reason = client.disconnectReason;
			client.close();
			throw new RuntimeException("TestProtocolPlayerClient timed out entering PLAY for " + username
				+ (reason != null ? " (disconnect: " + reason + ")" : ""));
		}
		try {
			client.playReady.get(1, TimeUnit.SECONDS);
		} catch (Exception e) {
			String reason = client.disconnectReason;
			client.close();
			throw new RuntimeException("TestProtocolPlayerClient failed entering PLAY for " + username
				+ (reason != null ? " (disconnect: " + reason + ")" : ""), e);
		}
		return client;
	}

	private ClientLoginPacketListener createLoginProxy(ClientConfigurationPacketListener configListener) {
		InvocationHandler handler = (proxy, method, args) -> {
			String name = method.getName();
			if ("isAcceptingMessages".equals(name)) {
				return this.connection.isConnected();
			}
			if ("protocol".equals(name)) {
				return ConnectionProtocol.LOGIN;
			}
			if ("handleCompression".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundSetupCompressionPacket p) {
				// MC 26.4.1 delays activating compression until LoginFinished.options()!
				this.pendingCompressionThreshold = p.compressionThreshold();
				return null;
			}
			if ("handleCustomQuery".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundCustomQueryPacket p) {
				this.connection.send(new ServerboundCustomQueryAnswerPacket(p.transactionId(), null));
				return null;
			}
			if ("handleLoginFinished".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundLoginFinishedPacket p) {
				this.connection.setupInboundProtocol(ConfigurationProtocols.CLIENTBOUND, configListener);
				byte opts = p.options();
				if (ConnectionOptionsPacket.isCompression(opts)) {
					this.connection.setupInboundCompression(this.pendingCompressionThreshold, false);
				}
				this.connection.send(ServerboundLoginAcknowledgedPacket.INSTANCE);
				if (ConnectionOptionsPacket.isCompression(opts)) {
					this.connection.setupOutboundCompression(this.pendingCompressionThreshold);
				}
				this.connection.setupOutboundProtocol(ConfigurationProtocols.SERVERBOUND);
				this.connection.send(new ServerboundCustomPayloadPacket(new BrandPayload("fabric")));
				this.connection.send(new ServerboundCustomPayloadPacket(ModListPayload.createClient()));
				this.connection.send(new ServerboundClientInformationPacket(ClientInformation.createDefault()));
				return null;
			}
			if ("handleDisconnect".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundLoginDisconnectPacket p) {
				this.disconnectReason = p.reason().getString();
				this.playReady.completeExceptionally(new IllegalStateException("Login disconnected: " + this.disconnectReason));
				return null;
			}
			if ("onDisconnect".equals(name) && args != null && args.length == 1) {
				this.disconnectReason = String.valueOf(args[0]);
				if (!this.playReady.isDone()) {
					this.playReady.completeExceptionally(new IllegalStateException("Disconnected during login: " + this.disconnectReason));
				}
				return null;
			}
			return handleCommonOrDefault(proxy, method, args);
		};
		return (ClientLoginPacketListener) Proxy.newProxyInstance(
			ClientLoginPacketListener.class.getClassLoader(),
			new Class<?>[]{ClientLoginPacketListener.class},
			handler
		);
	}

	private ClientConfigurationPacketListener createConfigProxy(
		RegistryAccess serverRegistryAccess,
		ClientGamePacketListener playListener
	) {
		Set<Identifier> configChannels = new HashSet<>();
		configChannels.add(CommonVersionPayload.TYPE.id());
		configChannels.add(CommonRegisterPayload.TYPE.id());
		configChannels.add(RegistrySyncPayload.ID.id());
		Identifier ctVersionQuery = tryResolveConvertTableVersionQueryId();
		if (ctVersionQuery != null) {
			configChannels.add(ctVersionQuery);
		}
		final boolean[] sentInitialConfigRegister = new boolean[]{false};
		final boolean[] sentPlayRegister = new boolean[]{false};

		InvocationHandler handler = (proxy, method, args) -> {
			String name = method.getName();
			if ("isAcceptingMessages".equals(name)) {
				return this.connection.isConnected();
			}
			if ("protocol".equals(name)) {
				return ConnectionProtocol.CONFIGURATION;
			}
			if ("handleKeepAlive".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundKeepAlivePacket p) {
				this.connection.send(new ServerboundKeepAlivePacket(p.getId()));
				return null;
			}
			if ("handlePing".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundPingPacket p) {
				this.connection.send(new ServerboundPongPacket(p.getId()));
				return null;
			}
			if ("handleSelectKnownPacks".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundSelectKnownPacks) {
				this.connection.send(new ServerboundSelectKnownPacks(List.of()));
				return null;
			}
			if ("handleCustomPayload".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundCustomPayloadPacket p) {
				CustomPacketPayload payload = p.payload();
				if (payload instanceof RegistrationPayload && !sentInitialConfigRegister[0]) {
					sentInitialConfigRegister[0] = true;
					this.connection.send(new ServerboundCustomPayloadPacket(
						new RegistrationPayload(RegistrationPayload.REGISTER, new ArrayList<>(configChannels))));
				} else if (payload instanceof CommonVersionPayload) {
					this.connection.send(new ServerboundCustomPayloadPacket(new CommonVersionPayload(new int[]{1})));
				} else if (payload instanceof CommonRegisterPayload reg) {
					Set<Identifier> replyChannels = CommonRegisterPayload.PLAY_PROTOCOL.equals(reg.protocol())
						? PLAY_CHANNELS
						: configChannels;
					this.connection.send(new ServerboundCustomPayloadPacket(
						new CommonRegisterPayload(1, reg.protocol(), replyChannels)));
				} else if (payload instanceof RegistrySyncPayload) {
					this.connection.send(new ServerboundCustomPayloadPacket(SyncCompletePayload.INSTANCE));
				} else if (payload != null && "com.example.converttable.VersionGate$Query".equals(payload.getClass().getName())) {
					CustomPacketPayload reply = tryBuildConvertTableVersionReply(payload);
					if (reply != null) {
						this.connection.send(new ServerboundCustomPayloadPacket(reply));
					}
				}
				return null;
			}
			if ("handleConfigurationFinished".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundFinishConfigurationPacket) {
				ProtocolInfo<ClientGamePacketListener> cbGame = GameProtocols.CLIENTBOUND_TEMPLATE.bind(
					RegistryFriendlyByteBuf.decorator(serverRegistryAccess));
				ProtocolInfo<ServerGamePacketListener> sbGame = GameProtocols.SERVERBOUND_TEMPLATE.bind(
					RegistryFriendlyByteBuf.decorator(serverRegistryAccess),
					new GameProtocols.Context() {
						@Override
						public boolean hasInfiniteMaterials() {
							return false;
						}

						@Override
						public boolean canUseCommandBlocks() {
							return false;
						}
					});
				this.connection.setupInboundProtocol(cbGame, playListener);
				this.connection.send(ServerboundFinishConfigurationPacket.INSTANCE);
				this.connection.setupOutboundProtocol(sbGame);
				// Also send standard minecraft:register in PLAY so ServerPlayNetworking.canSend is always true!
				this.connection.send(new ServerboundCustomPayloadPacket(
					new RegistrationPayload(RegistrationPayload.REGISTER, new ArrayList<>(PLAY_CHANNELS))));
				this.playReady.complete(null);
				return null;
			}
			if ("onDisconnect".equals(name) && args != null && args.length == 1) {
				this.disconnectReason = String.valueOf(args[0]);
				if (!this.playReady.isDone()) {
					this.playReady.completeExceptionally(new IllegalStateException("Disconnected during config: " + this.disconnectReason));
				}
				return null;
			}
			return handleCommonOrDefault(proxy, method, args);
		};
		return (ClientConfigurationPacketListener) Proxy.newProxyInstance(
			ClientConfigurationPacketListener.class.getClassLoader(),
			new Class<?>[]{ClientConfigurationPacketListener.class},
			handler
		);
	}

	private ClientGamePacketListener createPlayProxy() {
		InvocationHandler handler = (proxy, method, args) -> {
			String name = method.getName();
			if ("isAcceptingMessages".equals(name)) {
				return this.connection.isConnected();
			}
			if ("protocol".equals(name)) {
				return ConnectionProtocol.PLAY;
			}
			if ("handleKeepAlive".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundKeepAlivePacket p) {
				this.connection.send(new ServerboundKeepAlivePacket(p.getId()));
				return null;
			}
			if ("handlePing".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundPingPacket p) {
				this.connection.send(new ServerboundPongPacket(p.getId()));
				return null;
			}
			if ("handleMovePlayer".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundPlayerPositionPacket p) {
				Vec3 pos = p.change().position();
				this.connection.send(new ServerboundAcceptTeleportationPacket(
					p.id(), pos.x, pos.y, pos.z, p.change().yRot(), p.change().xRot()));
				return null;
			}
			if ("handleSystemChat".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundSystemChatPacket p) {
				this.chats.add(new ChatRecord(p.content().getString(), p.overlay()));
				return null;
			}
			if ("handleOpenScreen".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundOpenScreenPacket p) {
				this.lastOpenContainerId = p.getContainerId();
				return null;
			}
			if ("handleCustomPayload".equals(name) && args != null && args.length == 1
				&& args[0] instanceof ClientboundCustomPayloadPacket p) {
				CustomPacketPayload payload = p.payload();
				if (payload instanceof LaowuNetworking.ClientConfigSyncPayload cfg) {
					this.configSyncs.add(cfg);
				} else if (payload instanceof LaowuNetworking.BoardSyncPayload bs) {
					this.boardSyncs.add(bs);
				} else if (payload instanceof LaowuNetworking.NestSyncPayload ns) {
					this.nestSyncs.add(ns);
				} else if (payload instanceof LaowuNetworking.ThrowSwingPayload ts) {
					this.throwSwings.add(ts);
				} else if (payload instanceof Networking.OpenScreenPayload<?> open) {
					this.lastOpenContainerId = open.containerId();
					if (open.data() instanceof DispatchBoardSyncData bd) {
						this.boardSyncs.add(new LaowuNetworking.BoardSyncPayload(bd));
					}
				}
				return null;
			}
			if ("onDisconnect".equals(name) && args != null && args.length == 1) {
				this.disconnectReason = String.valueOf(args[0]);
				return null;
			}
			return handleCommonOrDefault(proxy, method, args);
		};
		return (ClientGamePacketListener) Proxy.newProxyInstance(
			ClientGamePacketListener.class.getClassLoader(),
			new Class<?>[]{ClientGamePacketListener.class},
			handler
		);
	}

	private static Identifier tryResolveConvertTableVersionQueryId() {
		try {
			Class<?> cls = Class.forName("com.example.converttable.VersionGate$Query");
			Object type = cls.getField("TYPE").get(null);
			return ((CustomPacketPayload.Type<?>) type).id();
		} catch (Throwable ignored) {
			return null;
		}
	}

	private static CustomPacketPayload tryBuildConvertTableVersionReply(CustomPacketPayload query) {
		try {
			Method verMethod = query.getClass().getMethod("version");
			String ver = (String) verMethod.invoke(query);
			Class<?> replyCls = Class.forName("com.example.converttable.VersionGate$Reply");
			Constructor<?> ctor = replyCls.getConstructor(String.class);
			return (CustomPacketPayload) ctor.newInstance(ver);
		} catch (Throwable ignored) {
			return null;
		}
	}

	private static Object handleCommonOrDefault(Object proxy, Method method, Object[] args) throws Throwable {
		String name = method.getName();
		if ("toString".equals(name) && method.getParameterCount() == 0) {
			return "TestProtocolPlayerClientProxy";
		}
		if ("hashCode".equals(name) && method.getParameterCount() == 0) {
			return System.identityHashCode(proxy);
		}
		if ("equals".equals(name) && method.getParameterCount() == 1) {
			return proxy == args[0];
		}
		if (method.isDefault()) {
			return InvocationHandler.invokeDefault(proxy, method, args);
		}
		Class<?> rt = method.getReturnType();
		if (rt == boolean.class) return false;
		if (rt == int.class) return 0;
		if (rt == long.class) return 0L;
		if (rt == float.class) return 0.0F;
		if (rt == double.class) return 0.0D;
		if (rt == byte.class) return (byte) 0;
		if (rt == short.class) return (short) 0;
		if (rt == char.class) return '\0';
		return null;
	}

	public void sendPacket(Packet<?> packet) {
		this.connection.send(packet);
	}

	public void sendChatCommand(String commandWithoutSlash) {
		this.connection.send(new ServerboundChatCommandPacket(commandWithoutSlash));
	}

	public void sendSneakInteractEntity(int entityId) {
		this.connection.send(new ServerboundPlayerInputPacket(new Input(false, false, false, false, false, true, false)));
		this.connection.send(new ServerboundInteractPacket(entityId, InteractionHand.MAIN_HAND, Vec3.ZERO, true));
		this.connection.send(new ServerboundPlayerInputPacket(Input.EMPTY));
	}

	public void sendUseBlock(BlockPos pos, Direction face) {
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
		this.connection.send(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, hit, this.actionSequence.getAndIncrement()));
	}

	public void sendStartDestroyBlock(BlockPos pos, Direction face) {
		this.connection.send(new ServerboundPlayerActionPacket(
			ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, pos, face, this.actionSequence.getAndIncrement()));
	}

	public void sendBoardAction(LaowuNetworking.BoardActionPayload payload) {
		this.connection.send(new ServerboundCustomPayloadPacket(payload));
	}

	public void sendNestAction(LaowuNetworking.NestActionPayload payload) {
		this.connection.send(new ServerboundCustomPayloadPacket(payload));
	}

	public void sendCloseContainer() {
		if (this.lastOpenContainerId >= 0) {
			this.connection.send(new ServerboundContainerClosePacket(this.lastOpenContainerId));
			this.lastOpenContainerId = -1;
		}
	}

	public boolean isConnected() {
		return this.connection.isConnected();
	}

	public List<LaowuNetworking.ClientConfigSyncPayload> configSyncs() {
		return this.configSyncs;
	}

	public List<LaowuNetworking.BoardSyncPayload> boardSyncs() {
		return this.boardSyncs;
	}

	public List<LaowuNetworking.NestSyncPayload> nestSyncs() {
		return this.nestSyncs;
	}

	public List<LaowuNetworking.ThrowSwingPayload> throwSwings() {
		return this.throwSwings;
	}

	public List<ChatRecord> chats() {
		return this.chats;
	}

	public int lastOpenContainerId() {
		return this.lastOpenContainerId;
	}

	@Override
	public void close() {
		try {
			if (this.connection.isConnected()) {
				this.connection.disconnect(net.minecraft.network.chat.Component.literal("TestProtocolPlayerClient closing"));
			}
		} catch (Throwable ignored) {
		}
	}
}
