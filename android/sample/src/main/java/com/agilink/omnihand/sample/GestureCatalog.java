package com.agilink.omnihand.sample;

import android.content.res.Resources;
import com.agilink.omnihand.OmniHand;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Same built-in presets as Toolbox ControlPanelBackend::initBuiltinPresets(). */
final class GestureCatalog {
  static final class Gesture {
    final int id;
    final String icon;
    final String name;

    Gesture(int id, String icon, String name) {
      this.id = id;
      this.icon = icon;
      this.name = name;
    }
  }

  static List<Gesture> forProduct(
      OmniHand.Product product, OmniHand.H3LModel model, Resources resources) {
    switch (product) {
      case OMNIHAND_2025:
        return sequential(
            new String[] {
              "0", "🖐", "✊", "👊", "👌", "🫰", "👍", "🤟", "1", "2", "3", "4", "6", "8", "🫶",
              "🫶", "🫶", "🤌"
            },
            resources.getStringArray(R.array.o10_gestures));
      case OMNIHAND_3_LITE:
        if (model == OmniHand.H3LModel.H3L_M) {
          // The C++ gesture table is calibrated for H3L-S only.
          return Collections.emptyList();
        }
        return sequential(
            new String[] {
              "🖐", "👌", "🫰", "👍", "✊", "👊", "🙏", "🫶", "🫶", "🫶", "👉", "🙏", "👋", "1", "3",
              "4", "7", "8"
            },
            resources.getStringArray(R.array.h3l_gestures));
      case OMNIHAND_PRO_2025:
        return named(
            new int[] {1, 2, 4},
            new String[] {"🖐", "✊", "📦"},
            resources.getStringArray(R.array.o12_gestures));
      case OMNIHAND_3_ULTRA_M:
        return named(
            new int[] {1, 2, 3, 4},
            new String[] {"👊", "✊", "🫰", "🖐"},
            resources.getStringArray(R.array.h3um_gestures));
      case OMNIPICKER_3:
      case OMNIPICKER_2025:
        return sequential(
            new String[] {"0%", "50%", "100%"}, resources.getStringArray(R.array.picker_gestures));
      default:
        return Collections.emptyList();
    }
  }

  private static List<Gesture> named(int[] ids, String[] icons, String[] names) {
    List<Gesture> gestures = new ArrayList<>();
    for (int index = 0; index < ids.length; ++index) {
      gestures.add(new Gesture(ids[index], icons[index], names[index]));
    }
    return gestures;
  }

  private static List<Gesture> sequential(String[] icons, String[] names) {
    List<Gesture> gestures = new ArrayList<>();
    for (int id = 0; id < names.length; ++id) {
      gestures.add(new Gesture(id, icons[id], names[id]));
    }
    return gestures;
  }

  private GestureCatalog() {}
}
