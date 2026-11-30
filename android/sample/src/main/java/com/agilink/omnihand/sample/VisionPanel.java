package com.agilink.omnihand.sample;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.camera.view.PreviewView;
import com.agilink.omnihand.vision.OmniHandVision;
import com.agilink.omnihand.vision.VisionResult;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

/** UI orchestration only; inference and camera analysis share one latest-frame worker. */
final class VisionPanel implements AutoCloseable, View.OnLayoutChangeListener {
  interface Listener {
    void requestCameraPermission();

    void onVisionAngles(double[] angles, long receivedNs);

    void onVisionControlStopped();
  }

  private final Activity activity;
  private final Listener listener;
  private final BiConsumer<String, Throwable> logger;
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final Handler main = new Handler(Looper.getMainLooper());
  private final Runnable previewRefresh = this::refreshModelAndMetrics;
  private final VisionPreviewPose previewPose = new VisionPreviewPose();
  private final VisionFrameStats frameStats = new VisionFrameStats();
  private final SharedPreferences calibration;
  private Context context;
  private FrameLayout previews;
  private FrameLayout cameraContainer;
  private FrameLayout modelContainer;
  private VisionHandView handView;
  private boolean modelActive;
  private PreviewView preview;
  private VisionOverlay overlay;
  private TextView status;
  private TextView confidenceValue;
  private TextView frameRateValue;
  private TextView latencyValue;
  private Button capture;
  private OmniHandVision.Model model;
  private OmniHandVision.Hand hand = OmniHandVision.Hand.RIGHT;
  private boolean active;
  private boolean connected;
  private boolean calibrated;
  private boolean cameraReady;
  private boolean calibrationPending;
  private int calibrationStep;
  private int frameWidth = 3;
  private int frameHeight = 4;
  private CameraRun run;

  VisionPanel(Activity activity, Listener listener, BiConsumer<String, Throwable> logger) {
    this.activity = activity;
    this.listener = listener;
    this.logger = logger;
    calibration = activity.getSharedPreferences("vision_calibration", Context.MODE_PRIVATE);
  }

  void attach(Context context, View page) {
    stop();
    setModelActive(false);
    this.context = context;
    View controls = page.findViewById(R.id.vision_controls);
    previews = page.findViewById(R.id.vision_previews);
    cameraContainer = page.findViewById(R.id.vision_camera);
    modelContainer = page.findViewById(R.id.vision_model);
    handView = new VisionHandView(context, logger);
    modelContainer.addView(handView);
    handView.onPause();
    page.addOnLayoutChangeListener(this);
    controls.addOnLayoutChangeListener(this);
    previews.addOnLayoutChangeListener(this);
    preview = page.findViewById(R.id.vision_preview);
    preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
    preview.setScaleType(PreviewView.ScaleType.FIT_CENTER);
    overlay = new VisionOverlay(context);
    cameraContainer.addView(overlay);
    status = page.findViewById(R.id.vision_status);
    confidenceValue = page.findViewById(R.id.vision_confidence_value);
    frameRateValue = page.findViewById(R.id.vision_frame_rate_value);
    latencyValue = page.findViewById(R.id.vision_latency_value);
    capture = page.findViewById(R.id.vision_capture);
    capture.setOnClickListener(this::calibrationClicked);
    updateCalibrationControls();
  }

  void configure(OmniHandVision.Model model, OmniHandVision.Hand hand, boolean connected) {
    boolean changed = this.model != model || this.hand != hand;
    boolean disconnected = this.connected && !connected;
    this.model = model;
    this.hand = hand;
    this.connected = connected;
    handView.configure(model, hand, worker, logger);
    if (changed) {
      stop();
      calibrated = false;
      if (active) {
        start();
      }
    }
    if (disconnected) {
      listener.onVisionControlStopped();
    }
    updateCalibrationControls();
  }

  void setActive(boolean active) {
    this.active = active;
    setModelActive(active);
    if (active && run == null) {
      start();
    } else if (!active) {
      stop();
    }
  }

  private void setModelActive(boolean active) {
    if (handView == null || modelActive == active) {
      return;
    }
    modelActive = active;
    if (active) {
      handView.onResume();
      main.post(previewRefresh);
    } else {
      main.removeCallbacks(previewRefresh);
      handView.onPause();
    }
  }

