package com.agilink.omnihand.sample;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ViewParent;
import com.agilink.omnihand.vision.OmniHandVision;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/** Sample-only model preview; it shares the inference worker for loading assets. */
final class VisionHandView extends GLSurfaceView {
  private final VisionHandRenderer renderer;
  private final GestureDetector gestures;
  private final AtomicInteger generation = new AtomicInteger();
  private String modelPath = "";

  VisionHandView(Context context, BiConsumer<String, Throwable> logger) {
    super(context);
    setEGLContextClientVersion(2);
    setPreserveEGLContextOnPause(true);
    renderer = new VisionHandRenderer(context.getColor(R.color.background), logger);
    gestures = new GestureDetector(context, new OrbitGestureListener());
    gestures.setIsLongpressEnabled(false);
    setRenderer(renderer);
    setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
  }

  void configure(
      OmniHandVision.Model model,
      OmniHandVision.Hand hand,
      Executor worker,
      BiConsumer<String, Throwable> logger) {
    String path = "";
    if (model != null) {
      String product = model == OmniHandVision.Model.OMNIHAND_2025 ? "o10" : "h3l_s";
      path =
          "hand_models/"
              + product
              + (hand == OmniHandVision.Hand.RIGHT ? "_right.glb" : "_left.glb");
    }
    if (path.equals(modelPath)) {
      return;
    }
    modelPath = path;
    renderer.resetCamera();
    renderer.setAngles(new double[0]);
    renderer.setModel(null);
    requestRender();
    worker.execute(new ModelLoad(path, generation.incrementAndGet(), logger));
  }

  void setAngles(double[] angles) {
    if (renderer.setAngles(angles)) {
      requestRender();
    }
  }

  @Override
  public boolean onTouchEvent(MotionEvent event) {
    ViewParent parent = getParent();
    int action = event.getActionMasked();
    if (parent != null) {
      if (action == MotionEvent.ACTION_DOWN) {
        parent.requestDisallowInterceptTouchEvent(true);
      } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
        parent.requestDisallowInterceptTouchEvent(false);
      }
    }
    return gestures.onTouchEvent(event);
  }

  @Override
  public boolean performClick() {
    super.performClick();
    return true;
  }

  private final class OrbitGestureListener extends GestureDetector.SimpleOnGestureListener {
    @Override
    public boolean onDown(MotionEvent event) {
      return true;
    }

    @Override
    public boolean onScroll(MotionEvent first, MotionEvent current, float dx, float dy) {
      if (current.getPointerCount() == 1) {
        float radiansPerPixel = (float) Math.PI / Math.max(1, Math.min(getWidth(), getHeight()));
        renderer.rotateCamera(dx * radiansPerPixel, dy * radiansPerPixel);
        requestRender();
      }
      return true;
    }

    @Override
    public boolean onSingleTapConfirmed(MotionEvent event) {
      return performClick();
    }

    @Override
    public boolean onDoubleTap(MotionEvent event) {
      renderer.resetCamera();
      requestRender();
      return performClick();
    }
  }

  private final class ModelLoad implements Runnable {
    private final String path;
    private final int requestedGeneration;
    private final BiConsumer<String, Throwable> logger;

    ModelLoad(String path, int requestedGeneration, BiConsumer<String, Throwable> logger) {
      this.path = path;
      this.requestedGeneration = requestedGeneration;
      this.logger = logger;
    }

    @Override
    public void run() {
      try {
        VisionHandAsset asset =
            path.isEmpty() ? null : VisionHandAsset.load(getContext().getAssets(), path);
        if (generation.get() == requestedGeneration) {
          renderer.setModel(asset);
          requestRender();
        }
      } catch (Exception error) {
        logger.accept("Loading hand preview failed", error);
      }
    }
  }
}
