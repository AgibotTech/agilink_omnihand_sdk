package com.agilink.omnihand.sample;

/** Projects protocol points onto the same sensor surfaces used by Toolbox's overview. */
final class TactileOverviewGeometry {
  enum Kind {
    O10,
    O12,
    H3L,
    H3UM_3D,
    H3UM_1D,
    OP3
  }

  private static final float[][] PAD = {
    {0.1f, 0}, {0.9f, 0}, {1, 0.1f}, {1, 0.9f},
    {0.9f, 1}, {0.1f, 1}, {0, 0.9f}, {0, 0.1f}
  };

  static Group create(Kind kind, TactileFrame.Sensor sensor, boolean leftHand) {
    boolean palm = sensor.id >= 6;
    if (kind == Kind.H3UM_1D && sensor.size() == (palm ? 38 : 30)) {
      return splitH3um(sensor, leftHand);
    }
    float height = palm ? 1.15f : 1.25f;
    float[][] outline;
    float[][] points;
    boolean direct = false;
    if (kind == Kind.O10) {
      outline =
          palm
              ? (sensor.id == 7 ? ellipse() : TactileShapeData.O10_PALM)
              : (sensor.id == 1 ? TactileShapeData.O10_THUMB : TactileShapeData.O10_FINGER);
      height = palm ? (sensor.id == 7 ? 1 : 1.15f) : (sensor.id == 1 ? 1.05f : 1.15f);
      points = o10Points(sensor, leftHand);
      direct = sensor.id == 7;
    } else if (kind == Kind.O12) {
      outline =
          palm
              ? TactileShapeData.O12_PALM
              : (sensor.id == 1 ? TactileShapeData.O12_THUMB : TactileShapeData.O12_FINGER);
      points = grid(sensor.size(), 0, leftHand, false);
    } else if (kind == Kind.H3UM_3D) {
      outline =
          palm
              ? TactileShapeData.H3UM_T13_PALM
              : (sensor.id == 1
                  ? TactileShapeData.H3UM_T13_THUMB
                  : TactileShapeData.H3UM_T13_FINGER);
      height = palm ? 1 / 0.88f : 1.25f;
      if (palm && sensor.size() == 27) {
        points = mirror(TactileShapeData.H3UM_T13_PALM_CENTERS, leftHand);
        direct = true;
      } else {
        points = grid(sensor.size(), sensor.size() == 15 ? 3 : 0, leftHand, !palm);
      }
    } else if (kind == Kind.OP3) {
      boolean known = sensor.size() == 70 || sensor.size() == 92;
      outline =
          !known
              ? PAD
              : sensor.size() == 70
                  ? TactileShapeData.OP3_70_OUTLINE
                  : TactileShapeData.OP3_92_OUTLINE;
      points =
          known
              ? mirror(
                  sensor.size() == 70
                      ? TactileShapeData.OP3_70_CENTERS
                      : TactileShapeData.OP3_92_CENTERS,
                  !leftHand)
              : grid(sensor.size(), 0, !leftHand, false);
      height = sensor.size() == 92 ? 8f / 13 : 0.8f;
      direct = known;
    } else {
      outline =
          palm
              ? TactileShapeData.H3L_PALM
              : (sensor.id == 1 ? TactileShapeData.H3L_THUMB : TactileShapeData.H3L_FINGER);
      int columns = kind == Kind.H3L ? (int) Math.ceil(Math.sqrt(sensor.size() / 1.3)) : 0;
      points = grid(sensor.size(), columns, leftHand, false);
    }
    outline = mirror(outline, !leftHand);
    return new Group(
        height,
        new Patch[] {
          new Patch(
              0,
              0,
              1,
              height,
              outline,
              project(
                  outline, points, direct, !palm && kind != Kind.OP3, kind == Kind.O10 && !palm),
              0)
        });
  }

  private static Group splitH3um(TactileFrame.Sensor sensor, boolean leftHand) {
    if (sensor.id < 6) {
      TactileShapeData.Sheet tip =
          sensor.id == 1
              ? (leftHand ? TactileShapeData.LEFT_THUMB : TactileShapeData.RIGHT_THUMB)
              : (leftHand ? TactileShapeData.LEFT_FINGER : TactileShapeData.RIGHT_FINGER);
      float[][] cap =
          mirror(
              sensor.id == 1 ? TactileShapeData.H3UM_T15_THUMB : TactileShapeData.H3UM_T15_FINGER,
              !leftHand);
      return new Group(
          1.85f,
          new Patch[] {
            new Patch(0, 0, 1, 1.15f, cap, project(cap, tip.centers, false, true, false), 0),
            new Patch(
                0.05f,
                1.3f,
                0.9f,
                0.55f,
                PAD,
                project(PAD, TactileShapeData.FINGER_BASE.centers, false, false, false),
                15)
          });
    }
    TactileShapeData.Sheet upper =
        leftHand ? TactileShapeData.LEFT_PALM_UPPER : TactileShapeData.RIGHT_PALM_UPPER;
    TactileShapeData.Sheet lower =
        leftHand ? TactileShapeData.LEFT_PALM_LOWER : TactileShapeData.RIGHT_PALM_LOWER;
    float ox = (leftHand ? 0.46f : 1 - lower.width / upper.width - 0.46f) * upper.width;
    float oy = (leftHand ? 0.37f : 0.33f) * upper.width;
    float left = Math.min(0, ox);
    float width = Math.max(upper.width, ox + lower.width) - left;
    float height = Math.max(upper.height, oy + lower.height) / width;
    return new Group(
        height,
        new Patch[] {
          new Patch(
              -left / width,
              0,
              upper.width / width,
              upper.height / width,
              mirror(TactileShapeData.H3UM_T15_PALM_0, leftHand),
              upper.centers,
              0),
          new Patch(
              (ox - left) / width,
              oy / width,
              lower.width / width,
              lower.height / width,
              mirror(TactileShapeData.H3UM_T15_PALM_1, leftHand),
              lower.centers,
              19)
        });
  }

