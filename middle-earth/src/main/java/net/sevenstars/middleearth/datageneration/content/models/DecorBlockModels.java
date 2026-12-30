package net.sevenstars.middleearth.datageneration.content.models;

import net.minecraft.block.Block;
import net.minecraft.block.LeveledCauldronBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.TrialSpawnerState;
import net.minecraft.block.enums.VaultState;
import net.minecraft.client.data.BlockStateModelGenerator;
import net.minecraft.client.data.BlockStateVariantMap;
import net.minecraft.client.data.ItemModels;
import net.minecraft.client.data.Model;
import net.minecraft.client.data.Models;
import net.minecraft.client.data.MultipartBlockModelDefinitionCreator;
import net.minecraft.client.data.TextureKey;
import net.minecraft.client.data.TextureMap;
import net.minecraft.client.data.TexturedModel;
import net.minecraft.client.data.VariantsBlockModelDefinitionCreator;
import net.minecraft.client.render.item.model.ItemModel;
import net.minecraft.client.render.item.property.select.ComponentSelectProperty;
import net.minecraft.client.render.item.property.select.DisplayContextProperty;
import net.minecraft.client.render.item.property.select.ItemBlockStateProperty;
import net.minecraft.client.render.item.tint.CustomModelDataTintSource;
import net.minecraft.client.render.item.tint.DyeTintSource;
import net.minecraft.client.render.model.json.ModelVariantOperator;
import net.minecraft.client.render.model.json.WeightedVariant;
import net.minecraft.item.Item;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.AxisRotation;
import net.minecraft.util.math.Direction;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.block.special.SkeletonBlock;
import net.sevenstars.middleearth.block.special.WoodBeam;
import net.sevenstars.middleearth.block.special.beamlamp.BeamLampBlock;
import net.sevenstars.middleearth.block.special.candles.ChandelierBlock;
import net.sevenstars.middleearth.block.special.candles.SmallChandelierBlock;
import net.sevenstars.middleearth.block.special.gems.GemKind;
import net.sevenstars.middleearth.block.special.gems.GemOreBlock;
import net.sevenstars.middleearth.block.special.gems.GemOreStone;
import net.sevenstars.middleearth.block.special.lapidarytable.LapidaryTableBlock;
import net.sevenstars.middleearth.block.special.pots.MendedPotBlock;
import net.sevenstars.middleearth.block.special.ringlore.RingLoreGroundTomeBlock;
import net.sevenstars.middleearth.block.special.ruintraps.DartSlitBlock;
import net.sevenstars.middleearth.block.special.ruintraps.LooseFlagstoneBlock;
import net.sevenstars.middleearth.block.special.ruintraps.RuinTrapBlocks;
import net.sevenstars.middleearth.block.special.ruintraps.SluiceGrateBlock;
import net.sevenstars.middleearth.block.special.statues.StatueBlock;
import net.sevenstars.middleearth.block.special.trial.BarrowTrialSpawner;
import net.sevenstars.middleearth.features.boardgames.BoardGames;
import net.sevenstars.middleearth.features.boardgames.block.BoardGameBlock;
import net.sevenstars.middleearth.features.boardgames.block.BoardKind;
import net.sevenstars.middleearth.features.boardgames.block.BoardPieceBlock;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.bowl.Bowls;
import net.sevenstars.middleearth.features.cooking.brew.BrewBlocks;
import net.sevenstars.middleearth.features.cooking.cheese.Cheese;
import net.sevenstars.middleearth.features.cooking.cheese.CheeseWheelBlock;
import net.sevenstars.middleearth.features.cooking.herb.DryingRackBlock;
import net.sevenstars.middleearth.features.cooking.herb.HerbBlocks;
import net.sevenstars.middleearth.features.cooking.spit.RoastingSpitBlock;
import net.sevenstars.middleearth.features.entjars.EntJarBlock;
import net.sevenstars.middleearth.features.entjars.EntJars;
import net.sevenstars.middleearth.features.remedies.MortarBlock;
import net.sevenstars.middleearth.features.remedies.Remedies;
import net.sevenstars.middleearth.features.smithing.SmithingBlocks;
import net.sevenstars.middleearth.features.smithing.ithildin.IthildinInlay;
import net.sevenstars.middleearth.features.smithing.rack.SmithingRacks;
import net.sevenstars.middleearth.features.water.ice.IcePanBlock;
import net.sevenstars.middleearth.features.water.ice.RiverIceBlocks;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.item.DecorativeItemsME;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.item.items.rings.RingLore;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static net.sevenstars.middleearth.datageneration.content.models.TemplateModels.FIRST_LAYER;
import static net.sevenstars.middleearth.datageneration.content.models.TemplateModels.SECOND_LAYER;
import static net.sevenstars.middleearth.datageneration.content.models.TemplateModels.template;
import static net.sevenstars.middleearth.datageneration.content.models.TemplateModels.withParticle;

