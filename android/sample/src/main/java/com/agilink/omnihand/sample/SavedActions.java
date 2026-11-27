package com.agilink.omnihand.sample;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.LinkedHashMap;

/** Versioned local actions, loaded separately for each product/model, hand side and motor count. */
final class SavedActions {
  private static final int MAGIC = 0x4F484131;
  private final LinkedHashMap<String, short[]> actions = new LinkedHashMap<>();
  private final PositionTargets targets;

  SavedActions(PositionTargets targets, String encoded) throws IOException {
    this.targets = targets;
    if (encoded.isEmpty()) {
      return;
    }
    try (DataInputStream input =
        new DataInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(encoded)))) {
      if (input.readInt() != MAGIC) {
        throw new IOException("Unsupported action data version");
      }
      int count = input.readInt();
      if (count < 0 || count > 100) {
        throw new IOException("Invalid saved action count");
      }
      for (int index = 0; index < count; ++index) {
        String name = input.readUTF();
        int length = input.readInt();
        if (length != targets.size()) {
          throw new IOException("Saved action motor count mismatch");
        }
        short[] positions = new short[length];
        for (int axis = 0; axis < length; ++axis) {
          positions[axis] = input.readShort();
        }
        put(name, positions);
      }
      if (input.available() != 0) {
        throw new IOException("Unexpected saved action data");
      }
    } catch (IllegalArgumentException error) {
      throw new IOException("Invalid saved action data", error);
    }
  }

  void put(String name, short[] positions) {
    name = name.trim();
    if (name.isEmpty() || name.length() > 60) {
      throw new IllegalArgumentException("Action name must contain 1 to 60 characters");
    }
    if (actions.size() >= 100 && !actions.containsKey(name)) {
      throw new IllegalArgumentException("At most 100 actions can be saved for this profile");
    }
    targets.validate(positions);
    actions.put(name, positions.clone());
  }

  String[] names() {
    return actions.keySet().toArray(new String[0]);
  }

  short[] get(String name) {
    short[] positions = actions.get(name);
    return positions == null ? null : positions.clone();
  }

  String encode() throws IOException {
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    try (DataOutputStream output = new DataOutputStream(buffer)) {
      output.writeInt(MAGIC);
      output.writeInt(actions.size());
      for (String name : actions.keySet()) {
        output.writeUTF(name);
        short[] positions = actions.get(name);
        output.writeInt(positions.length);
        for (short position : positions) {
          output.writeShort(position);
        }
      }
    }
    return Base64.getEncoder().encodeToString(buffer.toByteArray());
  }
}
