package local.bmo.companion;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.SpeechService;
import java.io.*;
import java.util.concurrent.*;

/** Detector local de una frase corta. No guarda ni transmite audio. */
final class WakeListener implements AutoCloseable {
    interface Callback { void ready(); void detected(); void failed(); }
    private final Context context;
    private final Callback callback;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService loader=Executors.newSingleThreadExecutor();
    private Model model;
    private Recognizer recognizer;
    private SpeechService service;
    private boolean running;
    private int generation;
    private volatile boolean closed;

    WakeListener(Context context,Callback callback) {
        this.context=context.getApplicationContext(); this.callback=callback;
        loader.execute(()-> {
            try {
                File folder=new File(this.context.getFilesDir(),"wake-es-042");
                File marker=new File(folder,"ready");
                if(!marker.exists()) { copy("vosk-es",folder); try(var out=new FileOutputStream(marker)) { out.write(1); } }
                Model loaded=new Model(folder.getAbsolutePath());
                ui.post(()-> { if(closed) loaded.close(); else { model=loaded; callback.ready(); } });
            } catch(Exception | UnsatisfiedLinkError e) { ui.post(()-> { if(!closed) callback.failed(); }); }
        });
    }
    private void copy(String path,File destination) throws IOException {
        String[] children=context.getAssets().list(path);
        if(children!=null && children.length>0) {
            if(!destination.isDirectory()&&!destination.mkdirs()) throw new IOException("No se pudo preparar el modelo");
            for(String child:children) copy(path+"/"+child,new File(destination,child));
        } else try(InputStream in=context.getAssets().open(path); OutputStream out=new FileOutputStream(destination)) {
            byte[] buffer=new byte[16384]; int n; while((n=in.read(buffer))!=-1) out.write(buffer,0,n);
        }
    }
    boolean start() {
        if(closed||model==null) return false;
        if(running) return true;
        try {
            // BMO/Bimo is an uncommon proper name. Spanish phonetic variants are
            // constrained here; [unk] permits rejecting unrelated speech.
            recognizer=new Recognizer(model,16000f,"[\"hola vemos\",\"hola vimos\",\"hola vivo\",\"[unk]\"]");
            service=new SpeechService(recognizer,16000f);
            final int epoch=++generation;
            running=true;
            boolean started=service.startListening(new org.vosk.android.RecognitionListener() {
                public void onPartialResult(String value) { result(value,"partial",epoch); }
                public void onResult(String value) { result(value,"text",epoch); }
                public void onFinalResult(String value) { }
                public void onError(Exception e) { if(running&&generation==epoch) { stop(); callback.failed(); } }
                public void onTimeout() { }
            });
            if(!started) {stop();callback.failed();return false;}
            return true;
        } catch(Exception | UnsatisfiedLinkError e) { stop(); callback.failed(); return false; }
    }
    private void result(String value,String key,int epoch) {
        if(!running||closed||epoch!=generation) return;
        try {
            String phrase=new JSONObject(value).optString(key).trim();
            if(phrase.equals("hola vemos")||phrase.equals("hola vimos")||phrase.equals("hola vivo")) {
                stop(); callback.detected();
            }
        } catch(Exception ignored) { }
    }
    void stop() {
        generation++;
        running=false;
        if(service!=null) { service.cancel(); service.shutdown(); service=null; }
        if(recognizer!=null) { recognizer.close(); recognizer=null; }
    }
    boolean isRunning() {return running;}
    public void close() {
        closed=true; stop(); if(model!=null) { model.close(); model=null; } loader.shutdownNow();
    }
}