/**
 * Blockstates, models built on hand-drawn templates, and item definitions for the barrow vault and sarcophagus,
 * chandeliers, beam lamps, mirrors, furnishings, board games, kitchen blocks, ruin traps and the gem ore; plus the
 * models of a few blocks whose blockstates come from {@link AuthoredBlockStates}. The shapes themselves stay authored.
 * Every block given a blockstate here that has a block item gets its item definition here too, unless datagen's
 * default (the block's own model) is the one it uses. Vanilla's grass models are written over to sway like the mod's.
 */
public final class DecorBlockModels {
    private static final Model PARTICLE_ONLY = new Model(Optional.empty(), Optional.empty(), TextureKey.PARTICLE);
    private static final Model THICK_CHAIN = template("thick_chain_template", TextureKey.PARTICLE, TextureKey.ALL);
    private static final Model SWAY_TINTED_CROSS = template("sway_tinted_cross", TextureKey.CROSS);
    private static final Model SWAY_TINTED_CROSS_LOWER = template("sway_tinted_cross_lower", TextureKey.CROSS);
    private static final Model SWAY_TINTED_CROSS_UPPER = template("sway_tinted_cross_upper", TextureKey.CROSS);

    private static final ModelVariantOperator X_90 = ModelVariantOperator.ROTATION_X.withValue(AxisRotation.R90);
    private static final ModelVariantOperator X_180 = ModelVariantOperator.ROTATION_X.withValue(AxisRotation.R180);
    private static final List<ItemDisplayContext> INVENTORY_CONTEXTS = List.of(ItemDisplayContext.GUI, ItemDisplayContext.GROUND,
        ItemDisplayContext.FIXED);

    private static final Identifier GNEISS_BRICKS = MiddleEarth.id("block/gneiss_bricks");
    private static final Identifier BARROW_PARTICLES = MiddleEarth.id("block/gabbro_pillar");
    private static final Identifier STRUCTURE_MARKER_TEXTURE = MiddleEarth.id("block/structure_nest_disabled");
    private static final String TOME_FOLDER = "block/ring_lore_ground_tome/";
    private static final String OPEN_TOME = "open_";
    private static final String BOARD_FOLDER = "block/board_games/";
    /** Board parts are numbered two to a row, near row first. */
    private static final int BOARD_COLUMNS = 2;

    /** By the beam's attachment: along a wall, a corner, under a ceiling. */
    private static final List<String> BEAM_SUFFIXES = List.of("_wall", "", "_ceiling");
    private static final List<String> ICE_PAN_SIZES = List.of("small", "medium", "large");
    private static final int FIRST_ARRANGEMENT = 1;
    private static final int EMPTY = 0;
    private static final int SLUICE_SHUT = 0;
    private static final int SKELETON_ITEM_POSE = 4;
    private static final int UNTINTED = -1;
    private static final int CHEESE_TINT_INDEX = 0;

    private DecorBlockModels() {
    }

    public static void register(BlockStateModelGenerator gen) {
        authoredStateModels(gen);
        barrow(gen);
        chandeliers(gen);
        lamps(gen);
        crystalMirror(gen);
        furnishings(gen);
        ringLoreTome(gen);
        boardGames(gen);
        foodAndDrink(gen);
        fixtures(gen);
        ruinTraps(gen);
        gemOre(gen);
        swayingGrass(gen);
    }

