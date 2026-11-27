package com.agilink.omnihand.sample;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import com.agilink.omnihand.OmniHand;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Scan, USB authorization, connect and read. No automatic motion or polling. */
public final class MainActivity extends Activity {
  private static final String USB_PERMISSION = "com.agilink.omnihand.sample.USB_PERMISSION";
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private OmniHand hand; // Owned exclusively by worker.
  private OmniHand.HcanAdapter[] adapters = new OmniHand.HcanAdapter[0];
  private Spinner products;
  private Spinner h3lModels;
  private Spinner devices;
  private EditText channel;
  private EditText deviceId;
  private TextView status;

  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    LinearLayout layout = new LinearLayout(this);
    layout.setOrientation(LinearLayout.VERTICAL);
    layout.setPadding(24, 32, 24, 16);
    products = new Spinner(this);
    products.setAdapter(
        new ArrayAdapter<>(
            this, android.R.layout.simple_spinner_dropdown_item, OmniHand.Product.values()));
    layout.addView(products);
    h3lModels = new Spinner(this);
    h3lModels.setAdapter(
        new ArrayAdapter<>(
            this, android.R.layout.simple_spinner_dropdown_item, OmniHand.H3LModel.values()));
    h3lModels.setVisibility(View.GONE);
    layout.addView(h3lModels);
    products.setOnItemSelectedListener(
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
            boolean isLite = products.getSelectedItem() == OmniHand.Product.OMNIHAND_3_LITE;
            h3lModels.setVisibility(isLite ? View.VISIBLE : View.GONE);
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {
            h3lModels.setVisibility(View.GONE);
          }
        });
    devices = new Spinner(this);
    layout.addView(devices);
    channel = numberField(layout, "Channel (0-based)", "0");
    deviceId = numberField(layout, "Hand device ID (0 = default/discovery)", "0");
    addButton(layout, "Scan HCAN", this::scan);
    addButton(layout, "Grant USB permission", this::requestPermission);
    addButton(layout, "Connect right hand", this::connect);
    addButton(
        layout,
        "Read all motor positions",
        () ->
            run(
                () -> {
                  if (hand == null) {
                    throw new IllegalStateException("Connect first");
                  }
                  show(Arrays.toString(hand.getAllJointMotorPositions()));
                }));
    addButton(layout, "Disconnect", () -> run(this::disconnect));
    status = new TextView(this);
    layout.addView(status);
    setContentView(layout);
    IntentFilter filter = new IntentFilter(USB_PERMISSION);
    filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
    if (Build.VERSION.SDK_INT >= 33) {
      registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
    } else {
      registerReceiver(receiver, filter);
    }
    scan();
  }

  private EditText numberField(LinearLayout layout, String hint, String value) {
    EditText field = new EditText(this);
    field.setHint(hint);
    field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    field.setText(value);
    layout.addView(field);
    return field;
  }

  private void addButton(LinearLayout layout, String text, Runnable action) {
    Button button = new Button(this);
    button.setText(text);
    button.setOnClickListener(view -> action.run());
    layout.addView(button);
  }

  private void scan() {
    run(
        () -> {
          if (hand != null) {
            throw new IllegalStateException("Disconnect before rescanning");
          }
          OmniHand.HcanAdapter[] found = OmniHand.scanHcan(getApplicationContext());
          runOnUiThread(
              () -> {
                if (isDestroyed()) {
                  return;
                }
                adapters = found;
                String[] labels = new String[found.length];
                for (int i = 0; i < found.length; ++i) {
                  labels[i] = "HCAN " + found[i].index + " " + found[i].usbDevice.getDeviceName();
                }
                devices.setAdapter(
                    new ArrayAdapter<>(
                        this, android.R.layout.simple_spinner_dropdown_item, labels));
                status.setText("Found " + found.length + " adapter(s)");
              });
        });
  }

  private OmniHand.HcanAdapter selectedAdapter() {
    int index = devices.getSelectedItemPosition();
    return index >= 0 && index < adapters.length ? adapters[index] : null;
  }

  private void requestPermission() {
    OmniHand.HcanAdapter adapter = selectedAdapter();
    if (adapter == null) {
      show("Scan and select an adapter first");
      return;
    }
    UsbManager usb = (UsbManager) getSystemService(USB_SERVICE);
    Intent intent = new Intent(USB_PERMISSION).setPackage(getPackageName());
    PendingIntent pending =
        PendingIntent.getBroadcast(
            this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    usb.requestPermission(adapter.usbDevice, pending);
  }

  private void connect() {
    OmniHand.HcanAdapter adapter = selectedAdapter();
    if (adapter == null) {
      show("Scan and select an adapter first");
      return;
    }
    try {
      int selectedChannel = Integer.parseInt(channel.getText().toString());
      int selectedId = Integer.parseInt(deviceId.getText().toString());
      OmniHand.Product product = (OmniHand.Product) products.getSelectedItem();
      OmniHand.H3LModel model = (OmniHand.H3LModel) h3lModels.getSelectedItem();
      run(
          () -> {
            if (hand != null) {
              throw new IllegalStateException("Already connected");
            }
            if (product == OmniHand.Product.OMNIHAND_3_LITE) {
              hand =
                  OmniHand.openHcan(
                      getApplicationContext(),
                      model,
                      OmniHand.Hand.RIGHT,
                      selectedId,
                      adapter.index,
                      selectedChannel);
            } else {
              hand =
                  OmniHand.openHcan(
                      getApplicationContext(),
                      product,
                      OmniHand.Hand.RIGHT,
                      selectedId,
                      adapter.index,
                      selectedChannel);
            }
            show("Connected; no motion command sent");
          });
    } catch (NumberFormatException error) {
      show("Enter numeric channel and device ID");
    }
  }

  private final BroadcastReceiver receiver =
      new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
          if (USB_PERMISSION.equals(intent.getAction())) {
            show(
                intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    ? "USB permission granted; connect when ready"
                    : "USB permission denied");
          } else if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(intent.getAction())) {
            // A detach invalidates permission and the open device. Close on worker.
            run(MainActivity.this::disconnect);
          }
        }
      };

  private void disconnect() {
    if (hand != null) {
      hand.close();
    }
    hand = null;
    show("Disconnected");
  }

  private void run(Runnable operation) {
    worker.execute(
        () -> {
          try {
            operation.run();
          } catch (Exception error) {
            show(error.toString());
          }
        });
  }

  private void show(String message) {
    runOnUiThread(
        () -> {
          if (!isDestroyed()) {
            status.setText(message);
          }
        });
  }

  @Override
  public void onDestroy() {
    unregisterReceiver(receiver);
    run(this::disconnect);
    worker.shutdown();
    super.onDestroy();
  }
}
