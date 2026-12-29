package net.sevenstars.middleearth.gui.lapidarytable;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Drawable;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.Selectable;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/**
 * What the Lapidary Table and Gem Study Bench screens share: one fixed board size, shrunk as a whole to fit small
 * windows, with the ink colours and side-panel text helpers both boards draw with.
 */
@Environment(EnvType.CLIENT)
abstract class LapidaryScreenBase<H extends LapidaryHandlerBase> extends HandledScreen<H> {
    static final int WIDTH = 248;
    static final int HEIGHT = 260;
    static final int BOARD_X = 84;
    static final int BOARD_Y = 90;
    static final int PANEL_X = 164;
    private static final int TEXT_BOTTOM = 156;
    private static final int PANEL_TEXT_WIDTH = 70;
    private static final float COST_WIDTH = 72F;
    private static final float MAX_FRAME_SECONDS = 0.1F;

    static final int COLOR_LABEL = 0xFF404040;
    static final int INK = 0xFF3B2A1A;
    static final int INK_DIM = 0xFF7A6448;
    static final int INK_GOOD = 0xFF2F6B1F;
    static final int INK_BAD = 0xFF9E2B25;

    protected final LapidaryParticles particles = new LapidaryParticles();
    private long lastFrame;
    private float fit = 1.0F;

    LapidaryScreenBase(H handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        backgroundWidth = WIDTH;
        backgroundHeight = HEIGHT;
        titleX = 8;
        titleY = 4;
        playerInventoryTitleX = LapidaryHandlerBase.INVENTORY_X;
        playerInventoryTitleY = LapidaryHandlerBase.INVENTORY_Y - 10;
    }

    int left() {
        return x;
    }

    int top() {
        return y;
    }

    <T extends Element & Drawable & Selectable> T add(T widget) {
        return addDrawableChild(widget);
    }

    void click(int id) {
        client.interactionManager.clickButton(handler.syncId, id);
    }

    void playClick(float pitch) {
        client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, pitch, 0.35F));
    }

    /** Scales the virtual screen so the whole board fits, then lays out at that size. */
    @Override
    protected void init() {
        int realWidth = client.getWindow().getScaledWidth();
        int realHeight = client.getWindow().getScaledHeight();
        fit = Math.min(1.0F, Math.min((float) realWidth / WIDTH, (float) realHeight / HEIGHT));
        width = (int) Math.ceil(realWidth / fit);
        height = (int) Math.ceil(realHeight / fit);
        super.init();
    }

    float fit() {
        return fit;
    }

    /** Draws text wrapped to the side panel, clipped above the inventory; returns the y below it. */
    int wrapped(DrawContext context, Text text, int tx, int ty, int color) {
        for (var line : textRenderer.wrapLines(text, PANEL_TEXT_WIDTH)) {
            if (ty <= TEXT_BOTTOM) {
                context.drawText(textRenderer, line, tx, ty, color, false);
            }
            ty += 10;
        }
        return ty;
    }

    /** The XP level cost line, shrunk to fit the panel and kept centred on its line. */
    void drawCost(DrawContext context, int cost, boolean affordable, int px, int line) {
        Text text = Text.translatable(cost == 1 ? "gui.middle-earth.lapidary.xp_cost_one"
            : "gui.middle-earth.lapidary.xp_cost", cost);
        float scale = Math.min(1F, COST_WIDTH / textRenderer.getWidth(text));
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(px, line + (1 - scale) * 4);
        context.getMatrices().scale(scale);
        context.drawText(textRenderer, text, 0, 0, affordable ? INK_GOOD : INK_BAD, false);
        context.getMatrices().popMatrix();
    }

    boolean isOverHelp(double mouseX, double mouseY) {
        return mouseX >= x + PANEL_X + 64 && mouseX < x + PANEL_X + 76 && mouseY >= y + 1 && mouseY < y + 14;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        context.getMatrices().pushMatrix();
        context.getMatrices().scale(fit);
        super.renderBackground(context, (int) (mouseX / fit), (int) (mouseY / fit), deltaTicks);
        context.getMatrices().popMatrix();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        context.getMatrices().pushMatrix();
        context.getMatrices().scale(fit);
        int fx = (int) (mouseX / fit), fy = (int) (mouseY / fit);
        long now = Util.getMeasuringTimeNano();
        float seconds = lastFrame == 0 ? 0 : Math.min(MAX_FRAME_SECONDS, (now - lastFrame) / 1.0E9F);
        lastFrame = now;
        frame(seconds);
        particles.update(seconds);
        super.render(context, fx, fy, deltaTicks);
        drawMouseoverTooltip(context, fx, fy);
        drawBoardTooltips(context, fx, fy);
        context.drawDeferredElements();
        context.getMatrices().popMatrix();
    }

    /** Advances the board's animation by {@code seconds}. */
    protected abstract void frame(float seconds);

    /** Tooltips the board draws over the slots; none by default. */
    protected void drawBoardTooltips(DrawContext context, int mouseX, int mouseY) {
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        context.drawText(textRenderer, title, titleX, titleY, COLOR_LABEL, false);
        context.drawText(textRenderer, playerInventoryTitle, playerInventoryTitleX, playerInventoryTitleY,
            COLOR_LABEL, false);
    }
}