    // models whose blockstates are written by AuthoredBlockStates
    private static void authoredStateModels(BlockStateModelGenerator gen) {
        // drawn by their block entities: the model only names the particles they break into
        PARTICLE_ONLY.upload(DecorativeBlockRegistryME.BEAM_LIGHT, TextureMap.particle(Identifier.ofVanilla("item/light")), gen.modelCollector);
        for (Block set : new Block[]{Bowls.SET_BOWL, BrewBlocks.SET_DRINKS}) {
            PARTICLE_ONLY.upload(set, TextureMap.particle(Identifier.ofVanilla("block/oak_planks")), gen.modelCollector);
        }
        for (Block chain : new Block[]{DecorativeBlockRegistryME.BRASS_CHAIN, DecorativeBlockRegistryME.BRASS_BROAD_CHAIN}) {
            THICK_CHAIN.upload(chain, withParticle(TextureKey.ALL, TextureMap.getId(chain)), gen.modelCollector);
        }
        TexturedModel.CUBE_ALL.upload(RuinTrapBlocks.CRACKED_CEILING, gen.modelCollector);
        // unlit, an inlaid stone is the plain carving it was cut into
        IthildinInlay.INLAID.forEach((stone, inlaid) -> new Model(Optional.of(MiddleEarth.id("block/" + stone)), Optional.empty())
            .upload(inlaid, new TextureMap(), gen.modelCollector));
    }

    private static void barrow(BlockStateModelGenerator gen) {
        Block vault = DecorativeBlockRegistryME.BARROW_VAULT;
        Model vaultTemplate = template(path(vault), SECOND_LAYER, TextureKey.PARTICLE);
        for (VaultState state : VaultState.values()) {
            if (state == VaultState.INACTIVE) continue;
            String suffix = "_" + state.asString();
            vaultTemplate.upload(vault, suffix, withParticle(SECOND_LAYER, blockId(vault, suffix)), gen.modelCollector);
        }
        facingStates(gen, vault, BlockStateVariantMap.models(Properties.OMINOUS, Properties.VAULT_STATE).generate((ominous, state) ->
            variant(vault, state == VaultState.INACTIVE ? "" : "_" + state.asString())), Direction.NORTH);

        Block sarcophagus = DecorativeBlockRegistryME.BARROW_SARCOPHAGUS_SPAWNER;
        template(path(sarcophagus), FIRST_LAYER, TextureKey.PARTICLE).upload(sarcophagus, "_active", new TextureMap()
            .put(FIRST_LAYER, blockId(sarcophagus, "_active")).put(TextureKey.PARTICLE, BARROW_PARTICLES), gen.modelCollector);
        facingStates(gen, sarcophagus, BlockStateVariantMap.models(BarrowTrialSpawner.PART, Properties.OMINOUS, Properties.TRIAL_SPAWNER_STATE)
            .generate((part, ominous, state) -> variant(sarcophagus, sarcophagusSuffix(part, state))), Direction.SOUTH);
        authoredItem(gen, DecorativeItemsME.BARROW_SARCOPHAGUS_SPAWNER);
    }

    // the lid stands open while the reward comes out; the head glows while the spawner is awake
    private static String sarcophagusSuffix(BedPart part, TrialSpawnerState state) {
        boolean open = state == TrialSpawnerState.COOLDOWN || state == TrialSpawnerState.EJECTING_REWARD;
        if (part == BedPart.FOOT) return open ? "_open_end" : "_end";
        if (open) return "_open";
        return state == TrialSpawnerState.INACTIVE ? "" : "_active";
    }

    private static void chandeliers(BlockStateModelGenerator gen) {
        Block large = DecorativeBlockRegistryME.BRASS_CHANDELIER;
        Block small = DecorativeBlockRegistryME.SMALL_BRASS_CHANDELIER;
        Identifier brass = blockId(large, "");
        template("chandelier", SECOND_LAYER, TextureKey.PARTICLE).upload(large, withParticle(SECOND_LAYER, brass), gen.modelCollector);
        template("chandelier_1", FIRST_LAYER, TextureKey.PARTICLE).upload(large, "_1", withParticle(FIRST_LAYER, blockId(large, "_1")),
            gen.modelCollector);
        // the small chandelier's first arrangement wears the large one's texture
        template("small_chandelier", FIRST_LAYER, TextureKey.PARTICLE).upload(small, withParticle(FIRST_LAYER, brass), gen.modelCollector);
        template("small_chandelier_1", FIRST_LAYER, TextureKey.PARTICLE).upload(small, "_1", withParticle(FIRST_LAYER, blockId(small, "_1")),
            gen.modelCollector);
        chandelierStates(gen, large, ChandelierBlock.VARIANT);
        chandelierStates(gen, small, SmallChandelierBlock.VARIANT);
    }

