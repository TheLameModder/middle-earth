package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.enums.DoorHinge;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.special.LargeDoorBlock;
import net.sevenstars.middleearth.features.crystals.LuminousBlocks;
import net.sevenstars.middleearth.features.generation.placement.SitedSpread;
import net.sevenstars.middleearth.features.smithing.block.crucible.CrucibleRecipes;
import net.sevenstars.middleearth.features.smithing.ithildin.IthildinDoorBlock;
import net.sevenstars.middleearth.features.smithing.ithildin.IthildinDoors;
import net.sevenstars.middleearth.features.smithing.ithildin.IthildinInlay;
import net.sevenstars.middleearth.features.smithing.recipe.AlloyingRecipe;
import net.sevenstars.middleearth.item.ResourceItemsME;

import java.util.List;
import java.util.Optional;

/** The ithildin doors: their 4x5 layout and slab depth, the night check, their recipes, and the West Gate's site. */
public class IthildinDoorTests {
    private static final double THIN = 3 / 16.0, THICK = 8 / 16.0;
    private static final int WEST_GATE_X = 46936, WEST_GATE_Z = 36560;

    @GameTest
    public void placingBuildsTwentyParts(TestContext context) {
        BlockPos origin = context.getAbsolutePos(new BlockPos(1, 2, 1));
        ServerWorld world = context.getWorld();
        IthildinDoorBlock door = (IthildinDoorBlock) IthildinDoors.HIDDEN_ITHILDIN_DOOR;
        BlockState state = door.getDefaultState().with(LargeDoorBlock.HORIZONTAL_FACING, Direction.NORTH).with(LargeDoorBlock.HINGE, DoorHinge.LEFT);
        world.setBlockState(origin, state);
        door.onPlaced(world, origin, state, null, new ItemStack(IthildinDoors.HIDDEN_ITHILDIN_DOOR_ITEM));
        for (int c = 0; c < 4; c++)
            for (int r = 0; r < 5; r++) {
                BlockState part = world.getBlockState(origin.east(c).up(r));
                context.assertTrue(part.isOf(door) && part.get(IthildinDoorBlock.PART) == c * 5 + r, "part " + (c * 5 + r) + " is not at column " + c + ", row " + r);
            }
        context.complete();
    }

    // the old per-door outline tables, written out, so the shared leaf-side rule is held to them
    @GameTest
    public void leavesKeepTheirSidesAndDepths(TestContext context) {
        checkLeaf(context, DecorativeBlockRegistryME.GREAT_DWARVEN_GATE, THIN);
        checkLeaf(context, DecorativeBlockRegistryME.HIDDEN_DWARVEN_DOOR, THICK);
        checkLeaf(context, IthildinDoors.DOORS_OF_DURIN, THICK);
        checkLeaf(context, IthildinDoors.HIDDEN_ITHILDIN_DOOR, THICK);
        context.complete();
    }

    // one part lit out of turn: the controller's check puts all twenty back to its own night check
    @GameTest
    public void controllerLightsEveryPartAlike(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos origin = context.getAbsolutePos(new BlockPos(1, 2, 4));
        IthildinDoorBlock door = placeDoor(world, origin);
        BlockPos stray = origin.east(3).up(4);
        world.setBlockState(stray, world.getBlockState(stray).with(IthildinDoorBlock.LIT, true));
        BlockPos controller = closedPart(origin, IthildinDoorBlock.CONTROLLER);
        world.getBlockState(controller).scheduledTick(world, controller, world.getRandom());
        boolean expected = IthildinInlay.InlaidBlock.shines(world, controller);
        for (int part = 0; part < 20; part++)
            context.assertTrue(world.getBlockState(closedPart(origin, part)).get(IthildinDoorBlock.LIT) == expected, "part " + part + " does not share the controller's light");
        context.assertTrue(world.getBlockTickScheduler().isQueued(controller, door), "the controller did not book its next check");
        for (int part = 0; part < 20; part++) {
            BlockPos pos = closedPart(origin, part);
            context.assertTrue(part == IthildinDoorBlock.CONTROLLER || !world.getBlockTickScheduler().isQueued(pos, door), "part " + part + " books checks of its own");
        }
        context.complete();
    }

    // a lit door opened at night: every re-placed part keeps its light, with no dark tick between
    @GameTest
    public void openingKeepsTheLight(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos origin = context.getAbsolutePos(new BlockPos(1, 2, 4));
        IthildinDoorBlock door = placeDoor(world, origin);
        for (int part = 0; part < 20; part++) {
            BlockPos pos = closedPart(origin, part);
            world.setBlockState(pos, world.getBlockState(pos).with(IthildinDoorBlock.LIT, true));
        }
        context.assertTrue(door.setOpen(world, origin, world.getBlockState(origin), true, null), "the door would not open");
        for (int c = 0; c < 4; c++)
            for (int r = 0; r < 5; r++) {
                BlockState part = world.getBlockState(origin.north(c).up(r));
                context.assertTrue(part.isOf(door) && part.get(LargeDoorBlock.OPEN) && part.get(IthildinDoorBlock.LIT), "open part " + (c * 5 + r) + " lost its light");
            }
        context.complete();
    }

