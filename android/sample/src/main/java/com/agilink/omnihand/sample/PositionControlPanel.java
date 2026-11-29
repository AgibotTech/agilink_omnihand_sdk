package com.agilink.omnihand.sample;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import com.agilink.omnihand.OmniHand;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/** A compact position-only editor sharing the Activity's single device worker. */
final class PositionControlPanel {
  private static final int SEND_INTERVAL_MS = 80;

  interface DeviceAccess {
    OmniHand get(int generation);
  }

  private final Executor worker;
  private final DeviceAccess access;
  private final SharedPreferences preferences;
  private final BiConsumer<String, Throwable> errors;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private final AtomicInteger version = new AtomicInteger();
  private final Runnable sendPending = this::sendPending;
  private final List<SeekBar> sliders = new ArrayList<>();
  private final List<TextView> labels = new ArrayList<>();
  private final List<EditText> editors = new ArrayList<>();
  private Context context;
  private GridLayout grid;
  private AutoCompleteTextView actionSelector;
  private Button save;
  private TextView hint;
  private int generation;
  private String scope;
  private String storageKey;
  private String selectedName;
  private boolean connected;
  private boolean available;
  private boolean active;
  private boolean op1;
  private boolean noReply;
  private boolean loading;
  private boolean sending;
  private boolean actionBusy;
  private boolean polling;
  private boolean positionFailed;
  private long lastSend;
  private PositionTargets targets;
  private SavedActions actions;
  private AlertDialog saveDialog;

  PositionControlPanel(
      Executor worker,
      DeviceAccess access,
      SharedPreferences preferences,
      BiConsumer<String, Throwable> errors) {
    this.worker = worker;
    this.access = access;
    this.preferences = preferences;
    this.errors = errors;
  }

  void attach(Context context, View page) {
    dismissDialog();
    this.context = context;
    grid = page.findViewById(R.id.position_grid);
    actionSelector = page.findViewById(R.id.saved_actions);
    save = page.findViewById(R.id.save_action);
    hint = page.findViewById(R.id.position_hint);
    save.setOnClickListener(view -> saveAction());
    actionSelector.setKeyListener(null);
    actionSelector.setShowSoftInputOnFocus(false);
    actionSelector.setOnClickListener(view -> actionSelector.showDropDown());
    // Item clicks include reselecting the current action; list refreshes never execute it.
    actionSelector.setOnItemClickListener(
        (parent, view, position, id) -> {
          if (!usable() || actions == null) {
            return;
          }
          selectedName = (String) parent.getItemAtPosition(position);
          executeAction();
        });
    renderActions();
    renderRows();
  }

  void setSession(
      int generation,
      String scope,
      boolean connected,
      boolean available,
      boolean op1,
      boolean noReply) {
    if (this.generation != generation
        || !Objects.equals(this.scope, scope)
        || this.connected != connected) {
      cancelPending();
      targets = null;
      positionFailed = false;
      actions = null;
      selectedName = null;
      this.generation = generation;
      this.scope = scope;
      this.connected = connected;
      renderActions();
      renderRows();
    }
    this.available = available;
    this.op1 = op1;
    this.noReply = noReply;
    if (!available && targets != null) {
      targets.clearPending();
    }
    if (active && connected && available && targets == null && !loading) {
      readPositions();
    }
    updateControls();
  }

  void setActive(boolean active) {
    if (this.active == active) {
      return;
    }
    this.active = active;
    cancelPending();
    if (active && connected && available) {
      if (targets == null) {
        readPositions();
      } else {
        pollPositions();
      }
    }
  }

  private void cancelPending() {
    dismissDialog();
    if (actionSelector != null) {
      actionSelector.dismissDropDown();
    }
    version.incrementAndGet();
    handler.removeCallbacks(sendPending);
    if (targets != null) {
      targets.clearPending();
    }
    loading = false;
    sending = false;
    actionBusy = false;
  }

