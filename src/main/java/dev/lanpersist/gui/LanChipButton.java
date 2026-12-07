package dev.lanpersist.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * A vanilla button with a small green "running" dot in front of the label. Used as the title-screen
 * indicator for a detached LAN server.
 */
public class LanChipButton extends Button {
	private static final int DOT_SIZE = 4;
	private static final int DOT_MARGIN_LEFT = 7;
	private static final int TEXT_GAP = 5;
	private static final int DOT_COLOR = 0xFF55E06A;

	public LanChipButton(int x, int y, int width, int height, Component message, OnPress onPress) {
		super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
	}

	/** Width needed for the given label, including the dot. */
	public static int widthFor(Font font, Component message) {
		return DOT_MARGIN_LEFT + DOT_SIZE + TEXT_GAP + font.width(message) + 8;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		this.extractDefaultSprite(graphics);

		int dotX = this.getX() + DOT_MARGIN_LEFT;
		int dotY = this.getY() + (this.getHeight() - DOT_SIZE) / 2;
		graphics.fill(dotX + 1, dotY, dotX + DOT_SIZE - 1, dotY + DOT_SIZE, DOT_COLOR);
		graphics.fill(dotX, dotY + 1, dotX + DOT_SIZE, dotY + DOT_SIZE - 1, DOT_COLOR);

		int textX = dotX + DOT_SIZE + TEXT_GAP;
		int textY = this.getY() + (this.getHeight() - 9) / 2;
		graphics.textRendererForWidget(this, GuiGraphicsExtractor.HoveredTextEffects.NONE)
				.accept(textX, textY, this.getMessage());
	}
}
