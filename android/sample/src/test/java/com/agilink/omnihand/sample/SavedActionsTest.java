package com.agilink.omnihand.sample;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertThrows;

import java.io.IOException;
import org.junit.Test;

public class SavedActionsTest {
  private static PositionTargets targets() {
    return new PositionTargets(new int[][] {{0, 4096}, {0, 2000}});
  }

  @Test
  public void namedActionsSurviveReloadWithoutSharingMutableArrays() throws IOException {
    SavedActions actions = new SavedActions(targets(), "");
    short[] positions = {100, 200};
    actions.put("握持", positions);
    positions[0] = 0;
    SavedActions restored = new SavedActions(targets(), actions.encode());
    restored.get("握持")[0] = 0;
    assertArrayEquals(new String[] {"握持"}, restored.names());
    assertArrayEquals(new short[] {100, 200}, restored.get("握持"));
  }

  @Test
  public void savingTheSameNameUpdatesItWithoutDuplicatingEntries() throws IOException {
    SavedActions actions = new SavedActions(targets(), "");
    actions.put("A", new short[] {100, 200});
    actions.put("B", new short[] {500, 600});
    actions.put(" A ", new short[] {700, 800});
    assertArrayEquals(new String[] {"A", "B"}, actions.names());
    assertArrayEquals(new short[] {700, 800}, actions.get("A"));
  }

  @Test
  public void incompatibleAxisCountsAndRangesAreRejectedOnReload() throws IOException {
    SavedActions actions = new SavedActions(targets(), "");
    actions.put("A", new short[] {4000, 2000});
    assertThrows(
        IOException.class,
        () -> new SavedActions(new PositionTargets(new int[][] {{0, 4096}}), actions.encode()));
    assertThrows(
        IOException.class,
        () ->
            new SavedActions(
                new PositionTargets(new int[][] {{0, 2000}, {0, 2000}}), actions.encode()));
    assertThrows(IllegalArgumentException.class, () -> actions.put("", new short[] {0, 0}));
  }

  @Test
  public void corruptedOrTruncatedStorageCannotBecomeAnExecutableAction() throws IOException {
    SavedActions actions = new SavedActions(targets(), "");
    actions.put("A", new short[] {100, 200});
    String encoded = actions.encode();
    assertThrows(IOException.class, () -> new SavedActions(targets(), "not base64"));
    assertThrows(IOException.class, () -> new SavedActions(targets(), encoded.substring(0, 12)));
  }
}
