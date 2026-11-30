package com.agilink.omnihand.sample;

/** Result timestamps come from the worker, so UI callback delay is not inference latency. */
final class VisionFrameStats {
  double confidence;
  double latencyMs;
  double fps;
  boolean available;
  private long windowStartNs;
  private int frames;

  void observe(double confidence, long receivedNs, long completedNs) {
    if (!available) {
      windowStartNs = receivedNs;
      available = true;
    }
    this.confidence = confidence;
    latencyMs = Math.max(0, completedNs - receivedNs) / 1_000_000.0;
    ++frames;
    long elapsed = completedNs - windowStartNs;
    if (elapsed >= 1_000_000_000L) {
      fps = frames * 1_000_000_000.0 / elapsed;
      frames = 0;
      windowStartNs = completedNs;
    }
  }

  void reset() {
    confidence = 0;
    latencyMs = 0;
    fps = 0;
    available = false;
    frames = 0;
  }
}
