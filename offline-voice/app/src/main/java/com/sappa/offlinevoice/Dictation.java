package com.sappa.offlinevoice;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.RecognitionListener;
import org.vosk.android.SpeechService;

import java.io.IOException;

/** One listening session: microphone in, recognised phrases out. */
final class Dictation implements RecognitionListener {

  interface Callback {
    /** Words heard so far in the current phrase (may still change). */
    void onPartial(String text);

    /** A finished phrase. */
    void onPhrase(String text);

    void onError(String message);
  }

  private static final float SAMPLE_RATE = 16000f;

  private final Callback callback;
  private Recognizer recognizer;
  private SpeechService service;

  Dictation(Callback callback) {
    this.callback = callback;
  }

  boolean isRunning() {
    return service != null;
  }

  void start(Model model) throws IOException {
    if (service != null) return;
    recognizer = new Recognizer(model, SAMPLE_RATE);
    service = new SpeechService(recognizer, SAMPLE_RATE);
    service.startListening(this);
  }

  void stop() {
    if (service != null) {
      service.stop();
      service.shutdown();
      service = null;
    }
    if (recognizer != null) {
      recognizer.close();
      recognizer = null;
    }
  }

  private static String field(String json, String name) {
    try {
      return new JSONObject(json).optString(name, "").trim();
    } catch (Exception e) {
      return "";
    }
  }

  @Override
  public void onPartialResult(String hypothesis) {
    callback.onPartial(field(hypothesis, "partial"));
  }

  @Override
  public void onResult(String hypothesis) {
    String text = field(hypothesis, "text");
    callback.onPartial("");
    if (!text.isEmpty()) callback.onPhrase(text);
  }

  @Override
  public void onFinalResult(String hypothesis) {
    onResult(hypothesis);
  }

  @Override
  public void onError(Exception exception) {
    callback.onError(exception.getMessage());
  }

  @Override
  public void onTimeout() {}
}
