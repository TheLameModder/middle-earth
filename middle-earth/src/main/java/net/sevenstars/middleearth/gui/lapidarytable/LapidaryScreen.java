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

/** Lapidary Table screen: the faceting cut on the wheel ({@link FacetingBench}). */
@Environment(EnvType.CLIENT)
public class LapidaryScreen extends LapidaryScreenBase<LapidaryScreenHandler> {
    static final Identifier BACKGROUND_FACETING = Identifier.of(MiddleEarth.MOD_ID, "textures/gui/lapidary_faceting.png");

    private final FacetingBench faceting = new FacetingBench(this, particles);

    public LapidaryScreen(LapidaryScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    @Override
    protected void init() {
        super.init();
        faceting.init(x, y);
        faceting.updateButtons();
    }

    @Override
    protected void handledScreenTick() {
        super.handledScreenTick();
        faceting.tick();
        faceting.updateButtons();
    }

    @Override
    protected void frame(float seconds) {
        faceting.frame(seconds);
    }

    @Override
    protected void drawBackground(DrawContext context, float deltaTicks, int mouseX, int mouseY) {
        context.drawTexture(RenderPipelines.GUI_TEXTURED, BACKGROUND_FACETING, x, y, 0, 0, WIDTH, HEIGHT,
            LapidaryBoardSprites.TEXTURE_WIDTH, LapidaryBoardSprites.TEXTURE_HEIGHT);
        faceting.drawBackground(context, x, y);
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        super.drawForeground(context, mouseX, mouseY);
        faceting.drawPanel(context);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x() / fit();
        double mouseY = click.y() / fit();
        return faceting.mouseClicked(mouseX, mouseY, click.button())
            || super.mouseClicked(new Click(mouseX, mouseY, click.buttonInfo()), doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        return super.mouseDragged(new Click(click.x() / fit(), click.y() / fit(), click.buttonInfo()),
            deltaX / fit(), deltaY / fit());
    }

    @Override
    public boolean mouseReleased(Click click) {
        return faceting.mouseReleased(click.button())
            || super.mouseReleased(new Click(click.x() / fit(), click.y() / fit(), click.buttonInfo()));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        return super.mouseScrolled(mouseX / fit(), mouseY / fit(), horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        return faceting.keyPressed(input.key()) || super.keyPressed(input);
    }

    @Override
    public boolean keyReleased(KeyInput input) {
        return faceting.keyReleased(input.key()) || super.keyReleased(input);
    }
}
