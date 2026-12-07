package dev.lanpersist.mixin;

import dev.lanpersist.LanPersist;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin {
	/**
	 * Clicking this machine's own detached LAN server in the multiplayer list joins it through the
	 * in-process channel instead of a loopback TCP connection. A loopback join looks like a remote
	 * client to server-side mods and several of them refuse it.
	 */
	@Inject(method = "startConnecting", at = @At("HEAD"), cancellable = true)
	private static void lanpersist$rejoinOwnServer(Screen parent, Minecraft minecraft, ServerAddress hostAndPort,
			ServerData data, boolean isQuickPlay, TransferState transferState, CallbackInfo ci) {
		if (minecraft.level != null || !LanPersist.isOwnDetachedServer(hostAndPort)) {
			return;
		}

		if (LanPersist.rejoinDetached(parent)) {
			ci.cancel();
		}
	}
}
