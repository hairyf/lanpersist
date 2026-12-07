package dev.lanpersist.mixin;

import dev.lanpersist.LanPersist;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
	@Shadow
	private Button disconnectButton;

	private PauseScreenMixin(boolean showPauseMenu) {
		super(Component.empty());
	}

	/**
	 * Adds one button below the vanilla "Save and Quit to Title" button, and only while the world is
	 * actually open to LAN. Everything else in the menu is left exactly as vanilla built it.
	 */
	@Inject(method = "createPauseMenu()V", at = @At("TAIL"))
	private void lanpersist$addKeepRunningButton(CallbackInfo ci) {
		Minecraft minecraft = this.minecraft;
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null || !server.isPublished() || this.disconnectButton == null) {
			return;
		}

		Button button = Button.builder(Component.translatable("lanpersist.button.keep_running"), pressed -> {
			pressed.active = false;
			LanPersist.requestDetach();
			minecraft.getReportingContext().draftReportHandled(
					minecraft, this, () -> minecraft.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE), true);
		})
				.bounds(this.disconnectButton.getX(), this.disconnectButton.getY() + this.disconnectButton.getHeight() + 4,
						this.disconnectButton.getWidth(), 20)
				.tooltip(Tooltip.create(Component.translatable("lanpersist.button.keep_running.tooltip")))
				.build();
		this.addRenderableWidget(button);
	}
}
