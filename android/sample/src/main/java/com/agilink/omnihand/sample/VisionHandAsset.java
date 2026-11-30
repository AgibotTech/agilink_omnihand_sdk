package com.agilink.omnihand.sample;

import android.content.res.AssetManager;
import android.opengl.Matrix;
import com.agilink.omnihand.OmniHand;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Loads the indexed, untextured GLB subset produced by the preview asset builder. */
final class VisionHandAsset {
  final Mesh[] meshes;
  final Node[] nodes;
  final int jointCount;
  final int activeJointCount;
  private final boolean omniHand2025;
  private final OmniHand.Hand hand;
  final float[] center = new float[3];
  float radius;

  private VisionHandAsset(byte[] bytes) throws JSONException, IOException {
    ByteBuffer header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    if (header.getInt() != 0x46546c67 || header.getInt() != 2 || header.getInt() != bytes.length) {
      throw new IOException("Invalid hand model GLB header");
    }
    int jsonLength = header.getInt();
    if (header.getInt() != 0x4e4f534a) {
      throw new IOException("Missing hand model GLB JSON chunk");
    }
    JSONObject document = new JSONObject(new String(bytes, 20, jsonLength, StandardCharsets.UTF_8));
    int binaryOffset = 20 + jsonLength + 8;
    JSONObject metadata = document.getJSONObject("extras");
    jointCount = metadata.getInt("jointCount");
    activeJointCount = metadata.getInt("activeJointCount");
    omniHand2025 = metadata.getString("product").equals("o10");
    hand = metadata.getString("hand").equals("left") ? OmniHand.Hand.LEFT : OmniHand.Hand.RIGHT;
    meshes = readMeshes(document, bytes, binaryOffset);
    nodes = readNodes(document);
    updatePose(new double[activeJointCount]);
    measureBounds();
  }

  static VisionHandAsset load(AssetManager assets, String path) throws IOException, JSONException {
    try (InputStream input = assets.open(path);
        ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      byte[] buffer = new byte[8192];
      int count;
      while ((count = input.read(buffer)) != -1) {
        output.write(buffer, 0, count);
      }
      return new VisionHandAsset(output.toByteArray());
    }
  }

  private static Mesh[] readMeshes(JSONObject document, byte[] bytes, int offset)
      throws JSONException {
    JSONArray definitions = document.getJSONArray("meshes");
    JSONArray materials = document.getJSONArray("materials");
    Mesh[] result = new Mesh[definitions.length()];
    for (int index = 0; index < result.length; ++index) {
      JSONObject primitive =
          definitions.getJSONObject(index).getJSONArray("primitives").getJSONObject(0);
      JSONObject attributes = primitive.getJSONObject("attributes");
      FloatBuffer positions =
          buffer(document, bytes, offset, attributes.getInt("POSITION")).asFloatBuffer();
      FloatBuffer normals =
          buffer(document, bytes, offset, attributes.getInt("NORMAL")).asFloatBuffer();
      ShortBuffer indices =
          buffer(document, bytes, offset, primitive.getInt("indices")).asShortBuffer();
      JSONObject material =
          materials
              .getJSONObject(primitive.getInt("material"))
              .getJSONObject("pbrMetallicRoughness");
      float[] color = floats(material.getJSONArray("baseColorFactor"));
      result[index] = new Mesh(positions, normals, indices, color);
    }
    return result;
  }

  private static ByteBuffer buffer(JSONObject document, byte[] bytes, int offset, int index)
      throws JSONException {
    JSONObject accessor = document.getJSONArray("accessors").getJSONObject(index);
    JSONObject view =
        document.getJSONArray("bufferViews").getJSONObject(accessor.getInt("bufferView"));
    int length = view.getInt("byteLength");
    ByteBuffer result = ByteBuffer.allocateDirect(length).order(ByteOrder.nativeOrder());
    result.put(bytes, offset + view.optInt("byteOffset"), length);
    result.flip();
    return result;
  }

  private static Node[] readNodes(JSONObject document) throws JSONException {
    JSONArray definitions = document.getJSONArray("nodes");
    Node[] result = new Node[definitions.length()];
    for (int index = 0; index < result.length; ++index) {
      result[index] = new Node(definitions.getJSONObject(index));
    }
    for (int index = 0; index < result.length; ++index) {
      JSONArray children = definitions.getJSONObject(index).optJSONArray("children");
      if (children == null) {
        continue;
      }
      for (int child = 0; child < children.length(); ++child) {
        int childIndex = children.getInt(child);
        if (childIndex <= index) {
          throw new JSONException("Hand model nodes must follow their parents");
        }
        result[childIndex].parent = index;
      }
    }
    return result;
  }

