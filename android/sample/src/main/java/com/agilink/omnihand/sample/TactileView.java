package com.agilink.omnihand.sample;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;
import com.agilink.omnihand.OmniHand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Sensor surfaces with soft contact heat, following Toolbox's compact tactile overview. */
final class TactileView extends View {
  private static final int[] COLORS = {0xff3071a0, 0xff34b7b9, 0xff76d38f, 0xfff9d569, 0xfff57152};
  private static final Comparator<HeatPoint> HEAT_ORDER =
      Comparator.comparingDouble(point -> Math.abs(point.value));
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Matrix heatMatrix = new Matrix();
  private final RadialGradient[] heat = new RadialGradient[128];
  private final List<Surface> surfaces = new ArrayList<>();
  private final float density;
  private final float fontSize;
  private final int surface;
  private final int border;
  private final int ink;
  private final int secondary;
  private final int material;
  private final String[] names;
  private TactileFrame frame;
  private TactilePanelLayout.Panel[] panels = new TactilePanelLayout.Panel[0];
  private OmniHand.Product product = OmniHand.Product.OMNIHAND_2025;
  private int axis = 2;
  private boolean leftHand;

  TactileView(Context context) {
    super(context);
    density = getResources().getDisplayMetrics().density;
    fontSize = 11 * getResources().getDisplayMetrics().scaledDensity;
    surface = context.getColor(R.color.surface);
    border = context.getColor(R.color.control_border);
    ink = context.getColor(R.color.ink);
    secondary = context.getColor(R.color.secondary);
    boolean dark =
        (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    material = dark ? 0xff80858c : 0xffd0d2d7;
    names = getResources().getStringArray(R.array.sensor_names);
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    setContentDescription(context.getString(R.string.tab_tactile));
  }

  void setFrame(TactileFrame next) {
    boolean geometryChanged =
        frame == null || next == null || frame.sensors.size() != next.sensors.size();
    if (!geometryChanged) {
      for (int index = 0; index < frame.sensors.size(); ++index) {
        TactileFrame.Sensor old = frame.sensors.get(index);
        TactileFrame.Sensor sensor = next.sensors.get(index);
        geometryChanged |=
            old.id != sensor.id
                || old.size() != sensor.size()
                || old.components != sensor.components;
      }
    }
    frame = next;
    if (geometryChanged) {
      updateLayout();
    }
    invalidate();
  }

  void setAxis(int next) {
    axis = next;
    invalidate();
  }

  void setProduct(OmniHand.Product next, OmniHand.Hand hand) {
    boolean nextLeft = hand == OmniHand.Hand.LEFT;
    if (product != next || leftHand != nextLeft) {
      product = next;
      leftHand = nextLeft;
      updateLayout();
      invalidate();
    }
  }

  @Override
  protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
    setMeasuredDimension(
        resolveSize((int) (320 * density), widthMeasureSpec),
        resolveSize((int) (420 * density), heightMeasureSpec));
  }

