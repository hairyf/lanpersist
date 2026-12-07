package dev.lanpersist;

import com.mojang.authlib.GameProfile;
import dev.lanpersist.gui.LanStatusScreen;
import dev.lanpersist.mixin.MinecraftAccessor;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketAddress;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps an already published LAN world running when the host quits to the title screen.
 *
 * <p>The vanilla LAN flow is untouched: the player opens the world to LAN exactly as before, and the
 * vanilla "Save and Quit to Title" button still stops the server as usual. The only addition is an
 * opt-in path ({@link #requestDetach()}) that lets the client leave the world without halting the
 * integrated server, so the server keeps accepting players while this game process stays open.
 *
 * <p>While a detached server is running the host can come back to it in three ways, all of which
 * end up in {@link #rejoinDetached(Screen)}: clicking the world in the singleplayer list, clicking
 * the LAN entry in the multiplayer list, or connecting to the port by hand. The rejoin uses the
 * same in-process channel vanilla uses for singleplayer, so mods see an ordinary local join.
 */
public final class LanPersist implements ClientModInitializer {
	public static final String MOD_ID = "lanpersist";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static final long SHUTDOWN_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(60L);

	/** The detached server that is still running, or {@code null}. */
	private static volatile IntegratedServer detachedServer;
	/** Folder name of the detached server's world, used to recognise it in the world list. */
	private static volatile String detachedLevelId;
	/** Absolute path of the detached server's world folder. */
	private static volatile Path detachedWorldPath;
	/** A server that is currently being stopped on a background thread, or {@code null}. */
	private static volatile IntegratedServer stoppingServer;
	/** Set by the pause-menu button right before the client leaves the world. */
	private static volatile boolean detachRequested;

	/** Public no-arg constructor required so Fabric Loader can instantiate the client entrypoint. */
	public LanPersist() {
	}

	@Override
	public void onInitializeClient() {
		// Safety net for exit paths that do not go through Minecraft#exitWorldAndClose
		// (crash handlers call System.exit, which only runs shutdown hooks).
		Runtime.getRuntime().addShutdownHook(new Thread(LanPersist::shutdownDetached, "LAN Persist Shutdown"));
		LOGGER.info("LAN Persist ready");
	}

	/** Marks the upcoming world exit as "leave the client but keep the server running". */
	public static void requestDetach() {
		detachRequested = true;
	}

	/**
	 * Consumes a pending detach request. Only a published LAN server can be detached; anything else
	 * (no server, LAN not open) clears the request and returns {@code false} so vanilla proceeds.
	 */
	public static boolean consumeDetachRequest(IntegratedServer server) {
		if (!detachRequested) {
			return false;
		}

		detachRequested = false;
		if (server == null || !server.isPublished()) {
			return false;
		}

		detachedServer = server;
		detachedLevelId = levelIdOf(server);
		detachedWorldPath = worldPathOf(server);
		LOGGER.info("Keeping LAN server running on port {} after the host leaves", server.getPort());
		scheduleServerStateRestore(server);
		return true;
	}

	/**
	 * Some mods tear their server-side state down when the host's client disconnects, because in
	 * vanilla that always meant the server was going away too. Wait for the client teardown to finish
	 * and then let those mods rebuild it on their server thread. Several attempts, because mods clean
	 * up at slightly different moments during the disconnect.
	 */
	private static void scheduleServerStateRestore(IntegratedServer server) {
		long[] delays = {1000L, 3000L, 8000L, 15000L};

		Thread thread = new Thread(() -> {
			long elapsed = 0L;
			for (long delay : delays) {
				try {
					Thread.sleep(delay - elapsed);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					return;
				}

				elapsed = delay;
				try {
					server.execute(() -> CarpetCompat.restoreServerState(server));
				} catch (Throwable t) {
					LOGGER.warn("Could not schedule the server state restore", t);
				}
			}
		}, "LAN Persist Restore");
		thread.setDaemon(true);
		thread.start();
	}

	/** The LAN server that is running without a host, or {@code null}. */
	public static IntegratedServer getDetachedServer() {
		return detachedServer;
	}

	/** True when {@code path} is the world folder of the running detached server. */
	public static boolean isDetachedWorldPath(Path path) {
		Path detached = detachedWorldPath;
		if (detachedServer == null || detached == null || path == null) {
			return false;
		}

		try {
			return detached.equals(path.toAbsolutePath().normalize());
		} catch (Throwable t) {
			return false;
		}
	}

	/** True when {@code levelId} is the world of the running detached server. */
	public static boolean isDetachedLevel(String levelId) {
		String detachedLevel = detachedLevelId;
		return detachedServer != null && detachedLevel != null && levelId != null
				&& detachedLevel.equalsIgnoreCase(levelId);
	}

	/**
	 * True while a detached server is still running and {@code server} is either that server or the
	 * {@code null} some mods pass when the client disconnects. Used to stop mods from tearing down
	 * server-side state just because the host's client left.
	 */
	public static boolean isDetachedServerRunning(MinecraftServer server) {
		IntegratedServer detached = detachedServer;
		return detached != null && (server == null || server == detached);
	}

	/** True when {@code server} is the running detached server. */
	public static boolean isDetachedServer(IntegratedServer server) {
		IntegratedServer detached = detachedServer;
		return detached != null && detached == server;
	}

	/** True when {@code address} points at this machine's own detached LAN server. */
	public static boolean isOwnDetachedServer(ServerAddress address) {		IntegratedServer detached = detachedServer;
		return detached != null && address.getPort() == detached.getPort() && isLocalAddress(address.getHost());
	}

	/**
	 * Rejoins the detached server through the in-process channel, exactly the way vanilla connects
	 * the host to a freshly started singleplayer world. The client does not own the server afterwards
	 * (it stays detached), so leaving again keeps the server running.
	 *
	 * @param parent screen to return to if the connection fails
	 * @return {@code false} when there is nothing to rejoin
	 */
	public static boolean rejoinDetached(Screen parent) {
		IntegratedServer server = detachedServer;
		Minecraft minecraft = Minecraft.getInstance();
		if (server == null || !server.isRunning() || server.isShutdown() || minecraft.level != null) {
			return false;
		}

		LOGGER.info("Rejoining the detached LAN server through the local channel");
		// Make sure server-side state mods dropped when the host left is back before the login starts.
		try {
			server.executeBlocking(() -> CarpetCompat.restoreServerState(server));
		} catch (Throwable t) {
			LOGGER.warn("Could not restore server-side state before rejoining", t);
		}

		minecraft.disconnectWithProgressScreen(false);
		minecraft.prepareForMultiplayer();
		minecraft.gui.setScreen(new GenericMessageScreen(Component.translatable("connect.connecting")));

		SocketAddress address = server.getConnection().startMemoryChannel();
		Connection connection = Connection.connectToLocalServer(address);
		connection.initiateServerboundPlayConnection(address.toString(), 0, new ClientHandshakePacketListenerImpl(
				connection, minecraft, null, parent, false, null, status -> {
		}, new LevelLoadTracker(), null));
		connection.send(new ServerboundHelloPacket(minecraft.getUser().getName(), minecraft.getUser().getProfileId()));

		MinecraftAccessor accessor = (MinecraftAccessor) minecraft;
		accessor.lanpersist$setPendingConnection(connection);
		accessor.lanpersist$setLocalServer(true);
		// Hand the server back to the client so the pause menu offers the world and LAN options again.
		accessor.lanpersist$setSingleplayerServer(server);
		scheduleOperatorGrant(server, minecraft.getGameProfile());
		return true;
	}

	/**
	 * Gives the host operator permissions once they are back in the world, so the world options screen
	 * lets them change LAN settings, game mode and commands like they could before leaving.
	 */
	private static void scheduleOperatorGrant(IntegratedServer server, GameProfile profile) {
		Thread thread = new Thread(() -> {
			for (int attempt = 0; attempt < 600; attempt++) {
				if (server.isShutdown()) {
					return;
				}

				try {
					Thread.sleep(100L);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					return;
				}

				if (server.getPlayerList().getPlayer(profile.id()) == null) {
					continue;
				}

				server.execute(() -> {
					try {
						NameAndId host = new NameAndId(profile);
						if (!server.getPlayerList().isOp(host)) {
							server.getPlayerList().op(host);
							LOGGER.info("Granted operator permissions to the host");
						}

						ServerPlayer online = server.getPlayerList().getPlayer(profile.id());
						if (online != null) {
							server.getPlayerList().sendPlayerPermissionLevel(online);
						}
					} catch (Throwable t) {
						LOGGER.warn("Could not grant operator permissions to the host", t);
					}
				});
				return;
			}
		}, "LAN Persist Operator");
		thread.setDaemon(true);
		thread.start();
	}

	/** Opens the status page of the running detached server. */
	public static void openStatusScreen(Screen parent) {
		if (detachedServer != null) {
			Minecraft.getInstance().gui.setScreen(new LanStatusScreen(parent));
		}
	}

	/**
	 * Saves and stops the detached server without blocking the render thread.
	 *
	 * @param onStopped run on the client thread once the server thread has finished
	 */
	public static void stopDetachedAsync(Runnable onStopped) {
		IntegratedServer server = detachedServer;
		if (server == null) {
			onStopped.run();
			return;
		}

		detachedServer = null;
		stoppingServer = server;

		Thread thread = new Thread(() -> {
			haltAndWait(server);
			stoppingServer = null;
			Minecraft.getInstance().execute(onStopped);
		}, "LAN Persist Stop");
		thread.setDaemon(true);
		thread.start();
	}

	/** Saves and stops the detached server, blocking until it has shut down. Used when the game exits. */
	public static void shutdownDetached() {
		IntegratedServer stopping = stoppingServer;
		if (stopping != null) {
			waitUntilShutdown(stopping);
		}

		IntegratedServer server = detachedServer;
		detachedServer = null;
		if (server != null) {
			haltAndWait(server);
		}
	}

	private static Path worldPathOf(IntegratedServer server) {
		try {
			return server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
		} catch (Throwable t) {
			LOGGER.warn("Could not read the world path of the LAN server", t);
			return null;
		}
	}

	private static String levelIdOf(IntegratedServer server) {
		try {
			// LevelResource.ROOT resolves to "<world>/.", so normalise first and then walk up to the
			// folder directly below the game's saves directory, which is the level id the world list uses.
			Path world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
			Path saves = server.getServerDirectory().toAbsolutePath().normalize().resolve("saves");
			Path current = world;
			while (current != null && !saves.equals(current.getParent())) {
				current = current.getParent();
			}

			Path fileName = (current == null ? world : current).getFileName();
			return fileName == null ? null : fileName.toString();
		} catch (Throwable t) {
			LOGGER.warn("Could not read the level id of the LAN server", t);
			return null;
		}
	}

	private static boolean isLocalAddress(String host) {
		if (host == null) {
			return false;
		}

		String name = host.toLowerCase(Locale.ROOT);
		if (name.equals("localhost") || name.equals("127.0.0.1") || name.equals("::1") || name.equals("0.0.0.0")) {
			return true;
		}

		try {
			InetAddress target = InetAddress.getByName(host);
			if (target.isLoopbackAddress()) {
				return true;
			}

			Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
			while (interfaces.hasMoreElements()) {
				Enumeration<InetAddress> addresses = interfaces.nextElement().getInetAddresses();
				while (addresses.hasMoreElements()) {
					if (addresses.nextElement().equals(target)) {
						return true;
					}
				}
			}
		} catch (Throwable ignored) {
			// Not a local address we can recognise.
		}

		return false;
	}

	private static void haltAndWait(IntegratedServer server) {
		LOGGER.info("Saving and stopping the detached LAN server");
		try {
			server.halt(false);
		} catch (Throwable t) {
			LOGGER.error("Failed to halt the detached LAN server", t);
		}

		waitUntilShutdown(server);
	}

	private static void waitUntilShutdown(IntegratedServer server) {
		long deadline = System.nanoTime() + SHUTDOWN_TIMEOUT_NANOS;

		try {
			while (!server.isShutdown() && System.nanoTime() < deadline) {
				Thread.sleep(50L);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}

		if (!server.isShutdown()) {
			LOGGER.warn("Detached LAN server did not shut down within 60 seconds");
		} else {
			LOGGER.info("Detached LAN server stopped");
		}
	}
}
