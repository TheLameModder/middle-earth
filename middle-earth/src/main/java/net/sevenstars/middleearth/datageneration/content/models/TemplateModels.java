package net.sevenstars.middleearth.datageneration.content.models;

import net.minecraft.client.data.BlockStateModelGenerator;
import net.minecraft.client.data.BlockStateVariantMap;
import net.minecraft.client.data.Model;
import net.minecraft.client.data.TextureKey;
import net.minecraft.client.data.TextureMap;
import net.minecraft.client.render.model.json.ModelVariantOperator;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.AxisRotation;
import net.minecraft.util.math.Direction;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.Optional;

/**
 * Shared pieces for models built on hand-drawn templates: the numbered texture slots the templates were drawn with,
 * a slot filled together with the particle texture, and the turn that faces a model drawn one way to each horizontal
 * facing of a block.
 */
final class TemplateModels {
    static final TextureKey FIRST_LAYER = TextureKey.of("0");
    static final TextureKey SECOND_LAYER = TextureKey.of("1");

    private static final int QUARTER_TURNS = 4;

    private TemplateModels() {
    }

    /** A model on the mod's template {@code block/<parent>}, filling the given texture slots. */
    static Model template(String parent, TextureKey... keys) {
        return new Model(Optional.of(MiddleEarth.id("block/" + parent)), Optional.empty(), keys);
    }

    /** One texture in a template's slot, also used for the particles the block breaks into. */
    static TextureMap withParticle(TextureKey slot, Identifier texture) {
        return new TextureMap().put(slot, texture).put(TextureKey.PARTICLE, texture);
    }

    /** The turn for each horizontal facing of a block whose model was drawn facing {@code front}. */
    static BlockStateVariantMap<ModelVariantOperator> facingFrom(Direction front) {
        BlockStateVariantMap.SingleProperty<ModelVariantOperator, Direction> turns = BlockStateVariantMap.operations(Properties.HORIZONTAL_FACING);
        for (Direction facing : Direction.Type.HORIZONTAL) turns.register(facing, turn(facing, front));
        return turns;
    }

    static ModelVariantOperator turn(Direction facing, Direction front) {
        int quarters = Math.floorMod(facing.getHorizontalQuarterTurns() - front.getHorizontalQuarterTurns(), QUARTER_TURNS);
        return quarters == 0 ? BlockStateModelGenerator.NO_OP : ModelVariantOperator.ROTATION_Y.withValue(AxisRotation.values()[quarters]);
    }
}
