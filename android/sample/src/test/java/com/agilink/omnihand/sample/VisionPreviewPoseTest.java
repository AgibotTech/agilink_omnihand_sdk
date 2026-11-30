package com.agilink.omnihand.sample;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.agilink.omnihand.vision.OmniHandVision;
import org.junit.Test;

public final class VisionPreviewPoseTest {
  @Test
  public void calibrationKeepsReferenceDespiteNewLiveResults() {
    VisionPreviewPose preview = o10(OmniHandVision.Hand.RIGHT);
    preview.setCalibrationStep(4);
    preview.observe(new double[10]);
    double[] reference = preview.poll(0);
    assertEquals(-1.499, reference[1], 0.000001);
    assertEquals(0.899, reference[4], 0.000001);
    preview.observe(new double[] {1});
    assertNull(preview.poll(200_000_000L));
    preview.setCalibrationStep(5);
    assertEquals(0.957, preview.poll(200_000_000L)[5], 0.000001);
  }

  @Test
  public void leavingCalibrationResumesLatestLiveAnglesAtTwoHundredMilliseconds() {
    VisionPreviewPose preview = o10(OmniHandVision.Hand.RIGHT);
    preview.setCalibrationStep(1);
    preview.poll(0);
    preview.setCalibrationStep(0);
    preview.observe(new double[] {0.2});
    assertNull(preview.poll(199_999_999L));
    preview.observe(new double[] {0.7});
    assertArrayEquals(new double[] {0.7}, preview.poll(200_000_000L), 0.000001);
    assertNull(preview.poll(400_000_000L));
  }

  @Test
  public void o10LeftAndRightReferencesAreNotSimpleSignMirrors() {
    VisionPreviewPose left = o10(OmniHandVision.Hand.LEFT);
    VisionPreviewPose right = o10(OmniHandVision.Hand.RIGHT);
    left.setCalibrationStep(2);
    right.setCalibrationStep(2);
    assertEquals(0.018488770, left.poll(0)[0], 0.000001);
    assertEquals(0.864787598, right.poll(0)[0], 0.000001);
  }

  @Test
  public void allSevenPosesHaveTheCorrectModelJointCount() {
    for (OmniHandVision.Model model : OmniHandVision.Model.values()) {
      for (OmniHandVision.Hand hand : OmniHandVision.Hand.values()) {
        VisionPreviewPose preview = new VisionPreviewPose();
        preview.reset(model, hand);
        for (int step = 1; step <= 7; ++step) {
          preview.setCalibrationStep(step);
          int expected = model == OmniHandVision.Model.OMNIHAND_2025 ? 10 : 4;
          assertEquals(expected, preview.poll(step * 200_000_000L).length);
        }
      }
    }
  }

  @Test
  public void resetDropsOldModelAndCalibrationState() {
    VisionPreviewPose preview = o10(OmniHandVision.Hand.RIGHT);
    preview.setCalibrationStep(7);
    preview.reset(OmniHandVision.Model.OMNIHAND_3_LITE_S, OmniHandVision.Hand.LEFT);
    assertNull(preview.poll(0));
    preview.setCalibrationStep(3);
    assertArrayEquals(
        new double[] {1.396, 1.396, 0.655, 0.525944870878}, preview.poll(0), 0.000001);
  }

  @Test
  public void earlyHandlerWakeRetriesRemainingMillisecondInsteadOfSkippingRefresh() {
    VisionPreviewPose preview = o10(OmniHandVision.Hand.RIGHT);
    preview.observe(new double[] {0});
    preview.poll(0);
    preview.observe(new double[] {1});
    assertNull(preview.poll(199_500_000L));
    assertEquals(1, preview.refreshDelayMs(199_500_000L));
    assertArrayEquals(new double[] {1}, preview.poll(200_500_000L), 0.000001);
    assertEquals(200, preview.refreshDelayMs(200_500_000L));
  }

  private static VisionPreviewPose o10(OmniHandVision.Hand hand) {
    VisionPreviewPose preview = new VisionPreviewPose();
    preview.reset(OmniHandVision.Model.OMNIHAND_2025, hand);
    return preview;
  }
}