    // facing north with the hinge on the left, the closed door's columns run east from its origin
    private static IthildinDoorBlock placeDoor(ServerWorld world, BlockPos origin) {
        IthildinDoorBlock door = (IthildinDoorBlock) IthildinDoors.DOORS_OF_DURIN;
        BlockState state = door.getDefaultState().with(LargeDoorBlock.HORIZONTAL_FACING, Direction.NORTH).with(LargeDoorBlock.HINGE, DoorHinge.LEFT);
        world.setBlockState(origin, state);
        door.onPlaced(world, origin, state, null, new ItemStack(IthildinDoors.DOORS_OF_DURIN_ITEM));
        return door;
    }

    private static BlockPos closedPart(BlockPos origin, int part) {
        return origin.east(part / 5).up(part % 5);
    }

    @GameTest
    public void ithildinTakesMoonstoneAndShard(TestContext context) {
        var recipes = context.getWorld().getServer().getRecipeManager();
        Optional<RecipeEntry<?>> entry = recipes.get(RegistryKey.of(RegistryKeys.RECIPE, MiddleEarth.id("ithildin_from_alloying")));
        context.assertTrue(entry.isPresent() && entry.get().value() instanceof AlloyingRecipe, "the ithildin alloy recipe is missing");
        AlloyingRecipe recipe = (AlloyingRecipe) entry.get().value();
        List<ItemStack> melt = List.of(new ItemStack(ResourceItemsME.MITHRIL_INGOT), new ItemStack(ResourceItemsME.EDHEL_STEEL_INGOT),
                new ItemStack(ResourceItemsME.RAW_MOONSTONE), new ItemStack(LuminousBlocks.LUMINOUS_SHARD));
        context.assertTrue(recipe.inputs.size() == 4 && CrucibleRecipes.assignable(melt, recipe.inputs), "ithildin is not mithril, edhel steel, raw moonstone and a luminous shard");
        context.assertTrue(recipes.get(RegistryKey.of(RegistryKeys.RECIPE, MiddleEarth.id("hidden_ithildin_door"))).isPresent(), "the hidden ithildin door has no recipe");
        context.assertFalse(recipes.values().stream().anyMatch(r -> r.id().getValue().getPath().contains("doors_of_durin")), "the Doors of Durin have a recipe");
        context.complete();
    }

    @GameTest
    public void westGateStandsOnItsSite(TestContext context) {
        ServerWorld world = context.getWorld();
        Structure gate = world.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE).get(MiddleEarth.id("moria_west_gate"));
        context.assertTrue(gate != null, "the West Gate structure is not registered");
        var generator = world.getChunkManager().getChunkGenerator();
        Structure.Context structureContext = new Structure.Context(world.getRegistryManager(), generator, generator.getBiomeSource(),
                world.getChunkManager().getNoiseConfig(), world.getStructureTemplateManager(), world.getSeed(), new ChunkPos(0, 0), world, biome -> true);
        context.assertTrue(SitedSpread.site(structureContext, gate).equals(Optional.of(new BlockPos(SitedSpread.scaled(WEST_GATE_X), 0, SitedSpread.scaled(WEST_GATE_Z)))),
                "the West Gate's site was not read from its structure set");
        Optional<StructureTemplate> piece = world.getStructureTemplateManager().getTemplate(MiddleEarth.id("moria/west_gate"));
        context.assertTrue(piece.isPresent() && piece.get().getSize().equals(new Vec3i(12, 11, 11)), "the West Gate piece did not load");
        context.complete();
    }

    private static void checkLeaf(TestContext context, Block door, double depth) {
        for (Direction facing : Direction.Type.HORIZONTAL)
            for (boolean open : new boolean[]{false, true})
                for (DoorHinge hinge : DoorHinge.values()) {
                    BlockState state = door.getDefaultState().with(LargeDoorBlock.HORIZONTAL_FACING, facing).with(LargeDoorBlock.OPEN, open).with(LargeDoorBlock.HINGE, hinge);
                    Box box = state.getOutlineShape(context.getWorld(), BlockPos.ORIGIN, ShapeContext.absent()).getBoundingBox();
                    Box expected = against(oldSide(facing, open, hinge), depth);
                    context.assertTrue(box.equals(expected), door + " " + facing + " open=" + open + " " + hinge + " is " + box + ", not " + expected);
                }
    }

    private static Direction oldSide(Direction facing, boolean open, DoorHinge hinge) {
        if (!open) return switch (facing) { case WEST -> Direction.EAST; case EAST -> Direction.WEST; case SOUTH -> Direction.NORTH; default -> Direction.SOUTH; };
        if (hinge == DoorHinge.LEFT) return switch (facing) { case WEST -> Direction.SOUTH; case EAST -> Direction.NORTH; case SOUTH -> Direction.EAST; default -> Direction.WEST; };
        return switch (facing) { case WEST -> Direction.NORTH; case EAST -> Direction.SOUTH; case SOUTH -> Direction.WEST; default -> Direction.EAST; };
    }

    private static Box against(Direction side, double depth) {
        return switch (side) {
            case NORTH -> new Box(0, 0, 0, 1, 1, depth);
            case SOUTH -> new Box(0, 0, 1 - depth, 1, 1, 1);
            case EAST -> new Box(1 - depth, 0, 0, 1, 1, 1);
            default -> new Box(0, 0, 0, depth, 1, 1);
        };
    }
}
