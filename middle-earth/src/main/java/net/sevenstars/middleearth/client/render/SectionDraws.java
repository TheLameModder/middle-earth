package net.sevenstars.middleearth.client.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.DynamicUniforms;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.BlockRenderLayer;
import net.minecraft.client.render.BlockRenderLayerGroup;
import net.minecraft.client.render.SectionRenderState;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.chunk.AbstractChunkRenderData;
import net.minecraft.client.render.chunk.Buffers;
import net.minecraft.client.render.chunk.ChunkBuilder;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.sevenstars.middleearth.client.lod.LodRenderer;
import net.sevenstars.middleearth.client.settings.OptionsFile;
import net.sevenstars.middleearth.compat.ModCompat;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Supplier;

/**
 * Batched terrain draws. Opaque section meshes are stored relative to their region (8x4x8 sections, see
 * SectionRegionMesh), so every section of a region shares one ChunkSection uniform (the region's origin) and all of a
 * region's sections in one arena draw in a single multi-draw call. Facing groups that turn their back on the camera
 * for a whole section are left out of the call. Translucent and tripwire meshes keep vanilla's per-section path.
 * <p>
 * The terrain shaders need no change: they add ChunkPosition to Position, which is still the world position.
 * Render thread only, except {@link #active()} and {@link #regionKey}.
 */
@Environment(EnvType.CLIENT)
public final class SectionDraws {
    public static final int REGION_X = 8, REGION_Y = 4, REGION_Z = 8;
    private static final int STRIDE = VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL.getVertexSize();
    private static final boolean ACTIVE = computeActive();

    private static final Batch FRAME = new Batch();
    private static boolean frameOpen;
    private static long frameMillis;
    private static double camX, camY, camZ;
    // Regions draw nearest first, so near ground, trunks and canopy fill the depth buffer before what they hide is
    // shaded. Sections inside a region keep vanilla's order, which already runs outward from the camera
    private static final boolean DRAW_ORDER = Boolean.parseBoolean(System.getProperty("middleearth.drawOrder", "true"));
    private static final List<String> SECTION_UNIFORM = List.of("ChunkSection");
    private static final Supplier<String> OPAQUE_PASS_LABEL = () -> "Section layers for " + BlockRenderLayerGroup.OPAQUE.getName();

    public static boolean drawOrder() {
        return DRAW_ORDER;
    }

    private static double regionDistanceSq(Sub s) {
        double dx = Math.max(0, Math.max(s.x - camX, camX - (s.x + REGION_X * 16)));
        double dy = Math.max(0, Math.max(s.y - camY, camY - (s.y + REGION_Y * 16)));
        double dz = Math.max(0, Math.max(s.z - camZ, camZ - (s.z + REGION_Z * 16)));
        return dx * dx + dy * dy + dz * dz;
    }
    private static final Matrix4f frameMatrix = new Matrix4f();
    private static int callsLastFrame, sectionsLastFrame;

    private SectionDraws() {
    }

    private static boolean computeActive() {
        if (ModCompat.SODIUM || ModCompat.TERRAIN_DRAWS_REPLACED) return false;
        if (!OptionsFile.engineSwitch(FabricLoader.getInstance().getGameDir(), "sectionMultiDraw", "multidraw")) return false;
        if (!SectionArena.active()) return false;
        return SectionMultiDrawer.class.isAssignableFrom(net.minecraft.client.gl.GlCommandEncoder.class);
    }

    /** Fixed for the session: opaque meshes are built region-relative and drawn here. Any thread. */
    public static boolean active() {
        return ACTIVE;
    }

    /** A packed section position's region, as a packed position of region coordinates. Any thread. */
    public static long regionKey(long sectionPos) {
        return ChunkSectionPos.asLong(ChunkSectionPos.unpackX(sectionPos) >> 3, ChunkSectionPos.unpackY(sectionPos) >> 2,
                ChunkSectionPos.unpackZ(sectionPos) >> 3);
    }

