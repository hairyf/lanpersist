package dev.lanpersist.mixin;

import dev.lanpersist.LanPersist;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Shadow
	private IntegratedServer singleplayerServer;

	/**
	 * When the player asked to keep the server running, hand the integrated server over to the mod
	 * and let vanilla tear down only the client side. With the field cleared, the vanilla code below
	 * finds no server to halt and returns to the title screen immediately, while the server thread
	 * keeps running and the other LAN players stay connected.
	 *
	 * <p>The same happens when the player leaves a world they had already rejoined: the server is
	 * still the detached one, so quitting it goes back to "running in the background" instead of
	 * silently stopping it. Use the status page to stop the server for real.
	 */
	@Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"), cancellable = true)
	private void lanpersist$keepServerRunning(Screen screen, boolean keepResourcePacks, boolean stopSound, CallbackInfo ci) {
		IntegratedServer server = this.singleplayerServer;
		boolean keepRunning = LanPersist.consumeDetachRequest(server) || LanPersist.isDetachedServer(server);
		if (!keepRunning) {
			return;
		}

		this.singleplayerServer = null;
		((Minecraft) (Object) this).disconnect(screen, keepResourcePacks, stopSound);
		ci.cancel();
	}

	/** Closing the game saves and stops the detached server, so the process can exit cleanly. */
	@Inject(method = "exitWorldAndClose()V", at = @At("HEAD"))
	private void lanpersist$stopDetachedServerOnExit(CallbackInfo ci) {
		LanPersist.shutdownDetached();
	}
}
