package net.sevenstars.middleearth.gui.lapidarytable;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.KeyInput;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;

/** Gem Study Bench screen: the Refraction Reading ({@link RefractionBoard}). */
@Environment(EnvType.CLIENT)
public class GemStudyScreen extends LapidaryScreenBase<GemStudyScreenHandler> {
    static final Identifier BACKGROUND = Identifier.of(MiddleEarth.MOD_ID, "textures/gui/lapidary_table.png");

    private final RefractionBoard reading = new RefractionBoard(this, particles);

    public GemStudyScreen(GemStudyScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    @Override
    protected void init() {
        super.init();
        reading.init(x, y);
    }

    @Override
    protected void handledScreenTick() {
        super.handledScreenTick();
        reading.tick();
    }

    @Override
    protected void frame(float seconds) {
        reading.frame(seconds);
    }

    @Override
    protected void drawBoardTooltips(DrawContext context, int mouseX, int mouseY) {
        reading.drawTooltips(context, mouseX, mouseY);
    }

    @Override
    protected void drawBackground(DrawContext context, float deltaTicks, int mouseX, int mouseY) {
        context.drawTexture(RenderPipelines.GUI_TEXTURED, BACKGROUND, x, y, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);
        reading.drawBackground(context, x, y, mouseX, mouseY);
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        super.drawForeground(context, mouseX, mouseY);
        reading.drawPanel(context, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x() / fit();
        double mouseY = click.y() / fit();
        return reading.mouseClicked(mouseX, mouseY, click.button())
            || super.mouseClicked(new Click(mouseX, mouseY, click.buttonInfo()), doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        double mouseX = click.x() / fit();
        double mouseY = click.y() / fit();
        return reading.mouseDragged(mouseX, mouseY)
            || super.mouseDragged(new Click(mouseX, mouseY, click.buttonInfo()), deltaX / fit(), deltaY / fit());
    }

    @Override
    public boolean mouseReleased(Click click) {
        return reading.mouseReleased()
            || super.mouseReleased(new Click(click.x() / fit(), click.y() / fit(), click.buttonInfo()));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        mouseX /= fit();
        mouseY /= fit();
        return reading.mouseScrolled(mouseX, mouseY, verticalAmount)
            || super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        return reading.keyPressed(input.key()) || super.keyPressed(input);
    }
}