    /**
     * The origin a section's mesh in this layer is drawn against: its region's origin when the mesh is region-relative,
     * otherwise the section's own (vanilla) origin. Pass it as ChunkSection's position.
     */
    public static BlockPos drawOrigin(ChunkBuilder.BuiltChunk chunk, BlockRenderLayer layer) {
        AbstractChunkRenderData data = chunk.getCurrentRenderData();
        Buffers buffers = data == null ? null : data.getBuffersForLayer(layer);
        if (buffers == null || groups(buffers) == null) return chunk.getOrigin();
        return regionOrigin(chunk.getOrigin());
    }

    /**
     * True when these section buffers hold a mesh packed in CompactTerrain's 16-byte format, which only a compact
     * pipeline (vertex format CompactTerrain.FORMAT) can draw.
     */
    public static boolean isCompact(Buffers buffers) {
        MeshGroups groups = buffers == null ? null : groups(buffers);
        return groups != null && groups.compact;
    }

    // a block coordinate masked with these gives its region's origin
    private static final int REGION_MASK_X = ~(REGION_X * 16 - 1), REGION_MASK_Y = ~(REGION_Y * 16 - 1), REGION_MASK_Z = ~(REGION_Z * 16 - 1);

    private static BlockPos regionOrigin(BlockPos sectionOrigin) {
        return new BlockPos(sectionOrigin.getX() & REGION_MASK_X, sectionOrigin.getY() & REGION_MASK_Y, sectionOrigin.getZ() & REGION_MASK_Z);
    }

    private static MeshGroups groups(Buffers buffers) {
        return ((MeshGroups.Holder) (Object) buffers).middleearth$groups();
    }

    // ---- the main terrain pass ----

    /** Start of WorldRenderer.renderBlockLayers. */
    public static void beginFrame(Matrix4fc modelView, double cameraX, double cameraY, double cameraZ) {
        if (!ACTIVE) return;
        frameOpen = true;
        frameMillis = Util.getMeasuringTimeMs();
        frameMatrix.set(modelView);
        camX = cameraX;
        camY = cameraY;
        camZ = cameraZ;
        FRAME.reset();
    }

    /**
     * Offered each section layer while vanilla builds its draw list; true when this class draws it, so vanilla leaves
     * it out (and writes no uniform for it).
     */
    public static boolean take(ChunkBuilder.BuiltChunk chunk, BlockRenderLayer layer, Buffers buffers) {
        if (buffers == null) return false;
        // hidden behind terrain: left out here as well as by HiZSectionMixin, whichever of the two runs first
        if (!HiZ.sectionVisible(chunk.getOrigin())) return true;
        MeshGroups groups = groups(buffers);
        // vanilla can't draw a packed mesh with its 32-byte pipeline: when this class can't either, it is skipped
        boolean compact = groups != null && groups.compact;
        if (!frameOpen) return compact;
        int li = layer == BlockRenderLayer.SOLID ? 0 : layer == BlockRenderLayer.CUTOUT ? 1 : -1;
        if (li < 0) return compact;
        if (groups == null || buffers.getIndexBuffer() != null) return compact;
        if (buffers.getIndexCount() == 0 || buffers.getVertexBuffer().isClosed()) return true;
        BlockPos o = chunk.getOrigin();
        // a fading section can't share its region's uniform; its fade is stepped in 1/32s so fading sections still
        // batch together instead of each needing its own call every frame. With the far land's edge band on,
        // terrain.fsh ignores the fade, so every section packs as fully faded in
        float visibility = LodRenderer.packChunkFade(1f);
        if (visibility <= 1.5f) {
            float fade = chunk.method_76298(frameMillis);
            if (fade < 1f) fade = Math.round(fade * 32f) / 32f;
            visibility = LodRenderer.packChunkFade(fade);
        }
        boolean cull = layer.getPipeline().isCull();
        FRAME.add(li, o.getX() & REGION_MASK_X, o.getY() & REGION_MASK_Y, o.getZ() & REGION_MASK_Z, buffers, groups, visibility, cull,
                camX - o.getX(), camY - o.getY(), camZ - o.getZ());
        return true;
    }

