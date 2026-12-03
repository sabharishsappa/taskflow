package com.sappa.offlinevoice;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import org.vosk.Model;

public class MainActivity extends Activity implements Dictation.Callback {

  private static final int MIC_REQUEST = 1;

  private TextView setupStatus;
  private TextView partial;
  private EditText transcript;
  private Button record;
  private Model model;
  private final Dictation dictation = new Dictation(this);

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);
    setupStatus = findViewById(R.id.setup_status);
    partial = findViewById(R.id.partial);
    transcript = findViewById(R.id.transcript);
    record = findViewById(R.id.record);

    findViewById(R.id.grant_mic).setOnClickListener(v -> askForMic());
    findViewById(R.id.enable_keyboard).setOnClickListener(v ->
        startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
    findViewById(R.id.choose_keyboard).setOnClickListener(v -> imm().showInputMethodPicker());

    record.setOnClickListener(v -> toggleRecording());
    findViewById(R.id.copy).setOnClickListener(v -> copy());
    findViewById(R.id.clear).setOnClickListener(v -> transcript.setText(""));

    record.setEnabled(false);
    partial.setText("Loading speech model…");
    SpeechModel.get(this, new SpeechModel.Listener() {
      @Override
      public void onReady(Model loaded) {
        model = loaded;
        record.setEnabled(true);
        partial.setText("");
      }

      @Override
      public void onError(String message) {
        partial.setText(message);
      }
    });

    if (!hasMic()) askForMic();
  }

  @Override
  protected void onResume() {
    super.onResume();
    updateSetupStatus();
  }

  @Override
  public void onWindowFocusChanged(boolean hasFocus) {
    super.onWindowFocusChanged(hasFocus);
    if (hasFocus) updateSetupStatus(); // picks up changes from the keyboard picker
  }

  @Override
  protected void onPause() {
    super.onPause();
    if (dictation.isRunning()) toggleRecording();
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
    super.onRequestPermissionsResult(requestCode, permissions, results);
    updateSetupStatus();
  }

  private boolean hasMic() {
    return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
  }

  private void askForMic() {
    if (hasMic()) {
      Toast.makeText(this, "Microphone is already allowed", Toast.LENGTH_SHORT).show();
    } else {
      requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, MIC_REQUEST);
    }
  }

  private InputMethodManager imm() {
    return (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
  }

  private void updateSetupStatus() {
    boolean enabled = false;
    for (InputMethodInfo info : imm().getEnabledInputMethodList()) {
      if (info.getPackageName().equals(getPackageName())) enabled = true;
    }
    String current = Settings.Secure.getString(getContentResolver(),
        Settings.Secure.DEFAULT_INPUT_METHOD);
    boolean selected = current != null && current.startsWith(getPackageName() + "/");
    setupStatus.setText(
        (hasMic() ? "✓" : "✗") + " Microphone allowed\n"
            + (enabled ? "✓" : "✗") + " Keyboard turned on\n"
            + (selected ? "✓" : "✗") + " Keyboard selected"
            + (selected ? "\n\nAll set. Tap any text box in any app and start speaking." : ""));
  }

  private void toggleRecording() {
    if (dictation.isRunning()) {
      dictation.stop();
      record.setText("🎤 Start");
      partial.setText("");
      return;
    }
    if (!hasMic()) {
      askForMic();
      return;
    }
    if (model == null) return;
    try {
      dictation.start(model);
      record.setText("■ Stop");
      partial.setText("Listening…");
    } catch (Exception e) {
      partial.setText("Could not start the microphone: " + e.getMessage());
    }
  }

  private void copy() {
    ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
    clipboard.setPrimaryClip(ClipData.newPlainText("Dictation", transcript.getText()));
    Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
  }

  @Override
  public void onPartial(String text) {
    if (dictation.isRunning()) partial.setText(text.isEmpty() ? "Listening…" : "… " + text);
  }

  @Override
  public void onPhrase(String text) {
    CharSequence current = transcript.getText();
    String sep = current.length() == 0 || current.toString().endsWith(" ") ? "" : " ";
    transcript.append(sep + text);
  }

  @Override
  public void onError(String message) {
    partial.setText("Microphone error: " + message);
    dictation.stop();
    record.setText("🎤 Start");
  }

  @Override
  protected void onDestroy() {
    dictation.stop();
    super.onDestroy();
  }
}
