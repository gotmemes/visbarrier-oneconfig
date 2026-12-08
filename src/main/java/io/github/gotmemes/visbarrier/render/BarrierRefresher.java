package io.github.gotmemes.visbarrier.render;

import io.github.gotmemes.visbarrier.VisbarrierState;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Re-meshes only the chunk sections that contain barriers, nearest first, a few per tick. This is the
 * smooth replacement for a forced reload.
 *
 * <p>{@code LevelExtractor.allChanged()} (what 1.8.9's full-range dirty amounts to, and what other
 * 26.x barrier mods call) releases every section buffer and builds a new {@code ViewArea}: the whole
 * world goes UNCOMPILED and fades back in. A plain {@code setSectionDirty} on the affected sections
 * avoids all of that:</p>
 * <ul>
 *   <li>{@code RenderSection.checkSectionMesh} swaps the new mesh in only after all of its buffers
 *       are uploaded, so the old mesh keeps drawing until then (no holes);</li>
 *   <li>{@code uploadedTime} is only ever set once, so a recompile does not fade in again;</li>
 *   <li>the compile queue ({@code SectionTaskDynamicQueue}) already picks the nearest section.</li>
 * </ul>
 *
 * <p>What it does cost is main-thread work: each visible dirty section gets a region copy in
 * {@code LevelExtractor.extract}, and with Chunk Builder set to "Nearby" sections within ~28 blocks
 * compile synchronously. So the dirtying is spread over ticks, nearest first, and the barriers
 * appear (or disappear) as a quick wave outward from the player.</p>
 */
public final class BarrierRefresher {

    /** Sections handed to vanilla per client tick. 32 x 20 tps covers a big barrier map in under a second. */
    public static final int SECTIONS_PER_TICK = 32;

    private static final Predicate<BlockState> IS_BARRIER = state -> state.is(Blocks.BARRIER);

    private static final LongArrayFIFOQueue QUEUE = new LongArrayFIFOQueue();
    private static volatile boolean scanRequested;
    private static int lastScanSections;

    private BarrierRefresher() {
    }

    /**
     * Re-mesh every barrier section in range on the next tick. Safe to call from any thread and as
     * often as wanted: a newer request replaces the pending queue, so mashing the key converges on
     * the latest state.
     */
    public static void request() {
        scanRequested = true;
    }

    /** For changes that only alter how visible barriers look (connected textures). */
    public static void requestIfVisible() {
        if (VisbarrierState.barriersVisible()) {
            request();
        }
    }

    /** True when there is nothing left to hand to vanilla (vanilla may still be compiling). */
    public static boolean isIdle() {
        return !scanRequested && QUEUE.isEmpty();
    }

    /** How many barrier sections the most recent scan found. */
    public static int lastScanSections() {
        return lastScanSections;
    }

    /** {@code ClientTickEvents.END_CLIENT_TICK}. */
    public static void tick(Minecraft minecraft) {
        ClientLevel level = minecraft.level;
        if (level == null) {
            QUEUE.clear();
            scanRequested = false;
            return;
        }
        if (scanRequested) {
            scanRequested = false;
            scan(minecraft, level);
        }
        for (int i = 0; i < SECTIONS_PER_TICK && !QUEUE.isEmpty(); i++) {
            long node = QUEUE.dequeueLong();
            minecraft.levelExtractor.setSectionDirty(SectionPos.x(node), SectionPos.y(node), SectionPos.z(node));
        }
    }

    /**
     * Finds the loaded sections within render distance whose block palette contains a barrier. This
     * is a palette lookup per section, not a block-by-block scan; a section with a global palette
     * always answers "maybe", which only costs one extra re-mesh.
     */
    private static void scan(Minecraft minecraft, ClientLevel level) {
        QUEUE.clear();
        SectionPos camera = SectionPos.of(minecraft.gameRenderer.mainCamera().position());
        int radius = minecraft.options.getEffectiveRenderDistance();
        ClientChunkCache chunks = level.getChunkSource();
        LongArrayList found = new LongArrayList();

        for (int cx = camera.x() - radius; cx <= camera.x() + radius; cx++) {
            for (int cz = camera.z() - radius; cz <= camera.z() + radius; cz++) {
                LevelChunk chunk = chunks.getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    LevelChunkSection section = sections[i];
                    if (!section.hasOnlyAir() && section.maybeHas(IS_BARRIER)) {
                        found.add(SectionPos.asLong(cx, chunk.getSectionYFromSectionIndex(i), cz));
                    }
                }
            }
        }

        int camX = camera.x(), camY = camera.y(), camZ = camera.z();
        found.sort((a, b) -> Long.compare(distanceSq(a, camX, camY, camZ), distanceSq(b, camX, camY, camZ)));
        for (int i = 0; i < found.size(); i++) {
            QUEUE.enqueue(found.getLong(i));
        }
        lastScanSections = found.size();
    }

    private static long distanceSq(long node, int camX, int camY, int camZ) {
        long dx = SectionPos.x(node) - camX;
        long dy = SectionPos.y(node) - camY;
        long dz = SectionPos.z(node) - camZ;
        return dx * dx + dy * dy + dz * dz;
    }
}