  private void readPositions() {
    int token = version.incrementAndGet();
    int connection = generation;
    boolean ratio = op1;
    PositionTargets previous = targets;
    loading = true;
    updateControls();
    worker.execute(
        () -> {
          PositionTargets next = null;
          try {
            if (version.get() != token) {
              return;
            }
            OmniHand device = access.get(connection);
            if (ratio) {
              // OP1 has no read-only position query on this interface. Never move it to initialize
              // UI.
              next = previous == null ? new PositionTargets(new int[][] {{0, 1000}}) : previous;
            } else {
              int count = device.getMotorCount();
              if (count < 1 || count > 32) {
                throw new IllegalStateException("Invalid motor count: " + count);
              }
              int[][] bounds = new int[count][];
              for (int axis = 0; axis < count; ++axis) {
                bounds[axis] = device.getJointMotorPositionRange(axis + 1);
              }
              next = new PositionTargets(bounds);
              try {
                next.updateFeedback(device.getAllJointMotorPositions());
              } catch (RuntimeException error) {
                errors.accept("Position query failed; unset axes cannot be saved", error);
              }
            }
          } catch (RuntimeException error) {
            errors.accept("Position controls unavailable", error);
          } finally {
            PositionTargets completed = next;
            handler.post(
                () -> {
                  if (token != version.get()) {
                    return;
                  }
                  loading = false;
                  targets = completed;
                  if (targets != null) {
                    storageKey = scope + "/" + targets.size();
                    try {
                      actions = new SavedActions(targets, preferences.getString(storageKey, ""));
                    } catch (IOException error) {
                      // Preserve invalid persisted data rather than overwriting it with an empty
                      // library.
                      actions = null;
                      errors.accept("Saved actions could not be loaded", error);
                    }
                  }
                  renderActions();
                  renderRows();
                });
          }
        });
  }

  void pollPositions() {
    if (!usable() || op1 || sending || polling) {
      return;
    }
    int token = version.get();
    int connection = generation;
    polling = true;
    worker.execute(
        () -> {
          short[] next = null;
          RuntimeException failure = null;
          try {
            if (token != version.get()) {
              return;
            }
            next = access.get(connection).getAllJointMotorPositions();
          } catch (RuntimeException error) {
            failure = error;
          } finally {
            short[] completed = next;
            RuntimeException queryFailure = failure;
            handler.post(
                () -> {
                  polling = false;
                  if (token != version.get()) {
                    return;
                  }
                  try {
                    if (completed == null) {
                      throw new IllegalStateException("No position reply");
                    }
                    targets.updateFeedback(completed);
                    positionFailed = false;
                  } catch (RuntimeException error) {
                    targets.clearFeedback();
                    if (!positionFailed) {
                      errors.accept(
                          "Position query failed", queryFailure == null ? error : queryFailure);
                    }
                    positionFailed = true;
                  }
                  renderFeedback();
                  updateControls();
                });
          }
        });
  }