  void cameraPermissionResult(boolean granted) {
    if (granted && active && run == null) {
      start();
    } else if (!granted) {
      logger.accept(context.getString(R.string.vision_camera_permission), null);
    }
  }

  private void start() {
    if (model == null) {
      logger.accept(context.getString(R.string.vision_unsupported), null);
      return;
    }
    if (activity.checkSelfPermission(Manifest.permission.CAMERA)
        != PackageManager.PERMISSION_GRANTED) {
      listener.requestCameraPermission();
      return;
    }
    calibrated = false;
    run = new CameraRun(model, hand);
    run.camera = new VisionCamera(activity, preview, worker, run);
    run.camera.start();
    updateCalibrationControls();
  }

  private void stop() {
    listener.onVisionControlStopped();
    CameraRun previous = run;
    run = null;
    calibrated = false;
    cameraReady = false;
    calibrationPending = false;
    calibrationStep = 0;
    frameStats.reset();
    previewPose.reset(model, hand);
    if (previous != null) {
      previous.stopped.set(true);
      previous.camera.close();
      worker.execute(previous::close);
    }
    if (overlay != null) {
      overlay.setPose(new double[0], 0, 0, 0);
    }
    if (confidenceValue != null) {
      confidenceValue.setText(R.string.vision_metric_waiting);
      frameRateValue.setText(R.string.vision_metric_waiting);
      latencyValue.setText(R.string.vision_metric_waiting);
    }
    updateCalibrationControls();
  }

  private void calibrationClicked(View view) {
    CameraRun current = run;
    if (current == null || !cameraReady || calibrationPending) {
      return;
    }
    listener.onVisionControlStopped();
    calibrationPending = true;
    int pose = calibrationStep;
    if (pose == 0) {
      calibrated = false;
      calibrationStep = 1;
      worker.execute(current::beginCalibration);
    } else {
      worker.execute(() -> current.capturePose(pose));
    }
    updateCalibrationControls();
  }

  private void updateCalibrationControls() {
    previewPose.setCalibrationStep(calibrationStep);
    if (capture == null) {
      return;
    }
    capture.setEnabled(active && cameraReady && run != null && !calibrationPending);
    if (calibrationStep > 0) {
      String[] poses = context.getResources().getStringArray(R.array.vision_poses);
      status.setText(poses[calibrationStep - 1]);
      capture.setText(R.string.vision_capture);
    } else {
      status.setText(calibrated ? R.string.vision_calibrated : R.string.vision_not_calibrated);
      capture.setText(R.string.vision_calibrate);
    }
  }

  private boolean canFollow() {
    return active
        && connected
        && calibrated
        && calibrationStep == 0
        && !calibrationPending
        && run != null;
  }

  private void showResult(
      CameraRun source,
      VisionResult result,
      long receivedNs,
      long completedNs,
      int width,
      int height,
      int rotation) {
    if (run != source || !active) {
      return;
    }
    frameWidth = rotation % 180 == 0 ? width : height;
    frameHeight = rotation % 180 == 0 ? height : width;
    resizePreview();
    frameStats.observe(result.confidence, receivedNs, completedNs);
    if (result.state != VisionResult.State.VALID) {
      listener.onVisionControlStopped();
      overlay.setPose(new double[0], 0, 0, 0);
      return;
    }
    overlay.setPose(result.imageLandmarks(), width, height, rotation);
    double[] jointAngles = result.jointAngles();
    previewPose.observe(jointAngles);
    if (canFollow() && result.confidence >= 0.8) {
      listener.onVisionAngles(jointAngles, receivedNs);
    } else {
      listener.onVisionControlStopped();
    }
  }

  private void refreshModelAndMetrics() {
    if (!modelActive) {
      return;
    }
    double[] angles = previewPose.poll(System.nanoTime());
    if (angles != null) {
      handView.setAngles(angles);
    }
    if (frameStats.available) {
      confidenceValue.setText(
          context.getString(R.string.vision_confidence_value, frameStats.confidence * 100));
      frameRateValue.setText(context.getString(R.string.vision_frame_rate_value, frameStats.fps));
      latencyValue.setText(context.getString(R.string.vision_latency_value, frameStats.latencyMs));
    }
    main.postDelayed(previewRefresh, previewPose.refreshDelayMs(System.nanoTime()));
  }