    // lit or not, each arrangement of candles is one model; in hand a chandelier is a flat sprite
    private static void chandelierStates(BlockStateModelGenerator gen, Block chandelier, IntProperty arrangement) {
        WeightedVariant first = variant(chandelier, "");
        WeightedVariant second = variant(chandelier, "_1");
        states(gen, chandelier, BlockStateVariantMap.models(arrangement, Properties.LIT)
            .generate((candles, lit) -> candles == FIRST_ARRANGEMENT ? first : second));
        gen.registerItemModel(item(chandelier));
    }

    private static void lamps(BlockStateModelGenerator gen) {
        for (Block lamp : new Block[]{DecorativeBlockRegistryME.CITRINE_BULLSEYE_LAMP, DecorativeBlockRegistryME.MIRDAIN_BEAM_LAMP}) {
            facingStates(gen, lamp, BlockStateVariantMap.models(BeamLampBlock.FACE, BeamLampBlock.LIT).generate((face, lit) ->
                variant(lamp, "_" + face.asString() + (lit ? "" : "_unlit"))), Direction.NORTH);
        }
        lampItem(gen, ResourceItemsME.CITRINE_BULLSEYE_LAMP);
        lampItem(gen, ResourceItemsME.MIRDAIN_BEAM_LAMP);
    }

    // inventories show the lamp lying flat; held, it shows lit or dark by the stack's switch
    private static void lampItem(BlockStateModelGenerator gen, Item lamp) {
        ItemModel.Unbaked held = ItemModels.select(new ComponentSelectProperty<>(DataComponentTypesME.LAMP_ON),
            ItemModels.basic(itemId(lamp, "")), ItemModels.switchCase(true, ItemModels.basic(itemId(lamp, "_lit"))));
        gen.itemModelOutput.accept(lamp, ItemModels.select(new DisplayContextProperty(), held,
            ItemModels.switchCase(INVENTORY_CONTEXTS, ItemModels.basic(itemId(lamp, "_flat")))));
    }

    // flat on the floor, tipped up against a wall, or hung face down from a ceiling
    private static void crystalMirror(BlockStateModelGenerator gen) {
        Block mirror = DecorativeBlockRegistryME.CRYSTAL_MIRROR;
        WeightedVariant flat = variant(mirror, "");
        states(gen, mirror, BlockStateVariantMap.models(Properties.BLOCK_FACE, Properties.HORIZONTAL_FACING).generate((face, facing) ->
            switch (face) {
                case FLOOR -> flat.apply(TemplateModels.turn(facing, Direction.NORTH));
                case WALL -> flat.apply(X_90).apply(TemplateModels.turn(facing, Direction.NORTH));
                case CEILING -> flat.apply(X_180).apply(TemplateModels.turn(facing, Direction.SOUTH));
            }));
    }

    private static void furnishings(BlockStateModelGenerator gen) {
        Block beam = DecorativeBlockRegistryME.BEAM_AGED_WOOD;
        facingStates(gen, beam, BlockStateVariantMap.models(WoodBeam.ATTACHMENT).generate(attachment ->
            variant(beam, BEAM_SUFFIXES.get(attachment))), Direction.NORTH);

        Block skeleton = DecorativeBlockRegistryME.ORC_SKELETON;
        facingStates(gen, skeleton, BlockStateVariantMap.models(SkeletonBlock.POSE).generate(pose ->
            variant(skeleton, String.valueOf(pose))), Direction.NORTH);
        gen.registerItemModel(item(skeleton), blockId(skeleton, String.valueOf(SKELETON_ITEM_POSE)));

        Block standingMirror = DecorativeBlockRegistryME.STANDING_MIRROR;
        facingStates(gen, standingMirror, BlockStateVariantMap.models(StatueBlock.HALF, StatueBlock.WATERLOGGED).generate((half, waterlogged) ->
            variant(standingMirror, half == DoubleBlockHalf.UPPER ? "_top" : "_bottom")), Direction.NORTH);
        authoredItem(gen, item(standingMirror));

        // the wheel and the gem on it are drawn by the table's renderer, so cutting looks the same
        Block table = DecorativeBlockRegistryME.LAPIDARY_TABLE;
        WeightedVariant tableBase = variant(table, "_base");
        facingStates(gen, table, BlockStateVariantMap.models(LapidaryTableBlock.CUTTING).generate(cutting -> tableBase), Direction.NORTH);
        authoredItem(gen, DecorativeItemsME.LAPIDARY_TABLE);

        dwarvenVase(gen);
    }

