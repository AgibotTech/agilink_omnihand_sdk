package com.agilink.omnihand.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

public final class VisionFrameStatsTest {
  @Test
  public void latencyUsesWorkerCompletionEvenWhenUiReceivesResultsMuchLater() {
    VisionFrameStats stats = new VisionFrameStats();
    // Invoking this after an arbitrary UI delay must still report exactly 20 ms.
    stats.observe(0.9, 1_000_000_000L, 1_020_000_000L);
    assertEquals(20, stats.latencyMs, 0.000001);
    assertEquals(0.9, stats.confidence, 0.000001);
    stats.observe(0.8, 2_000_000_000L, 2_040_000_000L);
    // Genuine processing variation remains visible; this is not a smoothed display.
    assertEquals(40, stats.latencyMs, 0.000001);
  }

  @Test
  public void frameRateUsesOneSecondOfCompletedFrames() {
    VisionFrameStats stats = new VisionFrameStats();
    for (int frame = 0; frame < 25; ++frame) {
      long receivedNs = frame * 40_000_000L;
      stats.observe(1, receivedNs, receivedNs + 40_000_000L);
    }
    assertEquals(25, stats.fps, 0.000001);
    stats.reset();
    assertFalse(stats.available);
    assertEquals(0, stats.fps, 0.000001);
    stats.observe(1, 10_000_000_000L, 10_020_000_000L);
    assertEquals(0, stats.fps, 0.000001);
    assertEquals(20, stats.latencyMs, 0.000001);
  }
}
