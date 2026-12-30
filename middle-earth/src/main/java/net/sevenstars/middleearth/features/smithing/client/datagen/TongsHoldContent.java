package net.sevenstars.middleearth.features.smithing.client.datagen;

import net.minecraft.item.Item;
import net.minecraft.item.Items;

import net.sevenstars.middleearth.features.smithing.client.TongsHolds;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.item.ToolItemsME;

import java.util.function.BiConsumer;

/**
 * Datagen: how each smithing piece sits in the tongs, in its sprite's pixels (see {@link TongsHolds} for what each
 * value turns or slides). Bars and nuggets share one pose each, so only their grip point differs between metals;
 * every other piece is posed on its own.
 */
public final class TongsHoldContent {
    // a bar is held by one end, its far end 6.5 pixels left and 8 down, slid 7 pixels out past the jaws
    private static final float BAR_FAR_X = -6.5F;
    private static final float BAR_FAR_Y = 8F;
    private static final float BAR_ALONG = 7F;
    // a nugget is held from above, its far point 4 pixels below the grip, slid 4 pixels out
    private static final float NUGGET_FAR_Y = 4F;
    private static final float NUGGET_ALONG = 4F;
    // the usual pose: turned square across the tongs and rolled flat against the jaws
    private static final float ACROSS = 90F;
    private static final float FLAT = -90F;

    private TongsHoldContent() {
    }

    public static void generate(BiConsumer<Item, TongsHolds.Hold> holds) {
        bars(holds);
        nuggets(holds);
        parts(holds);
    }

    private static void bars(BiConsumer<Item, TongsHolds.Hold> holds) {
        holds.accept(ResourceItemsME.BRASS_INGOT, bar(10.08F, 9.12F).build());
        holds.accept(ResourceItemsME.BRONZE_INGOT, bar(10.08F, 9.12F).build());
        holds.accept(ResourceItemsME.BURZUM_STEEL_INGOT, bar(10.08F, 8.12F).build());
        holds.accept(ResourceItemsME.CRUDE_INGOT, bar(9.08F, 9.12F).guiMove(-3F, -5F).build());
        holds.accept(ResourceItemsME.EDHEL_STEEL_INGOT, bar(9.58F, 10.12F).build());
        holds.accept(ResourceItemsME.KHAZAD_STEEL_INGOT, bar(9.08F, 9.12F).build());
        holds.accept(ResourceItemsME.LEAD_INGOT, bar(9.08F, 9.12F).guiMove(5F, 0F).build());
        holds.accept(ResourceItemsME.MITHRIL_INGOT, bar(9.58F, 10.12F).build());
        holds.accept(ResourceItemsME.SILVER_INGOT, bar(10.08F, 9.12F).build());
        holds.accept(ResourceItemsME.STEEL_INGOT, bar(10.08F, 9.12F).build());
        holds.accept(ResourceItemsME.THIKIL_MAHALUL_INGOT, bar(9.08F, 9.12F).build());
        holds.accept(ResourceItemsME.TIN_INGOT, bar(8.58F, 10.12F).build());
        holds.accept(ResourceItemsME.ZINC_INGOT, bar(8.58F, 10.12F).build());
        holds.accept(Items.COPPER_INGOT, bar(10.08F, 9.12F).build());
        holds.accept(Items.GOLD_INGOT, bar(10.08F, 9.12F).build());
        holds.accept(Items.IRON_INGOT, bar(10.08F, 9.12F).build());
        holds.accept(Items.NETHERITE_INGOT, bar(10.08F, 9.12F).build());
    }

    private static void nuggets(BiConsumer<Item, TongsHolds.Hold> holds) {
        holds.accept(ResourceItemsME.BRASS_NUGGET, nugget(7F, 6F).build());
        holds.accept(ResourceItemsME.BRONZE_NUGGET, nugget(7F, 6F).build());
        holds.accept(ResourceItemsME.BURZUM_STEEL_NUGGET, nugget(8F, 7F).build());
        holds.accept(ResourceItemsME.CRUDE_NUGGET, nugget(7.5F, 7F).build());
        holds.accept(ResourceItemsME.EDHEL_STEEL_NUGGET, nugget(7.5F, 8F).build());
        holds.accept(ResourceItemsME.KHAZAD_STEEL_NUGGET, nugget(7.5F, 6F).build());
        holds.accept(ResourceItemsME.LEAD_NUGGET, nugget(7F, 8F).build());
        holds.accept(ResourceItemsME.MITHRIL_NUGGET, nugget(7F, 6F).build());
        holds.accept(ResourceItemsME.SILVER_NUGGET, nugget(7F, 7F).build());
        holds.accept(ResourceItemsME.STEEL_NUGGET, nugget(7F, 7F).guiMove(0F, -4F).build());
        holds.accept(ResourceItemsME.THIKIL_MAHALUL_NUGGET, nugget(7.5F, 6F).build());
        holds.accept(ResourceItemsME.TIN_NUGGET, nugget(7.5F, 7F).guiMove(2F, 1F).build());
        holds.accept(ResourceItemsME.ZINC_NUGGET, nugget(7.5F, 7F).guiMove(2F, 1F).build());
        holds.accept(Items.COPPER_NUGGET, nugget(7F, 8F).build());
        holds.accept(Items.GOLD_NUGGET, nugget(7.5F, 7F).build());
        holds.accept(Items.IRON_NUGGET, nugget(7.5F, 8F).build());
    }