  @Override
  protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
    updateLayout();
  }

  private TactileOverviewGeometry.Kind kind(TactileFrame.Sensor sensor) {
    switch (product) {
      case OMNIHAND_PRO_2025:
        return TactileOverviewGeometry.Kind.O12;
      case OMNIHAND_3_LITE:
        return TactileOverviewGeometry.Kind.H3L;
      case OMNIHAND_3_ULTRA_M:
        return sensor.components == 1
            ? TactileOverviewGeometry.Kind.H3UM_1D
            : TactileOverviewGeometry.Kind.H3UM_3D;
      case OMNIPICKER_3:
        return TactileOverviewGeometry.Kind.OP3;
      default:
        return TactileOverviewGeometry.Kind.O10;
    }
  }

  private void updateLayout() {
    surfaces.clear();
    float padding = 8 * density;
    panels =
        frame == null || getWidth() <= padding * 2 || getHeight() <= padding * 2
            ? new TactilePanelLayout.Panel[0]
            : TactilePanelLayout.arrange(
                frame.sensors,
                getWidth() - padding * 2,
                getHeight() - padding * 2,
                density,
                leftHand);
    for (int index = 0; index < panels.length; ++index) {
      TactilePanelLayout.Panel original = panels[index];
      TactilePanelLayout.Panel panel =
          new TactilePanelLayout.Panel(
              original.left + padding, original.top + padding,
              original.right + padding, original.bottom + padding);
      panels[index] = panel;
      TactileFrame.Sensor sensor = frame.sensors.get(index);
      TactileOverviewGeometry.Group group =
          TactileOverviewGeometry.create(kind(sensor), sensor, leftHand);
      float bodyHeight = Math.max(0, panel.height() - 38 * density);
      float unit = Math.max(0, Math.min(panel.width() - 10 * density, bodyHeight / group.height));
      unit =
          Math.min(
              unit,
              (sensor.id < 6 && product != OmniHand.Product.OMNIPICKER_3 ? 144 : 300) * density);
      float left = (panel.left + panel.right - unit) / 2;
      float top = panel.top + 32 * density + (bodyHeight - group.height * unit) / 2;
      for (TactileOverviewGeometry.Patch patch : group.patches) {
        surfaces.add(
            new Surface(
                index,
                patch,
                left,
                top,
                unit,
                sensor.id < 6 && product != OmniHand.Product.OMNIPICKER_3));
      }
    }
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    if (frame == null || panels.length == 0) {
      return;
    }
    paint.setColor(surface);
    canvas.drawRoundRect(0, 0, getWidth(), getHeight(), 12 * density, 12 * density, paint);
    double maximum = product == OmniHand.Product.OMNIHAND_2025 ? 255 : 1;
    if (product != OmniHand.Product.OMNIHAND_2025) {
      for (TactileFrame.Sensor sensor : frame.sensors) {
        if (sensor.hasReadings()) {
          for (int point = 0; point < sensor.size(); ++point) {
            maximum = Math.max(maximum, Math.abs(sensor.value(point, axis)));
          }
        }
      }
    }
    for (Surface patch : surfaces) {
      drawSurface(canvas, patch, maximum);
    }
    for (int index = 0; index < panels.length; ++index) {
      drawHeader(canvas, frame.sensors.get(index), panels[index]);
    }
  }

  private void drawSurface(Canvas canvas, Surface patch, double maximum) {
    if (patch.radius <= 0) {
      return;
    }
    paint.setShader(patch.material);
    canvas.drawPath(patch.outline, paint);
    paint.setShader(null);
    TactileFrame.Sensor sensor = frame.sensors.get(patch.sensor);
    if (sensor.hasReadings()) {
      for (HeatPoint point : patch.points) {
        point.value = sensor.value(point.index, axis);
      }
      Arrays.sort(patch.points, HEAT_ORDER);
      canvas.save();
      canvas.clipPath(patch.outline);
      for (HeatPoint point : patch.points) {
        if (point.value == 0) {
          continue;
        }
        float ratio = (float) Math.min(1, Math.abs(point.value) / maximum);
        RadialGradient glow = heat(ratio, point.value < 0);
        heatMatrix.setScale(patch.radius, patch.radius);
        heatMatrix.postTranslate(point.x, point.y);
        glow.setLocalMatrix(heatMatrix);
        paint.setShader(glow);
        canvas.drawRect(
            point.x - patch.radius,
            point.y - patch.radius,
            point.x + patch.radius,
            point.y + patch.radius,
            paint);
      }
      paint.setShader(null);
      canvas.restore();
    }
    paint.setColor(border);
    paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeWidth(0.65f * density);
    canvas.drawPath(patch.outline, paint);
    paint.setStyle(Paint.Style.FILL);
  }

  private RadialGradient heat(float ratio, boolean negative) {
    int bucket = Math.max(1, Math.min(63, Math.round(ratio * 63)));
    int index = bucket + (negative ? 64 : 0);
    if (heat[index] == null) {
      float value = bucket / 63f;
      float position = value * 4;
      int stop = Math.min(3, (int) position);
      int color = negative ? 0xffff9500 : blend(COLORS[stop], COLORS[stop + 1], position - stop);
      int alpha = (int) (255 * (0.25 + 0.65 * Math.sqrt(value)));
      heat[index] =
          new RadialGradient(
              0,
              0,
              1,
              new int[] {
                withAlpha(color, alpha), withAlpha(color, (int) (alpha * 0.65)), withAlpha(color, 0)
              },
              new float[] {0, 0.4f, 1},
              Shader.TileMode.CLAMP);
    }
    return heat[index];
  }

  private void drawHeader(
      Canvas canvas, TactileFrame.Sensor sensor, TactilePanelLayout.Panel panel) {
    String name;
    if (product == OmniHand.Product.OMNIPICKER_3 && (sensor.id == 1 || sensor.id == 2)) {
      name =
          getResources()
              .getString(sensor.id == 1 ? R.string.sensor_side_a : R.string.sensor_side_b);
    } else {
      name =
          sensor.id > 0 && sensor.id < names.length
              ? names[sensor.id]
              : getResources().getString(R.string.tactile_sensor, sensor.id);
    }
    paint.setColor(ink);
    paint.setTextAlign(Paint.Align.CENTER);
    paint.setTextSize(fontSize);
    float availableWidth = Math.max(1, panel.width() - 8 * density);
    if (paint.measureText(name) > availableWidth) {
      paint.setTextSize(fontSize * availableWidth / paint.measureText(name));
    }
    float centerX = (panel.left + panel.right) / 2;
    float baseline = panel.top + 12 * density;
    canvas.drawText(name, centerX, baseline, paint);
    if (sensor.hasReadings()) {
      String value =
          Math.round(sensor.sum(axis)) + (product == OmniHand.Product.OMNIHAND_2025 ? "g" : "");
      paint.setColor(secondary);
      paint.setTextSize(fontSize);
      canvas.save();
      canvas.clipRect(
          panel.left + 4 * density, panel.top, panel.right - 4 * density, panel.top + 28 * density);
      canvas.drawText(value, centerX, panel.top + 24 * density, paint);
      canvas.restore();
    }
  }

  private static int withAlpha(int color, int alpha) {
    return (color & 0xffffff) | (alpha << 24);
  }

  private static int blend(int a, int b, float fraction) {
    return Color.rgb(
        (int) (Color.red(a) + fraction * (Color.red(b) - Color.red(a))),
        (int) (Color.green(a) + fraction * (Color.green(b) - Color.green(a))),
        (int) (Color.blue(a) + fraction * (Color.blue(b) - Color.blue(a))));
  }

  private final class Surface {
    final int sensor;
    final Path outline = new Path();
    final LinearGradient material;
    final HeatPoint[] points;
    final float radius;

    Surface(
        int sensor,
        TactileOverviewGeometry.Patch patch,
        float left,
        float top,
        float unit,
        boolean finger) {
      this.sensor = sensor;
      float x = left + patch.x * unit;
      float y = top + patch.y * unit;
      float width = patch.width * unit;
      float height = patch.height * unit;
      float[] previous = patch.outline[patch.outline.length - 1];
      float[] first = patch.outline[0];
      outline.moveTo(
          x + (previous[0] + first[0]) * width / 2, y + (previous[1] + first[1]) * height / 2);
      for (int i = 0; i < patch.outline.length; ++i) {
        float[] p = patch.outline[i];
        float[] next = patch.outline[(i + 1) % patch.outline.length];
        outline.quadTo(
            x + p[0] * width,
            y + p[1] * height,
            x + (p[0] + next[0]) * width / 2,
            y + (p[1] + next[1]) * height / 2);
      }
      outline.close();
      int neutral = TactileView.this.material;
      material =
          new LinearGradient(
              x,
              y,
              x + Math.max(1, width),
              y + height * 0.15f,
              new int[] {
                blend(neutral, Color.BLACK, 0.28f),
                blend(neutral, Color.WHITE, 0.2f),
                neutral,
                blend(neutral, Color.BLACK, 0.23f)
              },
              new float[] {0, 0.35f, 0.7f, 1},
              Shader.TileMode.CLAMP);
      points = new HeatPoint[patch.centers.length];
      for (int i = 0; i < points.length; ++i) {
        points[i] =
            new HeatPoint(
                x + patch.centers[i][0] * width,
                y + patch.centers[i][1] * height,
                patch.offset + i);
      }
      float spread =
          finger
              ? (product == OmniHand.Product.OMNIHAND_2025 ? 0.36f : 0.58f)
              : 2f / Math.max(3, (float) Math.sqrt(points.length));
      radius = Math.min(width, height) * spread;
    }
  }

  private static final class HeatPoint {
    final float x;
    final float y;
    final int index;
    double value;

    HeatPoint(float x, float y, int index) {
      this.x = x;
      this.y = y;
      this.index = index;
    }
  }
}
