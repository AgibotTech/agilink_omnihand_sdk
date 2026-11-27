package com.agilink.omnihand.sample;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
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
  private OmniHand.Product connectedProduct;
  private OmniHand.HcanAdapter[] adapters = new OmniHand.HcanAdapter[0];
  private OmniHand.SerialAdapter[] serialAdapters = new OmniHand.SerialAdapter[0];
  private Spinner transports;
  private Spinner hands;
  private int scanGeneration;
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
    transports = new Spinner(this);
    transports.setAdapter(
        new ArrayAdapter<>(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            new String[] {"HCAN", "RS485 (USB adapter)", "USB serial (O10)"}));
    layout.addView(transports);
    hands = new Spinner(this);
    hands.setAdapter(
        new ArrayAdapter<>(
            this, android.R.layout.simple_spinner_dropdown_item, OmniHand.Hand.values()));
    hands.setSelection(1);
    layout.addView(hands);
    devices = new Spinner(this);
    layout.addView(devices);
    channel = numberField(layout, "Channel (0-based)", "0");
    deviceId = numberField(layout, "Hand device ID (0 = default/discovery)", "0");
    addButton(layout, "Scan devices", this::scan);
    addButton(layout, "Grant USB permission", this::requestPermission);
    addButton(layout, "Connect", this::connect);
    addButton(
        layout,
        "Read positions / OP1 info",
        () ->
            run(
                () -> {
                  if (hand == null) {
                    throw new IllegalStateException("Connect first");
                  }
                  if (connectedProduct == OmniHand.Product.OMNIPICKER_2025) {
                    show(hand.getOp1DeviceInfoText());
                  } else {
                    show(Arrays.toString(hand.getAllJointMotorPositions()));
                  }
                }));
    addButton(layout, "Disconnect", () -> run(this::disconnect));
    status = new TextView(this);
    layout.addView(status);
    ScrollView scroll = new ScrollView(this);
    scroll.addView(layout);
    setContentView(scroll);
    configureTransportSelection();
    IntentFilter filter = new IntentFilter(USB_PERMISSION);
    filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
    if (Build.VERSION.SDK_INT >= 33) {
      registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
    } else {
      registerReceiver(receiver, filter);
    }
  }

  private EditText numberField(LinearLayout layout, String hint, String value) {
    EditText field = new EditText(this);
    field.setHint(hint);
    field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    field.setText(value);
    layout.addView(field);
    return field;
  }

  private void configureTransportSelection() {
    transports.setOnItemSelectedListener(
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
            ++scanGeneration;
            adapters = new OmniHand.HcanAdapter[0];
            serialAdapters = new OmniHand.SerialAdapter[0];
            devices.setAdapter(null);
            channel.setVisibility(position == 0 ? View.VISIBLE : View.GONE);
            show("Select transport, then scan devices");
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {}
        });
  }

  private void addButton(LinearLayout layout, String text, Runnable action) {
    Button button = new Button(this);
    button.setText(text);
    button.setOnClickListener(view -> action.run());
    layout.addView(button);
  }

  private void scan() {
    int transport = transports.getSelectedItemPosition();
    int generation = ++scanGeneration;
    run(
        () -> {
          if (hand != null) {
            throw new IllegalStateException("Disconnect before rescanning");
          }
          OmniHand.HcanAdapter[] found =
              transport == 0
                  ? OmniHand.scanHcan(getApplicationContext())
                  : new OmniHand.HcanAdapter[0];
          OmniHand.SerialAdapter[] serial =
              transport == 0
                  ? new OmniHand.SerialAdapter[0]
                  : OmniHand.scanSerial(getApplicationContext());
          runOnUiThread(() -> publishScanResult(generation, found, serial));
        });
  }

  private void publishScanResult(
      int generation, OmniHand.HcanAdapter[] found, OmniHand.SerialAdapter[] serial) {
    if (isDestroyed() || generation != scanGeneration) {
      return;
    }
    adapters = found;
    serialAdapters = serial;
    String[] labels = new String[found.length + serial.length];
    for (int i = 0; i < found.length; ++i) {
      labels[i] = "HCAN " + found[i].index + " " + found[i].usbDevice.getDeviceName();
    }
    for (int i = 0; i < serial.length; ++i) {
      labels[i] =
          serial[i].driverName
              + " "
              + serial[i].usbDevice.getDeviceName()
              + " port "
              + serial[i].portIndex;
    }
    devices.setAdapter(
        new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
    status.setText(
        labels.length == 0
            ? "No adapter found. Check USB Host/OTG and cable, then scan again."
            : "Found " + labels.length + " port(s)");
  }

  private OmniHand.HcanAdapter selectedAdapter() {
    int index = devices.getSelectedItemPosition();
    return index >= 0 && index < adapters.length ? adapters[index] : null;
  }

  private OmniHand.SerialAdapter selectedSerialAdapter() {
    int index = devices.getSelectedItemPosition();
    return index >= 0 && index < serialAdapters.length ? serialAdapters[index] : null;
  }

  private UsbDevice selectedUsbDevice() {
    if (transports.getSelectedItemPosition() == 0) {
      OmniHand.HcanAdapter adapter = selectedAdapter();
      return adapter == null ? null : adapter.usbDevice;
    }
    OmniHand.SerialAdapter adapter = selectedSerialAdapter();
    return adapter == null ? null : adapter.usbDevice;
  }

  private void requestPermission() {
    UsbDevice device = selectedUsbDevice();
    if (device == null) {
      show("Scan and select an adapter first");
      return;
    }
    UsbManager usb = (UsbManager) getSystemService(USB_SERVICE);
    Intent intent = new Intent(USB_PERMISSION).setPackage(getPackageName());
    PendingIntent pending =
        PendingIntent.getBroadcast(
            this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    usb.requestPermission(device, pending);
  }

  private void connect() {
    int transport = transports.getSelectedItemPosition();
    OmniHand.HcanAdapter adapter = selectedAdapter();
    OmniHand.SerialAdapter serial = selectedSerialAdapter();
    if ((transport == 0 && adapter == null) || (transport != 0 && serial == null)) {
      show("Scan and select an adapter first");
      return;
    }
    try {
      int selectedChannel = transport == 0 ? Integer.parseInt(channel.getText().toString()) : 0;
      int selectedId = Integer.parseInt(deviceId.getText().toString());
      OmniHand.Product product = (OmniHand.Product) products.getSelectedItem();
      OmniHand.H3LModel model = (OmniHand.H3LModel) h3lModels.getSelectedItem();
      OmniHand.Hand selectedHand = (OmniHand.Hand) hands.getSelectedItem();
      run(
          () -> {
            if (hand != null) {
              throw new IllegalStateException("Already connected");
            }
            hand =
                transport == 0
                    ? openHcan(product, model, selectedHand, selectedId, adapter, selectedChannel)
                    : openSerial(product, model, selectedHand, selectedId, serial, transport);
            connectedProduct = product;
            show("Connected; no motion command sent");
          });
    } catch (NumberFormatException error) {
      show("Enter numeric channel and device ID");
    }
  }

  private OmniHand openHcan(
      OmniHand.Product product,
      OmniHand.H3LModel model,
      OmniHand.Hand selectedHand,
      int id,
      OmniHand.HcanAdapter adapter,
      int selectedChannel) {
    if (product == OmniHand.Product.OMNIHAND_3_LITE) {
      return OmniHand.openHcan(
          getApplicationContext(), model, selectedHand, id, adapter.index, selectedChannel);
    }
    return OmniHand.openHcan(
        getApplicationContext(), product, selectedHand, id, adapter.index, selectedChannel);
  }

  private OmniHand openSerial(
      OmniHand.Product product,
      OmniHand.H3LModel model,
      OmniHand.Hand selectedHand,
      int id,
      OmniHand.SerialAdapter adapter,
      int transport) {
    OmniHand.SerialMode mode = transport == 1 ? OmniHand.SerialMode.RS485 : OmniHand.SerialMode.USB;
    if (product == OmniHand.Product.OMNIHAND_3_LITE && mode == OmniHand.SerialMode.RS485) {
      return OmniHand.openSerial(getApplicationContext(), model, selectedHand, id, adapter);
    }
    return OmniHand.openSerial(getApplicationContext(), product, selectedHand, id, adapter, mode);
  }

  private final BroadcastReceiver receiver =
      new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
          if (USB_PERMISSION.equals(intent.getAction())) {
            UsbDevice device = selectedUsbDevice();
            UsbManager usb = (UsbManager) getSystemService(USB_SERVICE);
            show(
                device != null && usb.hasPermission(device)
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
    connectedProduct = null;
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