  private void renderRows() {
    if (grid == null) {
      return;
    }
    grid.removeAllViews();
    grid.setFocusableInTouchMode(true);
    grid.requestFocus();
    sliders.clear();
    labels.clear();
    editors.clear();
    int columns = context.getResources().getConfiguration().screenWidthDp >= 600 ? 2 : 1;
    grid.setColumnCount(columns);
    if (targets != null) {
      for (int axis = 0; axis < targets.size(); ++axis) {
        final int index = axis;
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), 0, dp(8), 0);
        row.setBackground(context.getDrawable(R.drawable.surface));
        TextView label = new TextView(context);
        label.setTextSize(12);
        label.setTextColor(context.getColor(R.color.ink));
        label.setSingleLine(true);
        label.setText(context.getString(R.string.axis_name, axis + 1));
        row.addView(label, new LinearLayout.LayoutParams(dp(44), dp(44)));
        label.setGravity(Gravity.CENTER_VERTICAL);
        EditText editor = new EditText(context);
        editor.setSingleLine(true);
        editor.setTextSize(12);
        editor.setTextColor(context.getColorStateList(R.color.action_text));
        editor.setHintTextColor(context.getColor(R.color.secondary));
        editor.setHint("—");
        editor.setGravity(Gravity.CENTER);
        editor.setPadding(dp(3), 0, dp(3), 0);
        editor.setBackground(context.getDrawable(R.drawable.popup_background));
        editor.setSelectAllOnFocus(true);
        editor.setInputType(
            InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_SIGNED
                | (op1 ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        editor.setImeOptions(EditorInfo.IME_ACTION_DONE);
        editor.setContentDescription(context.getString(R.string.axis_target, axis + 1));
        editor.setOnEditorActionListener(
            (view, action, event) -> {
              if (action == EditorInfo.IME_ACTION_DONE
                  || (event != null
                      && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                      && event.getAction() == KeyEvent.ACTION_DOWN)) {
                commitValue(index);
                return true;
              }
              return false;
            });
        SeekBar slider = new SeekBar(context);
        slider.setMax(targets.maximum(axis) - targets.minimum(axis));
        slider.setThumbTintList(context.getColorStateList(R.color.action_text));
        slider.setProgressTintList(context.getColorStateList(R.color.action_text));
        slider.setProgressBackgroundTintList(context.getColorStateList(R.color.control_tint));
        slider.setSplitTrack(false);
        slider.setContentDescription(context.getString(R.string.axis_name, axis + 1));
        row.addView(slider, new LinearLayout.LayoutParams(0, dp(44), 1f));
        row.addView(editor, new LinearLayout.LayoutParams(dp(60), dp(34)));
        TextView actual = new TextView(context);
        actual.setTextSize(12);
        actual.setTextColor(context.getColor(R.color.secondary));
        actual.setSingleLine(true);
        actual.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        actual.setContentDescription(context.getString(R.string.axis_actual, axis + 1));
        row.addView(actual, new LinearLayout.LayoutParams(dp(52), dp(44)));
        slider.setOnSeekBarChangeListener(
            new SeekBar.OnSeekBarChangeListener() {
              @Override
              public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && usable()) {
                  targets.set(index, progress + targets.minimum(index));
                  renderValue(index);
                  updateControls();
                  scheduleSend();
                }
              }

              @Override
              public void onStartTrackingTouch(SeekBar seekBar) {}

              @Override
              public void onStopTrackingTouch(SeekBar seekBar) {}
            });
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = 0;
        params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        params.setMargins(dp(3), dp(3), dp(3), dp(3));
        grid.addView(row, params);
        sliders.add(slider);
        labels.add(actual);
        editors.add(editor);
      }
    }
    renderValues();
    updateControls();
  }

  private void renderValue(int axis) {
    EditText editor = editors.get(axis);
    String value = targets.known(axis) ? formatValue(targets.value(axis), false) : "";
    if (!editor.getText().toString().equals(value)) {
      editor.setText(value);
    }
    sliders.get(axis).setProgress(targets.value(axis) - targets.minimum(axis));
  }

  private String formatValue(int value, boolean withUnit) {
    return op1
        ? String.format(java.util.Locale.ROOT, withUnit ? "%.1f%%" : "%.1f", value / 10.0)
        : String.valueOf(value);
  }

  private void commitValue(int axis) {
    if (!usable()) {
      return;
    }
    EditText editor = editors.get(axis);
    try {
      String value = editor.getText().toString().trim();
      int position;
      if (op1) {
        double ratio = Double.parseDouble(value);
        if (!Double.isFinite(ratio) || ratio < 0 || ratio > 100) {
          throw new IllegalArgumentException("Invalid opening percentage");
        }
        position = (int) Math.round(ratio * 10);
      } else {
        position = Integer.parseInt(value);
      }
      targets.set(axis, position);
      editor.setError(null);
      renderValue(axis);
      updateControls();
      scheduleSend();
    } catch (IllegalArgumentException error) {
      editor.setError(
          context.getString(
              R.string.position_invalid,
              formatValue(targets.minimum(axis), false),
              formatValue(targets.maximum(axis), false)));
    }
  }

  private void renderFeedback() {
    for (int axis = 0; axis < labels.size(); ++axis) {
      labels
          .get(axis)
          .setText(targets.hasFeedback() ? formatValue(targets.feedback(axis), true) : "—");
      if (targets.known(axis) && editors.get(axis).length() == 0 && !editors.get(axis).hasFocus()) {
        renderValue(axis);
      }
    }
  }

  private void renderValues() {
    for (int axis = 0; axis < sliders.size(); ++axis) {
      renderValue(axis);
    }
    renderFeedback();
  }

  private boolean usable() {
    return active && connected && available && !loading && !actionBusy && targets != null;
  }

  private void updateControls() {
    if (save == null) {
      return;
    }
    boolean enabled = usable();
    for (SeekBar slider : sliders) {
      slider.setEnabled(enabled);
    }
    for (EditText editor : editors) {
      editor.setEnabled(enabled);
    }
    save.setEnabled(enabled && actions != null && targets.complete());
    actionSelector.setEnabled(enabled && actions != null && actions.names().length > 0);
    int message = connected && !loading && targets == null ? R.string.position_unavailable : 0;
    hint.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
    if (message != 0) {
      hint.setText(message);
    }
  }

  private void renderActions() {
    if (actionSelector == null) {
      return;
    }
    actionSelector.dismissDropDown();
    String[] names = actions == null ? new String[0] : actions.names();
    if (actions == null || actions.get(selectedName) == null) {
      selectedName = null;
    }
    actionSelector.setAdapter(new ArrayAdapter<>(context, R.layout.spinner_item, names));
    actionSelector.setText(selectedName == null ? "" : selectedName, false);
  }

  private void scheduleSend() {
    if (!sending && usable()) {
      handler.removeCallbacks(sendPending);
      handler.postDelayed(
          sendPending, Math.max(0, SEND_INTERVAL_MS - (SystemClock.uptimeMillis() - lastSend)));
    }
  }

  private void sendPending() {
    if (sending || !usable()) {
      return;
    }
    int[] command = targets.takePending();
    if (command == null) {
      return;
    }
    sending = true;
    lastSend = SystemClock.uptimeMillis();
    int token = version.get();
    int connection = generation;
    boolean ratio = op1;
    boolean allowNoReply = noReply;
    worker.execute(
        () -> {
          boolean failed = false;
          Integer op1Feedback = null;
          try {
            if (token != version.get()) {
              return;
            }
            OmniHand device = access.get(connection);
            if (ratio) {
              op1Feedback = sendOp1(device, command[1]);
            } else {
              int feedback = device.setJointMotorPosition(command[0] + 1, (short) command[1]);
              if (feedback == -1 && !allowNoReply) {
                throw new IllegalStateException("No position reply for motor " + (command[0] + 1));
              }
            }
          } catch (RuntimeException error) {
            failed = true;
            errors.accept("Position command failed", error);
          } finally {
            boolean error = failed;
            Integer completedFeedback = op1Feedback;
            handler.post(
                () -> {
                  if (token != version.get()) {
                    return;
                  }
                  sending = false;
                  if (completedFeedback != null) {
                    targets.updateFeedback(new short[] {completedFeedback.shortValue()});
                    renderFeedback();
                  }
                  if (error) {
                    targets.clearPending();
                  } else {
                    scheduleSend();
                  }
                });
          }
        });
  }

  private void saveAction() {
    if (!usable() || actions == null || !targets.complete()) {
      return;
    }
    int token = version.get();
    short[] positions = targets.snapshot();
    EditText name = new EditText(context);
    name.setSingleLine(true);
    name.setTextSize(12);
    name.setTextColor(context.getColor(R.color.ink));
    name.setFilters(new InputFilter[] {new InputFilter.LengthFilter(60)});
    name.setHint(R.string.action_name);
    name.setText(selectedName == null ? "" : selectedName);
    name.setSelectAllOnFocus(true);
    LinearLayout container = new LinearLayout(context);
    container.setPadding(dp(20), dp(8), dp(20), 0);
    container.addView(
        name,
        new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    TextView title = new TextView(context);
    title.setText(R.string.save_action);
    title.setTextSize(12);
    title.setTextColor(context.getColor(R.color.ink));
    title.setPadding(dp(20), dp(20), dp(20), dp(8));
    AlertDialog dialog =
        new AlertDialog.Builder(context)
            .setCustomTitle(title)
            .setView(container)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.save_action, null)
            .create();
    saveDialog = dialog;
    dialog.setOnDismissListener(
        ignored -> {
          if (saveDialog == dialog) {
            saveDialog = null;
          }
        });
    dialog.setOnShowListener(
        ignored ->
            dialog
                .getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(
                    view -> {
                      if (token != version.get() || !usable()) {
                        dialog.dismiss();
                        return;
                      }
                      String label = name.getText().toString().trim();
                      if (label.isEmpty()) {
                        name.setError(context.getString(R.string.action_name_required));
                        return;
                      }
                      try {
                        actions.put(label, positions);
                        preferences.edit().putString(storageKey, actions.encode()).apply();
                        selectedName = label;
                        renderActions();
                        updateControls();
                        dialog.dismiss();
                      } catch (IOException | IllegalArgumentException error) {
                        errors.accept("Saving action failed", error);
                        name.setError(context.getString(R.string.action_save_failed));
                      }
                    }));
    dialog.show();
    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextSize(12);
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextSize(12);
  }

  private void executeAction() {
    if (!usable() || actions == null || selectedName == null) {
      return;
    }
    short[] positions = actions.get(selectedName);
    targets.load(positions);
    cancelPending();
    actionBusy = true;
    renderValues();
    updateControls();
    int token = version.get();
    int connection = generation;
    boolean ratio = op1;
    boolean allowNoReply = noReply;
    worker.execute(
        () -> {
          Integer op1Feedback = null;
          try {
            if (token != version.get()) {
              return;
            }
            OmniHand device = access.get(connection);
            if (ratio) {
              op1Feedback = sendOp1(device, positions[0]);
            } else {
              short[] feedback = device.setAllJointMotorPositions(positions);
              if (!allowNoReply && (feedback == null || feedback.length != positions.length)) {
                throw new IllegalStateException("Incomplete action reply");
              }
            }
          } catch (RuntimeException error) {
            errors.accept("Action execution failed", error);
          } finally {
            Integer completedFeedback = op1Feedback;
            handler.post(
                () -> {
                  if (token == version.get()) {
                    actionBusy = false;
                    if (completedFeedback != null) {
                      targets.updateFeedback(new short[] {completedFeedback.shortValue()});
                      renderFeedback();
                    }
                    updateControls();
                  }
                });
          }
        });
  }

  void close() {
    active = false;
    cancelPending();
  }

  private static int sendOp1(OmniHand device, int position) {
    // Same motion parameters as the C++ OP1 position presets; only position is editable here.
    OmniHand.Op1Feedback feedback =
        device.controlOp1(Math.round(position * 255f / 1000f), 255, 255, 255, 255);
    if (feedback == null) {
      throw new IllegalStateException("No position reply");
    }
    if (feedback.position < 0 || feedback.position > 255) {
      throw new IllegalStateException("Invalid OP1 position reply");
    }
    return Math.round(feedback.position * 1000f / 255f);
  }

  private void dismissDialog() {
    if (saveDialog != null) {
      saveDialog.dismiss();
      saveDialog = null;
    }
  }

  private int dp(int value) {
    return Math.round(value * context.getResources().getDisplayMetrics().density);
  }
}
