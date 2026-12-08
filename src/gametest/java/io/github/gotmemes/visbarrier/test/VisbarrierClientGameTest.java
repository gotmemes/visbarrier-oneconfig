package io.github.gotmemes.visbarrier.test;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gotmemes.visbarrier.VisbarrierState;
import io.github.gotmemes.visbarrier.config.VisbarrierConfig;
import io.github.gotmemes.visbarrier.ctm.BarrierCtmModel;
import io.github.gotmemes.visbarrier.ctm.BarrierModelPlugin;
import io.github.gotmemes.visbarrier.ctm.CtmMath;
import io.github.gotmemes.visbarrier.render.BarrierRefresher;
import io.github.gotmemes.visbarrier.test.mixin.ClientLevelInvoker;
import io.github.gotmemes.visbarrier.test.mixin.ParticleEngineAccessor;
import io.github.gotmemes.visbarrier.test.mixin.ParticleGroupAccessor;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh;
import net.fabricmc.fabric.api.client.renderer.v1.sprite.SpriteFinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.particle.BlockMarker;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.BarrierBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.polyfrost.oneconfig.api.ui.v1.OneConfigUI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * End-to-end check on whichever backend the run was started with.
 *
 * <ul>
 *   <li>Toggling re-meshes exactly the barrier sections: no full invalidation, no compiled section
 *       ever drops back to UNCOMPILED (a hole), and every other section keeps its mesh object.</li>
 *   <li>The CTM model picks the 1.8.9 tile for every quadrant of a wall, an L corner and an
 *       isolated barrier, and faces between barriers are culled.</li>
 *   <li>Key B, {@code /visbarrier}, {@code ct}, {@code n} and {@code config} work, and holding a
 *       barrier in creative spawns no marker particles while barriers are visible.</li>
 * </ul>
 *
 * Screenshots (build/run/clientGameTest/screenshots/) are for judging the CTM look by eye.
 */
public final class VisbarrierClientGameTest implements FabricClientGameTest {

    private static final Logger LOGGER = LoggerFactory.getLogger("Visbarrier GameTest");

    // The player stands at (8.5, 100, 8.5) facing east, on a stone pad in section (0, 6, 0).
    // A 4 x 3 barrier wall at x = 20, y 99..101, z 3..6, seen from the west.
    private static final BlockPos WALL_CENTRE = new BlockPos(20, 100, 4);
    private static final BlockPos WALL_TOP_LEFT = new BlockPos(20, 101, 3);
    private static final BlockPos WALL_TOP_EDGE = new BlockPos(20, 101, 4);
    private static final BlockPos WALL_LEFT_EDGE = new BlockPos(20, 100, 3);
    /** L shape at x = 24: (z 10, y 100), (z 11, y 100), (z 10, y 101). This block has the inner corner. */
    private static final BlockPos L_CORNER = new BlockPos(24, 100, 10);
    private static final BlockPos ISOLATED = new BlockPos(20, 100, 13);
    /** 1 x 2 x 2 patch in a second barrier section, (2, 6, 0). */
    private static final BlockPos FAR_PATCH = new BlockPos(36, 100, 6);
    /** Stone pillar in section (1, 6, 1): must never be re-meshed by a toggle. */
    private static final BlockPos CONTROL = new BlockPos(20, 100, 17);

    /** One position per section that contains barriers. */
    private static final List<BlockPos> BARRIER_SECTIONS = List.of(WALL_CENTRE, FAR_PATCH);

