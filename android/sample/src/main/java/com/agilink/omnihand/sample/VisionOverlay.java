package com.agilink.omnihand.sample;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Matches the front camera's mirrored, fit-center preview. */
final class VisionOverlay extends View {
  private static final int[][] CONNECTIONS = {
    {0, 1, 2, 3, 4}, {0, 5, 6, 7, 8}, {5, 9, 10, 11, 12},
    {9, 13, 14, 15, 16}, {13, 17, 18, 19, 20}, {0, 17}
  };
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private double[] points = new double[0];
  private int imageWidth;
  private int imageHeight;
  private int rotation;

  VisionOverlay(Context context) {
    super(context);
    paint.setColor(0xff30d158);
    paint.setStrokeWidth(3 * getResources().getDisplayMetrics().density);
  }

  void setPose(double[] points, int width, int height, int rotation) {
    this.points = points;
    imageWidth = width;
    imageHeight = height;
    this.rotation = rotation;
    invalidate();
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    if (points.length != 63 || imageWidth == 0 || imageHeight == 0) {
      return;
    }
    int width = rotation % 180 == 0 ? imageWidth : imageHeight;
    int height = rotation % 180 == 0 ? imageHeight : imageWidth;
    float scale = Math.min((float) getWidth() / width, (float) getHeight() / height);
    float offsetX = (getWidth() - width * scale) / 2;
    float offsetY = (getHeight() - height * scale) / 2;
    float[] xy = VisionCoordinates.uprightMirrored(points, rotation);
    for (int i = 0; i < 21; ++i) {
      xy[i * 2] = offsetX + xy[i * 2] * width * scale;
      xy[i * 2 + 1] = offsetY + xy[i * 2 + 1] * height * scale;
    }
    drawSkeleton(canvas, xy);
  }

  private void drawSkeleton(Canvas canvas, float[] xy) {
    for (int[] finger : CONNECTIONS) {
      for (int i = 1; i < finger.length; ++i) {
        int start = finger[i - 1] * 2;
        int end = finger[i] * 2;
        canvas.drawLine(xy[start], xy[start + 1], xy[end], xy[end + 1], paint);
      }
    }
    for (int i = 0; i < 21; ++i) {
      canvas.drawCircle(xy[i * 2], xy[i * 2 + 1], paint.getStrokeWidth(), paint);
    }
  }
}