    // the mended vase shows its mended model in hand too
    private static void dwarvenVase(BlockStateModelGenerator gen) {
        Block vase = DecorativeBlockRegistryME.DWARVEN_VASE;
        Identifier whole = blockId(vase, "");
        Identifier mended = MiddleEarth.id("block/mended_" + path(vase));
        facingStates(gen, vase, BlockStateVariantMap.models(MendedPotBlock.MENDED).generate(isMended ->
            BlockStateModelGenerator.createWeightedVariant(isMended ? mended : whole)), Direction.NORTH);
        gen.itemModelOutput.accept(item(vase), ItemModels.select(new ItemBlockStateProperty(MendedPotBlock.MENDED.getName()),
            ItemModels.basic(whole), ItemModels.switchCase(String.valueOf(true), ItemModels.basic(mended))));
    }

    // each look comes ruined, mending and restored, open or shut; open and shut share a texture
    private static void ringLoreTome(BlockStateModelGenerator gen) {
        for (RingLoreGroundTomeBlock.Look look : RingLoreGroundTomeBlock.Look.values()) {
            for (String wear : RingLore.WEAR_NAMES) {
                Identifier texture = tomeId(look.asString() + "_" + wear);
                template("ring_lore_ground_tome/template_" + wear, FIRST_LAYER, TextureKey.PARTICLE)
                    .upload(texture, withParticle(FIRST_LAYER, texture), gen.modelCollector);
                template("ring_lore_ground_tome/" + OPEN_TOME + "template_" + wear, FIRST_LAYER, TextureKey.PARTICLE)
                    .upload(tomeId(OPEN_TOME + look.asString() + "_" + wear), withParticle(FIRST_LAYER, texture), gen.modelCollector);
            }
        }
        Block tome = DecorativeBlockRegistryME.RING_LORE_GROUND_TOME;
        facingStates(gen, tome, BlockStateVariantMap.models(RingLoreGroundTomeBlock.LOOK, RingLoreGroundTomeBlock.OPEN, RingLoreGroundTomeBlock.WEAR)
            .generate((look, open, wear) -> BlockStateModelGenerator.createWeightedVariant(
                tomeId((open ? OPEN_TOME : "") + look.asString() + "_" + RingLore.WEAR_NAMES.get(wear)))), Direction.NORTH);
    }

    private static void boardGames(BlockStateModelGenerator gen) {
        for (BoardGameBlock board : BoardGames.BOARDS) {
            facingStates(gen, board, BlockStateVariantMap.models(BoardGameBlock.PART).generate(part -> boardPart(board, part)), Direction.SOUTH);
            authoredItem(gen, item(board));
        }
        Block piece = BoardGames.BOARD_GAME_PIECE;
        states(gen, piece, BlockStateVariantMap.models(BoardPieceBlock.PIECE).generate(kind ->
            BlockStateModelGenerator.createWeightedVariant(MiddleEarth.id(BOARD_FOLDER + "piece_" + kind.asString()))));
    }

    // a part outside the board's footprint is never placed, and shows the first part
    private static WeightedVariant boardPart(BoardGameBlock board, int part) {
        BoardKind kind = board.kind();
        boolean onBoard = part % BOARD_COLUMNS < kind.width && part / BOARD_COLUMNS < kind.depth;
        return BlockStateModelGenerator.createWeightedVariant(MiddleEarth.id(BOARD_FOLDER + path(board) + "_part" + (onBoard ? part : 0)));
    }

