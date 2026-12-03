package com.sappa.offlinevoice;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.TextView;

import org.vosk.Model;

/**
 * A keyboard that listens as soon as a text field is focused and types what it hears.
 * Tap "Type" to hand over to your normal keyboard; listening stops while that is open.
 */
public class VoiceKeyboardService extends InputMethodService implements Dictation.Callback {

  private TextView status;
  private Button mic;
  private Model model;
  private String modelError;
  private final Dictation dictation = new Dictation(this);
  private boolean inputVisible;
  private boolean pausedByUser;
  private boolean askedForPermission;

  @Override
  public void onCreate() {
    super.onCreate();
    SpeechModel.get(this, new SpeechModel.Listener() {
      @Override
      public void onReady(Model loaded) {
        model = loaded;
        if (inputVisible && !pausedByUser) startListening();
        else refresh();
      }

      @Override
      public void onError(String message) {
        modelError = message;
        refresh();
      }
    });
  }

  @Override
  public View onCreateInputView() {
    View view = getLayoutInflater().inflate(R.layout.keyboard, null);
    status = view.findViewById(R.id.status);
    mic = view.findViewById(R.id.mic);

    mic.setOnClickListener(v -> {
      if (dictation.isRunning()) {
        pausedByUser = true;
        stopListening();
      } else {
        pausedByUser = false;
        startListening();
      }
    });
    view.findViewById(R.id.switch_keyboard).setOnClickListener(v -> switchToTypingKeyboard());
    view.findViewById(R.id.space).setOnClickListener(v -> commit(" "));
    view.findViewById(R.id.backspace).setOnClickListener(v -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL));
    view.findViewById(R.id.enter).setOnClickListener(v -> pressEnter());
    refresh();
    return view;
  }

  @Override
  public void onStartInputView(EditorInfo info, boolean restarting) {
    super.onStartInputView(info, restarting);
    inputVisible = true;
    pausedByUser = isPassword(info); // never listen into a password field on its own
    if (!pausedByUser) startListening();
    else refresh();
  }

  @Override
  public void onFinishInputView(boolean finishingInput) {
    inputVisible = false;
    stopListening();
    super.onFinishInputView(finishingInput);
  }

  @Override
  public void onDestroy() {
    dictation.stop();
    super.onDestroy();
  }

  private void startListening() {
    if (dictation.isRunning()) return;
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
      setStatus("Microphone permission needed. Open the Offline Voice app once and allow it.");
      if (!askedForPermission) {
        askedForPermission = true;
        openSetupApp();
      }
      return;
    }
    if (model == null) {
      refresh();
      return;
    }
    try {
      dictation.start(model);
    } catch (Exception e) {
      setStatus("Could not start the microphone: " + e.getMessage());
    }
    refresh();
  }

  private void stopListening() {
    dictation.stop();
    refresh();
  }

  private void refresh() {
    if (status == null) return;
    if (modelError != null) status.setText(modelError);
    else if (model == null) status.setText("Loading speech model…");
    else if (dictation.isRunning()) status.setText("Listening… speak now");
    else status.setText("Paused. Tap Listen to dictate, or Type to use your keyboard.");
    mic.setText(dictation.isRunning() ? "■ Pause" : "🎤 Listen");
  }

  private void setStatus(String text) {
    if (status != null) status.setText(text);
  }

  @Override
  public void onPartial(String text) {
    if (dictation.isRunning() && !text.isEmpty()) setStatus("… " + text);
  }

  @Override
  public void onPhrase(String text) {
    InputConnection ic = getCurrentInputConnection();
    if (ic == null) return;
    CharSequence before = ic.getTextBeforeCursor(1, 0);
    boolean needsSpace = before != null && before.length() > 0
        && !Character.isWhitespace(before.charAt(0));
    ic.commitText((needsSpace ? " " : "") + text, 1);
    if (dictation.isRunning()) setStatus("Listening… speak now");
  }

  @Override
  public void onError(String message) {
    setStatus("Microphone error: " + message);
    stopListening();
  }

  private void commit(String text) {
    InputConnection ic = getCurrentInputConnection();
    if (ic != null) ic.commitText(text, 1);
  }

  private void pressEnter() {
    EditorInfo info = getCurrentInputEditorInfo();
    InputConnection ic = getCurrentInputConnection();
    if (ic == null) return;
    int action = info == null ? EditorInfo.IME_ACTION_NONE
        : info.imeOptions & EditorInfo.IME_MASK_ACTION;
    boolean multiLine = info != null
        && (info.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
    boolean noEnterAction = info != null
        && (info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;
    if (!multiLine && !noEnterAction
        && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
      ic.performEditorAction(action);
    } else {
      sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
    }
  }

  private void switchToTypingKeyboard() {
    pausedByUser = true;
    stopListening();
    boolean switched = false;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      switched = switchToPreviousInputMethod();
    }
    if (!switched) {
      InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
      imm.showInputMethodPicker();
    }
  }

  private void openSetupApp() {
    Intent intent = new Intent(this, MainActivity.class);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    startActivity(intent);
  }

  private static boolean isPassword(EditorInfo info) {
    if (info == null) return false;
    int cls = info.inputType & InputType.TYPE_MASK_CLASS;
    int variation = info.inputType & InputType.TYPE_MASK_VARIATION;
    if (cls == InputType.TYPE_CLASS_TEXT) {
      return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
          || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
          || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
    }
    return cls == InputType.TYPE_CLASS_NUMBER
        && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
  }
}
