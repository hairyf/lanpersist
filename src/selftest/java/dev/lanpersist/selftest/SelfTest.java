package dev.lanpersist.selftest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import dev.lanpersist.LanPersist;
import dev.lanpersist.gui.LanStatusScreen;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Automated end-to-end check of the LAN Persist mod, driven inside a real client.
 *
 * <p>Only active when the game is started with {@code -Dlanpersist.selftest=<output directory>}.
 * With {@code -Dlanpersist.selftest.existingWorld=true} it opens the world folder
 * {@code saves/lanpersist-selftest} instead of creating a fresh one, which is how modpacks are tested.
 */
public final class SelfTest implements ClientModInitializer {
	private static final Logger LOGGER = LoggerFactory.getLogger("lanpersist-selftest");
	private static final String LEVEL_ID = "lanpersist-selftest";
	private static final int PORT = 25599;

	private final List<String> report = new ArrayList<>();
	private Path reportFile;
	private int failures;

	@Override
	public void onInitializeClient() {
		String output = System.getProperty("lanpersist.selftest");
		if (output == null || output.isEmpty()) {
			return;
		}

		this.reportFile = Path.of(output, "selftest-report.txt");
		Thread thread = new Thread(this::run, "LAN Persist SelfTest");
		thread.setDaemon(true);
		thread.start();
	}