    private static void foodAndDrink(BlockStateModelGenerator gen) {
        Block cheese = Cheese.WHEEL_BLOCK;
        facingStates(gen, cheese, BlockStateVariantMap.models(CheeseWheelBlock.WEDGES).generate(wedges ->
            variant(cheese, "_" + wedges)), Direction.NORTH);
        gen.itemModelOutput.accept(Cheese.WHEEL, ItemModels.tinted(itemId(Cheese.WHEEL, ""),
            new CustomModelDataTintSource(CHEESE_TINT_INDEX, UNTINTED), new DyeTintSource(UNTINTED)));

        Block rack = HerbBlocks.DRYING_RACK;
        facingStates(gen, rack, BlockStateVariantMap.models(DryingRackBlock.HANGING).generate(hanging ->
            variant(rack, hanging ? "_hanging" : "_wall")), Direction.NORTH);
        gen.registerItemModel(item(rack), blockId(rack, "_wall"));

        Block mortar = Remedies.MORTAR;
        states(gen, mortar, BlockStateVariantMap.models(MortarBlock.HERBS).generate(herbs ->
            variant(mortar, herbs == EMPTY ? "" : "_" + herbs)));

        // every brew fills the same jar
        Block jar = EntJars.ENT_JAR;
        states(gen, jar, BlockStateVariantMap.models(EntJarBlock.CONTENT, EntJarBlock.LEVEL).generate((content, level) ->
            variant(jar, level == EMPTY ? "" : "_level_" + level)));

        Block spit = CookingBlocks.ROASTING_SPIT;
        facingStates(gen, spit, BlockStateVariantMap.models(RoastingSpitBlock.FIRE, RoastingSpitBlock.PART).generate((fire, part) ->
            BlockStateModelGenerator.createWeightedVariant(MiddleEarth.id("block/roasting_spit/"
                + (part == RoastingSpitBlock.Part.HEAD ? fire.asString() : "tail")))), Direction.NORTH);
        authoredItem(gen, item(spit));
    }

    private static void fixtures(BlockStateModelGenerator gen) {
        Block cauldron = SmithingBlocks.OIL_CAULDRON;
        states(gen, cauldron, BlockStateVariantMap.models(LeveledCauldronBlock.LEVEL).generate(level ->
            variant(cauldron, level == LeveledCauldronBlock.MAX_LEVEL ? "_full" : "_level" + level)));

        Block pan = RiverIceBlocks.ICE_PAN;
        facingStates(gen, pan, BlockStateVariantMap.models(IcePanBlock.SIZE).generate(size ->
            variant(pan, "_" + ICE_PAN_SIZES.get(size))), Direction.SOUTH);
        authoredItem(gen, RiverIceBlocks.ICE_PAN_ITEM);

        Models.CROSS.upload(DecorativeBlockRegistryME.STRUCTURE_MARKER, TextureMap.cross(STRUCTURE_MARKER_TEXTURE), gen.modelCollector);
        authoredItem(gen, DecorativeItemsME.STRUCTURE_MARKER);
        // one model in every state
        for (Block part : new Block[]{BrewBlocks.BIG_KEG_PART, DecorativeBlockRegistryME.STRUCTURE_MARKER, SmithingRacks.WEAPON_RACK_PART}) {
            gen.blockStateCollector.accept(MultipartBlockModelDefinitionCreator.create(part).with(variant(part, "")));
        }
    }

    private static void ruinTraps(BlockStateModelGenerator gen) {
        Block flagstone = RuinTrapBlocks.LOOSE_FLAGSTONE;
        WeightedVariant laid = variant(flagstone, "");
        WeightedVariant sprung = variant(flagstone, "_sprung");
        states(gen, flagstone, BlockStateVariantMap.models(LooseFlagstoneBlock.SPRUNG, LooseFlagstoneBlock.TRAP).generate((isSprung, trap) ->
            isSprung ? sprung : laid));

        Block slit = RuinTrapBlocks.DART_SLIT;
        WeightedVariant slitFace = BlockStateModelGenerator.createWeightedVariant(
            Models.ORIENTABLE.upload(slit, inGneissWall(blockId(slit, "")), gen.modelCollector));
        facingStates(gen, slit, BlockStateVariantMap.models(DartSlitBlock.SHOTS).generate(shots -> slitFace), Direction.NORTH);

        Block sluice = RuinTrapBlocks.SLUICE_GRATE;
        WeightedVariant shut = BlockStateModelGenerator.createWeightedVariant(
            Models.ORIENTABLE.upload(sluice, inGneissWall(blockId(sluice, "")), gen.modelCollector));
        WeightedVariant open = BlockStateModelGenerator.createWeightedVariant(
            Models.ORIENTABLE.upload(sluice, "_open", inGneissWall(blockId(sluice, "_open")), gen.modelCollector));
        facingStates(gen, sluice, BlockStateVariantMap.models(SluiceGrateBlock.FLOOD).generate(flood ->
            flood == SLUICE_SHUT ? shut : open), Direction.NORTH);
    }

