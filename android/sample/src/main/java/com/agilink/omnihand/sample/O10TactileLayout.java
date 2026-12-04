package com.agilink.omnihand.sample;

/** O10 protocol-order coordinates, matching Toolbox pressure_tactile_layout.cpp. */
final class O10TactileLayout {
  private static final int[] COUNTS = {0, 16, 18, 18, 18, 18, 78, 102};
  private static final int[] ROWS = {0, 8, 9, 9, 9, 9, 14, 11};
  private static final int[] COLUMNS = {0, 2, 2, 2, 2, 2, 15, 12};
  // Each run is {row, first column, last column}, in protocol point order.
  private static final int[] PALM =
      expand(
          new int[][] {
            {13, 3, 2}, {12, 3, 1}, {11, 3, 0}, {10, 3, 0}, {9, 3, 0},
            {8, 3, 0}, {7, 3, 0}, {6, 3, 0}, {5, 3, 0}, {4, 4, 0},
            {3, 5, 0}, {2, 7, 0}, {1, 14, 1}, {0, 14, 3}
          });
  private static final int[] DORSUM =
      expand(
          new int[][] {
            {10, 3, 8},
            {9, 2, 9},
            {8, 1, 10},
            {7, 1, 10},
            {6, 0, 11},
            {5, 0, 11},
            {4, 0, 11},
            {3, 1, 10},
            {2, 1, 10},
            {1, 2, 9},
            {0, 4, 7}
          });

  private O10TactileLayout() {}

  static int pointCount(int id) {
    return id > 0 && id < COUNTS.length ? COUNTS[id] : 0;
  }

  static boolean matches(TactileFrame.Sensor sensor) {
    return sensor.components == 1 && sensor.size() == pointCount(sensor.id) && sensor.size() > 0;
  }

  static int rows(int id) {
    return ROWS[id];
  }

  static int columns(int id) {
    return COLUMNS[id];
  }

  static int row(int id, int point) {
    if (id <= 5) {
      return ROWS[id] - 1 - point / 2;
    }
    return (id == 6 ? PALM : DORSUM)[point * 2];
  }

  static int column(int id, int point, boolean leftHand) {
    int column = id <= 5 ? point % 2 : (id == 6 ? PALM : DORSUM)[point * 2 + 1];
    return leftHand ? COLUMNS[id] - 1 - column : column;
  }

  private static int[] expand(int[][] runs) {
    int count = 0;
    for (int[] run : runs) {
      count += Math.abs(run[2] - run[1]) + 1;
    }
    int[] result = new int[count * 2];
    int offset = 0;
    for (int[] run : runs) {
      int step = run[2] >= run[1] ? 1 : -1;
      for (int column = run[1]; column != run[2] + step; column += step) {
        result[offset++] = run[0];
        result[offset++] = column;
      }
    }
    return result;
  }
}
