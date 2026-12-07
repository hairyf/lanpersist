package dev.lanpersist.gui;

import dev.lanpersist.LanPersist;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Status page of the detached LAN server, opened from the title-screen chip. It is an ordinary
 * menu screen, so it gets the same dimmed, blurred background as the vanilla options screen.
 */
public class LanStatusScreen extends Screen {
	private static final int TEXT_WIDTH = 260;
	private static final int BUTTON_WIDTH = 200;

	private final Screen parent;

	public LanStatusScreen(Screen parent) {
		super(Component.translatable("lanpersist.popup.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		IntegratedServer server = LanPersist.getDetachedServer();

		LinearLayout layout = LinearLayout.vertical().spacing(8);
		layout.defaultCellSetting().alignHorizontallyCenter();
		layout.addChild(new StringWidget(this.title.copy().withStyle(ChatFormatting.BOLD), this.font));
		if (server != null) {
			layout.addChild(new StringWidget(Component.translatable("lanpersist.popup.world", server.getWorldData().getLevelName()), this.font));
			layout.addChild(new StringWidget(Component.translatable("lanpersist.popup.port", String.valueOf(server.getPort())), this.font));
			layout.addChild(new StringWidget(Component.translatable("lanpersist.popup.players", String.valueOf(server.getPlayerCount())), this.font));
		}

		layout.addChild(new MultiLineTextWidget(Component.translatable("lanpersist.popup.hint"), this.font)
				.setMaxWidth(TEXT_WIDTH).setCentered(true));
		layout.addChild(Button.builder(Component.translatable("lanpersist.popup.stop"), button -> this.confirmStop())
				.width(BUTTON_WIDTH).build());
		layout.addChild(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
				.width(BUTTON_WIDTH).build());

		layout.arrangeElements();
		FrameLayout.centerInRectangle(layout, this.getRectangle());
		layout.visitWidgets(this::addRenderableWidget);
	}

	private void confirmStop() {
		this.minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
			if (confirmed) {
				this.minecraft.gui.setScreen(new GenericMessageScreen(Component.translatable("lanpersist.message.stopping")));
				LanPersist.stopDetachedAsync(() -> this.minecraft.gui.setScreen(new TitleScreen()));
			} else {
				this.minecraft.gui.setScreen(this);
			}
		}, Component.translatable("lanpersist.confirm.stop.title"), Component.translatable("lanpersist.confirm.stop.message")));
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(this.parent);
	}
}
