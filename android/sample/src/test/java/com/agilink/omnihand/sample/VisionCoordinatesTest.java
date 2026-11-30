package com.agilink.omnihand.sample;

import static org.junit.Assert.assertArrayEquals;

import org.junit.Test;

public final class VisionCoordinatesTest {
  @Test
  public void portraitPreviewUsesImageHeightInsteadOfFillingThePage() {
    assertArrayEquals(new int[] {984, 1312}, VisionCoordinates.fitPreview(480, 640, 984, 1760));
  }

  @Test
  public void landscapePreviewReservesRoomForControlsWithoutStretching() {
    assertArrayEquals(new int[] {400, 300}, VisionCoordinates.fitPreview(640, 480, 1200, 300));
  }

  @Test
  public void frontPreviewMirrorsAfterEachClockwiseRotation() {
    double[] landmark = {0.2, 0.7, 0};
    assertArrayEquals(
        new float[] {0.8f, 0.7f}, VisionCoordinates.uprightMirrored(landmark, 0), 0.00001f);
    assertArrayEquals(
        new float[] {0.7f, 0.2f}, VisionCoordinates.uprightMirrored(landmark, 90), 0.00001f);
    assertArrayEquals(
        new float[] {0.2f, 0.3f}, VisionCoordinates.uprightMirrored(landmark, 180), 0.00001f);
    assertArrayEquals(
        new float[] {0.3f, 0.8f}, VisionCoordinates.uprightMirrored(landmark, 270), 0.00001f);
  }
}
