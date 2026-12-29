package net.sevenstars.middleearth.features.generation.caves;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructurePiecesCollector;
import net.minecraft.structure.pool.StructurePool;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureType;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.biomes.caves.DepthBands;
import net.sevenstars.middleearth.features.generation.biomes.surface.MapBasedCustomBiome;
import net.sevenstars.middleearth.features.generation.chunkgen.CaveProbe;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapRuntime;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A dwarf mine in the Misty Mountains' caves: rooms from its pools grown through the rock by MineGrower, and where an
 * open end looks over a chasm, a bridge to the far rim with the mine going on behind it. The start is chosen by depth
 * band and refused where the rock is too broken. Its numbers and peaks tag come from its structure JSON; the peaks are read
 * once per server, so a /reload that changes the tag takes effect at the next server start.
 */
public final class MistyDwarfMineStructure extends Structure {
    public static final MapCodec<MistyDwarfMineStructure> CODEC = RecordCodecBuilder.mapCodec(
            instance -> instance.group(
                    configCodecBuilder(instance),
                    StructurePool.REGISTRY_CODEC.fieldOf("start_pool").forGetter(structure -> structure.startPool),
                    StructurePool.REGISTRY_CODEC.fieldOf("corridor_pool").forGetter(structure -> structure.corridorPool),
                    StructurePool.REGISTRY_CODEC.fieldOf("ends_pool").forGetter(structure -> structure.endsPool),
                    StructurePool.REGISTRY_CODEC.fieldOf("plugs_pool").forGetter(structure -> structure.plugsPool),
                    Codec.intRange(0, 20).fieldOf("size").forGetter(structure -> structure.size),
                    Codec.intRange(1, 128).fieldOf("max_distance_from_center").forGetter(structure -> structure.maxDistance),
                    MineLayout.CODEC.fieldOf("layout").forGetter(structure -> structure.layout),
                    TagKey.codec(RegistryKeys.BIOME).fieldOf("peaks").forGetter(structure -> structure.peaks),
                    MistyStart.CODEC.fieldOf("start").forGetter(structure -> structure.startRules),
                    MistyBridges.CODEC.fieldOf("bridges").forGetter(structure -> structure.bridgeRules)
            ).apply(instance, MistyDwarfMineStructure::new));

    private static final int MASK_2 = 3;

    private static final Identifier MINE_CORRIDOR = MiddleEarth.id("mine_corridor");

    private final RegistryEntry<StructurePool> startPool;
    private final RegistryEntry<StructurePool> corridorPool;
    private final RegistryEntry<StructurePool> endsPool;
    private final RegistryEntry<StructurePool> plugsPool;
    private final int size;
    private final int maxDistance;
    private final MineLayout layout;
    private final TagKey<Biome> peaks;
    private final MistyStart startRules;
    private final MistyBridges bridgeRules;
    // the peaks tag's biomes, read once from the server's biome registry the structure belongs to
    private volatile Set<RegistryKey<Biome>> peakBiomes;

    private MistyDwarfMineStructure(Config config, RegistryEntry<StructurePool> startPool, RegistryEntry<StructurePool> corridorPool, RegistryEntry<StructurePool> endsPool,
                                    RegistryEntry<StructurePool> plugsPool, int size, int maxDistance, MineLayout layout, TagKey<Biome> peaks, MistyStart startRules,
                                    MistyBridges bridgeRules) {
        super(config);
        this.startPool = startPool;
        this.corridorPool = corridorPool;
        this.endsPool = endsPool;
        this.plugsPool = plugsPool;
        this.size = size;
        this.maxDistance = maxDistance;
        this.layout = layout;
        this.peaks = peaks;
        this.startRules = startRules;
        this.bridgeRules = bridgeRules;
    }

    /** The biomes of the peaks tag, where starts are likelier; an empty tag is logged, as it leaves no peaks. */
    public Set<RegistryKey<Biome>> peakBiomes(DynamicRegistryManager registries) {
        Set<RegistryKey<Biome>> biomes = peakBiomes;
        if (biomes != null) return biomes;
        Set<RegistryKey<Biome>> found = new HashSet<>();
        registries.getOrThrow(RegistryKeys.BIOME).iterateEntries(peaks).forEach(entry -> entry.getKey().ifPresent(found::add));
        if (found.isEmpty()) MiddleEarth.LOGGER.logError("The Misty dwarf mine's peaks tag " + peaks.id() + " holds no biomes");
        biomes = Set.copyOf(found);
        peakBiomes = biomes;
        return biomes;
    }

