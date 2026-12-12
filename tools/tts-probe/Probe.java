package local.ttsprobe;

import android.app.Instrumentation;
import android.app.Activity;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public class Probe extends Instrumentation {
    private final Bundle results = new Bundle();
    private final StringBuilder log = new StringBuilder();
    private synchronized void emit(String s) { log.append(s).append('\n'); android.util.Log.i("ZAD_TTS_PROBE", s); }
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    @Override public void onStart() {
        TextToSpeech tts = null;
        try {
            Locale ar = Locale.forLanguageTag("ar");
            CountDownLatch init = new CountDownLatch(1);
            int[] initStatus = { Integer.MIN_VALUE };
            tts = new TextToSpeech(getTargetContext(), s -> { initStatus[0] = s; init.countDown(); });
            List<TextToSpeech.EngineInfo> engines = tts.getEngines();
            emit("engines_count=" + engines.size());
            for (TextToSpeech.EngineInfo e : engines) emit("engine=" + e.name + " label=" + e.label);
            if (!init.await(20, TimeUnit.SECONDS)) throw new IllegalStateException("TTS init timed out");
            emit("init=" + initStatus[0]);
            emit("default_engine=" + tts.getDefaultEngine());
            if (initStatus[0] != TextToSpeech.SUCCESS) {
                emit("Arabic locale/voices and speak unmeasured: no initialized engine");
            } else {
                emit("ar_isLanguageAvailable=" + tts.isLanguageAvailable(ar));
                Set<Voice> voices = tts.getVoices();
                int arabic = 0;
                if (voices != null) for (Voice v : voices) if (v.getLocale().getLanguage().equals("ar")) {
                    arabic++; emit("ar_voice=" + v.getName() + " locale=" + v.getLocale() + " networkRequired=" + v.isNetworkConnectionRequired());
                }
                emit("ar_voice_count=" + (voices == null ? "unavailable" : arabic));
                int set = tts.setLanguage(ar);
                emit("setLanguage_ar=" + set);
                if (set < 0) emit("Arabic speak not attempted: Arabic not selected (no fallback language)");
                else {
                    CountDownLatch completed = new CountDownLatch(1);
                    AtomicLong callbacks = new AtomicLong(0), bytes = new AtomicLong(0), nonzero = new AtomicLong(0);
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override public void onStart(String id) { callbacks.getAndUpdate(x -> x | 1); }
                        @Override public void onDone(String id) { callbacks.getAndUpdate(x -> x | 2); completed.countDown(); }
                        @Override public void onError(String id) { onError(id, -1); }
                        @Override public void onError(String id, int code) { emit("onError_code=" + code); callbacks.getAndUpdate(x -> x | 4); completed.countDown(); }
                        @Override public void onAudioAvailable(String id, byte[] pcm) {
                            bytes.addAndGet(pcm.length); long n = 0; for (byte b : pcm) if (b != 0) n++; nonzero.addAndGet(n);
                        }
                    });
                    int result = tts.speak("هذا اختبار قصير للقراءة الصوتية باللغة العربية", TextToSpeech.QUEUE_FLUSH, new Bundle(), "probe-arabic");
                    emit("speak_return=" + result);
                    boolean done = completed.await(result == TextToSpeech.SUCCESS ? 20 : 2, TimeUnit.SECONDS);
                    emit("callbacks onStart=" + ((callbacks.get() & 1) != 0) + " onDone=" + ((callbacks.get() & 2) != 0) + " onError=" + ((callbacks.get() & 4) != 0) + " terminal=" + done);
                    emit("engine_pcm_bytes=" + bytes + " nonzero_bytes=" + nonzero + " speaker_output=unmeasured");
                }
            }
            finishWith(Activity.RESULT_OK);
        } catch (Exception e) {
            emit("probe_failure=" + e); finishWith(Activity.RESULT_CANCELED);
        } finally { if (tts != null) tts.shutdown(); }
    }
    private void finishWith(int status) { results.putString("stream", "\n" + log); finish(status, results); }
}