    /**
     * Replaces SectionRenderState.renderSection for the opaque group while a batched frame is open: vanilla's own
     * (left-over) draws, then the batched ones, in one pass per the vanilla order. False to let vanilla draw.
     */
    public static boolean renderOpaque(SectionRenderState state, BlockRenderLayerGroup group, GpuSampler sampler) {
        if (!frameOpen || group != BlockRenderLayerGroup.OPAQUE) return false;
        frameOpen = false;
        long span = FrameStats.spanStart();
        GpuTextureView atlas = state.textureView();
        FRAME.prepare(frameMatrix, atlas.getWidth(0), atlas.getHeight(0), state.maxIndicesRequired());
        if (RegionLightTable.ENABLED) {
            RegionLightTable.beginFrame();
            FRAME.assignLightRows();
        }
        MinecraftClient client = MinecraftClient.getInstance();
        Framebuffer framebuffer = group.getFramebuffer();
        int calls = 0;
        boolean wireframe = SharedConstants.HOTKEYS && client.wireFrame;
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                OPAQUE_PASS_LABEL, framebuffer.getColorAttachmentView(), OptionalInt.empty(),
                framebuffer.getDepthAttachmentView(), OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.bindTexture("Sampler2", client.gameRenderer.getLightmapTextureManager().getGlTextureView(),
                    RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            for (BlockRenderLayer layer : group.getLayers()) {
                List<RenderPass.RenderObject<GpuBufferSlice[]>> vanilla = state.drawsPerLayer().get(layer);
                int li = layer == BlockRenderLayer.SOLID ? 0 : layer == BlockRenderLayer.CUTOUT ? 1 : -1;
                boolean ours = li >= 0 && FRAME.hasDraws(li, false);
                boolean packed = li >= 0 && FRAME.hasDraws(li, true);
                if ((vanilla == null || vanilla.isEmpty()) && !ours && !packed) continue;
                pass.setPipeline(wireframe ? RenderPipelines.WIREFRAME : layer.getPipeline());
                pass.bindTexture("Sampler0", atlas, sampler);
                if (vanilla != null && !vanilla.isEmpty()) {
                    if (layer.isTranslucent()) vanilla = vanilla.reversed();
                    pass.drawMultipleIndexed(vanilla, FRAME.indexBuffer, FRAME.indexType, SECTION_UNIFORM, state.chunkSectionInfos());
                }
                if (ours) calls += FRAME.draw(pass, li, false);
                if (packed) {
                    pass.setPipeline(CompactTerrain.pipeline(layer));
                    pass.bindTexture("Sampler0", atlas, sampler);
                    calls += FRAME.draw(pass, li, true);
                }
            }
        }
        callsLastFrame = calls;
        sectionsLastFrame = FRAME.sections;
        FrameStats.spanEnd(span);
        return true;
    }

    /** Multi-draw calls and sections drawn by the last opaque terrain pass. */
    public static int callsLastFrame() {
        return callsLastFrame;
    }

    public static int sectionsLastFrame() {
        return sectionsLastFrame;
    }

    // ---- one set of draws: per layer, per region, per buffer and visibility value ----

    private static final class Sub {
        final int x, y, z;
        final GpuBuffer buffer;
        final int visibilityBits;
        final boolean compact;
        final IntArrayList counts = new IntArrayList();
        final IntArrayList bases = new IntArrayList();
        int uniform;
        int stamp;
        int lightRow = -1;
        // sort key for this frame (distance squared), and the uniform value kept from frame to frame: it reads the
        // shared frame matrix, which is updated in place, so only an atlas resize makes a new one
        double order;
        DynamicUniforms.ChunkSectionsValue value;
        int valueAtlasW, valueAtlasH;

