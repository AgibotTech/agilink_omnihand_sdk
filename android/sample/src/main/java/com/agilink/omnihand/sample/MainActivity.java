package com.agilink.omnihand.sample;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import com.agilink.omnihand.OmniHand;
import com.agilink.omnihand.vision.OmniHandVision;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Explicit motion commands and page-scoped polling on one device worker. */
public final class MainActivity extends Activity implements VisionPanel.Listener {
  private static final String USB_PERMISSION = "com.agilink.omnihand.sample.USB_PERMISSION";
  private static final String PERMISSION_REQUEST_ID = "permission_request_id";
  private static final int TAB_SETTINGS = 0;
  private static final int TAB_CONTROL = 1;
  private static final int TAB_TACTILE = 3;
  private static final int TAB_VISION = 4;
  private static final int TAB_LOG = 5;
  private static final int CAMERA_PERMISSION_REQUEST = 100;
  private static final int POLL_INTERVAL_MS = 300;
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final AtomicInteger connectionGeneration = new AtomicInteger();
  private final List<Button> gestureButtons = new ArrayList<>();
  // These three fields belong exclusively to worker.
  private OmniHand hand;
  private OmniHand.Product connectedProduct;
  private OmniHand.ScannedDevice activeDevice;
  // UI state belongs exclusively to the main thread.
  private OmniHand.ScannedDevice[] devices = new OmniHand.ScannedDevice[0];
  private OmniHand.ScannedDevice selected;
  private UsbDevice sessionDevice;
  private ConnectionRequest permissionRequest;
  private PendingIntent permissionIntent;
  private int permissionSequence;
  private int scanGeneration;
  private int pendingTasks;
  private boolean connected;
  private OmniHand.Hand appliedHand;
  private Spinner products;
  private Spinner hands;
  private Spinner serialModes;
  private LinearLayout serialModeField;
  private Spinner deviceSelector;
  private TextView gestureHint;
  private LinearLayout deviceInfo;
  private TextView logView;
  private final SystemLog systemLog = new SystemLog();
  private volatile boolean communicationLogging;
  private GridLayout gestureGrid;
  private ImageButton scanButton;
  private Button connectButton;
  private Context uiContext;
  private SharedPreferences preferences;
  private String language;
  private boolean dark;
  private boolean rebuilding;
  private int currentTab;
  private OmniHand.VendorInfo vendorDetails;
  private Integer connectedDeviceId;
  private Integer connectedPrivateDeviceId;
  private final Handler mainHandler = new Handler(Looper.getMainLooper());
  private final Runnable logRefresh = this::renderLog;
  private final AtomicBoolean logUpdatePending = new AtomicBoolean();
  private final AtomicInteger tactileGeneration = new AtomicInteger();
  private final Runnable devicePoll = this::pollDevice;
  private boolean screenActive;
  private boolean tactileInFlight;
  private boolean tactileFailed;
  // Metadata belongs to worker, as does the hand handle.
  private boolean tactileInitialized;
  private TactileFrame tactileFrame;
  private TactileView tactileView;
  private Spinner tactileAxis;
  private PositionControlPanel positionControls;
  private VisionPanel visionPanel;
  private final AtomicBoolean visionCommandPending = new AtomicBoolean();
  private final AtomicInteger visionControlGeneration = new AtomicInteger();
  private long lastVisionCommandNs;

  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    preferences = getSharedPreferences("appearance", MODE_PRIVATE);
    positionControls =
        new PositionControlPanel(
            worker,
            generation -> {
              requireConnection(generation);
              return hand;
            },
            getSharedPreferences("saved_actions", MODE_PRIVATE),
            this::logWarning);
    language =
        preferences.getString(
            "language", Locale.getDefault().getLanguage().equals("zh") ? "zh" : "en");
    dark =
        preferences.getBoolean(
            "dark",
            (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES);
    communicationLogging = preferences.getBoolean("communication_logging", false);
    visionPanel = new VisionPanel(this, this, this::logWarning);
    buildInterface();
    OmniHand.setLogListener(message -> appendLog("SDK", message));

    IntentFilter filter = new IntentFilter(USB_PERMISSION);
    filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
    filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
    if (Build.VERSION.SDK_INT >= 33) {
      registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
    } else {
      registerReceiver(receiver, filter);
    }
  }

