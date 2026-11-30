package com.agilink.omnihand.sample;

import android.graphics.Color;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import java.util.Arrays;
import java.util.function.BiConsumer;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** An on-demand renderer with static mesh buffers and articulated URDF transforms. */
final class VisionHandRenderer implements GLSurfaceView.Renderer {
  private static final float DEFAULT_YAW = (float) Math.atan2(-0.8, 4);
  private static final float DEFAULT_PITCH = (float) Math.atan2(0.4, Math.hypot(4, 0.8));
  private static final float CAMERA_DISTANCE = (float) Math.sqrt(16.8);
  private static final float MAX_PITCH = (float) Math.toRadians(85);
  private static final String VERTEX_SHADER =
      "uniform mat4 uClip; uniform mat4 uWorld;"
          + "attribute vec3 aPosition; attribute vec3 aNormal; varying mediump vec3 vNormal;"
          + "void main(){gl_Position=uClip*vec4(aPosition,1.0);"
          + "vNormal=normalize(mat3(uWorld)*aNormal);}";
  private static final String FRAGMENT_SHADER =
      "precision mediump float; uniform vec4 uColor; varying mediump vec3 vNormal;"
          + "void main(){vec3 n=normalize(vNormal);"
          + "float light=0.62+0.28*abs(dot(n,normalize(vec3(1.0,-0.5,0.8))))"
          + "+0.10*abs(dot(n,normalize(vec3(-0.5,0.8,0.4))));"
          + "gl_FragColor=vec4(uColor.rgb*light,1.0);}";

  private final float[] background = new float[4];
  private final float[] projection = new float[16];
  private final float[] camera = new float[16];
  private final float[] viewProjection = new float[16];
  private final float[] clip = new float[16];
  private final BiConsumer<String, Throwable> logger;
  private volatile VisionHandAsset asset;
  private volatile double[] angles = new double[0];
  private volatile float[] cameraAngles = {DEFAULT_YAW, DEFAULT_PITCH};
  private float aspect = 1;
  private int program;
  private int positionLocation;
  private int normalLocation;
  private int worldLocation;
  private int clipLocation;
  private int colorLocation;

  VisionHandRenderer(int color, BiConsumer<String, Throwable> logger) {
    this.logger = logger;
    background[0] = Color.red(color) / 255f;
    background[1] = Color.green(color) / 255f;
    background[2] = Color.blue(color) / 255f;
    background[3] = 1;
  }

  void setModel(VisionHandAsset asset) {
    this.asset = asset;
  }

  void rotateCamera(float yaw, float pitch) {
    float[] previous = cameraAngles;
    cameraAngles =
        new float[] {
          (float) Math.IEEEremainder(previous[0] + yaw, 2 * Math.PI),
          Math.max(-MAX_PITCH, Math.min(MAX_PITCH, previous[1] + pitch))
        };
  }

  void resetCamera() {
    cameraAngles = new float[] {DEFAULT_YAW, DEFAULT_PITCH};
  }

  boolean setAngles(double[] values) {
    if (Arrays.equals(angles, values)) {
      return false;
    }
    angles = values.clone();
    return true;
  }

  @Override
  public void onSurfaceCreated(GL10 gl, EGLConfig config) {
    GLES20.glClearColor(background[0], background[1], background[2], background[3]);
    GLES20.glEnable(GLES20.GL_DEPTH_TEST);
    try {
      createProgram();
    } catch (IllegalStateException error) {
      GLES20.glDeleteProgram(program);
      program = 0;
      logger.accept("Hand preview rendering failed", error);
    }
  }

