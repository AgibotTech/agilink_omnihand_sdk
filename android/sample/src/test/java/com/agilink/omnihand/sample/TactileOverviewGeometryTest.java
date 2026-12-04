package com.agilink.omnihand.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TactileOverviewGeometryTest {
  @Test
  public void everyRawIndexIsRepresentedExactlyOnceForEachProductAndHand() {
    for (boolean left : new boolean[] {false, true}) {
      for (int id = 1; id <= 7; ++id) {
        check(TactileOverviewGeometry.Kind.O10, id, 1, O10TactileLayout.pointCount(id), left);
      }
      for (int id = 1; id <= 6; ++id) {
        check(TactileOverviewGeometry.Kind.H3L, id, 1, 37 + id, left);
        check(TactileOverviewGeometry.Kind.H3UM_3D, id, 3, id == 6 ? 27 : 15, left);
        check(TactileOverviewGeometry.Kind.H3UM_1D, id, 1, id == 6 ? 38 : 30, left);
      }
      check(TactileOverviewGeometry.Kind.OP3, 1, 1, 70, left);
      check(TactileOverviewGeometry.Kind.OP3, 2, 1, 92, left);
    }
  }

  @Test
  public void unknownPointCountsRemainVisibleWithoutAssumingAFirmwareLayout() {
    for (TactileOverviewGeometry.Kind kind : TactileOverviewGeometry.Kind.values()) {
      for (int count : new int[] {0, 1, 17, 101, 256}) {
        check(kind, 1, 1, count, true);
        check(kind, 6, 1, count, false);
      }
    }
  }

  @Test
  public void o10HandednessMirrorsTheSameProtocolIndices() {
    for (int id = 1; id <= 7; ++id) {
      TactileFrame.Sensor sensor =
          new TactileFrame.Sensor(id, 1, new int[O10TactileLayout.pointCount(id)]);
      TactileOverviewGeometry.Patch right =
          TactileOverviewGeometry.create(TactileOverviewGeometry.Kind.O10, sensor, false)
              .patches[0];
      TactileOverviewGeometry.Patch left =
          TactileOverviewGeometry.create(TactileOverviewGeometry.Kind.O10, sensor, true).patches[0];
      for (int i = 0; i < sensor.size(); ++i) {
        assertEquals(1, right.centers[i][0] + left.centers[i][0], 0.0001);
        assertEquals(right.centers[i][1], left.centers[i][1], 0);
      }
    }
  }

  @Test
  public void dorsumCentersStayInsideTheCircularCover() {
    TactileFrame.Sensor sensor = new TactileFrame.Sensor(7, 1, new int[102]);
    for (boolean left : new boolean[] {false, true}) {
      TactileOverviewGeometry.Group group =
          TactileOverviewGeometry.create(TactileOverviewGeometry.Kind.O10, sensor, left);
      for (float[] point : group.patches[0].centers) {
        double x = (point[0] - 0.5) * 2;
        double y = (point[1] - 0.5) * 2;
        assertTrue(x * x + y * y < 0.98);
      }
    }
  }

  @Test
  public void h3umT15SeparatesTipAndBaseAndBothPalmSheets() {
    for (boolean left : new boolean[] {false, true}) {
      TactileOverviewGeometry.Group finger =
          TactileOverviewGeometry.create(
              TactileOverviewGeometry.Kind.H3UM_1D,
              new TactileFrame.Sensor(1, 1, new int[30]),
              left);
      assertEquals(2, finger.patches.length);
      assertEquals(15, finger.patches[1].offset);
      assertTrue(finger.patches[0].y + finger.patches[0].height < finger.patches[1].y);
      TactileOverviewGeometry.Group palm =
          TactileOverviewGeometry.create(
              TactileOverviewGeometry.Kind.H3UM_1D,
              new TactileFrame.Sensor(6, 1, new int[38]),
              left);
      assertEquals(2, palm.patches.length);
      assertEquals(19, palm.patches[1].offset);
      assertTrue(palm.patches[1].y > palm.patches[0].y);
    }
  }

  private static void check(
      TactileOverviewGeometry.Kind kind, int id, int components, int count, boolean left) {
    TactileFrame.Sensor sensor =
        new TactileFrame.Sensor(id, components, new int[count * components]);
    TactileOverviewGeometry.Group group = TactileOverviewGeometry.create(kind, sensor, left);
    boolean[] seen = new boolean[count];
    assertTrue(group.height > 0);
    for (TactileOverviewGeometry.Patch patch : group.patches) {
      assertTrue(patch.x >= 0 && patch.y >= 0);
      assertTrue(patch.width > 0 && patch.height > 0);
      assertTrue(patch.x + patch.width <= 1.0001f);
      assertTrue(patch.y + patch.height <= group.height + 0.0001f);
      for (float[] p : patch.outline) {
        checkPoint(p);
      }
      for (int i = 0; i < patch.centers.length; ++i) {
        checkPoint(patch.centers[i]);
        int rawIndex = patch.offset + i;
        assertTrue(rawIndex >= 0 && rawIndex < count);
        assertFalse(seen[rawIndex]);
        seen[rawIndex] = true;
      }
    }
    for (boolean point : seen) {
      assertTrue(point);
    }
  }

  private static void checkPoint(float[] p) {
    assertTrue(Float.isFinite(p[0]) && Float.isFinite(p[1]));
    assertTrue(p[0] >= -0.0001f && p[0] <= 1.0001f);
    assertTrue(p[1] >= -0.0001f && p[1] <= 1.0001f);
  }
}
