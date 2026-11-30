package com.agilink.omnihand.sample;

final class VisionCoordinates {
  private VisionCoordinates() {}

  static int[] fitPreview(int imageWidth, int imageHeight, int width, int height) {
    double scale = Math.min((double) width / imageWidth, (double) height / imageHeight);
    return new int[] {(int) Math.round(imageWidth * scale), (int) Math.round(imageHeight * scale)};
  }

  static float[] uprightMirrored(double[] xyz, int rotation) {
    float[] result = new float[xyz.length / 3 * 2];
    for (int i = 0; i < xyz.length / 3; ++i) {
      double x = xyz[i * 3];
      double y = xyz[i * 3 + 1];
      switch (rotation) {
        case 90:
          result[i * 2] = (float) y;
          result[i * 2 + 1] = (float) x;
          break;
        case 180:
          result[i * 2] = (float) x;
          result[i * 2 + 1] = (float) (1 - y);
          break;
        case 270:
          result[i * 2] = (float) (1 - y);
          result[i * 2 + 1] = (float) (1 - x);
          break;
        case 0:
          result[i * 2] = (float) (1 - x);
          result[i * 2 + 1] = (float) y;
          break;
        default:
          throw new IllegalArgumentException("Expected quarter rotation");
      }
    }
    return result;
  }
}
