package dev.lanpersist.mixin;

import dev.lanpersist.LanPersist;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldOpenFlows.class)
public abstract class WorldOpenFlowsMixin {
	/**
	 * Clicking the world of the running detached server in the singleplayer list joins it instead of
	 * trying to open it a second time. Always cancelled for that world: the folder is locked by the
	 * running server, so letting vanilla proceed would only fail with a lock error and an empty screen.
	 *
	 * <p>Opening a <em>different</em> world while the server is still running would spin up a second
	 * integrated server, which several mods (Xaero's included) refuse hard. Ask first, then stop the
	 * running server and continue.
	 */
	@Inject(method = "openWorld(Ljava/lang/String;Ljava/lang/Runnable;)V", at = @At("HEAD"), cancellable = true)
	private void lanpersist$rejoinRunningWorld(String levelId, Runnable onCancel, CallbackInfo ci) {
		Minecraft minecraft = Minecraft.getInstance();

		if (LanPersist.isDetachedLevel(levelId)) {
			ci.cancel();
			LanPersist.rejoinDetached(minecraft.gui.screen());
			return;
		}

		if (LanPersist.getDetachedServer() == null) {
			return;
		}

		ci.cancel();
		Screen parent = minecraft.gui.screen();
		minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
			if (!confirmed) {
				minecraft.gui.setScreen(parent);
				return;
			}

			LanPersist.stopDetachedAsync(() -> minecraft.createWorldOpenFlows().openWorld(levelId, onCancel));
		}, Component.translatable("lanpersist.confirm.switch.title"), Component.translatable("lanpersist.confirm.switch.message"),
				Component.translatable("lanpersist.confirm.switch.yes"), CommonComponents.GUI_CANCEL));
	}
}