    @Override
    protected Optional<StructurePosition> getStructurePosition(Context context) {
        ChunkPos chunkPos = context.chunkPos();
        MiddleEarthMapRuntime map = MiddleEarthMapRuntime.getInstance();
        int x = chunkPos.getCenterX();
        int z = chunkPos.getCenterZ();
        if (MistyCaves.weight(map, x, z) < startRules.minWeight()) return Optional.empty();
        MapBasedCustomBiome biome = map.getBiome(x, z);
        boolean onPeaks = biome != null && peakBiomes(context.dynamicRegistryManager()).contains(biome.getBiomeKey());
        if (context.random().nextInt(startRules.placementRoll()) >= (onPeaks ? startRules.peaksChance() : startRules.elsewhereChance())) return Optional.empty();
        DepthBands.Edges edges = new MistyCaves(context.seed()).edgesAt(map, x, z);
        CaveProbe probe = new CaveProbe(context.seed(), context.world());
        // band rolled once. A start the rock refuses is retried higher or lower in the same band, so the share holds
        boolean delved = context.random().nextInt(startRules.bandRoll()) < startRules.delvedDeep();
        for (int attempt = 0; attempt < startRules.tries(); attempt++) {
            Optional<StructurePosition> position = tryStart(context, probe, new BlockPos(chunkPos.getStartX(), startY(edges, context.random(), delved), chunkPos.getStartZ()));
            if (position.isPresent()) return position;
        }
        return Optional.empty();
    }

    private Optional<StructurePosition> tryStart(Context context, CaveProbe probe, BlockPos pos) {
        if (airShare(probe, pos) > startRules.maxAir()) return Optional.empty();
        MineSession session = new MineSession(context, probe, new MistyCaves(context.seed()));
        List<StructurePiece> all = JigsawAssembler.assemble(context, startPool, Optional.empty(), Optional.empty(), pos, size, startRules.targetMax(), List.of(), session::fits, session::capFits,
                MineGrower.random(context.seed(), pos, layout.salts().random() + startRules.salt()));
        if (all.size() < startRules.minPieces()) return Optional.empty();
        MineGrower grower = new MineGrower(session, layout, new Growth(context), all, 1, List.of(pos));
        grower.grow(context.chunkPos().x, context.chunkPos().z, startRules.targetMin(), startRules.targetMax());
        grower.joinNearbyEnds();
        continueAcrossDrops(grower);
        grower.sealLevels();
        grower.capOpenings();
        BlockBox first = all.get(0).getBoundingBox();
        StructurePiecesCollector collector = new StructurePiecesCollector();
        all.forEach(collector::addPiece);
        return Optional.of(new StructurePosition(new BlockPos(first.getCenter().getX(), pos.getY(), first.getCenter().getZ()), Either.right(collector)));
    }

    private static int startY(DepthBands.Edges edges, Random random, boolean delved) {
        float share = random.nextFloat() * 0.5f;
        if (delved) return edges.at(DepthBands.Band.MITHRIL, 0.5f + share);
        return edges.at(DepthBands.Band.MIDDLE, share);
    }

    private float airShare(CaveProbe probe, BlockPos pos) {
        int air = 0;
        int total = 0;
        for (int x = pos.getX() - startRules.airRadius(); x <= pos.getX() + startRules.airRadius(); x++) {
            for (int y = pos.getY(); y <= pos.getY() + startRules.airHeight(); y += 2) {
                for (int z = pos.getZ() - startRules.airRadius(); z <= pos.getZ() + startRules.airRadius(); z++) {
                    total++;
                    if (!probe.solid(x, y, z)) air++;
                }
            }
        }
        return (float) air / total;
    }