	private void run() {
		try {
			Files.createDirectories(this.reportFile.getParent());
			log("=== LAN Persist self-test (existing world: " + Boolean.getBoolean("lanpersist.selftest.existingWorld") + ") ===");

			Minecraft mc = Minecraft.getInstance();
			// A fresh game directory shows the accessibility onboarding screen first.
			check("client finished loading", waitFor(() -> mc.gui != null && mc.gui.screen() != null, 300_000L));

			openOrCreateWorld(mc);
			check("entered the world", waitFor(() -> mc.level != null && mc.player != null && mc.getSingleplayerServer() != null, 900_000L));
			IntegratedServer firstServer = mc.getSingleplayerServer();
			check("server thread is running", firstServer != null && firstServer.isRunning() && !firstServer.isShutdown());

			// The pause menu must stay vanilla while LAN is closed.
			check("no keep-running button before LAN is opened", !hasButton(openPauseMenu(mc), Component.translatable("lanpersist.button.keep_running")));

			boolean published = onClient(() -> firstServer.publishServer(MinecraftServer.MultiplayerScope.LAN, PORT));
			check("published LAN on port " + PORT, published && firstServer.isPublished() && firstServer.getPort() == PORT);
			check("server has the host online", waitFor(() -> firstServer.getPlayerCount() == 1, 30_000L));

			// The button appears exactly when the world is open to LAN.
			check("keep-running button present after LAN is opened", hasButton(openPauseMenu(mc), Component.translatable("lanpersist.button.keep_running")));
			onClientRun(() -> mc.gui.setScreen(null));

			// Regression: the vanilla quit button must still stop the server as before.
			log("leaving the world through the vanilla quit path");
			onClientRun(() -> mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE));
			check("vanilla quit returned to the title screen", waitFor(() -> mc.level == null && mc.gui.screen() instanceof TitleScreen, 60_000L));
			check("vanilla quit stopped the server", waitFor(firstServer::isShutdown, 60_000L));
			check("mod holds no server after a vanilla quit", LanPersist.getDetachedServer() == null);

			// Reopen the same world for the detach run.
			onClientRun(() -> mc.createWorldOpenFlows().openWorld(LEVEL_ID, () -> {
			}));
			check("reopened the world", waitFor(() -> mc.level != null && mc.player != null && mc.getSingleplayerServer() != null, 900_000L));
			IntegratedServer server = mc.getSingleplayerServer();
			published = onClient(() -> server.publishServer(MinecraftServer.MultiplayerScope.LAN, PORT));
			check("published LAN again", published && server.isPublished());
			check("server has the host online again", waitFor(() -> server.getPlayerCount() == 1, 30_000L));

			detach(mc);
			check("client returned to title screen", waitFor(() -> mc.level == null && mc.player == null && mc.gui.screen() instanceof TitleScreen, 60_000L));
			check("mod holds the detached server", LanPersist.getDetachedServer() == server);
			check("client no longer owns the server", mc.getSingleplayerServer() == null);
			check("server thread still alive", server.isRunning() && !server.isShutdown());
			check("host was removed from the server", waitFor(() -> server.getPlayerCount() == 0, 30_000L));

			int emptyTicksBefore = server.getTickCount();
			boolean pausedWhenEmpty = server.isPaused();
			Thread.sleep(3000L);
			log("while empty: isPaused=" + pausedWhenEmpty + ", ticks " + emptyTicksBefore + " -> " + server.getTickCount()
					+ " (vanilla behaviour is to pause with nobody online)");

			// The singleplayer list must still offer the world that is running in the background.
			logWorldList(mc, LEVEL_ID);

			check("title screen shows the chip", hasButton(onClient(() -> mc.gui.screen()),
					Component.translatable("lanpersist.chip.running", String.valueOf(PORT))));			onClientRun(() -> LanPersist.openStatusScreen(mc.gui.screen()));
			check("chip opens the status page", onClient(() -> mc.gui.screen() instanceof LanStatusScreen));
			onClientRun(() -> mc.gui.setScreen(new TitleScreen()));

			// Path 1: the in-process rejoin used by the world list and the server list.
			log("rejoining through the local channel");
			onClientRun(() -> LanPersist.rejoinDetached(new TitleScreen()));
			check("host rejoined", waitFor(() -> mc.level != null && mc.player != null && mc.getConnection() != null
					&& mc.getConnection().getConnection().isConnected(), 120_000L));
			check("rejoin used the in-process channel", onClient(() -> mc.getConnection().getConnection().isMemoryConnection()));
			check("server sees exactly one player", waitFor(() -> server.getPlayerCount() == 1, 30_000L));
			String hostName = mc.getUser().getName();
			check("host is online under the same name (" + hostName + ")", server.getPlayerList().getPlayer(hostName) != null);
			check("host keeps the same UUID", onClient(() -> mc.player != null && server.getPlayerList().getPlayer(mc.player.getUUID()) != null));
			check("client owns the server again after rejoining", mc.getSingleplayerServer() == server);
			check("host is operator after rejoining", waitFor(
					() -> server.getPlayerList().isOp(new NameAndId(mc.getGameProfile())), 30_000L));
			leave(mc, server, "left after the first rejoin");

			// Path 2: clicking the world in the singleplayer list.
			log("clicking the world in the singleplayer list");
			onClientRun(() -> mc.createWorldOpenFlows().openWorld(LEVEL_ID, () -> {
			}));
			check("world list click rejoined", waitFor(() -> mc.level != null && mc.player != null && mc.getConnection() != null
					&& mc.getConnection().getConnection().isConnected(), 120_000L));
			check("server sees the host again", waitFor(() -> server.getPlayerCount() == 1, 30_000L));
			check("client owns the server again after the world list click", mc.getSingleplayerServer() == server);
			leave(mc, server, "left after the world list click");

			// Path 3: clicking the LAN entry in the multiplayer list (a loopback TCP connect).
			log("clicking the LAN entry in the multiplayer list");
			onClientRun(() -> ConnectScreen.startConnecting(new TitleScreen(), mc, new ServerAddress("127.0.0.1", PORT),
					new ServerData("LAN Persist SelfTest", "127.0.0.1:" + PORT, ServerData.Type.OTHER), false, null));
			check("server list click rejoined", waitFor(() -> mc.level != null && mc.player != null && mc.getConnection() != null
					&& mc.getConnection().getConnection().isConnected(), 120_000L));
			check("server list click used the in-process channel", onClient(() -> mc.getConnection().getConnection().isMemoryConnection()));
			check("server sees the host after the server list click", waitFor(() -> server.getPlayerCount() == 1, 30_000L));
			leave(mc, server, "left after the server list click");

			onClientRun(() -> LanPersist.stopDetachedAsync(() -> {
			}));
			check("server shut down after stop", waitFor(server::isShutdown, 120_000L));
			check("mod released the server", LanPersist.getDetachedServer() == null);
			check("world was saved", Files.exists(mc.gameDirectory.toPath().resolve("saves").resolve(LEVEL_ID).resolve("level.dat")));
		} catch (Throwable t) {
			failures++;
			log("EXCEPTION: " + t);
			for (StackTraceElement element : t.getStackTrace()) {
				log("    at " + element);
			}
		}

		log("=== result: " + (failures == 0 ? "PASS" : "FAIL (" + failures + " failed checks)") + " ===");
		writeReport();

