package io.github.gotmemes.visbarrier.test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Counters filled by the test-only mixins. */
public final class RenderCounters {

    /** Calls to {@code LevelRenderer.invalidateCompiledGeometry}, i.e. full reloads. */
    public static final AtomicInteger INVALIDATIONS = new AtomicInteger();

    private static final AtomicLong MAX_FRAME_NS = new AtomicLong();
    private static final AtomicLong TOTAL_FRAME_NS = new AtomicLong();
    private static final AtomicInteger FRAMES = new AtomicInteger();

    private RenderCounters() {
    }

    static void resetFrames() {
        MAX_FRAME_NS.set(0);
        TOTAL_FRAME_NS.set(0);
        FRAMES.set(0);
    }

    public static void recordFrame(long frameNs) {
        MAX_FRAME_NS.accumulateAndGet(frameNs, Math::max);
        TOTAL_FRAME_NS.addAndGet(frameNs);
        FRAMES.incrementAndGet();
    }

    /** "n frames, avg x ms, max y ms" since the last reset. */
    static String frameSummary() {
        int frames = FRAMES.get();
        double avg = frames == 0 ? 0 : TOTAL_FRAME_NS.get() / 1e6 / frames;
        return String.format("%d frames, avg %.2f ms, max %.2f ms", frames, avg, MAX_FRAME_NS.get() / 1e6);
    }
}
