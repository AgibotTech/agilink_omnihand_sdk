package com.agilink.omnihand.sample;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** UI-thread position targets; a stalled device retains only the latest command for each axis. */
final class PositionTargets {
  private final int[][] bounds;
  private final short[] values;
  private final boolean[] known;
  private short[] feedback;
  private final LinkedHashMap<Integer, Integer> pending = new LinkedHashMap<>();

  PositionTargets(int[][] bounds) {
    if (bounds.length == 0 || bounds.length > 32) {
      throw new IllegalArgumentException("Invalid motor count");
    }
    this.bounds = new int[bounds.length][2];
    values = new short[bounds.length];
    known = new boolean[bounds.length];
    for (int axis = 0; axis < bounds.length; ++axis) {
      if (bounds[axis].length != 2
          || bounds[axis][0] < Short.MIN_VALUE
          || bounds[axis][1] > Short.MAX_VALUE
          || bounds[axis][0] >= bounds[axis][1]) {
        throw new IllegalArgumentException("Invalid position bounds");
      }
      this.bounds[axis] = bounds[axis].clone();
      values[axis] = (short) bounds[axis][0];
    }
  }

  int size() {
    return values.length;
  }

  int minimum(int axis) {
    return bounds[axis][0];
  }

  int maximum(int axis) {
    return bounds[axis][1];
  }

  int value(int axis) {
    return values[axis];
  }

  boolean known(int axis) {
    return known[axis];
  }

  boolean hasFeedback() {
    return feedback != null;
  }

  int feedback(int axis) {
    if (feedback == null) {
      throw new IllegalStateException("No position feedback");
    }
    return feedback[axis];
  }

  void updateFeedback(short[] positions) {
    validate(positions);
    feedback = positions.clone();
    for (int axis = 0; axis < size(); ++axis) {
      if (!known[axis]) {
        values[axis] = positions[axis];
        known[axis] = true;
      }
    }
  }

  void clearFeedback() {
    feedback = null;
  }

  boolean complete() {
    for (boolean value : known) {
      if (!value) {
        return false;
      }
    }
    return true;
  }

  void validate(short[] positions) {
    if (positions.length != size()) {
      throw new IllegalArgumentException("Action motor count does not match this device");
    }
    for (int axis = 0; axis < size(); ++axis) {
      validate(axis, positions[axis]);
    }
  }

  private void validate(int axis, int position) {
    if (position < minimum(axis) || position > maximum(axis)) {
      throw new IllegalArgumentException("Position outside SDK bounds for motor " + (axis + 1));
    }
  }

  void load(short[] positions) {
    validate(positions);
    System.arraycopy(positions, 0, values, 0, size());
    Arrays.fill(known, true);
    clearPending();
  }

  void set(int axis, int position) {
    validate(axis, position);
    values[axis] = (short) position;
    known[axis] = true;
    pending.put(axis, position);
  }

  short[] snapshot() {
    if (!complete()) {
      throw new IllegalStateException("Read or set every axis before saving an action");
    }
    return values.clone();
  }

  int[] takePending() {
    if (pending.isEmpty()) {
      return null;
    }
    Map.Entry<Integer, Integer> entry = pending.entrySet().iterator().next();
    int[] command = {entry.getKey(), entry.getValue()};
    pending.remove(entry.getKey());
    return command;
  }

  void clearPending() {
    pending.clear();
  }
}