    @Override
    public void runTest(ClientGameTestContext context) {
        // The test window is a real window on the desktop; losing focus would open the pause
        // screen, and keybinds (correctly) do not fire while a screen is open.
        context.runOnClient(mc -> {
            mc.options.pauseOnLostFocus = false;
            // The harness turns chunk fade-in off (0.0) and sets Chunk Builder to PLAYER_AFFECTED. Use
            // the vanilla defaults (0.75 s, NONE): a forced reload is visible as every section fading
            // in again, and SectionWatch asserts that a smooth refresh never does that.
            mc.options.chunkSectionFadeInTime().set(0.75);
            mc.options.prioritizeChunkUpdates().set(PrioritizeChunkUpdates.NONE);
        });

        try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
            buildScene(singleplayer);
            singleplayer.getConnection().waitForChunksRender();
            context.waitTicks(40);

            context.runOnClient(mc -> {
                if (VisbarrierState.barriersVisible()) {
                    throw new AssertionError("Barriers must start hidden");
                }
                if (!VisbarrierConfig.connectedTextures) {
                    throw new AssertionError("Connected textures should default to on (stale run config?)");
                }
            });
            expectBarrierSectionsShown(context, false, "start");
            LOGGER.info("00_hidden -> {}", context.takeScreenshot("00_hidden"));

            toggleSmoothly(context, () -> VisbarrierState.setVisible(true), true, "01_visible_ctm");
            int scanned = context.computeOnClient(mc -> BarrierRefresher.lastScanSections());
            if (scanned != BARRIER_SECTIONS.size()) {
                throw new AssertionError("Scan should find exactly the " + BARRIER_SECTIONS.size()
                        + " barrier sections, found " + scanned);
            }

            checkCtmModel(context);

            toggleSmoothly(context, () -> VisbarrierState.setVisible(false), false, "02_hidden_again");

            checkMarkerParticles(singleplayer, context);
            checkKeybindAndCommands(context);
            checkLargeStructure(singleplayer, context);
            checkResourcePackBypass(context);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Resource pack bypass
    // ---------------------------------------------------------------------------------------------

    private static final String TEST_PACK = "visbarrier-test-pack";

    /**
     * A resource pack that brings its own {@code textures/block/barrier.png} turns CTM off (1.8.9
     * behaviour), so the pack's texture shows on a plain cube. Removing the pack turns CTM back on.
     * The pack's texture is a byte copy of ours: only where it comes from matters.
     */
    private static void checkResourcePackBypass(ClientGameTestContext context) {
        Path pack = context.computeOnClient(mc -> {
            Path dir = mc.getResourcePackDirectory().resolve(TEST_PACK);
            Path texture = dir.resolve("assets/minecraft/textures/block/barrier.png");
            try (InputStream in = mc.getResourceManager().open(Identifier.withDefaultNamespace("textures/block/barrier.png"))) {
                Files.createDirectories(texture.getParent());
                Files.writeString(dir.resolve("pack.mcmeta"),
                        "{\"pack\":{\"description\":\"Visbarrier game test\",\"min_format\":97,\"max_format\":97}}");
                Files.write(texture, in.readAllBytes());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return dir;
        });

        reloadWithPack(context, true);
        context.runOnClient(mc -> {
            BlockStateModel model = model(mc, Blocks.BARRIER.defaultBlockState());
            LOGGER.info("with {}: ctmActive={}, model={}", TEST_PACK, BarrierModelPlugin.isCtmActive(), model.getClass().getSimpleName());
            if (BarrierModelPlugin.isCtmActive() || model instanceof BarrierCtmModel) {
                throw new AssertionError("A resource pack barrier texture should turn connected textures off");
            }
        });

        reloadWithPack(context, false);
        context.runOnClient(mc -> {
            if (!BarrierModelPlugin.isCtmActive() || !(model(mc, Blocks.BARRIER.defaultBlockState()) instanceof BarrierCtmModel)) {
                throw new AssertionError("Connected textures should come back once the resource pack is removed");
            }
            LOGGER.info("without {}: connected textures back on", TEST_PACK);
        });
        try (var files = Files.walk(pack)) {
            files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void reloadWithPack(ClientGameTestContext context, boolean enabled) {
        String id = "file/" + TEST_PACK;
        AtomicReference<CompletableFuture<Void>> reload = new AtomicReference<>();
        context.runOnClient(mc -> {
            PackRepository repository = mc.getResourcePackRepository();
            repository.reload();
            boolean changed = enabled ? repository.addPack(id) : repository.removePack(id);
            if (!changed) {
                throw new AssertionError("Could not " + (enabled ? "enable" : "disable") + " " + id + "; available: " + repository.getAvailableIds());
            }
            reload.set(mc.reloadResourcePacks());
        });
        context.waitFor(mc -> reload.get().isDone() && mc.gui.overlay() == null, 600);
        context.waitTicks(10);
    }

    // ---------------------------------------------------------------------------------------------
    // Scale: a barrier ceiling over the whole render distance
    // ---------------------------------------------------------------------------------------------

    /**
     * A 160 x 160 barrier ceiling at y 120 (section y 7) puts barriers in every column within render
     * distance, so the refresh is several ticks of budgeted dirtying rather than one. Same
     * guarantees as {@link #toggleSmoothly}: no invalidation, no holes, and only barrier sections
     * re-meshed. Frame times are logged, and a forced reload ({@code allChanged}) is run at the end
     * for comparison.
     */
    private static void checkLargeStructure(TestSingleplayerContext singleplayer, ClientGameTestContext context) {
        singleplayer.getServer().runCommand("fill -72 120 -72 87 120 87 minecraft:barrier");
        singleplayer.getServer().runCommand("tp @a 8.5 100 8.5 -90 -30");
        waitForRefresh(context);
        context.waitTicks(40);

        for (PrioritizeChunkUpdates mode : new PrioritizeChunkUpdates[]{PrioritizeChunkUpdates.NONE, PrioritizeChunkUpdates.NEARBY})
        for (boolean visible : new boolean[]{true, false}) {
            context.runOnClient(mc -> mc.options.prioritizeChunkUpdates().set(mode));
            String shot = (visible ? "08_ceiling_visible_" : "09_ceiling_hidden_") + mode.name().toLowerCase(java.util.Locale.ROOT);
            Long2ObjectOpenHashMap<SectionMesh> before = context.computeOnClient(VisbarrierClientGameTest::visibleMeshes);
            RenderCounters.INVALIDATIONS.set(0);
            RenderCounters.resetFrames();
            SectionWatch watch = new SectionWatch(before);

            context.runOnClient(mc -> VisbarrierState.setVisible(visible));
            int ticks = context.waitFor(mc -> {
                watch.poll(mc);
                SectionRenderDispatcher dispatcher = mc.levelRenderer.sectionRenderDispatcher();
                return BarrierRefresher.isIdle() && dispatcher != null && dispatcher.isQueueEmpty()
                        && barrierSectionsShow(mc, visible);
            }, 400);
            context.waitTicks(5);
            String frames = RenderCounters.frameSummary();

            Long2ObjectOpenHashMap<SectionMesh> after = context.computeOnClient(VisbarrierClientGameTest::visibleMeshes);
            LongOpenHashSet rebuilt = new LongOpenHashSet();
            for (var entry : before.long2ObjectEntrySet()) {
                SectionMesh now = after.get(entry.getLongKey());
                if (now != null && now != entry.getValue()) {
                    rebuilt.add(entry.getLongKey());
                }
            }
            int scanned = context.computeOnClient(mc -> BarrierRefresher.lastScanSections());
            LOGGER.info("{}: {} barrier sections scanned, applied in {} ticks ({} per tick); rebuilt {} of {} compiled visible sections; {}; invalidations={}; {} -> {}",
                    shot, scanned, ticks, BarrierRefresher.SECTIONS_PER_TICK, rebuilt.size(), before.size(),
                    watch.summary(), RenderCounters.INVALIDATIONS.get(), frames, context.takeScreenshot(shot));

            if (scanned <= BarrierRefresher.SECTIONS_PER_TICK) {
                throw new AssertionError(shot + ": the ceiling should put more than one tick's budget of sections in range, scanned " + scanned);
            }
            if (RenderCounters.INVALIDATIONS.get() != 0) {
                throw new AssertionError(shot + ": all geometry was invalidated (a forced reload)");
            }
            watch.assertSmooth(shot);
            LongSet barrierNodes = barrierNodes();
            for (long node : rebuilt) {
                if (SectionPos.y(node) != 7 && !barrierNodes.contains(node)) {
                    throw new AssertionError(shot + ": non-barrier section " + SectionPos.of(node) + " was re-meshed");
                }
            }
            if (rebuilt.size() < 10) {
                throw new AssertionError(shot + ": expected the visible ceiling sections to be re-meshed, only " + rebuilt.size() + " were");
            }
        }

        // For comparison only (not asserted): what the forced reload costs on the same scene, with the
        // barriers visible so both have the same geometry to build.
        context.runOnClient(mc -> {
            mc.options.prioritizeChunkUpdates().set(PrioritizeChunkUpdates.NONE);
            VisbarrierState.setVisible(true);
        });
        waitForRefresh(context);
        context.waitTicks(20);
        RenderCounters.resetFrames();
        Long2ObjectOpenHashMap<SectionMesh> before = context.computeOnClient(VisbarrierClientGameTest::visibleMeshes);
        SectionWatch watch = new SectionWatch(before);
        RenderCounters.INVALIDATIONS.set(0);
        context.runOnClient(mc -> mc.levelExtractor.allChanged());
        // allChanged only sets a flag; the invalidation happens in the next extract. Then watch the
        // whole fade-in (chunkSectionFadeInTime, 0.75 s by default).
        context.waitFor(mc -> RenderCounters.INVALIDATIONS.get() > 0, 40);
        for (int tick = 0; tick < 30; tick++) {
            context.runOnClient(watch::poll);
            context.waitTicks(1);
        }
        LOGGER.info("comparison, forced reload (allChanged) with barriers visible: {}; invalidations={}; {}",
                watch.summary(), RenderCounters.INVALIDATIONS.get(), RenderCounters.frameSummary());
        context.runOnClient(mc -> VisbarrierState.setVisible(false));
        waitForRefresh(context);
    }

    // ---------------------------------------------------------------------------------------------
    // Smooth refresh
    // ---------------------------------------------------------------------------------------------

    /**
     * Applies a change and waits for the barrier sections to show it, checking every tick that no
     * previously compiled visible section went back to UNCOMPILED. Afterwards exactly the barrier
     * sections must have new mesh objects, and nothing may have invalidated all geometry.
     */
    private static void toggleSmoothly(ClientGameTestContext context, Runnable change, boolean expectVisible, String shot) {
        Long2ObjectOpenHashMap<SectionMesh> before = context.computeOnClient(VisbarrierClientGameTest::visibleMeshes);
        LongSet barrierNodes = barrierNodes();
        for (long node : barrierNodes) {
            if (!before.containsKey(node)) {
                throw new AssertionError(shot + ": barrier section " + SectionPos.of(node) + " is not a compiled visible section");
            }
        }
        RenderCounters.INVALIDATIONS.set(0);
        SectionWatch watch = new SectionWatch(before);

        context.runOnClient(mc -> change.run());
        int ticks = context.waitFor(mc -> {
            watch.poll(mc);
            SectionRenderDispatcher dispatcher = mc.levelRenderer.sectionRenderDispatcher();
            return BarrierRefresher.isIdle() && dispatcher != null && dispatcher.isQueueEmpty()
                    && barrierSectionsShow(mc, expectVisible);
        }, 200);
        context.waitTicks(5);

        Long2ObjectOpenHashMap<SectionMesh> after = context.computeOnClient(VisbarrierClientGameTest::visibleMeshes);
        LongOpenHashSet rebuilt = new LongOpenHashSet();
        for (var entry : before.long2ObjectEntrySet()) {
            SectionMesh now = after.get(entry.getLongKey());
            if (now != null && now != entry.getValue()) {
                rebuilt.add(entry.getLongKey());
            }
        }
        LOGGER.info("{}: applied in {} ticks; rebuilt {} of {} compiled visible sections: {}; {}; invalidations={} -> {}",
                shot, ticks, rebuilt.size(), before.size(), describe(rebuilt), watch.summary(),
                RenderCounters.INVALIDATIONS.get(), context.takeScreenshot(shot));

        if (RenderCounters.INVALIDATIONS.get() != 0) {
            throw new AssertionError(shot + ": all geometry was invalidated (a forced reload)");
        }
        watch.assertSmooth(shot);
        if (!rebuilt.equals(barrierNodes)) {
            throw new AssertionError(shot + ": expected only the barrier sections " + describe(barrierNodes)
                    + " to be re-meshed, got " + describe(rebuilt));
        }
        long control = SectionPos.asLong(SectionPos.blockToSectionCoord(CONTROL.getX()),
                SectionPos.blockToSectionCoord(CONTROL.getY()), SectionPos.blockToSectionCoord(CONTROL.getZ()));
        if (!before.containsKey(control) || before.get(control) == CompiledSectionMesh.EMPTY) {
            throw new AssertionError(shot + ": the control section should be a compiled, non-empty visible section");
        }
    }

    private static Long2ObjectOpenHashMap<SectionMesh> visibleMeshes(Minecraft mc) {
        Long2ObjectOpenHashMap<SectionMesh> meshes = new Long2ObjectOpenHashMap<>();
        for (SectionRenderDispatcher.RenderSection section : mc.levelRenderer.visibleSections()) {
            SectionMesh mesh = section.getSectionMesh();
            if (mesh != CompiledSectionMesh.UNCOMPILED) {
                meshes.put(section.getSectionNode(), mesh);
            }
        }
        return meshes;
    }

    /**
     * Polled every tick while a change applies. It watches the sections that were compiled and
     * visible before the change, and records any that drop to UNCOMPILED (a hole) or start fading in
     * again ({@code getVisibility < 1}, the chunk fade a forced reload causes).
     */
    private static final class SectionWatch {
        private final Long2ObjectOpenHashMap<SectionMesh> before;
        private final AtomicReference<String> firstHole = new AtomicReference<>();
        private final AtomicReference<String> firstFade = new AtomicReference<>();
        private final AtomicInteger maxUncompiled = new AtomicInteger();
        private final AtomicInteger maxFading = new AtomicInteger();

        SectionWatch(Long2ObjectOpenHashMap<SectionMesh> before) {
            this.before = before;
        }

        void poll(Minecraft mc) {
            long now = Util.getMillis();
            long fadeMillis = Util.toMillis(mc.options.chunkSectionFadeInTime().get());
            int uncompiled = 0;
            int fading = 0;
            for (SectionRenderDispatcher.RenderSection section : mc.levelRenderer.visibleSections()) {
                long node = section.getSectionNode();
                if (!this.before.containsKey(node)) {
                    continue;
                }
                if (section.getSectionMesh() == CompiledSectionMesh.UNCOMPILED) {
                    uncompiled++;
                    this.firstHole.compareAndSet(null, SectionPos.of(node).toString());
                } else if (fadeMillis > 0 && section.getVisibility(now, fadeMillis) < 1.0F) {
                    fading++;
                    this.firstFade.compareAndSet(null, SectionPos.of(node).toString());
                }
            }
            this.maxUncompiled.accumulateAndGet(uncompiled, Math::max);
            this.maxFading.accumulateAndGet(fading, Math::max);
        }

        String summary() {
            return "of " + this.before.size() + " watched sections, at most " + this.maxUncompiled.get()
                    + " UNCOMPILED and " + this.maxFading.get() + " fading in at once";
        }

        void assertSmooth(String shot) {
            if (this.firstHole.get() != null) {
                throw new AssertionError(shot + ": section " + this.firstHole.get() + " dropped to UNCOMPILED during the refresh");
            }
            if (this.firstFade.get() != null) {
                throw new AssertionError(shot + ": section " + this.firstFade.get() + " faded in again during the refresh");
            }
        }
    }

    private static LongSet barrierNodes() {
        LongOpenHashSet nodes = new LongOpenHashSet();
        for (BlockPos pos : BARRIER_SECTIONS) {
            nodes.add(SectionPos.asLong(pos));
        }
        return nodes;
    }

    private static boolean barrierSectionsShow(Minecraft mc, boolean visible) {
        for (BlockPos pos : BARRIER_SECTIONS) {
            SectionRenderDispatcher.RenderSection section = mc.levelRenderer.viewArea().getRenderSectionAt(pos);
            if (section == null || section.getSectionMesh().hasTranslucentGeometry() != visible) {
                return false;
            }
        }
        return true;
    }

    private static void expectBarrierSectionsShown(ClientGameTestContext context, boolean visible, String when) {
        boolean ok = context.computeOnClient(mc -> barrierSectionsShow(mc, visible));
        if (!ok) {
            throw new AssertionError(when + ": barrier sections should " + (visible ? "" : "not ") + "have translucent geometry");
        }
    }

    private static String describe(LongSet nodes) {
        List<String> out = new ArrayList<>();
        for (long node : nodes) {
            out.add("[" + SectionPos.x(node) + "," + SectionPos.y(node) + "," + SectionPos.z(node) + "]");
        }
        return out.toString();
    }

    // ---------------------------------------------------------------------------------------------
    // CTM model
    // ---------------------------------------------------------------------------------------------

    /**
     * Emits single faces of real barriers into a mesh and reads each quadrant's tile back through
     * the blocks atlas. Expected tiles follow 1.8.9: WEST faces have U+ = south (+z), V+ = down.
     */
    private static void checkCtmModel(ClientGameTestContext context) {
        context.runOnClient(mc -> {
            if (!BarrierModelPlugin.isCtmActive()) {
                throw new AssertionError("The CTM model should be active with the bundled barrier texture");
            }
            BlockState barrier = Blocks.BARRIER.defaultBlockState();
            for (BlockState state : List.of(barrier, barrier.setValue(BarrierBlock.WATERLOGGED, true))) {
                if (!(model(mc, state) instanceof BarrierCtmModel)) {
                    throw new AssertionError(state + " is not using BarrierCtmModel: " + model(mc, state));
                }
            }

            int full = CtmMath.TILE_FULL, iso = CtmMath.TILE_ISOLATED, vert = CtmMath.TILE_VERTICAL;
            int horiz = CtmMath.TILE_HORIZONTAL, corner = CtmMath.TILE_CORNER;
            // Uniform faces are one whole-tile quad; mixed faces are 4 quadrant quads (TL, TR, BL, BR).
            expectTiles(mc, WALL_CENTRE, Direction.WEST, List.of(full));
            expectTiles(mc, WALL_TOP_LEFT, Direction.WEST, List.of(iso, horiz, vert, full));
            expectTiles(mc, WALL_TOP_EDGE, Direction.WEST, List.of(horiz, horiz, full, full));
            expectTiles(mc, WALL_LEFT_EDGE, Direction.WEST, List.of(vert, full, vert, full));
            expectTiles(mc, L_CORNER, Direction.WEST, List.of(vert, corner, iso, horiz));
            for (Direction face : Direction.values()) {
                expectTiles(mc, ISOLATED, face, List.of(iso));
            }

            // Faces between barriers are culled; faces against air are not.
            for (Direction direction : Direction.values()) {
                if (Block.shouldRenderFace(barrier, barrier, direction)) {
                    throw new AssertionError("Face " + direction + " between two barriers should be culled");
                }
                if (!Block.shouldRenderFace(barrier, Blocks.AIR.defaultBlockState(), direction)) {
                    throw new AssertionError("Face " + direction + " against air should render");
                }
            }
            int quads = emittedTiles(mc, ISOLATED, null).size();
            if (quads != 6) {
                throw new AssertionError("Isolated barrier with CTM should emit one whole-tile quad per face, got " + quads);
            }
            LOGGER.info("CTM model: all tile checks passed");
        });
    }

    private static BlockStateModel model(Minecraft mc, BlockState state) {
        return mc.getModelManager().getBlockStateModelSet().get(state);
    }

    private static void expectTiles(Minecraft mc, BlockPos pos, Direction face, List<Integer> expected) {
        List<Integer> actual = emittedTiles(mc, pos, face);
        if (!actual.equals(expected)) {
            throw new AssertionError("CTM tiles at " + pos.toShortString() + " " + face + ": expected TL,TR,BL,BR "
                    + expected + ", got " + actual);
        }
    }

    /**
     * Tile index (0..4) of each emitted quad, or -1 for the plain barrier texture, -2 for anything
     * else. {@code face == null} emits every face.
     */
    private static List<Integer> emittedTiles(Minecraft mc, BlockPos pos, Direction face) {
        BlockState state = mc.level.getBlockState(pos);
        if (!state.is(Blocks.BARRIER)) {
            throw new AssertionError("Expected a barrier at " + pos.toShortString() + ", found " + state);
        }
        MutableMesh mesh = Renderer.get().mutableMesh();
        model(mc, state).emitQuads(mesh.emitter(), mc.level, pos, state, RandomSource.create(42L),
                direction -> face != null && direction != face);
        SpriteFinder finder = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).spriteFinder();
        List<Integer> tiles = new ArrayList<>();
        mesh.forEach(quad -> tiles.add(tileIndex(finder.find(quad))));
        return tiles;
    }

    private static int tileIndex(TextureAtlasSprite sprite) {
        Identifier name = sprite.contents().name();
        for (int i = 0; i < CtmMath.TILE_COUNT; i++) {
            if (name.equals(BarrierModelPlugin.tileSprite(i))) {
                return i;
            }
        }
        return name.equals(Identifier.withDefaultNamespace("block/barrier")) ? -1 : -2;
    }

    // ---------------------------------------------------------------------------------------------
    // Marker particles, key and commands
    // ---------------------------------------------------------------------------------------------

    /**
     * Holding a barrier in creative: vanilla spawns markers while barriers are hidden. Once they are
     * visible no new markers spawn, and the existing ones expire on their next tick (1.8.9 did both).
     * The scene has no light blocks, so every BlockMarker is a barrier marker.
     */
    private static void checkMarkerParticles(TestSingleplayerContext singleplayer, ClientGameTestContext context) {
        singleplayer.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:barrier");
        context.waitTicks(30);
        Block hidden = context.computeOnClient(mc -> ((ClientLevelInvoker) mc.level).visbarrierTest$getMarkerParticleTarget());
        int markersHidden = context.computeOnClient(VisbarrierClientGameTest::countMarkers);
        LOGGER.info("06_markers_hidden: {} markers -> {}", markersHidden, context.takeScreenshot("06_markers_hidden"));

        context.runOnClient(mc -> VisbarrierState.setVisible(true));
        context.waitTicks(2);
        Block visible = context.computeOnClient(mc -> ((ClientLevelInvoker) mc.level).visbarrierTest$getMarkerParticleTarget());
        int markersVisible = context.computeOnClient(VisbarrierClientGameTest::countMarkers);
        waitForRefresh(context);
        LOGGER.info("07_markers_visible: {} markers -> {}", markersVisible, context.takeScreenshot("07_markers_visible"));

        context.runOnClient(mc -> VisbarrierState.setVisible(false));
        singleplayer.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
        LOGGER.info("marker particle target: hidden={}, visible={}", hidden, visible);
        if (hidden != Blocks.BARRIER) {
            throw new AssertionError("Holding a barrier in creative should target barrier markers while hidden, got " + hidden);
        }
        if (markersHidden == 0) {
            throw new AssertionError("Expected vanilla barrier markers while hidden (30 ticks holding a barrier), saw none");
        }
        if (visible != null) {
            throw new AssertionError("No barrier markers should spawn while barriers are visible, got target " + visible);
        }
        if (markersVisible != 0) {
            throw new AssertionError("Existing barrier markers should expire once barriers are visible, " + markersVisible + " left");
        }
        waitForRefresh(context);
        context.waitTicks(80); // let the markers spawned in the last hidden ticks die before the screenshots below
    }

    private static int countMarkers(Minecraft mc) {
        int count = 0;
        for (ParticleGroup<?> group : ((ParticleEngineAccessor) mc.particleEngine).visbarrierTest$particles().values()) {
            for (Object particle : ((ParticleGroupAccessor) group).visbarrierTest$particles()) {
                if (particle instanceof BlockMarker) {
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * The toggle key goes through OneConfig's keybind layer, which samples held keys per tick
     * ({@code holdKeyFor}, not {@code pressKey}); typed commands are attended, so they pass the
     * {@code attended()} guard; {@code /visbarrier config} opens OneConfig on the next tick.
     */
    private static void checkKeybindAndCommands(ClientGameTestContext context) {
        context.setScreen(() -> null);
        context.waitTicks(2);

        int key = context.computeOnClient(mc -> VisbarrierConfig.toggleKey.getKeyCodes()[0]);
        if (key != InputConstants.KEY_B) {
            throw new AssertionError("Default toggle key should be B (scancode 5), was " + key);
        }
        context.getInput().holdKeyFor(key, 3);
        context.waitTicks(2);
        expectVisible(context, true, "B should show barriers");
        waitForRefresh(context);
        expectBarrierSectionsShown(context, true, "after B");
        LOGGER.info("03_key_b -> {}", context.takeScreenshot("03_key_b"));

        typeCommand(context, "/visbarrier ct");
        expectFlag(context, false, () -> VisbarrierConfig.connectedTextures, "/visbarrier ct should turn CTM off");
        int plain = context.computeOnClient(mc -> {
            List<Integer> tiles = emittedTiles(mc, ISOLATED, null);
            if (tiles.stream().anyMatch(tile -> tile != -1)) {
                throw new AssertionError("With CTM off the barrier should use the plain texture, got " + tiles);
            }
            return tiles.size();
        });
        if (plain != 6) {
            throw new AssertionError("With CTM off an isolated barrier should emit 6 quads, got " + plain);
        }
        waitForRefresh(context);
        LOGGER.info("04_ctm_off -> {}", context.takeScreenshot("04_ctm_off"));
        typeCommand(context, "/visbarrier connect");
        expectFlag(context, true, () -> VisbarrierConfig.connectedTextures, "/visbarrier connect should turn CTM back on");
        waitForRefresh(context);

        typeCommand(context, "/visbarrier n");
        expectFlag(context, false, () -> VisbarrierConfig.keybindNotifications, "/visbarrier n should turn notifications off");
        typeCommand(context, "/visbarrier notify");
        expectFlag(context, true, () -> VisbarrierConfig.keybindNotifications, "/visbarrier notify should turn them back on");

        typeCommand(context, "/visbarrier");
        expectVisible(context, false, "/visbarrier (typed, attended) should hide barriers");
        waitForRefresh(context);
        expectBarrierSectionsShown(context, false, "after /visbarrier");

        typeCommand(context, "/visbarrier config");
        context.waitTicks(10);
        boolean open = context.computeOnClient(mc -> OneConfigUI.isOneConfigScreen(mc.gui.screen()));
        LOGGER.info("/visbarrier config opened OneConfig: {} -> {}", open, context.takeScreenshot("05_config_page"));
        if (!open) {
            throw new AssertionError("/visbarrier config did not open the OneConfig screen");
        }
        context.runOnClient(mc -> mc.gui.setScreen(null));
        context.waitTicks(2);
    }

    private static void waitForRefresh(ClientGameTestContext context) {
        context.waitFor(mc -> {
            SectionRenderDispatcher dispatcher = mc.levelRenderer.sectionRenderDispatcher();
            return BarrierRefresher.isIdle() && dispatcher != null && dispatcher.isQueueEmpty();
        }, 200);
        context.waitTicks(5);
    }

    private static void expectVisible(ClientGameTestContext context, boolean visible, String what) {
        expectFlag(context, visible, VisbarrierState::barriersVisible, what);
    }

    private static void expectFlag(ClientGameTestContext context, boolean expected,
                                   java.util.function.BooleanSupplier flag, String what) {
        boolean actual = context.computeOnClient(mc -> flag.getAsBoolean());
        LOGGER.info("{}: {}", what, actual);
        if (actual != expected) {
            throw new AssertionError(what + " (was " + actual + ")");
        }
    }

    private static void typeCommand(ClientGameTestContext context, String command) {
        context.getInput().pressKey(options -> options.keyChat);
        context.waitTicks(2);
        context.getInput().typeChars(command);
        context.getInput().pressKey(InputConstants.KEY_RETURN);
        context.waitTicks(3);
    }

    // ---------------------------------------------------------------------------------------------
    // Scene
    // ---------------------------------------------------------------------------------------------

    /**
     * Everything floats at y 99..101 in the flat world's sky, so each section holds only what the
     * test puts there: barriers in (1,6,0) and (2,6,0), stone in the control section (1,6,1), and
     * the stone pad under the player in (0,6,0).
     */
    private static void buildScene(TestSingleplayerContext singleplayer) {
        String[] commands = {
                "gamemode creative @a",
                "time set noon",
                "fill 4 99 4 12 99 12 minecraft:stone",
                "tp @a 8.5 100 8.5 -90 8",
                "fill 20 99 3 20 101 6 minecraft:barrier",
                "setblock 24 100 10 minecraft:barrier",
                "setblock 24 100 11 minecraft:barrier",
                "setblock 24 101 10 minecraft:barrier",
                "setblock 20 100 13 minecraft:barrier",
                "fill 36 100 6 36 101 7 minecraft:barrier",
                "fill 20 99 17 20 101 18 minecraft:stone",
        };
        for (String command : commands) {
            singleplayer.getServer().runCommand(command);
        }
    }
}