  @Override
  public void onLayoutChange(
      View view,
      int left,
      int top,
      int right,
      int bottom,
      int oldLeft,
      int oldTop,
      int oldRight,
      int oldBottom) {
    resizePreview();
  }

  private void resizePreview() {
    int width = previews.getWidth();
    int height = previews.getHeight();
    if (width <= 0 || height <= 0) {
      return;
    }
    int[] size = VisionCoordinates.fitPreview(frameWidth, frameHeight, width, height);
    FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) cameraContainer.getLayoutParams();
    if (params.width == size[0] && params.height == size[1]) {
      return;
    }
    params.width = size[0];
    params.height = size[1];
    cameraContainer.setLayoutParams(params);
  }

  private void showError(CameraRun source, Exception error) {
    if (run != source) {
      return;
    }
    stop();
    logger.accept("Vision failed", error);
  }

  @Override
  public void close() {
    setModelActive(false);
    stop();
    worker.shutdown();
  }

  private final class CameraRun implements VisionCamera.Listener {
    final AtomicBoolean stopped = new AtomicBoolean();
    final OmniHandVision.Model model;
    final OmniHandVision.Hand hand;
    final String key;
    VisionCamera camera;
    OmniHandVision vision;

    CameraRun(OmniHandVision.Model model, OmniHandVision.Hand hand) {
      this.model = model;
      this.hand = hand;
      key = model.name() + ":" + hand.name() + ":front:rgb";
    }

    private void prepare() {
      vision = new OmniHandVision(activity, model, hand, hand);
      String saved = calibration.getString(key, "");
      boolean restored = false;
      if (!saved.isEmpty()) {
        try {
          vision.importCalibration(Base64.decode(saved, Base64.NO_WRAP));
          restored = true;
        } catch (RuntimeException error) {
          logger.accept("Saved vision calibration unavailable", error);
        }
      }
      publishCalibration(restored, 0);
    }

    @Override
    public void onFrame(Bitmap bitmap, long timestampNs, long receivedNs, int rotation) {
      if (stopped.get()) {
        return;
      }
      if (vision == null) {
        prepare();
      }
      VisionResult result = vision.process(bitmap, timestampNs, rotation);
      long completedNs = System.nanoTime();
      int width = bitmap.getWidth();
      int height = bitmap.getHeight();
      main.post(() -> showResult(this, result, receivedNs, completedNs, width, height, rotation));
    }

    @Override
    public void onCameraError(Exception error) {
      stopped.set(true);
      main.post(() -> showError(this, error));
    }

    void beginCalibration() {
      if (stopped.get() || vision == null) {
        return;
      }
      try {
        vision.beginCalibration();
        publishCalibration(false, 1);
      } catch (RuntimeException error) {
        main.post(() -> calibrationRejected(this, error, true));
      }
    }

    void capturePose(int pose) {
      if (stopped.get() || vision == null) {
        return;
      }
      try {
        vision.captureCalibration(pose);
        if (pose == 7) {
          String saved = Base64.encodeToString(vision.exportCalibration(), Base64.NO_WRAP);
          calibration.edit().putString(key, saved).apply();
          publishCalibration(true, 0);
        } else {
          publishCalibration(false, pose + 1);
        }
      } catch (RuntimeException error) {
        main.post(() -> calibrationRejected(this, error, false));
      }
    }

    private void publishCalibration(boolean ready, int pose) {
      main.post(() -> updateCalibration(this, ready, pose));
    }

    void close() {
      if (vision != null) {
        try {
          vision.close();
        } catch (RuntimeException error) {
          logger.accept("Closing vision failed", error);
        }
        vision = null;
      }
    }
  }

  private void updateCalibration(CameraRun source, boolean ready, int pose) {
    if (run == source) {
      calibrated = ready;
      cameraReady = true;
      calibrationPending = false;
      calibrationStep = pose;
      updateCalibrationControls();
    }
  }

  private void calibrationRejected(CameraRun source, RuntimeException error, boolean starting) {
    if (run != source) {
      return;
    }
    calibrationPending = false;
    if (starting) {
      calibrationStep = 0;
    }
    updateCalibrationControls();
    logger.accept("Calibration capture rejected; hold the requested pose", error);
  }
}