    private static void parts(BiConsumer<Item, TongsHolds.Hold> holds) {
        holds.accept(ResourceItemsME.ARMOR_PLATE, grip(6.5F, 10.5F).far(6.5F, 5F).roll(90F).along(3F).build());
        holds.accept(ResourceItemsME.AXE_HEAD, grip(10.75F, 11.16F).far(5.5F, 6.5F).angle(-90F).roll(FLAT)
                .guiTurn(90F).guiMove(4F, -4F).build());
        holds.accept(ResourceItemsME.BLADE, grip(1.83F, 14.24F).far(12.5F, 2.5F).angle(ACROSS).roll(FLAT).build());
        holds.accept(ResourceItemsME.HELMET_PLATE, grip(7.5F, 8.5F).far(11.5F, 8.5F).angle(ACROSS).roll(FLAT)
                .along(6F).build());
        holds.accept(ResourceItemsME.HOE_HEAD, grip(11F, 9.82F).far(5.5F, 5F).angle(-90F).roll(FLAT).guiTurn(-90F)
                .build());
        holds.accept(ResourceItemsME.LARGE_ROD, grip(1.89F, 14.11F).far(13.5F, 2.5F).angle(ACROSS).roll(FLAT).build());
        holds.accept(ResourceItemsME.LONG_BLADE, grip(0.83F, 15.24F).far(14.5F, 1.5F).angle(ACROSS).roll(FLAT).build());
        holds.accept(ResourceItemsME.MAIL_RING, grip(7.5F, 8F).far(7.5F, 4F).angle(ACROSS).roll(FLAT).along(3F)
                .build());
        holds.accept(ResourceItemsME.PICKAXE_HEAD, grip(12.21F, 12.21F).far(4F, 4F).angle(-90F).roll(FLAT).along(1F)
                .guiTurn(-90F).guiMove(7F, -7F).build());
        holds.accept(ToolItemsME.RING, grip(6.38F, 10.62F).far(9.21F, 7.79F).angle(ACROSS).roll(FLAT).along(2F)
                .build());
        holds.accept(ResourceItemsME.ROD, grip(2.83F, 14.24F).far(13.5F, 2.5F).angle(ACROSS).roll(FLAT).build());
        holds.accept(ResourceItemsME.SCALE, grip(7.5F, 9F).far(7.5F, 5F).angle(ACROSS).roll(FLAT).along(3F).build());
        holds.accept(ResourceItemsME.SHIELD_BORDER, grip(7.5F, 7.5F).far(11.5F, 7.5F).angle(ACROSS).roll(FLAT)
                .along(8F).build());
        holds.accept(ResourceItemsME.SHIELD_PLATE, grip(7.5F, 7.5F).far(11.5F, 7.5F).angle(ACROSS).roll(FLAT)
                .along(8F).build());
        holds.accept(ResourceItemsME.SHORT_BLADE, grip(2.83F, 13.24F).far(11.5F, 3.5F).angle(ACROSS).roll(FLAT)
                .build());
        holds.accept(ResourceItemsME.SHOVEL_HEAD, grip(7.5F, 9.5F).far(7.5F, 5F).roll(90F).along(3F).build());
        holds.accept(ResourceItemsME.SWORD_HILT, grip(5.2F, 5.2F).far(11F, 10.5F).angle(-90F).roll(90F).along(3F)
                .guiTurn(-90F).build());
        holds.accept(ResourceItemsME.UNFINISHED_PIECE, grip(10.08F, 9.12F).far(3.58F, 17.12F).angle(ACROSS)
                .roll(FLAT).along(7F).build());
    }

    private static Pose bar(float gripX, float gripY) {
        return grip(gripX, gripY).far(gripX + BAR_FAR_X, gripY + BAR_FAR_Y).angle(ACROSS).roll(FLAT).along(BAR_ALONG);
    }

    private static Pose nugget(float gripX, float gripY) {
        return grip(gripX, gripY).far(gripX, gripY + NUGGET_FAR_Y).angle(ACROSS).roll(FLAT).along(NUGGET_ALONG);
    }

    private static Pose grip(float x, float y) {
        return new Pose(new TongsHolds.Point(x, y));
    }

    /** A hold being written. Every piece sets its roll; an angle, slide or slot nudge left unset is none. */
    private static final class Pose {
        private final TongsHolds.Point grip;
        private TongsHolds.Point far;
        private float angle;
        private float roll;
        private float along;
        private float guiTurn;
        private TongsHolds.Point guiMove = TongsHolds.Point.ZERO;

        private Pose(TongsHolds.Point grip) {
            this.grip = grip;
        }

        Pose far(float x, float y) {
            far = new TongsHolds.Point(x, y);
            return this;
        }

        Pose angle(float degrees) {
            angle = degrees;
            return this;
        }

        Pose roll(float degrees) {
            roll = degrees;
            return this;
        }

        Pose along(float pixels) {
            along = pixels;
            return this;
        }

        Pose guiTurn(float degrees) {
            guiTurn = degrees;
            return this;
        }

        Pose guiMove(float x, float y) {
            guiMove = new TongsHolds.Point(x, y);
            return this;
        }

        TongsHolds.Hold build() {
            return new TongsHolds.Hold(grip, far, angle, roll, along, 0F, new TongsHolds.Gui(guiTurn, guiMove));
        }
    }
}