        Sub(int x, int y, int z, GpuBuffer buffer, int visibilityBits, boolean compact) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.buffer = buffer;
            this.visibilityBits = visibilityBits;
            this.compact = compact;
        }
    }

    private static final class Batch {
        @SuppressWarnings("unchecked")
        final Long2ObjectOpenHashMap<ArrayList<Sub>>[] byRegion = new Long2ObjectOpenHashMap[]{new Long2ObjectOpenHashMap<>(), new Long2ObjectOpenHashMap<>()};
        @SuppressWarnings("unchecked")
        final ArrayList<Sub>[] live = new ArrayList[]{new ArrayList<>(), new ArrayList<>()};
        int stamp;
        int sections;
        int maxIndices;
        GpuBufferSlice[] uniforms = new GpuBufferSlice[0];
        DynamicUniforms.ChunkSectionsValue[] values = new DynamicUniforms.ChunkSectionsValue[0];
        final ArrayList<Sub> lightOrder = new ArrayList<>();
        GpuBuffer indexBuffer;
        VertexFormat.IndexType indexType;
        long nativeInts;
        int nativeIntCapacity;
        long offsets;
        int offsetCapacity;

        void reset() {
            stamp++;
            sections = 0;
            maxIndices = 0;
            live[0].clear();
            live[1].clear();
            // forget regions not drawn for a while, so walking away doesn't keep every region ever seen
            if ((stamp & 63) == 0) {
                for (Long2ObjectOpenHashMap<ArrayList<Sub>> map : byRegion) {
                    map.values().removeIf(list -> {
                        list.removeIf(s -> stamp - s.stamp > 60);
                        return list.isEmpty();
                    });
                }
            }
        }

        void add(int li, int rx, int ry, int rz, Buffers buffers, MeshGroups groups, float visibility, boolean cull, double lx, double ly, double lz) {
            GpuBuffer vb = buffers.getVertexBuffer();
            boolean compact = groups != null && groups.compact;
            int stride = compact ? CompactTerrain.STRIDE : STRIDE;
            GpuBuffer target;
            int base;
            if (vb instanceof ArenaSlice slice) {
                target = slice.arenaBuffer();
                base = (int) (slice.offset / stride);
            } else {
                target = vb;
                base = 0;
            }
            int bits = Float.floatToIntBits(visibility);
            long key = BlockPos.asLong(rx, ry, rz);
            ArrayList<Sub> list = byRegion[li].get(key);
            if (list == null) byRegion[li].put(key, list = new ArrayList<>(1));
            Sub sub = null;
            for (int i = 0, n = list.size(); i < n; i++) {
                Sub s = list.get(i);
                if (s.buffer == target && s.visibilityBits == bits && s.compact == compact) {
                    sub = s;
                    break;
                }
            }
            if (sub == null) list.add(sub = new Sub(rx, ry, rz, target, bits, compact));
            if (sub.stamp != stamp) {
                sub.stamp = stamp;
                sub.counts.clear();
                sub.bases.clear();
                live[li].add(sub);
            }
            sections++;
            if (groups == null) {
                emit(sub, base, 0, buffers.getIndexCount() / 6);
                return;
            }
            // contiguous groups that face the camera merge into one range
            int quad = 0, runStart = -1, runEnd = -1;
            for (int g = 0; g < MeshGroups.COUNT; g++) {
                int n = groups.quads[g];
                if (n == 0) continue;
                if (!cull || groups.faces(g, lx, ly, lz)) {
                    if (runEnd == quad) {
                        runEnd += n;
                    } else {
                        if (runStart >= 0) emit(sub, base, runStart, runEnd);
                        runStart = quad;
                        runEnd = quad + n;
                    }
                }
                quad += n;
            }
            if (runStart >= 0) emit(sub, base, runStart, runEnd);
        }

        private void emit(Sub sub, int base, int fromQuad, int toQuad) {
            int count = (toQuad - fromQuad) * 6;
            if (count <= 0) return;
            sub.counts.add(count);
            sub.bases.add(base + fromQuad * 4);
            if (count > maxIndices) maxIndices = count;
        }

        boolean hasDraws(int li, boolean compact) {
            if (indexBuffer == null) return false;
            ArrayList<Sub> subs = live[li];
            for (int i = 0, n = subs.size(); i < n; i++) if (subs.get(i).compact == compact) return true;
            return false;
        }

        /** Uniforms and the shared quad index buffer, before the pass opens. */
        void prepare(Matrix4fc modelView, int atlasW, int atlasH, int vanillaMaxIndices) {
            if (DRAW_ORDER) {
                for (ArrayList<Sub> layer : live) {
                    for (int i = 0, n = layer.size(); i < n; i++) layer.get(i).order = regionDistanceSq(layer.get(i));
                    sortByOrder(layer);
                }
            }
            int n = live[0].size() + live[1].size();
            int need = Math.max(maxIndices, vanillaMaxIndices);
            RenderSystem.ShapeIndexBuffer quads = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
            indexBuffer = need == 0 ? null : quads.getIndexBuffer(need);
            indexType = need == 0 ? null : quads.getIndexType();
            if (n == 0) return;
            // the uniform writer takes an array of exactly n values: kept while the count holds, as it does when still
            if (values.length != n) values = new DynamicUniforms.ChunkSectionsValue[n];
            int i = 0;
            for (ArrayList<Sub> layer : live) {
                for (int k = 0, m = layer.size(); k < m; k++) {
                    Sub s = layer.get(k);
                    s.uniform = i;
                    if (s.value == null || s.value.modelView() != modelView || s.valueAtlasW != atlasW || s.valueAtlasH != atlasH) {
                        s.value = new DynamicUniforms.ChunkSectionsValue(modelView, s.x, s.y, s.z, Float.intBitsToFloat(s.visibilityBits), atlasW, atlasH);
                        s.valueAtlasW = atlasW;
                        s.valueAtlasH = atlasH;
                    }
                    values[i++] = s.value;
                }
            }
            uniforms = RenderSystem.getDynamicUniforms().writeChunkSections(values);
        }

        // nearest regions first, so when rows run short it is the far ones that keep vertex light
        void assignLightRows() {
            lightOrder.clear();
            // added one by one: addAll copies through a fresh array
            for (ArrayList<Sub> layer : live) for (int i = 0, n = layer.size(); i < n; i++) lightOrder.add(layer.get(i));
            double cx = camX - REGION_X * 8, cy = camY - REGION_Y * 8, cz = camZ - REGION_Z * 8;
            for (int i = 0, n = lightOrder.size(); i < n; i++) {
                Sub s = lightOrder.get(i);
                s.order = (s.x - cx) * (s.x - cx) + (s.y - cy) * (s.y - cy) + (s.z - cz) * (s.z - cz);
            }
            sortByOrder(lightOrder);
            for (int i = 0, n = lightOrder.size(); i < n; i++) {
                Sub s = lightOrder.get(i);
                s.lightRow = RegionLightTable.row(s.x, s.y, s.z);
            }
        }

        // stable insertion sort by Sub.order: allocation-free (a List.sort of this size would make TimSort scratch every
        // frame), and the order barely changes between frames, so it runs in close to one pass
        private static void sortByOrder(ArrayList<Sub> list) {
            for (int i = 1, n = list.size(); i < n; i++) {
                Sub s = list.get(i);
                int j = i - 1;
                while (j >= 0 && list.get(j).order > s.order) {
                    list.set(j + 1, list.get(j));
                    j--;
                }
                list.set(j + 1, s);
            }
        }

        /** Draws one layer's batches of one vertex format into the open pass; returns the multi-draw calls made. */
        int draw(RenderPass pass, int li, boolean compact) {
            SectionMultiDrawer drawer = (SectionMultiDrawer) RenderSystem.getDevice().createCommandEncoder();
            int calls = 0;
            ArrayList<Sub> subs = live[li];
            for (int k = 0, m = subs.size(); k < m; k++) {
                Sub s = subs.get(k);
                int n = s.counts.size();
                if (n == 0 || s.compact != compact) continue;
                ensureNative(n);
                long counts = nativeInts, bases = nativeInts + 4L * n;
                for (int i = 0; i < n; i++) {
                    MemoryUtil.memPutInt(counts + 4L * i, s.counts.getInt(i));
                    MemoryUtil.memPutInt(bases + 4L * i, s.bases.getInt(i));
                }
                drawer.middleearth$multiDraw(pass, s.buffer, indexBuffer, indexType, uniforms[s.uniform], counts, bases, offsets, n, s.lightRow);
                calls++;
            }
            return calls;
        }

        private void ensureNative(int draws) {
            if (nativeIntCapacity < draws) {
                if (nativeInts != 0) MemoryUtil.nmemFree(nativeInts);
                nativeIntCapacity = Math.max(draws, nativeIntCapacity * 2);
                nativeInts = MemoryUtil.nmemAlloc(8L * nativeIntCapacity);
            }
            if (offsetCapacity < draws) {
                if (offsets != 0) MemoryUtil.nmemFree(offsets);
                offsetCapacity = Math.max(draws, offsetCapacity * 2);
                // every range starts at the first index; its base vertex picks its quads
                offsets = MemoryUtil.nmemCalloc(offsetCapacity, 8);
            }
        }
    }
}
