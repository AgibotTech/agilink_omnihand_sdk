package com.agilink.omnihand.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.agilink.omnihand.OmniHand;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public class TactileFrameTest {
  @Test
  public void supportedProductsShowWaitingSurfacesWithoutInventingReadings() {
    OmniHand.Product[] products = {
      OmniHand.Product.OMNIHAND_PRO_2025,
      OmniHand.Product.OMNIHAND_3_LITE,
      OmniHand.Product.OMNIHAND_3_ULTRA_M,
      OmniHand.Product.OMNIPICKER_3
    };
    int[] counts = {6, 6, 6, 2};
    for (int i = 0; i < products.length; ++i) {
      TactileFrame frame = TactileFrame.defaults(products[i]);
      assertEquals(counts[i], frame.sensors.size());
      assertFalse(frame.hasReadings());
      if (products[i] == OmniHand.Product.OMNIHAND_3_ULTRA_M) {
        for (TactileFrame.Sensor sensor : frame.sensors) {
          assertEquals(1, sensor.components);
          assertEquals(sensor.id <= 5 ? 30 : 38, sensor.size());
          assertEquals(
              2,
              TactileOverviewGeometry.create(TactileOverviewGeometry.Kind.H3UM_1D, sensor, false)
                  .patches
                  .length);
        }
      }
    }
    assertTrue(TactileFrame.defaults(OmniHand.Product.OMNIPICKER_2025).sensors.isEmpty());
  }

  @Test
  public void o10HasAll268WaitingPointsWithoutAReply() {
    TactileFrame frame = TactileFrame.o10Defaults();
    assertEquals(7, frame.sensors.size());
    assertEquals(268, frame.sensors.stream().mapToInt(TactileFrame.Sensor::size).sum());
    assertFalse(frame.hasReadings());
    for (TactileFrame.Sensor sensor : frame.sensors) {
      assertFalse(sensor.hasReadings());
      assertThrows(IllegalStateException.class, () -> sensor.value(0, 2));
    }
  }

  @Test
  public void genuineZeroValuesAreDifferentFromWaitingPoints() {
    TactileFrame.Sensor sensor = new TactileFrame.Sensor(1, 1, new int[16]);
    TactileFrame frame = new TactileFrame(Collections.singletonList(sensor));
    assertTrue(frame.hasReadings());
    assertEquals(0, sensor.value(0, 2), 0);
    TactileFrame waiting = frame.withoutReadings();
    assertFalse(waiting.hasReadings());
    assertEquals(16, waiting.sensors.get(0).size());
    assertTrue(frame.hasReadings());
  }

  @Test
  public void xyzRemainInterleavedAcrossPointsAndSignedAxesArePreserved() {
    TactileFrame.Sensor sensor = new TactileFrame.Sensor(3, 3, new int[] {3, 4, 0, -2, -3, -6});
    assertEquals(2, sensor.size());
    assertEquals(-2, sensor.value(1, 0), 0);
    assertEquals(-3, sensor.value(1, 1), 0);
    assertEquals(-6, sensor.value(1, 2), 0);
    assertEquals(5, sensor.value(0, 3), 0);
    assertEquals(7, sensor.value(1, 3), 0);
  }

  @Test
  public void scalarUnsignedValuesRemainFullWidthForEveryAxisSelection() {
    TactileFrame.Sensor sensor = new TactileFrame.Sensor(6, 1, new int[] {0, 32768, 65535});
    assertEquals(3, sensor.size());
    for (int axis = 0; axis < 4; ++axis) {
      assertEquals(65535, sensor.value(2, axis), 0);
    }
  }

  @Test
  public void newReceiveBufferCannotMutateTheDisplayedFrame() {
    int[] buffer = {10, 20};
    TactileFrame.Sensor sensor = new TactileFrame.Sensor(1, 1, buffer);
    TactileFrame frame = new TactileFrame(Collections.singletonList(sensor));
    buffer[0] = 99;
    assertEquals(10, frame.sensors.get(0).value(0, 2), 0);
    assertThrows(UnsupportedOperationException.class, () -> frame.sensors.clear());
  }

  @Test
  public void malformedVectorsAreRejectedInsteadOfShiftingPointBoundaries() {
    assertThrows(
        IllegalArgumentException.class, () -> new TactileFrame.Sensor(1, 3, new int[] {1, 2}));
    assertThrows(IllegalArgumentException.class, () -> new TactileFrame.Sensor(1, 0, new int[0]));
  }

  @Test
  public void sumUsesTheSelectedComponentWithoutIntegerOverflow() {
    int[] readings = new int[40000];
    Arrays.fill(readings, 65535);
    TactileFrame.Sensor scalar = new TactileFrame.Sensor(1, 1, readings);
    assertEquals(2621400000.0, scalar.sum(2), 0);

    TactileFrame.Sensor vector = new TactileFrame.Sensor(2, 3, new int[] {3, 4, 0, -2, -3, -6});
    assertEquals(1, vector.sum(0), 0);
    assertEquals(1, vector.sum(1), 0);
    assertEquals(-6, vector.sum(2), 0);
    assertEquals(12, vector.sum(3), 0);
  }

  @Test
  public void vectorMagnitudeDoesNotOverflowIntegerMultiplication() {
    TactileFrame.Sensor sensor = new TactileFrame.Sensor(1, 3, new int[] {-32768, -32768, -32768});
    assertEquals(Math.sqrt(3) * 32768, sensor.value(0, 3), 0.0001);
  }
}
