package dev.lanpersist.mixin;

import dev.lanpersist.LanPersist;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ServerCommonPacketListenerImplMixin {
	@Shadow
	@Final
	protected MinecraftServer server;

	/**
	 * 26.3 stops the integrated server on its own as soon as the singleplayer owner logs out. That
	 * rule stays in force for normal quits; it is only skipped for the server the player explicitly
	 * asked to keep running, so the host can leave and come back through the server list.
	 */
	@Inject(method = "onDisconnect(Lnet/minecraft/network/DisconnectionDetails;)V", at = @At("HEAD"), cancellable = true)
	private void lanpersist$keepDetachedServerAlive(DisconnectionDetails details, CallbackInfo ci) {
		if (LanPersist.getDetachedServer() == this.server) {
			ci.cancel();
		}
	}
}