  void updatePose(double[] angles) {
    if (omniHand2025) {
      angles = OmniHand.getOmniHand2025AllJointAngles(hand, angles);
    }
    for (Node node : nodes) {
      System.arraycopy(node.base, 0, node.local, 0, 16);
      if (node.source >= 0 && node.source < angles.length) {
        double radians = angle(angles[node.source], node.coefficients);
        Matrix.rotateM(
            node.local,
            0,
            (float) Math.toDegrees(radians),
            node.axis[0],
            node.axis[1],
            node.axis[2]);
      }
      if (node.parent < 0) {
        System.arraycopy(node.local, 0, node.world, 0, 16);
      } else {
        Matrix.multiplyMM(node.world, 0, nodes[node.parent].world, 0, node.local, 0);
      }
    }
  }

  static double angle(double source, double[] coefficients) {
    double result = 0;
    for (int index = coefficients.length - 1; index >= 0; --index) {
      result = result * source + coefficients[index];
    }
    return result;
  }

  private void measureBounds() {
    float[] low = new float[3];
    float[] high = new float[3];
    Arrays.fill(low, Float.POSITIVE_INFINITY);
    Arrays.fill(high, Float.NEGATIVE_INFINITY);
    float[] point = new float[4];
    float[] transformed = new float[4];
    for (Node node : nodes) {
      if (node.mesh < 0) {
        continue;
      }
      FloatBuffer positions = meshes[node.mesh].positions;
      for (int index = 0; index < positions.limit(); index += 3) {
        for (int axis = 0; axis < 3; ++axis) {
          point[axis] = positions.get(index + axis);
        }
        point[3] = 1;
        Matrix.multiplyMV(transformed, 0, node.world, 0, point, 0);
        for (int axis = 0; axis < 3; ++axis) {
          low[axis] = Math.min(low[axis], transformed[axis]);
          high[axis] = Math.max(high[axis], transformed[axis]);
        }
      }
    }
    double squared = 0;
    for (int axis = 0; axis < 3; ++axis) {
      center[axis] = (low[axis] + high[axis]) / 2;
      squared += Math.pow(high[axis] - low[axis], 2);
    }
    radius = (float) Math.sqrt(squared) * 0.58f;
  }

  private static float[] floats(JSONArray values) throws JSONException {
    float[] result = new float[values.length()];
    for (int index = 0; index < result.length; ++index) {
      result[index] = (float) values.getDouble(index);
    }
    return result;
  }

  static final class Mesh {
    final FloatBuffer positions;
    final FloatBuffer normals;
    final ShortBuffer indices;
    final float[] color;

    Mesh(FloatBuffer positions, FloatBuffer normals, ShortBuffer indices, float[] color) {
      this.positions = positions;
      this.normals = normals;
      this.indices = indices;
      this.color = color;
    }
  }

  static final class Node {
    final float[] base = new float[16];
    final float[] local = new float[16];
    final float[] world = new float[16];
    final int mesh;
    final int source;
    final float[] axis;
    final double[] coefficients;
    int parent = -1;

    Node(JSONObject definition) throws JSONException {
      Matrix.setIdentityM(base, 0);
      JSONArray translation = definition.optJSONArray("translation");
      if (translation != null) {
        float[] xyz = floats(translation);
        Matrix.translateM(base, 0, xyz[0], xyz[1], xyz[2]);
      }
      JSONArray rotation = definition.optJSONArray("rotation");
      if (rotation != null) {
        float[] xyzw = floats(rotation);
        if (Math.abs(xyzw[0]) + Math.abs(xyzw[1]) + Math.abs(xyzw[2]) > 0.000001f) {
          float degrees = (float) Math.toDegrees(2 * Math.acos(Math.max(-1, Math.min(1, xyzw[3]))));
          Matrix.rotateM(base, 0, degrees, xyzw[0], xyzw[1], xyzw[2]);
        }
      }
      JSONArray scale = definition.optJSONArray("scale");
      if (scale != null) {
        float[] xyz = floats(scale);
        Matrix.scaleM(base, 0, xyz[0], xyz[1], xyz[2]);
      }
      mesh = definition.optInt("mesh", -1);
      JSONObject extras = definition.optJSONObject("extras");
      source = extras == null ? -1 : extras.optInt("source", -1);
      axis =
          extras != null && extras.has("axis")
              ? floats(extras.getJSONArray("axis"))
              : new float[] {1, 0, 0};
      JSONArray polynomial = extras == null ? null : extras.optJSONArray("coefficients");
      coefficients = new double[polynomial == null ? 0 : polynomial.length()];
      for (int index = 0; index < coefficients.length; ++index) {
        coefficients[index] = polynomial.getDouble(index);
      }
    }
  }
}
