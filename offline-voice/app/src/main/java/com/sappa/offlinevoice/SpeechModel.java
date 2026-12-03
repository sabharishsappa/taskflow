package com.sappa.offlinevoice;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.vosk.Model;
import org.vosk.android.StorageService;

import java.util.ArrayList;
import java.util.List;

/** Unpacks the bundled Vosk model once and shares it between the app screen and the keyboard. */
final class SpeechModel {

  interface Listener {
    void onReady(Model model);

    void onError(String message);
  }

  private static Model model;
  private static boolean loading;
  private static String error;
  private static final List<Listener> waiting = new ArrayList<>();

  private SpeechModel() {}

  static void get(Context context, Listener listener) {
    Handler main = new Handler(Looper.getMainLooper());
    main.post(() -> {
      if (model != null) {
        listener.onReady(model);
        return;
      }
      if (error != null) {
        listener.onError(error);
        return;
      }
      waiting.add(listener);
      if (loading) return;
      loading = true;
      // "model-en-us" is the folder under assets/ (it must contain a "uuid" file).
      StorageService.unpack(context.getApplicationContext(), "model-en-us", "model",
          loaded -> {
            loading = false;
            model = loaded;
            for (Listener l : new ArrayList<>(waiting)) l.onReady(loaded);
            waiting.clear();
          },
          exception -> {
            loading = false;
            error = "Could not load the speech model: " + exception.getMessage();
            for (Listener l : new ArrayList<>(waiting)) l.onError(error);
            waiting.clear();
          });
    });
  }
}
