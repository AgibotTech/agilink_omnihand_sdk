package com.agilink.omnihand.sample;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class VisionHandAssetTest {
  @Test
  public void activeAndLinearMimicJointsKeepSignedRadians() {
    assertEquals(-0.4, VisionHandAsset.angle(-0.4, new double[] {0, 1}), 0.000001);
    assertEquals(0.665, VisionHandAsset.angle(0.5, new double[] {0, 1.33}), 0.000001);
    assertEquals(-0.665, VisionHandAsset.angle(-0.5, new double[] {0, 1.33}), 0.000001);
  }
}
