package com.agilink.omnihand.sample;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PositionTargetsTest {
  @Test
  public void pollingRefreshesFeedbackWithoutReplacingTargetsOrDroppingCommands() {
    PositionTargets targets = new PositionTargets(new int[][] {{0, 4096}, {0, 2000}});
    targets.updateFeedback(new short[] {100, 200});
    targets.set(0, 3000);
    targets.updateFeedback(new short[] {500, 600});
    assertEquals(500, targets.feedback(0));
    assertEquals(600, targets.feedback(1));
    assertArrayEquals(new short[] {3000, 200}, targets.snapshot());
    assertArrayEquals(new int[] {0, 3000}, targets.takePending());
    targets.load(new short[] {800, 900});
    targets.updateFeedback(new short[] {700, 750});
    assertArrayEquals(new short[] {800, 900}, targets.snapshot());
    assertEquals(700, targets.feedback(0));
    assertNull(targets.takePending());
  }

  @Test
  public void lateFeedbackInitializesOnlyTheAxesTheUserHasNotSet() {
    PositionTargets targets = new PositionTargets(new int[][] {{0, 4096}, {0, 2000}});
    targets.set(0, 1000);
    targets.updateFeedback(new short[] {200, 300});
    assertArrayEquals(new short[] {1000, 300}, targets.snapshot());
    assertArrayEquals(new int[] {0, 1000}, targets.takePending());
  }

  @Test
  public void clearingOrRejectingFeedbackPreservesEditedTargets() {
    PositionTargets targets = new PositionTargets(new int[][] {{0, 4096}, {0, 2000}});
    targets.updateFeedback(new short[] {100, 200});
    targets.set(1, 1500);
    assertThrows(IllegalArgumentException.class, () -> targets.updateFeedback(new short[] {500}));
    assertThrows(
        IllegalArgumentException.class, () -> targets.updateFeedback(new short[] {500, 2500}));
    assertEquals(100, targets.feedback(0));
    targets.clearFeedback();
    assertFalse(targets.hasFeedback());
    assertThrows(IllegalStateException.class, () -> targets.feedback(0));
    assertArrayEquals(new short[] {100, 1500}, targets.snapshot());
    assertArrayEquals(new int[] {1, 1500}, targets.takePending());
  }

  @Test
  public void unknownAxesCannotBeSavedAsZeros() {
    PositionTargets targets = new PositionTargets(new int[][] {{0, 4096}, {0, 2000}});
    assertFalse(targets.complete());
    assertThrows(IllegalStateException.class, targets::snapshot);
    targets.set(0, 100);
    assertFalse(targets.complete());
    targets.set(1, 200);
    assertTrue(targets.complete());
    assertArrayEquals(new short[] {100, 200}, targets.snapshot());
  }

  @Test
  public void slowConnectionKeepsLatestValuePerAxisAndDoesNotStarveOtherAxes() {
    PositionTargets targets = new PositionTargets(new int[][] {{0, 4096}, {0, 2000}});
    for (int index = 0; index < 10000; ++index) {
      targets.set(0, index % 4097);
      targets.set(1, index % 2001);
    }
    assertArrayEquals(new int[] {0, 9999 % 4097}, targets.takePending());
    assertArrayEquals(new int[] {1, 9999 % 2001}, targets.takePending());
    assertNull(targets.takePending());
  }

  @Test
  public void loadingTargetsNeverQueuesMotion() {
    PositionTargets targets = new PositionTargets(new int[][] {{-100, 100}, {0, 4095}});
    targets.set(1, 800);
    short[] positions = {-80, 1200};
    targets.load(positions);
    positions[0] = 90;
    short[] snapshot = targets.snapshot();
    snapshot[0] = 100;
    assertArrayEquals(new short[] {-80, 1200}, targets.snapshot());
    assertNull(targets.takePending());
  }

  @Test
  public void invalidRepliesCannotPartiallyInitializeTheTargets() {
    PositionTargets targets = new PositionTargets(new int[][] {{0, 4096}, {0, 2000}});
    assertThrows(IllegalArgumentException.class, () -> targets.load(new short[] {1}));
    assertThrows(IllegalArgumentException.class, () -> targets.load(new short[] {1, 2500}));
    assertFalse(targets.known(0));
    assertFalse(targets.known(1));
    assertThrows(IllegalArgumentException.class, () -> targets.set(0, -1));
    assertNull(targets.takePending());
  }
}
