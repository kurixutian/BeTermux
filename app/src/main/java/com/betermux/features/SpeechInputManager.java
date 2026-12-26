package com.betermux.features;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Manages speech-to-text input for BeTermux terminal sessions.
 * Integrates with Android's SpeechRecognizer API for offline/online recognition.
 */
public class SpeechInputManager {

    private static final String TAG = "SpeechInputManager";

    public interface SpeechCallback {
        void onResult(String text);
        void onError(String error);
        void onListeningStarted();
        void onListeningStopped();
    }

    private final Context mContext;
    private SpeechRecognizer mSpeechRecognizer;
    private SpeechCallback mCallback;
    private boolean mIsListening = false;

    public SpeechInputManager(Context context) {
        mContext = context;
    }

    public static boolean isAvailable(Context context) {
        return SpeechRecognizer.isRecognitionAvailable(context);
    }

    public void setCallback(SpeechCallback callback) {
        mCallback = callback;
    }

    public void startListening() {
        if (mIsListening) return;

        if (!SpeechRecognizer.isRecognitionAvailable(mContext)) {
            if (mCallback != null) mCallback.onError("Speech recognition not available on this device.");
            return;
        }

        if (mSpeechRecognizer != null) {
            mSpeechRecognizer.destroy();
        }
        mSpeechRecognizer = SpeechRecognizer.createSpeechRecognizer(mContext);
        mSpeechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {
                mIsListening = true;
                if (mCallback != null) mCallback.onListeningStarted();
            }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {
                finishListening(true);
            }
            @Override public void onError(int error) {
                finishListening(true);
                String msg = speechErrorToString(error);
                Log.e(TAG, "Speech error: " + msg);
                if (mCallback != null) mCallback.onError(msg);
            }
            @Override public void onResults(Bundle results) {
                finishListening(true);
                ArrayList<String> matches = results != null
                    ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    : null;
                if (matches != null && !matches.isEmpty()) {
                    String text = matches.get(0);
                    Log.d(TAG, "Speech result: " + text);
                    if (mCallback != null) mCallback.onResult(text);
                }
            }
            @Override public void onPartialResults(Bundle partialResults) {}
            @Override public void onEvent(int eventType, Bundle params) {}
        });

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a command...");

        try {
            mSpeechRecognizer.startListening(intent);
        } catch (Exception e) {
            finishListening(true);
            String msg = e.getMessage() != null ? e.getMessage() : "Failed to start speech recognition";
            Log.e(TAG, "startListening failed: " + msg, e);
            if (mCallback != null) mCallback.onError(msg);
        }
    }

    public void stopListening() {
        if (mSpeechRecognizer != null && mIsListening) {
            mSpeechRecognizer.stopListening();
        }
        finishListening(true);
    }

    public void cancel() {
        if (mSpeechRecognizer != null) {
            mSpeechRecognizer.cancel();
        }
        finishListening(true);
    }

    private void finishListening(boolean notifyStopped) {
        boolean wasListening = mIsListening;
        mIsListening = false;
        if (notifyStopped && wasListening && mCallback != null) {
            mCallback.onListeningStopped();
        }
    }

    public boolean isListening() {
        return mIsListening;
    }

    public void destroy() {
        if (mSpeechRecognizer != null) {
            mSpeechRecognizer.destroy();
            mSpeechRecognizer = null;
        }
        mIsListening = false;
    }

    private String speechErrorToString(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO: return "Audio recording error";
            case SpeechRecognizer.ERROR_CLIENT: return "Client error";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "Microphone permission denied";
            case SpeechRecognizer.ERROR_NETWORK: return "Network error";
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "Network timeout";
            case SpeechRecognizer.ERROR_NO_MATCH: return "No speech recognized";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "Recognizer busy";
            case SpeechRecognizer.ERROR_SERVER: return "Server error";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "No speech input";
            default: return "Unknown error (" + error + ")";
        }
    }
}