    // where an opening faces a drop, a bridge to rock on the far side and a mine continuing from there
    private void continueAcrossDrops(MineGrower grower) {
        MineOpenings openings = new MineOpenings(grower.session, grower.pieces);
        for (int i = 0; i < openings.size() && grower.bridged.size() < bridgeRules.maxContinuations(); i++) {
            if (openings.facings.get(i).getAxis() == Direction.Axis.Y || openings.connected(i) || grower.bridged.contains(openings.positions.get(i))) continue;
            tryBridge(grower, openings.positions.get(i), openings.facings.get(i));
        }
    }

    // a bridge from an open end, with the mine continuing on the far side. True when one was added
    private boolean tryBridge(MineGrower grower, BlockPos opening, Direction out) {
        if (grower.bridged.size() >= bridgeRules.maxContinuations()) return false;
        int landing = MineBridge.landingLength(grower.session.context.structureTemplateManager(), false);
        if (landing < 0) return false;
        Optional<List<StructurePiece>> added = continueFrom(grower, opening, out, landing, MineGrower.boxesOf(grower.pieces));
        if (added.isEmpty()) return false;
        for (StructurePiece piece : grower.pieces) {
            if (piece.getBoundingBox().contains(opening)) {
                grower.session.links.computeIfAbsent(piece, key -> new ArrayList<>()).addAll(added.get());
                break;
            }
        }
        grower.pieces.addAll(added.get());
        grower.bridged.add(opening);
        return true;
    }

    // pieces added by a bridge from the opening, 0 when there is none
    private int bridgeFrom(MineGrower grower, BlockPos opening, Direction out, List<BlockBox> taken) {
        int before = grower.pieces.size();
        if (!tryBridge(grower, opening, out)) return 0;
        grower.pieces.subList(before, grower.pieces.size()).forEach(piece -> taken.add(piece.getBoundingBox()));
        return grower.pieces.size() - before;
    }

    private Optional<List<StructurePiece>> continueFrom(MineGrower grower, BlockPos opening, Direction out, int landing, List<BlockBox> taken) {
        MineSession session = grower.session;
        Context context = session.context;
        CaveProbe probe = session.probe;
        int deckY = opening.getY() - 1;
        // the pieces stop short of the chasm, so the floor ahead of the opening is walked to its edge first
        int lead = 0;
        while (lead < bridgeRules.maxLead()) {
            BlockPos cell = opening.offset(out, lead + 1);
            if (!probe.solid(cell.getX(), deckY, cell.getZ())) break;
            lead++;
        }
        int[] chasm = measureChasm(probe, opening, out, lead, deckY);
        int gap = chasm[0];
        int dropped = chasm[1];
        if (gap < bridgeRules.minGap() || gap >= bridgeRules.maxGap() || dropped < gap * bridgeRules.dropShare()) return Optional.empty();
        // the walk to the edge is a plain tunnel, the span starts at the edge
        MineTunnelPiece tunnel = lead > 0 ? MineGrower.tunnel(opening, out, 1, lead, deckY) : null;
        int count = grower.bridged.size();
        // every span that reaches the far rim without overshooting too far is tried, shortest first
        for (int span = 0; span < MineBridge.SPAN_LENGTH.length; span++) {
            int length = MineBridge.SPAN_LENGTH[span];
            int over = length - 1 - gap;
            if (over < -bridgeRules.spanShortBy() || over > bridgeRules.spanLongBy()) continue;
            int hash = MistyCaves.mix(opening.getX(), opening.getZ(), bridgeRules.salt() + count);
            Optional<List<StructurePiece>> bridge = MineBridge.bridge(context.structureTemplateManager(), probe, span, (MistyCaves.mix(hash, 1, 0) & MASK_2) == 0, out,
                    opening.offset(out, lead + (length - 1) / 2).withY(deckY),
                    (MistyCaves.mix(hash, 2, 0) & MASK_2) == 0, (MistyCaves.mix(hash, 3, 0) & MASK_2) == 0, true, false, false);
            if (bridge.isEmpty()) continue;
            List<StructurePiece> built = new ArrayList<>(bridge.get());
            if (tunnel != null) built.add(tunnel);
            if (overlapsPiece(built, taken)) continue;

            // the continuation starts right behind the far landing, with a corridor end facing back at it
            BlockPos start = opening.offset(out, lead + length + landing).withY(deckY + 1);
            List<BlockBox> blocked = new ArrayList<>(taken);
            built.forEach(piece -> blocked.add(piece.getBoundingBox()));
            List<StructurePiece> pieces = JigsawAssembler.assemble(context, corridorPool, Optional.of(MINE_CORRIDOR), Optional.of(out.getOpposite()), start, bridgeRules.continuationSize(), Integer.MAX_VALUE,
                    blocked, session::fits, session::capFits, grower.random(opening, bridgeRules.continuationSalt()));
            if (pieces.size() < bridgeRules.continuationMinPieces()) continue;
            List<StructurePiece> result = new ArrayList<>(built);
            result.addAll(pieces);
            return Optional.of(result);
        }
        return Optional.empty();
    }