  private void createProgram() {
    program = GLES20.glCreateProgram();
    int vertex = compile(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER);
    int fragment = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
    GLES20.glAttachShader(program, vertex);
    GLES20.glAttachShader(program, fragment);
    GLES20.glLinkProgram(program);
    GLES20.glDeleteShader(vertex);
    GLES20.glDeleteShader(fragment);
    int[] linked = new int[1];
    GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0);
    if (linked[0] == 0) {
      throw new IllegalStateException(GLES20.glGetProgramInfoLog(program));
    }
    positionLocation = GLES20.glGetAttribLocation(program, "aPosition");
    normalLocation = GLES20.glGetAttribLocation(program, "aNormal");
    worldLocation = GLES20.glGetUniformLocation(program, "uWorld");
    clipLocation = GLES20.glGetUniformLocation(program, "uClip");
    colorLocation = GLES20.glGetUniformLocation(program, "uColor");
  }

  @Override
  public void onSurfaceChanged(GL10 gl, int width, int height) {
    GLES20.glViewport(0, 0, width, height);
    aspect = (float) width / Math.max(1, height);
  }

  @Override
  public void onDrawFrame(GL10 gl) {
    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
    VisionHandAsset current = asset;
    if (current == null || program == 0) {
      return;
    }
    double[] pose = angles;
    if (pose.length != current.activeJointCount) {
      // Render the URDF rest pose before the first tracking or calibration result.
      pose = new double[current.activeJointCount];
    }
    current.updatePose(pose);
    positionCamera(current);
    GLES20.glUseProgram(program);
    GLES20.glEnableVertexAttribArray(positionLocation);
    GLES20.glEnableVertexAttribArray(normalLocation);
    for (VisionHandAsset.Node node : current.nodes) {
      if (node.mesh >= 0) {
        drawMesh(current.meshes[node.mesh], node.world);
      }
    }
    GLES20.glDisableVertexAttribArray(positionLocation);
    GLES20.glDisableVertexAttribArray(normalLocation);
  }

  private void positionCamera(VisionHandAsset model) {
    float radius = model.radius;
    float vertical = radius / Math.min(1, aspect);
    Matrix.orthoM(
        projection,
        0,
        -vertical * aspect,
        vertical * aspect,
        -vertical,
        vertical,
        radius,
        radius * 8);
    float[] center = model.center;
    float[] orbit = cameraAngles;
    float distance = radius * CAMERA_DISTANCE;
    float horizontal = distance * (float) Math.cos(orbit[1]);
    Matrix.setLookAtM(
        camera,
        0,
        center[0] + horizontal * (float) Math.cos(orbit[0]),
        center[1] + horizontal * (float) Math.sin(orbit[0]),
        center[2] + distance * (float) Math.sin(orbit[1]),
        center[0],
        center[1],
        center[2],
        0,
        0,
        1);
    Matrix.multiplyMM(viewProjection, 0, projection, 0, camera, 0);
  }

  private void drawMesh(VisionHandAsset.Mesh mesh, float[] world) {
    Matrix.multiplyMM(clip, 0, viewProjection, 0, world, 0);
    GLES20.glUniformMatrix4fv(clipLocation, 1, false, clip, 0);
    GLES20.glUniformMatrix4fv(worldLocation, 1, false, world, 0);
    GLES20.glUniform4fv(colorLocation, 1, mesh.color, 0);
    GLES20.glVertexAttribPointer(positionLocation, 3, GLES20.GL_FLOAT, false, 0, mesh.positions);
    GLES20.glVertexAttribPointer(normalLocation, 3, GLES20.GL_FLOAT, false, 0, mesh.normals);
    GLES20.glDrawElements(
        GLES20.GL_TRIANGLES, mesh.indices.limit(), GLES20.GL_UNSIGNED_SHORT, mesh.indices);
  }

  private static int compile(int type, String source) {
    int shader = GLES20.glCreateShader(type);
    GLES20.glShaderSource(shader, source);
    GLES20.glCompileShader(shader);
    int[] compiled = new int[1];
    GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0);
    if (compiled[0] == 0) {
      String message = GLES20.glGetShaderInfoLog(shader);
      GLES20.glDeleteShader(shader);
      throw new IllegalStateException(message);
    }
    return shader;
  }
}
