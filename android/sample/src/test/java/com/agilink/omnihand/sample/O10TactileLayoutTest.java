package com.agilink.omnihand.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class O10TactileLayoutTest {
  @Test
  public void everyProtocolPointHasADistinctCellAndMirrorsWithTheHand() {
    for (TactileFrame.Sensor sensor : TactileFrame.o10Defaults().sensors) {
      assertTrue(O10TactileLayout.matches(sensor));
      Set<Integer> cells = new HashSet<>();
      for (int point = 0; point < sensor.size(); ++point) {
        int row = O10TactileLayout.row(sensor.id, point);
        int right = O10TactileLayout.column(sensor.id, point, false);
        int left = O10TactileLayout.column(sensor.id, point, true);
        assertTrue(row >= 0 && row < O10TactileLayout.rows(sensor.id));
        assertTrue(right >= 0 && right < O10TactileLayout.columns(sensor.id));
        assertEquals(O10TactileLayout.columns(sensor.id) - 1, right + left);
        assertTrue(cells.add(row * 100 + right));
      }
      assertEquals(sensor.size(), cells.size());
    }
  }

  @Test
  public void palmAndDorsumKeepToolboxProtocolOrderAtTheBoundaries() {
    assertEquals(13, O10TactileLayout.row(6, 0));
    assertEquals(3, O10TactileLayout.column(6, 0, false));
    assertEquals(2, O10TactileLayout.column(6, 1, false));
    assertEquals(0, O10TactileLayout.row(6, 77));
    assertEquals(3, O10TactileLayout.column(6, 77, false));
    assertEquals(10, O10TactileLayout.row(7, 0));
    assertEquals(3, O10TactileLayout.column(7, 0, false));
    assertEquals(0, O10TactileLayout.row(7, 101));
    assertEquals(7, O10TactileLayout.column(7, 101, false));
  }
}
