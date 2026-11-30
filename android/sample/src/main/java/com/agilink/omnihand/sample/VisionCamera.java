package com.agilink.omnihand.sample;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Range;
import android.util.Size;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;
import com.google.common.util.concurrent.ListenableFuture;
import java.nio.ByteBuffer;
import java.util.concurrent.Executor;

/** CameraX acquisition stays in the application; no camera types cross the Vision API. */
final class VisionCamera implements LifecycleOwner, ImageAnalysis.Analyzer, AutoCloseable {
  interface Listener {
    void onFrame(Bitmap bitmap, long timestampNs, long receivedNs, int rotationDegrees);

    void onCameraError(Exception error);
  }

  private final LifecycleRegistry lifecycle = new LifecycleRegistry(this);
  private final Handler main = new Handler(Looper.getMainLooper());
  private final Context context;
  private final PreviewView previewView;
  private final Executor worker;
  private final Listener listener;
  private ProcessCameraProvider provider;
  private Preview preview;
  private ImageAnalysis analysis;
  private boolean closed;
  // Accessed only by the serial analysis worker, never by close() on the UI thread.
  private ByteBuffer packedPixels;
  private byte[] rowPixels;

  VisionCamera(Context context, PreviewView previewView, Executor worker, Listener listener) {
    this.context = context;
    this.previewView = previewView;
    this.worker = worker;
    this.listener = listener;
    lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE);
  }

  void start() {
    lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START);
    lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME);
    ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(context);
    future.addListener(() -> bind(future), main::post);
  }

  private void bind(ListenableFuture<ProcessCameraProvider> future) {
    if (closed) {
      return;
    }
    try {
      provider = future.get();
      ResolutionSelector resolution =
          new ResolutionSelector.Builder()
              .setResolutionStrategy(
                  new ResolutionStrategy(
                      new Size(640, 480),
                      ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
              .build();
      preview =
          new Preview.Builder()
              .setResolutionSelector(resolution)
              .setTargetFrameRate(new Range<>(30, 30))
              .build();
      preview.setSurfaceProvider(previewView.getSurfaceProvider());
      analysis =
          new ImageAnalysis.Builder()
              .setResolutionSelector(resolution)
              .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
              .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
              .build();
      analysis.setAnalyzer(worker, this);
      provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis);
    } catch (Exception error) {
      close();
      listener.onCameraError(error);
    }
  }

  @Override
  public void analyze(ImageProxy image) {
    long receivedNs = System.nanoTime();
    Bitmap bitmap = null;
    try {
      bitmap = copyRgba(image);
      listener.onFrame(
          bitmap,
          image.getImageInfo().getTimestamp(),
          receivedNs,
          image.getImageInfo().getRotationDegrees());
    } catch (Exception error) {
      listener.onCameraError(error);
    } finally {
      if (bitmap != null) {
        bitmap.recycle();
      }
      image.close();
    }
  }

  private Bitmap copyRgba(ImageProxy image) {
    ImageProxy.PlaneProxy plane = image.getPlanes()[0];
    ByteBuffer source = plane.getBuffer().duplicate();
    int width = image.getWidth();
    int height = image.getHeight();
    int stride = plane.getRowStride();
    int pixelStride = plane.getPixelStride();
    if (pixelStride != 4) {
      throw new IllegalStateException("CameraX did not return RGBA pixels");
    }
    if (packedPixels == null || packedPixels.capacity() != width * height * 4) {
      packedPixels = ByteBuffer.allocate(width * height * 4);
    }
    if (rowPixels == null || rowPixels.length != width * 4) {
      rowPixels = new byte[width * 4];
    }
    packedPixels.clear();
    int offset = source.position();
    for (int y = 0; y < height; ++y) {
      source.position(offset + y * stride);
      source.get(rowPixels);
      packedPixels.put(rowPixels);
    }
    packedPixels.flip();
    Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
    result.copyPixelsFromBuffer(packedPixels);
    return result;
  }

  @Override
  public Lifecycle getLifecycle() {
    return lifecycle;
  }

  @Override
  public void close() {
    if (closed) {
      return;
    }
    closed = true;
    if (analysis != null) {
      analysis.clearAnalyzer();
    }
    if (provider != null && preview != null && analysis != null) {
      provider.unbind(preview, analysis);
    }
    lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY);
  }
}
