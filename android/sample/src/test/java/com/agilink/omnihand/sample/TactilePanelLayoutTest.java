package com.agilink.omnihand.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.agilink.omnihand.OmniHand;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class TactilePanelLayoutTest {
  @Test
  public void sixSensorHandsAndTwoSidedPickersFitAcrossViewportSizes() {
    for (OmniHand.Product product :
        new OmniHand.Product[] {
          OmniHand.Product.OMNIHAND_PRO_2025,
          OmniHand.Product.OMNIHAND_3_LITE,
          OmniHand.Product.OMNIHAND_3_ULTRA_M,
          OmniHand.Product.OMNIPICKER_3
        }) {
      for (int[] size : new int[][] {{288, 420}, {760, 240}, {768, 900}, {1100, 620}}) {
        for (boolean left : new boolean[] {true, false}) {
          TactilePanelLayout.Panel[] panels =
              TactilePanelLayout.arrange(
                  TactileFrame.defaults(product).sensors, size[0], size[1], 1, left);
          checkBounds(panels, size[0], size[1]);
        }
      }
    }
  }

  @Test
  public void everyO10SensorFitsWithoutOverlapOnPhonesAndTabletsInBothOrientations() {
    int[][] sizes = {{288, 420}, {328, 640}, {760, 240}, {768, 900}, {1100, 620}};
    for (int[] size : sizes) {
      for (boolean left : new boolean[] {false, true}) {
        TactilePanelLayout.Panel[] panels =
            TactilePanelLayout.arrange(
                TactileFrame.o10Defaults().sensors, size[0], size[1], 1, left);
        assertEquals(7, panels.length);
        checkBounds(panels, size[0], size[1]);
        assertTrue(left ? panels[0].left < panels[4].left : panels[0].left > panels[4].left);
      }
    }
  }

  @Test
  public void unknownPointCountsUseGridWithoutLosingAnySensor() {
    List<TactileFrame.Sensor> sensors =
        java.util.Arrays.asList(
            new TactileFrame.Sensor(1, 3, new int[30]),
            new TactileFrame.Sensor(2, 3, new int[30]),
            new TactileFrame.Sensor(3, 3, new int[30]),
            new TactileFrame.Sensor(4, 3, new int[30]),
            new TactileFrame.Sensor(5, 3, new int[30]));
    TactilePanelLayout.Panel[] panels = TactilePanelLayout.arrange(sensors, 320, 480, 1, false);
    assertEquals(5, panels.length);
    checkBounds(panels, 320, 480);
    assertEquals(0, TactilePanelLayout.arrange(Collections.emptyList(), 320, 480, 1, false).length);
  }

  private static void checkBounds(TactilePanelLayout.Panel[] panels, int width, int height) {
    for (int index = 0; index < panels.length; ++index) {
      TactilePanelLayout.Panel panel = panels[index];
      assertTrue(panel.width() > 0 && panel.height() > 32);
      assertTrue(panel.left >= 0 && panel.top >= 0);
      assertTrue(panel.right <= width + 0.01f && panel.bottom <= height + 0.01f);
      for (int other = index + 1; other < panels.length; ++other) {
        TactilePanelLayout.Panel next = panels[other];
        float overlapWidth = Math.min(panel.right, next.right) - Math.max(panel.left, next.left);
        float overlapHeight = Math.min(panel.bottom, next.bottom) - Math.max(panel.top, next.top);
        assertTrue(overlapWidth <= 0.01f || overlapHeight <= 0.01f);
      }
    }
  }
}
