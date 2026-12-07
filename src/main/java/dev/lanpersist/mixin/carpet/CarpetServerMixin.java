package dev.lanpersist.mixin.carpet;

import dev.lanpersist.LanPersist;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Carpet treats "the client disconnected" as "the server closed" and drops its server-side script
 * server, which makes the next player join fail. That is harmless in vanilla because the integrated
 * server always stops together with the host's client; while our detached server keeps running it
 * has to be skipped. Stopping the detached server for real still runs Carpet's cleanup.
 *
 * <p>Only applied when Carpet is installed, see {@code ConditionalMixinPlugin}.
 */
@Mixin(value = carpet.CarpetServer.class, remap = false)
public abstract class CarpetServerMixin {
	@Inject(method = "onServerClosed", at = @At("HEAD"), cancellable = true, remap = false)
	private static void lanpersist$keepScriptServerWhileDetached(MinecraftServer server, CallbackInfo ci) {
		if (LanPersist.isDetachedServerRunning(server)) {
			LanPersist.LOGGER.info("Keeping Carpet's script server alive while the LAN server keeps running");
			ci.cancel();
		}
	}
}
