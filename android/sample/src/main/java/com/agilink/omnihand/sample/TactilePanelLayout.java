package com.agilink.omnihand.sample;

import java.util.List;

/** Sensor panels fit inside the available phone/tablet viewport in either orientation. */
final class TactilePanelLayout {
  private static final float THUMB_WEIGHT = 1.25f;

  static Panel[] arrange(
      List<TactileFrame.Sensor> sensors,
      float width,
      float height,
      float density,
      boolean leftHand) {
    Panel[] panels = new Panel[sensors.size()];
    if (sensors.isEmpty() || width <= 0 || height <= 0) {
      return panels;
    }
    boolean hand = sensors.size() >= 5;
    int lowerCount = 0;
    for (TactileFrame.Sensor sensor : sensors) {
      hand &= sensor.id >= 1 && sensor.id <= 7;
      if (sensor.id >= 6) {
        ++lowerCount;
      }
    }
    boolean wide = width > height * 1.4f;
    float gap = Math.min(6 * density, Math.min(width, height) / 20);
    if (hand && !wide) {
      float heading = 32 * density;
      float fingerHeight = Math.min(height * (lowerCount > 0 ? 0.43f : 1), width * 0.55f + heading);
      float lowerHeight =
          lowerCount == 0
              ? 0
              : Math.min(height - fingerHeight - gap, (width / lowerCount) * 1.3f + heading);
      float top =
          Math.max(0, (height - fingerHeight - lowerHeight - (lowerCount > 0 ? gap : 0)) / 2);
      float fingerWidth = (width - 4 * gap) / (4 + THUMB_WEIGHT);
      float thumbWidth = fingerWidth * THUMB_WEIGHT;
      float lowerWidth = lowerCount == 0 ? 0 : (width - (lowerCount - 1) * gap) / lowerCount;
      int lower = 0;
      for (int index = 0; index < sensors.size(); ++index) {
        int id = sensors.get(index).id;
        if (id <= 5) {
          int column = leftHand ? id - 1 : 5 - id;
          float left = column * (fingerWidth + gap);
          if (leftHand && id != 1) {
            left += thumbWidth - fingerWidth;
          }
          float panelWidth = id == 1 ? thumbWidth : fingerWidth;
          panels[index] = new Panel(left, top, left + panelWidth, top + fingerHeight);
        } else {
          float left = lower++ * (lowerWidth + gap);
          float lowerTop = top + fingerHeight + gap;
          panels[index] = new Panel(left, lowerTop, left + lowerWidth, lowerTop + lowerHeight);
        }
      }
    } else {
      int columns =
          hand || sensors.size() <= 2 ? sensors.size() : Math.min(sensors.size(), wide ? 4 : 3);
      int rows = (sensors.size() + columns - 1) / columns;
      float totalWeight = hand ? 4 + THUMB_WEIGHT + lowerCount * 1.7f : columns;
      float unit = (width - (columns - 1) * gap) / totalWeight;
      float panelHeight = (height - (rows - 1) * gap) / rows;
      float cursor = 0;
      for (int index = 0; index < panels.length; ++index) {
        int source = hand && !leftHand ? panels.length - 1 - index : index;
        float weight = 1;
        if (hand) {
          int id = sensors.get(source).id;
          if (id >= 6) {
            weight = 1.7f;
          } else if (id == 1) {
            weight = THUMB_WEIGHT;
          }
        }
        float panelWidth = unit * weight;
        float left = hand ? cursor : (index % columns) * (panelWidth + gap);
        float top = (index / columns) * (panelHeight + gap);
        panels[source] = new Panel(left, top, left + panelWidth, top + panelHeight);
        cursor += panelWidth + gap;
      }
    }
    return panels;
  }

  static final class Panel {
    final float left;
    final float top;
    final float right;
    final float bottom;

    Panel(float left, float top, float right, float bottom) {
      this.left = left;
      this.top = top;
      this.right = right;
      this.bottom = bottom;
    }

    float width() {
      return right - left;
    }

    float height() {
      return bottom - top;
    }
  }

  private TactilePanelLayout() {}
}