  @SuppressWarnings("deprecation") // System bar flags retain compatibility with Android 8.
  private void buildInterface() {
    int productIndex = products == null ? 0 : products.getSelectedItemPosition();
    int handIndex = hands == null ? OmniHand.Hand.RIGHT.ordinal() : hands.getSelectedItemPosition();
    int modeIndex = serialModes == null ? 0 : serialModes.getSelectedItemPosition();
    int axisIndex = tactileAxis == null ? 0 : tactileAxis.getSelectedItemPosition();
    String previous = selected == null ? "" : selected.id;
    rebuilding = true;
    Configuration configuration = new Configuration(getResources().getConfiguration());
    configuration.setLocale(Locale.forLanguageTag(language));
    configuration.uiMode =
        (configuration.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
            | (dark ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
    ContextThemeWrapper themed =
        new ContextThemeWrapper(this, dark ? R.style.AppTheme_Dark : R.style.AppTheme);
    themed.applyOverrideConfiguration(configuration);
    uiContext = themed;
    ViewGroup content = getWindow().getDecorView().findViewById(android.R.id.content);
    setContentView(LayoutInflater.from(uiContext).inflate(R.layout.activity_main, content, false));
    getWindow().setStatusBarColor(uiContext.getColor(R.color.background));
    getWindow().setNavigationBarColor(uiContext.getColor(R.color.surface));
    getWindow()
        .getDecorView()
        .setSystemUiVisibility(
            dark
                ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    products = findViewById(R.id.products);
    hands = findViewById(R.id.hands);
    serialModes = findViewById(R.id.serial_modes);
    serialModeField = findViewById(R.id.serial_mode_field);
    deviceSelector = findViewById(R.id.device_selector);
    deviceInfo = findViewById(R.id.device_info);
    gestureHint = findViewById(R.id.gesture_hint);
    gestureGrid = findViewById(R.id.gesture_grid);
    scanButton = findViewById(R.id.scan);
    connectButton = findViewById(R.id.connect);
    positionControls.attach(uiContext, findViewById(R.id.control_page));
    visionPanel.attach(uiContext, findViewById(R.id.vision_page));
    logView = findViewById(R.id.system_log);
    Button communicationButton = findViewById(R.id.communication_log);
    communicationButton.setSelected(communicationLogging);
    communicationButton.setOnClickListener(
        view -> {
          communicationLogging = !communicationLogging;
          view.setSelected(communicationLogging);
          preferences.edit().putBoolean("communication_logging", communicationLogging).apply();
          submit(
              () -> {
                if (hand != null) {
                  hand.showDataDetails(communicationLogging);
                }
              });
        });
    findViewById(R.id.clear_log)
        .setOnClickListener(
            view -> {
              systemLog.clear();
              renderLog();
            });
    findViewById(R.id.copy_log)
        .setOnClickListener(
            view -> {
              ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
              clipboard.setPrimaryClip(
                  ClipData.newPlainText(text(R.string.system_log), systemLog.text()));
              Toast.makeText(uiContext, R.string.log_copied, Toast.LENGTH_SHORT).show();
            });
    tactileAxis = findViewById(R.id.tactile_axis);
    choices(tactileAxis, new String[] {"Z", "X", "Y", "|XYZ|"}, axisIndex);
    tactileView = new TactileView(uiContext);
    ((FrameLayout) findViewById(R.id.tactile_container)).addView(tactileView);
    tactileView.setFrame(tactileFrame);
    tactileView.setAxis(new int[] {2, 0, 1, 3}[axisIndex]);
    watchSelection(
        tactileAxis,
        () -> tactileView.setAxis(new int[] {2, 0, 1, 3}[tactileAxis.getSelectedItemPosition()]));
    choices(
        products,
        Arrays.stream(ProductOption.values()).map(option -> option.label).toArray(String[]::new),
        productIndex);
    choices(hands, new String[] {text(R.string.left_hand), text(R.string.right_hand)}, handIndex);
    choices(serialModes, new String[] {"RS485", "USB"}, modeIndex);
    scanButton.setOnClickListener(view -> scan());
    connectButton.setOnClickListener(
        view -> {
          if (connected) {
            disconnect();
          } else {
            connect();
          }
        });
    watchSelection(deviceSelector, this::selectDevice);
    watchSelection(products, this::rebuildGestures);
    watchSelection(hands, this::changeHand);
    findViewById(R.id.nav_settings).setOnClickListener(view -> selectTab(TAB_SETTINGS));
    findViewById(R.id.nav_control).setOnClickListener(view -> selectTab(TAB_CONTROL));
    findViewById(R.id.nav_gestures).setOnClickListener(view -> selectTab(2));
    findViewById(R.id.nav_tactile).setOnClickListener(view -> selectTab(TAB_TACTILE));
    findViewById(R.id.nav_vision).setOnClickListener(view -> selectTab(TAB_VISION));
    findViewById(R.id.nav_log).setOnClickListener(view -> selectTab(TAB_LOG));
    findViewById(R.id.language_zh).setSelected(language.equals("zh"));
    findViewById(R.id.language_en).setSelected(language.equals("en"));
    findViewById(R.id.theme_light).setSelected(!dark);
    findViewById(R.id.theme_dark).setSelected(dark);
    findViewById(R.id.language_zh).setOnClickListener(view -> changeAppearance("zh", dark));
    findViewById(R.id.language_en).setOnClickListener(view -> changeAppearance("en", dark));
    findViewById(R.id.theme_light).setOnClickListener(view -> changeAppearance(language, false));
    findViewById(R.id.theme_dark).setOnClickListener(view -> changeAppearance(language, true));
    publishDevices(devices, previous);
    rebuildGestures();
    renderDeviceInformation();
    renderLog();
    selectTab(currentTab);
    rebuilding = false;
  }

  private void selectTab(int tab) {
    currentTab = tab;
    if (tab == TAB_LOG) {
      renderLog();
    }
    int[] pages = {
      R.id.settings_page,
      R.id.control_page,
      R.id.gesture_page,
      R.id.tactile_page,
      R.id.vision_page,
      R.id.log_page
    };
    int[] navigation = {
      R.id.nav_settings,
      R.id.nav_control,
      R.id.nav_gestures,
      R.id.nav_tactile,
      R.id.nav_vision,
      R.id.nav_log
    };
    for (int index = 0; index < pages.length; ++index) {
      findViewById(pages[index]).setVisibility(index == tab ? View.VISIBLE : View.GONE);
      View item = findViewById(navigation[index]);
      item.setSelected(index == tab);
      item.setAccessibilityDelegate(
          new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(
                View host, android.view.accessibility.AccessibilityNodeInfo info) {
              super.onInitializeAccessibilityNodeInfo(host, info);
              info.setClassName("android.widget.Button");
              info.setSelected(host.isSelected());
            }
          });
    }
    positionControls.setActive(screenActive && tab == TAB_CONTROL);
    visionPanel.setActive(screenActive && tab == TAB_VISION);
    restartPolling();
  }

  private void changeAppearance(String nextLanguage, boolean nextDark) {
    if (language.equals(nextLanguage) && dark == nextDark) {
      return;
    }
    language = nextLanguage;
    dark = nextDark;
    preferences.edit().putString("language", language).putBoolean("dark", dark).apply();
    // Rebind views only. The worker, native handle and USB session remain alive.
    buildInterface();
  }

  private void choices(Spinner spinner, String[] values, int selection) {
    ArrayAdapter<String> adapter =
        new ArrayAdapter<String>(uiContext, R.layout.spinner_item, values) {
          @Override
          public View getView(int position, View convertView, ViewGroup parent) {
            View row = super.getView(position, convertView, parent);
            row.setEnabled(spinner.isEnabled());
            return row;
          }
        };
    adapter.setDropDownViewResource(R.layout.spinner_item);
    spinner.setAdapter(adapter);
    spinner.setSelection(selection);
  }

  private String text(int resource, Object... arguments) {
    return uiContext.getString(resource, arguments);
  }

  private void scan() {
    String previous = selected == null ? "" : selected.id;
    int generation = ++scanGeneration;
    publishDevices(new OmniHand.ScannedDevice[0], "");
    submit(
        () -> {
          if (hand != null) {
            throw new IllegalStateException("Disconnect before refreshing devices");
          }
          OmniHand.ScannedDevice[] found = OmniHand.scanDevices(getApplicationContext());
          ui(
              () -> {
                if (generation != scanGeneration) {
                  return;
                }
                publishDevices(found, previous);
              });
        });
  }

  private void publishDevices(OmniHand.ScannedDevice[] found, String previous) {
    devices = found;
    int choice = 0;
    String[] labels = new String[Math.max(1, found.length)];
    if (found.length == 0) {
      labels[0] = text(R.string.no_devices);
    }
    for (int index = 0; index < found.length; ++index) {
      OmniHand.ScannedDevice device = found[index];
      labels[index] = device.displayName;
      if (device.id.equals(previous)) {
        choice = index;
      }
    }
    selected = found.length == 0 ? null : found[choice];
    ArrayAdapter<String> adapter =
        new ArrayAdapter<String>(uiContext, R.layout.device_spinner_item, labels) {
          @Override
          public View getView(int position, View convertView, ViewGroup parent) {
            View row = super.getView(position, convertView, parent);
            row.setEnabled(deviceSelector.isEnabled());
            return row;
          }
        };
    adapter.setDropDownViewResource(R.layout.device_dropdown_item);
    deviceSelector.setAdapter(adapter);
    deviceSelector.setSelection(choice);
    deviceSelector.setContentDescription(
        selected == null ? text(R.string.devices) : selected.displayName);
    updateControls();
  }

  private void selectDevice() {
    int index = deviceSelector.getSelectedItemPosition();
    selected = index >= 0 && index < devices.length ? devices[index] : null;
    deviceSelector.setContentDescription(
        selected == null ? text(R.string.devices) : selected.displayName);
    updateControls();
  }

  private void connect() {
    if (selected == null || !selected.isAttached(this)) {
      show(R.string.device_changed);
      return;
    }
    OmniHand.SerialMode mode =
        product() == OmniHand.Product.OMNIHAND_2025 && serialModes.getSelectedItemPosition() == 1
            ? OmniHand.SerialMode.USB
            : OmniHand.SerialMode.RS485;
    ConnectionRequest request =
        new ConnectionRequest(
            selected,
            product(),
            productOption().model,
            OmniHand.Hand.values()[hands.getSelectedItemPosition()],
            mode,
            connectionGeneration.incrementAndGet());
    sessionDevice = selected.usbDevice;
    if (usb().hasPermission(sessionDevice)) {
      startConnection(request);
    } else {
      requestPermission(request);
    }
  }

  private void requestPermission(ConnectionRequest request) {
    permissionRequest = request;
    Intent intent = new Intent(USB_PERMISSION).setPackage(getPackageName());
    intent.putExtra(PERMISSION_REQUEST_ID, ++permissionSequence);
    permissionIntent =
        PendingIntent.getBroadcast(
            this,
            permissionSequence,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    try {
      usb().requestPermission(request.device.usbDevice, permissionIntent);
      show(R.string.usb_permission);
    } catch (RuntimeException error) {
      cancelPermission();
      show(R.string.operation_failed, error.getMessage());
    }
    updateControls();
  }

  private void finishPermission(Intent intent) {
    if (permissionRequest == null
        || intent.getIntExtra(PERMISSION_REQUEST_ID, -1) != permissionSequence) {
      return;
    }
    ConnectionRequest request = permissionRequest;
    cancelPermission();
    if (request.device.isAttached(this) && usb().hasPermission(request.device.usbDevice)) {
      startConnection(request);
    } else {
      sessionDevice = null;
      show(R.string.permission_denied);
      updateControls();
    }
  }

  private void startConnection(ConnectionRequest request) {
    submit(
        () -> {
          if (request.generation != connectionGeneration.get()) {
            return;
          }
          OmniHand candidate = request.open(getApplicationContext());
          try {
            if (request.generation != connectionGeneration.get()
                || !request.device.isAttached(this)) {
              return;
            }
            candidate.setRequestInterval(5);
            candidate.setFrameRecvTimeout(250);
            candidate.setFrameSendTimeout(
                request.device.transport == OmniHand.Transport.HCAN ? 100 : 20);
            candidate.showDataDetails(communicationLogging);
            int[] ids = readDeviceIds(candidate, request.product);
            OmniHand.VendorInfo information = readDeviceInformation(candidate);
            // Firmware discovery can update the SDK's side; retain the user's selection.
            candidate.setHandType(request.hand);
            if (request.generation != connectionGeneration.get()
                || !request.device.isAttached(this)) {
              return;
            }
            hand = candidate;
            activeDevice = request.device;
            connectedProduct = request.product;
            ui(
                () -> {
                  if (request.generation == connectionGeneration.get()) {
                    appliedHand = request.hand;
                    connected = true;
                    vendorDetails = information;
                    connectedDeviceId = ids[0] > 0 ? ids[0] : null;
                    connectedPrivateDeviceId = ids[1] > 0 ? ids[1] : null;
                    renderDeviceInformation();
                    updateControls();
                    restartPolling();
                  }
                });
          } finally {
            if (hand != candidate) {
              candidate.close();
            }
          }
        });
  }

  private OmniHand.VendorInfo readDeviceInformation(OmniHand device) {
    try {
      return device.getVendorInfo();
    } catch (RuntimeException error) {
      logWarning("Device information unavailable", error);
      return null;
    }
  }

  private int[] readDeviceIds(OmniHand device, OmniHand.Product product) {
    int[] ids = new int[2];
    // Match Toolbox: H3UM discovers its ID during creation; O12 and OP1 have no broadcast query.
    if (product != OmniHand.Product.OMNIHAND_3_ULTRA_M
        && product != OmniHand.Product.OMNIHAND_PRO_2025
        && product != OmniHand.Product.OMNIPICKER_2025) {
      try {
        device.discoverHandDeviceId();
        if (product == OmniHand.Product.OMNIHAND_2025
            || product == OmniHand.Product.OMNIHAND_3_LITE) {
          int privateId = device.getPrivateHandDeviceId();
          if (privateId > 0 && privateId < 0x7ff) {
            ids[1] = privateId;
          }
        }
      } catch (RuntimeException error) {
        logWarning("Device ID discovery unavailable", error);
      }
    }
    try {
      int id = device.getDeviceInfo().deviceId;
      ids[0] = id > 0 ? id : 0;
    } catch (RuntimeException error) {
      logWarning("Device ID unavailable", error);
    }
    return ids;
  }

  private void renderDeviceInformation() {
    findViewById(R.id.info_section).setVisibility(connected ? View.VISIBLE : View.GONE);
    OmniHand.VendorInfo info = vendorDetails;
    String id =
        connectedDeviceId == null ? text(R.string.unavailable) : String.valueOf(connectedDeviceId);
    if (connectedPrivateDeviceId != null) {
      id += " (" + connectedPrivateDeviceId + ")";
    }
    String[] values = {
      available(info == null ? null : info.model),
      version(info == null ? null : info.softwareVersion),
      version(info == null ? null : info.hardwareVersion),
      info != null && info.voltageMv > 0 ? info.voltageMv + " mV" : text(R.string.unavailable),
      info != null && info.activeDof > 0
          ? String.valueOf(info.activeDof)
          : text(R.string.unavailable),
      id,
      available(info == null ? null : info.serialNumber)
    };
    String[] labels = uiContext.getResources().getStringArray(R.array.device_info_labels);
    deviceInfo.removeAllViews();
    for (int index = 0; index < values.length; ++index) {
      LinearLayout row = new LinearLayout(uiContext);
      row.setGravity(Gravity.TOP);
      row.setPadding(0, dp(5), 0, dp(5));
      TextView label = new TextView(uiContext);
      label.setText(labels[index]);
      label.setTextSize(12);
      label.setTextColor(uiContext.getColor(R.color.secondary));
      row.addView(
          label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.36f));
      TextView value = new TextView(uiContext);
      value.setText(values[index]);
      value.setTextSize(12);
      value.setGravity(Gravity.END);
      value.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
      value.setTextColor(
          uiContext.getColor(
              values[index].equals(text(R.string.unavailable)) ? R.color.secondary : R.color.ink));
      value.setTextIsSelectable(true);
      row.addView(
          value, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.64f));
      deviceInfo.addView(row);
    }
  }

  private String available(String value) {
    return value == null || value.isEmpty() ? text(R.string.unavailable) : value;
  }

  private String version(String value) {
    return "0.0.0".equals(value) ? text(R.string.unavailable) : available(value);
  }

  private void changeHand() {
    renderTactileFrame();
    OmniHand.Hand next = OmniHand.Hand.values()[hands.getSelectedItemPosition()];
    if (rebuilding || pendingTasks > 0 || !connected || next == appliedHand) {
      updateControls();
      return;
    }
    int generation = connectionGeneration.get();
    submit(
        () -> {
          try {
            requireConnection(generation);
            hand.setHandType(next);
            ui(
                () -> {
                  if (generation == connectionGeneration.get()) {
                    appliedHand = next;
                  }
                });
          } catch (RuntimeException error) {
            ui(
                () -> {
                  if (generation == connectionGeneration.get() && appliedHand != null) {
                    hands.setSelection(appliedHand.ordinal());
                  }
                });
            throw error;
          }
        });
  }

  private void disconnect() {
    disconnect(R.string.disconnected);
  }

  private void disconnect(int message) {
    connectionGeneration.incrementAndGet();
    cancelPermission();
    connected = false;
    appliedHand = null;
    sessionDevice = null;
    vendorDetails = null;
    connectedDeviceId = null;
    connectedPrivateDeviceId = null;
    tactileFrame = null;
    tactileFailed = false;
    renderTactileFrame();
    stopPolling();
    renderDeviceInformation();
    submit(
        () -> {
          closeHand();
          show(message);
        });
  }

  private void closeHand() {
    OmniHand closing = hand;
    hand = null;
    activeDevice = null;
    connectedProduct = null;
    tactileInitialized = false;
    if (closing != null) {
      closing.close();
    }
  }

  private void executeGesture(GestureCatalog.Gesture gesture) {
    int generation = connectionGeneration.get();
    submit(
        () -> {
          requireConnection(generation);
          hand.setHandGesture(gesture.id);
        });
  }

  private void requireConnection(int generation) {
    if (generation != connectionGeneration.get() || hand == null) {
      throw new IllegalStateException("Connection changed; reconnect before sending");
    }
    if (!activeDevice.isAttached(this)) {
      throw new IllegalStateException("USB device removed; reconnect before sending");
    }
  }

  private void rebuildGestures() {
    gestureGrid.removeAllViews();
    gestureButtons.clear();
    List<GestureCatalog.Gesture> gestures =
        GestureCatalog.forProduct(product(), productOption().model, uiContext.getResources());
    for (GestureCatalog.Gesture gesture : gestures) {
      Button card = new Button(uiContext);
      card.setText(gesture.icon + "\n" + gesture.name);
      card.setTextSize(12);
      card.setAllCaps(false);
      card.setMinHeight(0);
      card.setMinimumHeight(0);
      card.setMinWidth(0);
      card.setMinimumWidth(0);
      card.setPadding(dp(2), dp(2), dp(2), dp(2));
      card.setBackground(uiContext.getDrawable(R.drawable.gesture_card));
      card.setBackgroundTintList(null);
      card.setStateListAnimator(null);
      card.setElevation(0);
      card.setTextColor(uiContext.getColorStateList(R.color.control_text));

      card.setOnClickListener(view -> executeGesture(gesture));
      GridLayout.LayoutParams params = new GridLayout.LayoutParams();
      params.width = 0;
      params.height = dp(64);
      params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
      params.setMargins(dp(3), dp(3), dp(3), dp(3));
      gestureGrid.addView(card, params);
      gestureButtons.add(card);
    }
    renderTactileFrame();
    updateControls();
  }

  private void configureVision() {
    OmniHandVision.Model model = null;
    if (productOption() == ProductOption.OMNIHAND_2025) {
      model = OmniHandVision.Model.OMNIHAND_2025;
    } else if (productOption() == ProductOption.OMNIHAND_3_LITE_S) {
      model = OmniHandVision.Model.OMNIHAND_3_LITE_S;
    }
    OmniHandVision.Hand side =
        hands.getSelectedItemPosition() == OmniHand.Hand.RIGHT.ordinal()
            ? OmniHandVision.Hand.RIGHT
            : OmniHandVision.Hand.LEFT;
    visionPanel.configure(model, side, connected);
  }

  @Override
  public void requestCameraPermission() {
    requestPermissions(new String[] {Manifest.permission.CAMERA}, CAMERA_PERMISSION_REQUEST);
  }

  @Override
  public void onRequestPermissionsResult(
      int requestCode, String[] permissions, int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    if (requestCode == CAMERA_PERMISSION_REQUEST) {
      visionPanel.cameraPermissionResult(
          grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED);
    }
  }

  @Override
  public void onVisionAngles(double[] angles, long receivedNs) {
    long now = System.nanoTime();
    if (!connected
        || pendingTasks > 0
        || now - lastVisionCommandNs < 33_000_000L
        || now - receivedNs > 250_000_000L
        || !visionCommandPending.compareAndSet(false, true)) {
      return;
    }
    lastVisionCommandNs = now;
    int generation = connectionGeneration.get();
    worker.execute(
        new VisionCommand(angles, receivedNs, generation, visionControlGeneration.get()));
  }

  @Override
  public void onVisionControlStopped() {
    visionControlGeneration.incrementAndGet();
  }

  private final class VisionCommand implements Runnable {
    private final double[] angles;
    private final long receivedNs;
    private final int generation;
    private final int controlGeneration;

    VisionCommand(double[] angles, long receivedNs, int generation, int controlGeneration) {
      this.angles = angles.clone();
      this.receivedNs = receivedNs;
      this.generation = generation;
      this.controlGeneration = controlGeneration;
    }

    @Override
    public void run() {
      try {
        if (generation != connectionGeneration.get()
            || controlGeneration != visionControlGeneration.get()
            || System.nanoTime() - receivedNs > 250_000_000L) {
          return;
        }
        requireConnection(generation);
        double[] reply = hand.setAllActiveJointAngles(angles);
        if (reply.length != angles.length) {
          throw new IllegalStateException("Vision control returned no joint feedback");
        }
      } catch (RuntimeException error) {
        logWarning("Vision control failed", error);
      } finally {
        visionCommandPending.set(false);
      }
    }
  }

  private void renderTactileFrame() {
    tactileView.setProduct(product(), OmniHand.Hand.values()[hands.getSelectedItemPosition()]);
    tactileView.setFrame(tactileFrame != null ? tactileFrame : TactileFrame.defaults(product()));
  }

  private void updateControls() {
    configureVision();
    boolean idle = pendingTasks == 0 && permissionRequest == null;
    boolean editable = idle && !connected;
    setSpinnerEnabled(products, editable);
    setSpinnerEnabled(hands, idle);
    setSpinnerEnabled(serialModes, editable);
    serialModeField.setVisibility(
        selected != null
                && selected.transport == OmniHand.Transport.SERIAL
                && product() == OmniHand.Product.OMNIHAND_2025
            ? View.VISIBLE
            : View.INVISIBLE);
    setSpinnerEnabled(deviceSelector, editable && devices.length > 0);
    scanButton.setEnabled(editable);
    connectButton.setEnabled(idle && (connected || selected != null));
    connectButton.setText(text(connected ? R.string.disconnect : R.string.connect));
    connectButton.setTextColor(
        uiContext.getColorStateList(connected ? R.color.disconnect_text : R.color.button_text));
    connectButton.setBackground(
        new RippleDrawable(
            uiContext.getColorStateList(R.color.ripple),
            rounded(
                !connectButton.isEnabled()
                    ? R.color.disabled_surface
                    : connected ? R.color.disconnect_fill : R.color.button_fill),
            null));
    TextView state = findViewById(R.id.connection_state);
    state.setText(text(connected ? R.string.connected : R.string.disconnected));
    state.setTextColor(
        uiContext.getColor(connected ? R.color.connected_status_text : R.color.secondary));
    state.setBackground(rounded(connected ? R.color.connected_status_fill : R.color.surface));
    gestureHint.setText(text(R.string.no_gestures));
    gestureHint.setVisibility(gestureButtons.isEmpty() ? View.VISIBLE : View.GONE);
    for (Button card : gestureButtons) {
      card.setEnabled(idle && connected);
    }
    positionControls.setSession(
        connectionGeneration.get(),
        productOption().name() + "/" + hands.getSelectedItemPosition(),
        connected,
        idle,
        product() == OmniHand.Product.OMNIPICKER_2025,
        isO10Usb());
    updateTactileAxis();
  }

  private static void setSpinnerEnabled(Spinner spinner, boolean enabled) {
    spinner.setEnabled(enabled);
    View selectedView = spinner.getSelectedView();
    if (selectedView != null) {
      selectedView.setEnabled(enabled);
    }
  }

  private GradientDrawable rounded(int color) {
    GradientDrawable background = new GradientDrawable();
    background.setColor(uiContext.getColor(color));
    background.setCornerRadius(dp(9));
    return background;
  }

  private boolean supportsTactile() {
    return product() != OmniHand.Product.OMNIPICKER_2025
        && product() != OmniHand.Product.OMNIHAND_PRO_2025;
  }

  private boolean isO10Usb() {
    return product() == OmniHand.Product.OMNIHAND_2025
        && selected != null
        && selected.transport == OmniHand.Transport.SERIAL
        && serialModes.getSelectedItemPosition() == 1;
  }

  private void stopPolling() {
    tactileGeneration.incrementAndGet();
    mainHandler.removeCallbacks(devicePoll);
  }

  private void restartPolling() {
    stopPolling();
    updateTactileAxis();
    if (currentTab == TAB_TACTILE && connected && !supportsTactile()) {
      show(R.string.tactile_unsupported);
    }
    if (screenActive && connected) {
      mainHandler.post(devicePoll);
    }
  }

  private void updateTactileAxis() {
    boolean vectors = false;
    if (tactileFrame != null) {
      for (TactileFrame.Sensor sensor : tactileFrame.sensors) {
        vectors |= sensor.components == 3;
      }
    }
    tactileAxis.setEnabled(vectors);
    tactileAxis.setVisibility(vectors ? View.VISIBLE : View.GONE);
  }

  private void pollDevice() {
    if (!screenActive || !connected) {
      return;
    }
    if (currentTab != TAB_CONTROL && (currentTab != TAB_TACTILE || !supportsTactile())) {
      return;
    }
    mainHandler.postDelayed(devicePoll, POLL_INTERVAL_MS);
    if (pendingTasks > 0 || tactileInFlight) {
      return;
    }
    if (currentTab == TAB_CONTROL) {
      positionControls.pollPositions();
      return;
    }
    pollTactile();
  }

  private void pollTactile() {
    int token = tactileGeneration.get();
    int connection = connectionGeneration.get();
    boolean wasFailed = tactileFailed;
    tactileInFlight = true;
    updateTactileAxis();
    // Skip busy timer ticks; never queue another read behind an active request.
    worker.execute(
        () -> {
          TactileFrame next = null;
          Exception failure = null;
          try {
            if (token != tactileGeneration.get()) {
              return;
            }
            requireConnection(connection);
            if (!tactileInitialized) {
              boolean initialized = hand.initTactilePointsMap();
              if (!initialized && hand.getNumOfTactilePoints(OmniHand.Finger.ALL) == 0) {
                throw new IllegalStateException("Tactile metadata unavailable");
              }
              if (!initialized) {
                appendLog("WARN", "Using the SDK's existing tactile point map for raw reads");
              }
              tactileInitialized = true;
            }
            next = TactileFrame.read(hand, () -> token == tactileGeneration.get());
          } catch (Exception error) {
            failure = error;
            if (token == tactileGeneration.get() && !wasFailed) {
              logWarning("Tactile query failed", error);
            }
          } finally {
            TactileFrame completed = next;
            boolean failed = failure != null;
            ui(
                () -> {
                  tactileInFlight = false;
                  if (token != tactileGeneration.get()
                      || connection != connectionGeneration.get()) {
                    updateTactileAxis();
                    return;
                  }
                  tactileFailed = failed;
                  if (completed != null) {
                    tactileFrame = completed;
                  } else if (failed && tactileFrame != null) {
                    tactileFrame = tactileFrame.withoutReadings();
                  }
                  renderTactileFrame();
                  updateTactileAxis();
                });
          }
        });
  }

  @Override
  protected void onStart() {
    super.onStart();
    screenActive = true;
    positionControls.setActive(currentTab == TAB_CONTROL);
    visionPanel.setActive(currentTab == TAB_VISION);
    restartPolling();
  }

  @Override
  protected void onStop() {
    screenActive = false;
    visionPanel.setActive(false);
    positionControls.setActive(false);
    stopPolling();
    super.onStop();
  }

  private void usbChanged(UsbDevice device, boolean detached) {
    ++scanGeneration;
    String previous = selected == null ? "" : selected.id;
    List<OmniHand.ScannedDevice> remaining = new ArrayList<>();
    for (OmniHand.ScannedDevice entry : devices) {
      if (entry.isAttached(this)) {
        remaining.add(entry);
      }
    }
    publishDevices(remaining.toArray(new OmniHand.ScannedDevice[0]), previous);
    if (detached && sameDevice(sessionDevice, device)) {
      disconnect(R.string.device_removed);
    } else if (!connected) {
      show(R.string.device_changed);
    }
  }

  private final BroadcastReceiver receiver =
      new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
          if (USB_PERMISSION.equals(intent.getAction())) {
            finishPermission(intent);
            return;
          }
          UsbDevice device = usbDevice(intent);
          usbChanged(device, UsbManager.ACTION_USB_DEVICE_DETACHED.equals(intent.getAction()));
        }
      };

  @SuppressWarnings("deprecation")
  private static UsbDevice usbDevice(Intent intent) {
    if (Build.VERSION.SDK_INT >= 33) {
      return intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice.class);
    }
    return intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
  }

  private void cancelPermission() {
    permissionRequest = null;
    if (permissionIntent != null) {
      permissionIntent.cancel();
      permissionIntent = null;
    }
  }

  private void submit(Runnable operation) {
    ++pendingTasks;
    updateControls();
    worker.execute(
        () -> {
          try {
            operation.run();
          } catch (Exception error) {
            logWarning("Device operation failed", error);
          } finally {
            ui(
                () -> {
                  --pendingTasks;
                  updateControls();
                });
          }
        });
  }

  private void show(int resource, Object... arguments) {
    if (resource == R.string.connected || resource == R.string.disconnected) {
      return;
    }
    ui(
        () -> {
          appendLog("APP", text(resource, arguments));
        });
  }

  private void logWarning(String message, Throwable error) {
    Log.w("OmniHandSample", message, error);
    appendLog("WARN", message + "\n" + Log.getStackTraceString(error));
  }

  private void appendLog(String source, String message) {
    systemLog.append(source, message);
    if (logUpdatePending.compareAndSet(false, true)) {
      mainHandler.postDelayed(logRefresh, 100);
    }
  }

  private void renderLog() {
    logUpdatePending.set(false);
    if (!isDestroyed() && logView != null && currentTab == TAB_LOG) {
      logView.setText(systemLog.isEmpty() ? text(R.string.log_empty) : systemLog.text());
    }
  }

  private void ui(Runnable update) {
    runOnUiThread(
        () -> {
          if (!isDestroyed()) {
            update.run();
          }
        });
  }

  private UsbManager usb() {
    return (UsbManager) getSystemService(USB_SERVICE);
  }

  private OmniHand.Product product() {
    return productOption().product;
  }

  private ProductOption productOption() {
    return ProductOption.values()[products.getSelectedItemPosition()];
  }

  private static boolean sameDevice(UsbDevice first, UsbDevice second) {
    return first != null
        && second != null
        && first.getDeviceName().equals(second.getDeviceName())
        && first.getVendorId() == second.getVendorId()
        && first.getProductId() == second.getProductId();
  }

  private void watchSelection(Spinner spinner, Runnable action) {
    spinner.setOnItemSelectedListener(
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
            if (!rebuilding
                && (parent == products
                    || parent == deviceSelector
                    || parent == hands
                    || parent == tactileAxis)) {
              action.run();
            }
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {}
        });
  }

  private int dp(int value) {
    return Math.round(value * getResources().getDisplayMetrics().density);
  }

  @Override
  public void onDestroy() {
    OmniHand.setLogListener(null);
    positionControls.close();
    visionPanel.close();
    mainHandler.removeCallbacks(logRefresh);
    stopPolling();
    unregisterReceiver(receiver);
    connectionGeneration.incrementAndGet();
    cancelPermission();
    worker.execute(
        () -> {
          try {
            closeHand();
          } catch (Exception error) {
            logWarning("Closing device failed", error);
          }
        });
    worker.shutdown();
    super.onDestroy();
  }

  private enum ProductOption {
    OMNIHAND_2025("OmniHand 2025", OmniHand.Product.OMNIHAND_2025),
    OMNIHAND_PRO_2025("OmniHand Pro 2025", OmniHand.Product.OMNIHAND_PRO_2025),
    OMNIHAND_3_LITE_S(
        "OmniHand 3 Lite S", OmniHand.Product.OMNIHAND_3_LITE, OmniHand.H3LModel.H3L_S),
    OMNIHAND_3_LITE_M(
        "OmniHand 3 Lite M", OmniHand.Product.OMNIHAND_3_LITE, OmniHand.H3LModel.H3L_M),
    OMNIHAND_3_ULTRA_M("OmniHand 3 Ultra M", OmniHand.Product.OMNIHAND_3_ULTRA_M),
    OMNIPICKER_3("OmniPicker 3", OmniHand.Product.OMNIPICKER_3),
    OMNIPICKER_2025("OmniPicker 2025", OmniHand.Product.OMNIPICKER_2025);

    final String label;
    final OmniHand.Product product;
    final OmniHand.H3LModel model;

    ProductOption(String label, OmniHand.Product product) {
      this(label, product, OmniHand.H3LModel.H3L_S);
    }

    ProductOption(String label, OmniHand.Product product, OmniHand.H3LModel model) {
      this.label = label;
      this.product = product;
      this.model = model;
    }
  }

  private static final class ConnectionRequest {
    final OmniHand.ScannedDevice device;
    final OmniHand.Product product;
    final OmniHand.H3LModel model;
    final OmniHand.Hand hand;
    final OmniHand.SerialMode mode;
    final int generation;

    ConnectionRequest(
        OmniHand.ScannedDevice device,
        OmniHand.Product product,
        OmniHand.H3LModel model,
        OmniHand.Hand hand,
        OmniHand.SerialMode mode,
        int generation) {
      this.device = device;
      this.product = product;
      this.model = model;
      this.hand = hand;
      this.mode = mode;
      this.generation = generation;
    }

    OmniHand open(Context context) {
      if (product == OmniHand.Product.OMNIHAND_3_LITE) {
        return OmniHand.open(context, model, hand, 0, device);
      }
      return OmniHand.open(context, product, hand, 0, device, mode);
    }
  }
}