    // the cells past the lead that are open air at deck height, and how many of them have a drop under them
    private int[] measureChasm(CaveProbe probe, BlockPos opening, Direction out, int lead, int deckY) {
        int gap = 0;
        int dropped = 0;
        while (gap < bridgeRules.maxGap()) {
            BlockPos cell = opening.offset(out, lead + gap + 1);
            if (probe.solid(cell.getX(), deckY, cell.getZ()) || probe.solid(cell.getX(), deckY + 1, cell.getZ())) break;
            boolean drop = true;
            for (int down = 1; down <= bridgeRules.dropDepth() && drop; down++) drop = !probe.solid(cell.getX(), deckY - down, cell.getZ());
            if (drop) dropped++;
            gap++;
        }
        return new int[]{gap, dropped};
    }

    // bridge pieces may touch the pieces around them by a block, as assembled ones do, but not share space
    private static boolean overlapsPiece(List<StructurePiece> pieces, List<BlockBox> taken) {
        for (StructurePiece piece : pieces) {
            BlockBox box = piece.getBoundingBox();
            for (BlockBox other : taken) {
                if (box.getMinX() + 1 <= other.getMaxX() && box.getMaxX() - 1 >= other.getMinX()
                        && box.getMinY() + 1 <= other.getMaxY() && box.getMaxY() - 1 >= other.getMinY()
                        && box.getMinZ() + 1 <= other.getMaxZ() && box.getMaxZ() - 1 >= other.getMinZ()) return true;
            }
        }
        return false;
    }

    // the Misty mine's side of the growth: its own pools, bridges where growth is blocked or an end looks over a drop,
    // and a wave's pieces counted again against the target, so its waves stop sooner
    private final class Growth implements MineGrower.Hooks {
        private final Context context;

        private Growth(Context context) {
            this.context = context;
        }

        @Override
        public List<StructurePiece> assemble(MineGrower.Pool pool, BlockPos start, Direction facing, int size, int limit, List<BlockBox> taken,
                                             JigsawAssembler.Fit accept, JigsawAssembler.Fit acceptEnd, Random random) {
            RegistryEntry<StructurePool> entry = switch (pool) {
                case CORRIDORS -> corridorPool;
                case ENDS -> endsPool;
                case PLUGS -> plugsPool;
            };
            return JigsawAssembler.assemble(context, entry, Optional.of(MINE_CORRIDOR), Optional.of(facing), start, size, limit, taken, accept, acceptEnd, random);
        }

        @Override
        public int whereBlocked(MineGrower grower, BlockPos opening, Direction out, List<BlockBox> taken) {
            // nothing fits there, perhaps because a cave lies in the way: try to bridge it
            return bridgeFrom(grower, opening, out, taken);
        }

        @Override
        public int overDrops(MineGrower grower, MineOpenings openings, List<Integer> drops, List<BlockBox> taken) {
            int added = 0;
            for (int n = 0; n < Math.min(bridgeRules.waveBridges(), drops.size()) && grower.bridged.size() < bridgeRules.maxContinuations(); n++) {
                int index = drops.get(n);
                added += bridgeFrom(grower, openings.positions.get(index), openings.facings.get(index), taken);
            }
            return added;
        }

        @Override
        public int grownSize(int pieces, int addedThisWave) {
            return pieces + addedThisWave;
        }
    }

    @Override
    public StructureType<?> getType() {
        return Caves.MISTY_DWARF_MINE;
    }
}