		try {
			onClientRun(() -> Minecraft.getInstance().stop());
		} catch (Throwable ignored) {
			System.exit(failures == 0 ? 0 : 1);
		}
	}

	/** Reads the same level summaries the singleplayer world list uses, and reports what it sees. */
	private void logWorldList(Minecraft mc, String levelId) throws Exception {
		try {
			LevelStorageSource source = mc.getLevelSource();
			List<LevelSummary> summaries = source.loadLevelSummaries(source.findLevelCandidates()).join();
			log("singleplayer list sees " + summaries.size() + " world(s)");
			for (LevelSummary summary : summaries) {
				log("  id=" + summary.getLevelId() + " name=" + summary.getLevelName()
						+ " locked=" + summary.isLocked() + " compatible=" + summary.isCompatible()
						+ " kind=" + summary.getClass().getSimpleName());
			}

			check("detached world is still listed in the singleplayer list",
					summaries.stream().anyMatch(summary -> levelId.equals(summary.getLevelId())));
		} catch (Throwable t) {
			failures++;
			log("EXCEPTION while reading the world list: " + t);
		}
	}

	private void leave(Minecraft mc, IntegratedServer server, String what) throws Exception {		onClientRun(() -> mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE));
		check("client " + what, waitFor(() -> mc.level == null && mc.player == null, 60_000L));
		check("server still alive after the host " + what, server.isRunning() && !server.isShutdown());
		check("server is empty after the host " + what, waitFor(() -> server.getPlayerCount() == 0, 30_000L));
		check("client handed the server back after " + what, mc.getSingleplayerServer() == null);
	}

	private void openOrCreateWorld(Minecraft mc) throws Exception {
		if (Boolean.getBoolean("lanpersist.selftest.existingWorld")) {
			log("opening existing world '" + LEVEL_ID + "'");
			onClientRun(() -> mc.createWorldOpenFlows().openWorld(LEVEL_ID, () -> {
			}));
			return;
		}

		log("creating world '" + LEVEL_ID + "'");
		onClientRun(() -> {
			LevelSettings settings = new LevelSettings("LAN Persist SelfTest", GameType.SURVIVAL,
					new LevelSettings.DifficultySettings(Difficulty.NORMAL, false, false), false, WorldDataConfiguration.DEFAULT);
			mc.createWorldOpenFlows().createFreshLevel(LEVEL_ID, settings, WorldOptions.defaultWithRandomSeed(),
					registries -> WorldPresets.createNormalWorldDimensions(registries), new TitleScreen());
		});
	}

	private Screen openPauseMenu(Minecraft mc) throws Exception {
		onClientRun(() -> mc.gui.setScreen(new PauseScreen(true)));
		waitFor(() -> mc.gui.screen() instanceof PauseScreen, 10_000L);
		return onClient(() -> mc.gui.screen());
	}

	private void detach(Minecraft mc) throws Exception {
		log("leaving the world through the detach path");
		onClientRun(() -> {
			LanPersist.requestDetach();
			mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
		});
	}

	private static boolean hasButton(Screen screen, Component expected) {
		if (screen == null) {
			return false;
		}

		String text = expected.getString();
		for (GuiEventListener child : screen.children()) {
			if (child instanceof AbstractWidget widget && text.equals(widget.getMessage().getString())) {
				return true;
			}
		}

		return false;
	}

	private static <T> T onClient(Supplier<T> supplier) throws Exception {
		CompletableFuture<T> future = new CompletableFuture<>();
		Minecraft.getInstance().execute(() -> {
			try {
				future.complete(supplier.get());
			} catch (Throwable t) {
				future.completeExceptionally(t);
			}
		});
		return future.get(120, TimeUnit.SECONDS);
	}

	private static void onClientRun(Runnable runnable) throws Exception {
		onClient(() -> {
			runnable.run();
			return null;
		});
	}

	private static boolean waitFor(BooleanSupplier condition, long timeoutMs) throws InterruptedException {
		long deadline = System.currentTimeMillis() + timeoutMs;
		while (System.currentTimeMillis() < deadline) {
			if (condition.getAsBoolean()) {
				return true;
			}

			Thread.sleep(100L);
		}

		return condition.getAsBoolean();
	}

	private void check(String description, boolean ok) {
		if (!ok) {
			failures++;
		}

		log((ok ? "[ok]   " : "[FAIL] ") + description);
	}

	private void log(String line) {
		LOGGER.info("{}", line);
		this.report.add(line);
	}

	private void writeReport() {
		try {
			Files.write(this.reportFile, this.report, StandardCharsets.UTF_8);
		} catch (IOException e) {
			LOGGER.error("Could not write the self-test report", e);
		}
	}
}
