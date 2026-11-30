package com.agilink.omnihand.sample;

import com.agilink.omnihand.vision.OmniHandVision;

/** Main-thread model state; calibration references take precedence over live mapping. */
final class VisionPreviewPose {
  static final long REFRESH_INTERVAL_MS = 200;
  private static final long REFRESH_INTERVAL_NS = REFRESH_INTERVAL_MS * 1_000_000L;

  // Same joint-space references as Vision 0.7.0's o10_calibration_targets.h and
  // h3l_s_calibration_targets.h, also used by Toolbox. Angles are radians, not commands.
  private static final double[][] O10_LEFT = {
    {0.018488770, -0.014516602, -0.026824642, 0.157851562, 0, 0, -0.107868652, 0, -0.189118652, 0},
    {0.018488770, -0.014516602, -0.026824642, 0, 0, 0, -0.000539551, 0, -0.002133789, 0},
    {
      -0.498112793,
      0.981081543,
      -0.749210909,
      0.000742188,
      1.479141542,
      1.479431349,
      -0.000539551,
      1.479576183,
      -0.003850098,
      1.479141542
    },
    {0.026, 1.429, -0.754, 0.158, 0.950, 0, 0, 0, 0, 0},
    {-0.350, 1.296, -0.779, 0, 0, 0.913, 0, 0, 0, 0},
    {-0.660, 1.257, -0.774, 0, 0, 0, -0.167, 0.999, 0, 0},
    {-0.959, 1.332, -0.763, 0, 0, 0, 0, 0, -0.176, 1.072}
  };
  private static final double[][] O10_RIGHT = {
    {
      -0.027473145,
      0.050,
      0.011917762,
      -0.150507813,
      0,
      0.001388512,
      0.070100098,
      0.001388512,
      0.189165039,
      0.001388512
    },
    {
      0.864787598,
      -0.536713867,
      0.522407457,
      -0.010898437,
      0.001388512,
      0.001388512,
      0.000498047,
      0.001388512,
      0.000463867,
      0
    },
    {
      0.499235840,
      -0.980668945,
      0.748823767,
      -0.013789063,
      1.475490609,
      1.475624797,
      0.000498047,
      1.476027262,
      0.004360352,
      1.475893123
    },
    {-0.029, -1.499, 0.751, -0.155, 0.899, 0, 0, 0, 0, 0},
    {0.434, -1.293, 0.783, 0, 0, 0.957, 0, 0, 0, 0},
    {0.791, -1.293, 0.770, 0, 0, 0, 0.022, 0.950, 0, 0},
    {0.912, -1.631, 0.785, 0, 0, 0, 0, 0, 0, 1.067}
  };
  private static final double[][] H3L_S = {
    {0, 0, 0, 0.000944870878},
    {0, 0, 0.890161, 0.000767},
    {1.396, 1.396, 0.655, 0.525944870878},
    {0, 0.950, 0.523, 1.305944870878},
    {0.954, 0.830, 0.520, 1.479944870878},
    {0.954, 0.830, 0.520, 1.479944870878},
    {0.954, 0.830, 0.520, 1.479944870878}
  };

  private OmniHandVision.Model model;
  private OmniHandVision.Hand hand;
  private int step;
  private double[] angles;
  private boolean dirty;
  private boolean refreshed;
  private long lastRefreshNs;

  void reset(OmniHandVision.Model model, OmniHandVision.Hand hand) {
    this.model = model;
    this.hand = hand;
    step = 0;
    angles = null;
    dirty = false;
    refreshed = false;
  }

  void setCalibrationStep(int step) {
    if (this.step == step) {
      return;
    }
    this.step = step;
    if (step > 0 && model != null) {
      double[][] targets = H3L_S;
      if (model == OmniHandVision.Model.OMNIHAND_2025) {
        targets = hand == OmniHandVision.Hand.LEFT ? O10_LEFT : O10_RIGHT;
      }
      angles = targets[step - 1].clone();
      dirty = true;
    }
  }

  void observe(double[] liveAngles) {
    if (step == 0) {
      angles = liveAngles.clone();
      dirty = true;
    }
  }

  double[] poll(long nowNs) {
    if (!dirty || (refreshed && nowNs - lastRefreshNs < REFRESH_INTERVAL_NS)) {
      return null;
    }
    lastRefreshNs = nowNs;
    refreshed = true;
    dirty = false;
    return angles.clone();
  }

  long refreshDelayMs(long nowNs) {
    if (refreshed) {
      long remainingNs = REFRESH_INTERVAL_NS - (nowNs - lastRefreshNs);
      if (remainingNs > 0) {
        // Handler uses whole milliseconds; an early wake must not skip an entire refresh.
        return (remainingNs + 999_999L) / 1_000_000L;
      }
    }
    return REFRESH_INTERVAL_MS;
  }
}