  private static float[][] o10Points(TactileFrame.Sensor sensor, boolean leftHand) {
    if (!O10TactileLayout.matches(sensor)) {
      return grid(sensor.size(), 0, leftHand, false);
    }
    float[][] result = new float[sensor.size()][2];
    int columns = O10TactileLayout.columns(sensor.id);
    int rows = O10TactileLayout.rows(sensor.id);
    for (int point = 0; point < result.length; ++point) {
      int column = O10TactileLayout.column(sensor.id, point, leftHand);
      int row = O10TactileLayout.row(sensor.id, point);
      result[point][0] = sensor.id < 6 ? column / (float) (columns - 1) : (column + 0.5f) / columns;
      result[point][1] = sensor.id < 6 ? row / (float) (rows - 1) : (row + 0.5f) / rows;
      if (sensor.id == 7) {
        // Keep the outermost centers inside the rounded cover's clipping edge.
        result[point][0] = 0.5f + (result[point][0] - 0.5f) * 0.98f;
        result[point][1] = 0.5f + (result[point][1] - 0.5f) * 0.98f;
      }
    }
    return result;
  }

  private static float[][] grid(int count, int columns, boolean mirror, boolean reverseRows) {
    columns = Math.max(1, columns > 0 ? columns : (int) Math.ceil(Math.sqrt(count)));
    int rows = Math.max(1, (count + columns - 1) / columns);
    float[][] points = new float[count][2];
    for (int i = 0; i < count; ++i) {
      float x = columns == 1 ? 0.5f : (i % columns) / (float) (columns - 1);
      float y = rows == 1 ? 0.5f : (i / columns) / (float) (rows - 1);
      points[i][0] = mirror ? 1 - x : x;
      points[i][1] = reverseRows ? 1 - y : y;
    }
    return points;
  }

  private static float[][] project(
      float[][] outline, float[][] points, boolean direct, boolean curved, boolean narrow) {
    if (direct) {
      return points;
    }
    float[][] projected = new float[points.length][2];
    for (int i = 0; i < points.length; ++i) {
      float y =
          curved
              ? 0.035f + 0.86f * (1 - (float) Math.cos(points[i][1] * Math.PI / 2))
              : 0.15f + points[i][1] * 0.7f;
      float left = 1;
      float right = 0;
      for (int edge = 0; edge < outline.length; ++edge) {
        float[] a = outline[edge];
        float[] b = outline[(edge + 1) % outline.length];
        if ((a[1] <= y && b[1] > y) || (b[1] <= y && a[1] > y)) {
          float x = a[0] + (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1]);
          left = Math.min(left, x);
          right = Math.max(right, x);
        }
      }
      if (left > right) {
        left = 0;
        right = 1;
      }
      float x = narrow ? 0.35f + points[i][0] * 0.3f : 0.18f + points[i][0] * 0.64f;
      projected[i][0] = left + (right - left) * x;
      projected[i][1] = y;
    }
    return projected;
  }

  private static float[][] mirror(float[][] points, boolean mirrored) {
    float[][] result = new float[points.length][2];
    for (int i = 0; i < points.length; ++i) {
      result[i][0] = mirrored ? 1 - points[i][0] : points[i][0];
      result[i][1] = points[i][1];
    }
    return result;
  }

  private static float[][] ellipse() {
    float[][] points = new float[32][2];
    for (int i = 0; i < points.length; ++i) {
      points[i][0] = 0.5f + 0.5f * (float) Math.cos(i * Math.PI / 16);
      points[i][1] = 0.5f + 0.5f * (float) Math.sin(i * Math.PI / 16);
    }
    return points;
  }

  static final class Group {
    final float height;
    final Patch[] patches;

    Group(float height, Patch[] patches) {
      this.height = height;
      this.patches = patches;
    }
  }

  static final class Patch {
    final float x;
    final float y;
    final float width;
    final float height;
    final float[][] outline;
    final float[][] centers;
    final int offset;

    Patch(
        float x,
        float y,
        float width,
        float height,
        float[][] outline,
        float[][] centers,
        int offset) {
      this.x = x;
      this.y = y;
      this.width = width;
      this.height = height;
      this.outline = outline;
      this.centers = centers;
      this.offset = offset;
    }
  }

  private TactileOverviewGeometry() {}
}
