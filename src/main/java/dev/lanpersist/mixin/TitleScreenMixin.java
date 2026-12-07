package dev.lanpersist.mixin;

import dev.lanpersist.LanPersist;
import dev.lanpersist.gui.LanChipButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
	private TitleScreenMixin() {
		super(Component.empty());
	}

	/**
	 * While a detached LAN server is running, shows a small chip in the bottom-left corner with a
	 * green dot and the port. Clicking it opens the status page.
	 */
	@Inject(method = "init()V", at = @At("TAIL"))
	private void lanpersist$showDetachedServer(CallbackInfo ci) {
		IntegratedServer server = LanPersist.getDetachedServer();
		if (server == null) {
			return;
		}

		Component label = Component.translatable("lanpersist.chip.running", String.valueOf(server.getPort()));
		int width = Math.max(56, LanChipButton.widthFor(this.font, label));
		int x = 4;
		int y = this.height - 24;
		this.addRenderableWidget(new LanChipButton(x, y, width, 20, label, button -> LanPersist.openStatusScreen(this)));
	}
}
