package dev.lanpersist;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;

/**
 * Carpet keeps server-side state (its script server) in a static field and drops it whenever it
 * believes the server closed. In vanilla that is always correct, because the integrated server dies
 * together with the host's client. With a detached LAN server the server keeps running, so that state
 * has to be rebuilt, otherwise the next player to join crashes inside Carpet.
 *
 * <p>Everything here is reflection and only runs when Carpet is installed, so the mod does not depend
 * on it. It is deliberately written as "rebuild if missing" instead of trying to catch every code path
 * that clears the field: whatever cleared it, the server is usable again afterwards.
 */
final class CarpetCompat {
	private static Boolean present;

	private CarpetCompat() {
	}

	static boolean isPresent() {
		if (present == null) {
			try {
				present = FabricLoader.getInstance().isModLoaded("carpet");
			} catch (Throwable t) {
				present = false;
			}
		}

		return present;
	}

	/** Runs on the server thread. Recreates Carpet's server-side state when it went missing. */
	static void restoreServerState(MinecraftServer server) {
		if (!isPresent() || server == null) {
			return;
		}

		try {
			Class<?> carpetServer = Class.forName("carpet.CarpetServer");
			Field scriptServer = carpetServer.getField("scriptServer");
			if (scriptServer.get(null) != null) {
				return;
			}

			LanPersist.LOGGER.info("Restoring Carpet's server-side state after the host left");

			// Preferred: Carpet's own initialisation path, which also registers the script server on
			// the server instance.
			try {
				carpetServer.getMethod("onServerLoaded", MinecraftServer.class).invoke(null, server);
				carpetServer.getMethod("onServerLoadedWorlds", MinecraftServer.class).invoke(null, server);
			} catch (Throwable t) {
				LanPersist.LOGGER.warn("Carpet's own initialisation failed, creating the script server directly", t);
			}

			if (scriptServer.get(null) != null) {
				return;
			}

			createScriptServerDirectly(server, scriptServer);
		} catch (Throwable t) {
			LanPersist.LOGGER.warn("Could not restore Carpet's server-side state", t);
		}
	}

	private static void createScriptServerDirectly(MinecraftServer server, Field scriptServer) throws Exception {
		Class<?> scriptServerClass = Class.forName("carpet.script.CarpetScriptServer");
		Object instance = scriptServerClass.getConstructor(MinecraftServer.class).newInstance(server);
		scriptServer.set(null, instance);

		// The server holds its own reference, used by Carpet's own mixins and extensions.
		Class<?> carpetExternal = Class.forName("carpet.script.external.Carpet");
		Method addScriptServer = carpetExternal.getMethod("MinecraftServer_addScriptServer", MinecraftServer.class, scriptServerClass);
		addScriptServer.invoke(null, server, instance);
		LanPersist.LOGGER.info("Created a fresh Carpet script server for the detached world");
	}
}
