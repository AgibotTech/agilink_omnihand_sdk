package com.agilink.omnihand.sample;

import com.agilink.omnihand.OmniHand;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** An immutable raw snapshot or a waiting layout without measured values. */
final class TactileFrame {
  private static final TactileFrame O10_DEFAULT = createO10Defaults();
  final List<Sensor> sensors;

  TactileFrame(List<Sensor> sensors) {
    this.sensors = Collections.unmodifiableList(new ArrayList<>(sensors));
  }

  static TactileFrame o10Defaults() {
    return O10_DEFAULT;
  }

  static TactileFrame defaults(OmniHand.Product product) {
    if (product == OmniHand.Product.OMNIHAND_2025) {
      return O10_DEFAULT;
    }
    int count;
    switch (product) {
      case OMNIHAND_PRO_2025:
      case OMNIHAND_3_LITE:
      case OMNIHAND_3_ULTRA_M:
        count = 6;
        break;
      case OMNIPICKER_3:
        count = 2;
        break;
      default:
        count = 0;
        break;
    }
    List<Sensor> sensors = new ArrayList<>();
    for (int id = 1; id <= count; ++id) {
      int points = product == OmniHand.Product.OMNIHAND_3_ULTRA_M ? (id <= 5 ? 30 : 38) : 0;
      sensors.add(new Sensor(id, 1, points));
    }
    return new TactileFrame(sensors);
  }

  private static TactileFrame createO10Defaults() {
    List<Sensor> sensors = new ArrayList<>();
    for (int id = 1; id <= 7; ++id) {
      sensors.add(new Sensor(id, 1, O10TactileLayout.pointCount(id)));
    }
    return new TactileFrame(sensors);
  }

  TactileFrame withoutReadings() {
    List<Sensor> waiting = new ArrayList<>();
    for (Sensor sensor : sensors) {
      waiting.add(new Sensor(sensor.id, sensor.components, sensor.size()));
    }
    return new TactileFrame(waiting);
  }

  boolean hasReadings() {
    for (Sensor sensor : sensors) {
      if (sensor.hasReadings()) {
        return true;
      }
    }
    return false;
  }

  static TactileFrame read(OmniHand hand, BooleanSupplier active) {
    List<Sensor> sensors = new ArrayList<>();
    requireActive(active);
    OmniHand.TactileData[] raw = hand.getAllTactileSensorDataRaw();
    requireActive(active);
    for (OmniHand.TactileData data : raw) {
      if (data.values.length > 0) {
        sensors.add(new Sensor(data.sensorId, data.components, data.values));
      }
    }
    if (sensors.isEmpty()) {
      throw new IllegalStateException("No tactile data received");
    }
    return new TactileFrame(sensors);
  }

  private static void requireActive(BooleanSupplier active) {
    if (!active.getAsBoolean()) {
      throw new CancellationException("Tactile page is no longer visible");
    }
  }

  static final class Sensor {
    final int id;
    final int components;
    private final int pointCount;
    private final int[] values;

    Sensor(int id, int components, int[] values) {
      if ((components != 1 && components != 3) || values.length % components != 0) {
        throw new IllegalArgumentException("Incomplete tactile point components");
      }
      this.id = id;
      this.components = components;
      pointCount = values.length / components;
      this.values = values.clone();
    }

    private Sensor(int id, int components, int pointCount) {
      this.id = id;
      this.components = components;
      this.pointCount = pointCount;
      values = null;
    }

    boolean hasReadings() {
      return values != null;
    }

    int size() {
      return pointCount;
    }

    double sum(int axis) {
      double result = 0;
      for (int point = 0; point < pointCount; ++point) {
        result += value(point, axis);
      }
      return result;
    }

    double value(int point, int axis) {
      if (!hasReadings()) {
        throw new IllegalStateException("Waiting points have no measured value");
      }
      if (components == 1) {
        return values[point];
      }
      if (axis < 3) {
        return values[point * 3 + axis];
      }
      double x = values[point * 3];
      double y = values[point * 3 + 1];
      double z = values[point * 3 + 2];
      return Math.sqrt(x * x + y * y + z * z);
    }
  }
}