    private static TextureMap inGneissWall(Identifier front) {
        return new TextureMap().put(TextureKey.FRONT, front).put(TextureKey.SIDE, GNEISS_BRICKS).put(TextureKey.TOP, GNEISS_BRICKS);
    }

    // the host stone underneath, then the gem's overlay; overlays are listed by gem name
    private static void gemOre(BlockStateModelGenerator gen) {
        MultipartBlockModelDefinitionCreator ore = MultipartBlockModelDefinitionCreator.create(NatureBlockRegistryME.GEM_ORE);
        for (GemOreStone stone : GemOreStone.values()) {
            ore.with(BlockStateModelGenerator.createMultipartConditionBuilder().put(GemOreBlock.STONE, stone),
                BlockStateModelGenerator.createWeightedVariant(stone.blockId().withPrefixedPath("block/")));
        }
        for (GemKind gem : Arrays.stream(GemKind.values()).sorted(Comparator.comparing(GemKind::asString)).toList()) {
            Identifier overlay = MiddleEarth.id("block/gem_ore/" + gem.asString());
            ore.with(BlockStateModelGenerator.createMultipartConditionBuilder().put(GemOreBlock.GEM, gem),
                BlockStateModelGenerator.createWeightedVariant(Models.CUBE_ALL.upload(overlay, TextureMap.all(overlay), gen.modelCollector)));
        }
        gen.blockStateCollector.accept(ore);
    }

    // vanilla's grass, given the swaying templates the mod's own plants use
    private static void swayingGrass(BlockStateModelGenerator gen) {
        vanillaGrass(gen, SWAY_TINTED_CROSS, "short_grass");
        vanillaGrass(gen, SWAY_TINTED_CROSS_LOWER, "tall_grass_bottom");
        vanillaGrass(gen, SWAY_TINTED_CROSS_UPPER, "tall_grass_top");
    }

    private static void vanillaGrass(BlockStateModelGenerator gen, Model template, String name) {
        Identifier model = Identifier.ofVanilla("block/" + name);
        template.upload(model, TextureMap.cross(model), gen.modelCollector);
    }

    private static void facingStates(BlockStateModelGenerator gen, Block block, BlockStateVariantMap<WeightedVariant> models, Direction front) {
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(block).with(models).apply(TemplateModels.facingFrom(front)));
    }

    private static void states(BlockStateModelGenerator gen, Block block, BlockStateVariantMap<WeightedVariant> models) {
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(block).with(models));
    }

    // an item definition naming the authored item model of the item's own id
    private static void authoredItem(BlockStateModelGenerator gen, Item item) {
        gen.registerItemModel(item, itemId(item, ""));
    }

    private static WeightedVariant variant(Block block, String suffix) {
        return BlockStateModelGenerator.createWeightedVariant(blockId(block, suffix));
    }

    private static Identifier blockId(Block block, String suffix) {
        return MiddleEarth.id("block/" + path(block) + suffix);
    }

    private static Identifier itemId(Item item, String suffix) {
        return MiddleEarth.id("item/" + Registries.ITEM.getId(item).getPath() + suffix);
    }

    private static Identifier tomeId(String name) {
        return MiddleEarth.id(TOME_FOLDER + name);
    }

    private static Item item(Block block) {
        Item item = block.asItem();
        if (item == Items.AIR) throw new IllegalStateException(path(block) + " has no block item");
        return item;
    }

    private static String path(Block block) {
        return Registries.BLOCK.getId(block).getPath();
    }
}
