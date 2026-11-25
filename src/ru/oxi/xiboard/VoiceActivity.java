package ru.oxi.xiboard;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.widget.Toast;

import java.util.ArrayList;

/**
 * Запускает системный экран распознавания речи и возвращает текст в IME.
 * Запись звука делает приложение распознавания, поэтому xiboard не просит
 * разрешение RECORD_AUDIO и не получает доступ к микрофону напрямую.
 */
public class VoiceActivity extends Activity {

    static final String EXTRA_LANG = "lang";
    private static final int REQUEST = 1;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) return;
        Intent voice = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        voice.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        voice.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        String lang = getIntent().getStringExtra(EXTRA_LANG);
        if (lang != null && !lang.trim().isEmpty()) {
            voice.putExtra(RecognizerIntent.EXTRA_LANGUAGE,
                    lang.replace('_', '-'));
        }
        try {
            startActivityForResult(voice, REQUEST);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "распознавание речи недоступно",
                    Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == REQUEST && result == RESULT_OK && data != null) {
            ArrayList<String> found = data.getStringArrayListExtra(
                    RecognizerIntent.EXTRA_RESULTS);
            if (found != null && !found.isEmpty()) {
                VoiceBus.deliver(found.get(0));
            }
        }
        finish();
    }
}
