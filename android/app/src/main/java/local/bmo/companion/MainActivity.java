package local.bmo.companion;

import android.Manifest;
import android.app.*;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.*;
import android.os.*;
import android.speech.*;
import android.speech.tts.*;
import android.telephony.*;
import android.view.*;
import android.widget.EditText;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService voiceWorker = Executors.newSingleThreadExecutor();
    private final JSONArray history = new JSONArray();
    private BmoFace face;
    private final StudyTimer study=new StudyTimer();
    private String displayMode="auto";
    private BmoMenu openedMenu;
    private long lastTelemetryAlert;
    private final BehaviorEngine behavior=new BehaviorEngine(SystemClock.elapsedRealtime(),new Random());
    private PowerManager powerManager;
    private PowerManager.OnThermalStatusChangedListener thermalListener;
    private int thermalStatus;
    private float batteryTemperature=-1;
    private boolean lowPower,oledDark;
    private long mutedUntil;
    private String manualContext="auto",detectedContext="none",contextSource="none",activeContext="none",activeContextSource="none";
    private long contextObservedAt;
    private long lastBehaviorDiagnostics;
    private String lastBehaviorEvent="none";
    private boolean heatNotified;
    private ActivityClient activityClient;
    private ContextContent windowsContent;
    private ContextContent windowsMusic;
    private final ActivityBehavior activityBehavior=new ActivityBehavior();
    private String windowsEvent="",activityError="";
    private int windowsDiagnosticId=-2;
    private long windowsEventObservedAt,windowsEventReceivedAt;
    private final Runnable activityDiagnostic=()-> {if(MainActivity.this.resumed)diagnostics();};
    private final Runnable behaviorTick=new Runnable() {
        public void run() {
            if(!resumed)return;
            refreshPower();
            checkReminder();
            long now=SystemClock.elapsedRealtime();
            String studyEvent=study.tick(now,System.currentTimeMillis());
            if(!studyEvent.isEmpty()) {
                saveStudy();
                if(studyEvent.equals("FOCUS_COMPLETED")||studyEvent.equals("SESSION_COMPLETED"))recordStudy();
                if(!busy&&!speaking&&!listening)face.express(Expression.CELEBRATING,.45f,"nod",2200);
                notice(study.phase.equals("break")?"Concentración completada · tiempo de descanso":"Sesión completada");
            }
            String context=manualContext.equals("auto")?(now-contextObservedAt<20000?detectedContext:"none"):manualContext;
            activeContextSource=manualContext.equals("auto")?(now-contextObservedAt<20000?contextSource:"none"):"user_declared";
            if(manualContext.equals("auto")&&(windowsContent==null||!windowsContent.visible())&&audio.isMusicActive()&&!speaking) {context="music";activeContextSource="android_media_active";}
            activeContext=context;
            face.context(context);
            if(!context.equals("none"))behavior.activity(context);
            behavior.tick(now,Calendar.getInstance().get(Calendar.HOUR_OF_DAY),busy||speaking||listening||conversationOpen||!windowFocused,sleeping);
            face.behavior(behavior.energy,behavior.mood,behavior.curiosity,behavior.enthusiasm,behavior.frequency);
            face.conversation(busy||speaking||listening||conversationOpen||!windowFocused);
            if(now-lastBehaviorDiagnostics>=30000) {lastBehaviorDiagnostics=now;diagnostics();}
            ui.postDelayed(this,2000);
        }
    };
    private TextToSpeech tts;
    private MediaPlayer referencePlayer;
    private File playbackFile;
    private volatile int audioGeneration;
    private final ArrayDeque<SpeechPiece> preparedSpeech=new ArrayDeque<>();
    private final Set<File> pendingSpeechFiles=ConcurrentHashMap.newKeySet();
    private boolean speechDownloadsDone, firstSpeechPlayed;
    private int speechPartsTotal,speechPartsPlayed;
    private volatile int speechFaultFrom=-1;
    private volatile long speechRequestStartedMs;
    private long firstTextMs=-1;
    private boolean parallelSpeech;
    private long responseStartedMs, lastChatMs=-1, lastSpeechPrepareMs=-1, lastFirstAudioMs=-1;
    private volatile HttpURLConnection voiceConnection;
    private static final class SpeechPiece {
        final File file; final int index; final AudioEnvelope envelope;
        SpeechPiece(File file,int index,AudioEnvelope envelope) { this.file=file; this.index=index; this.envelope=envelope; }
    }
    private SpeechRecognizer recognizer;
    private RecognitionListener recognitionListener;
    private int recognitionGeneration,recognitionBusyRetries,recognitionRecoveries,recognitionReadyCount;
    private Runnable recognitionStart;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private TelephonyManager telephony;
    private CallMonitor callMonitor;
    private boolean resumed, busy, listening, sleeping, ttsReady, callActive;
    private volatile HttpURLConnection connection;
    private int generation;
    private String endpoint = "", token = "", lastReply = "Todavía no hemos conversado.";
    private boolean lastReplyTruncated;
    private String status = "Iniciando", voiceName = "No disponible";
    private boolean onDeviceAvailable;
    private WakeListener wakeListener;
    private boolean wakeEnabled, windowFocused, speaking, awaitingQuestion;
    private String wakeStatus="Preparando";
    private int wakeCount;
    private boolean conversationOpen;
    private long followupUntil;
    private final Runnable retryFollowup=()-> {
        if(conversationOpen&&resumed&&windowFocused&&!busy&&!speaking) tap();
    };
    private final Runnable resumeWake=()->maybeStartWake();
    private int voiceStyle;
    private static final String[] VOICE_STYLES={"Aguda y alegre","Suave y pausada","Natural","Compañero curioso · laptop"};
    private String recognitionStatus="Sin iniciar", speechSupport="Por comprobar", speechLanguage="es-US", ttsStatus="Sin reproducir";
    private final Runnable recognitionTimeout=()-> {
        if(listening||conversationOpen) {
            conversationOpen=false; followupUntil=0;
            stopAudio(); recognitionStatus="Tiempo de escucha agotado"; diagnostics(); setFaceMood("idle");
            notice("Di Hola BMO cuando quieras seguir conversando");
            scheduleWake();
        }
    };
    private final Runnable rest = () -> sleep();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setDecorFitsSystemWindows(false);
        brightness(.35f);
        face = new BmoFace(this, this::tap, this::menu,this::faceGesture); setContentView(face);
        restoreStudy();face.tools(study);displayMode=getPreferences(MODE_PRIVATE).getString("display_mode","auto");face.mode(displayMode);
        lowPower=getPreferences(MODE_PRIVATE).getBoolean("low_power",false);
        oledDark=getPreferences(MODE_PRIVATE).getBoolean("oled_dark",false);
        behavior.configure(getPreferences(MODE_PRIVATE).getInt("spontaneity",2),SystemClock.elapsedRealtime());
        getPreferences(MODE_PRIVATE).edit().remove("activity_comments").remove("activity_comment_minutes").apply();
        powerManager=(PowerManager)getSystemService(POWER_SERVICE);
        thermalListener=value->{thermalStatus=value;ui.post(this::refreshPower);};
        face.post(() -> {
            WindowInsetsController controller=face.getWindowInsetsController();
            if(controller!=null) {
                controller.hide(WindowInsets.Type.systemBars());
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        });
        audio = (AudioManager)getSystemService(AUDIO_SERVICE);
        telephony = (TelephonyManager)getSystemService(TELEPHONY_SERVICE);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setOnAudioFocusChangeListener(change -> { if (change < 0) stopAudio(); }, ui).build();
        onDeviceAvailable = SpeechRecognizer.isOnDeviceRecognitionAvailable(this);
        wakeEnabled=getPreferences(MODE_PRIVATE).getBoolean("wake_enabled",true);
        wakeListener=new WakeListener(this,new WakeListener.Callback() {
            public void ready() { wakeStatus="Listo"; diagnostics(); scheduleWake(); }
            public void failed() {
                wakeStatus="Reintentando activación";diagnostics();
                if(resumed&&wakeEnabled) {ui.removeCallbacks(resumeWake);ui.postDelayed(resumeWake,2500);}
            }
            public void detected() {
                if(!resumed||!windowFocused||busy||listening||speaking||!wakeEnabled||!voiceAllowed()) return;
                wakeCount++; wakeStatus="Frase detectada"; wake(); stopAudio(); awaitingQuestion=true;
                status="Te escucho después del saludo"; diagnostics(); speak("¡Aquí estoy! Te escucho.");
            }
        });
        probeRecognition();
        readConnection();
        tts = new TextToSpeech(this, result -> ui.post(() -> configureVoice(result)));
        face.notice("Toca para hablar · mantén pulsado para opciones"); checkConnection();
    }
    private void brightness(float value) {
        WindowManager.LayoutParams p = getWindow().getAttributes();
        if(Math.abs(p.screenBrightness-value)>.001f) {p.screenBrightness = value; getWindow().setAttributes(p);}
    }
    private void readConnection() {
        try {
            JSONObject config = new JSONObject(new String(Files.readAllBytes(new File(getFilesDir(), "connection.json").toPath()), StandardCharsets.UTF_8));
            URI uri = URI.create(config.getString("endpoint"));
            if (!"http".equals(uri.getScheme()) || !"127.0.0.1".equals(uri.getHost()) || uri.getPort()!=8765
                    || uri.getUserInfo()!=null || uri.getQuery()!=null || !(uri.getPath().isEmpty() || uri.getPath().equals("/"))) throw new Exception();
            endpoint="http://127.0.0.1:8765"; token=config.getString("token");
            if(token.length()<32) throw new Exception();
        } catch(Exception e) { endpoint=""; token=""; status="Falta conectar la laptop"; }
    }
    private void configureVoice(int result) {
        if (isDestroyed()) return;
        if(result==TextToSpeech.SUCCESS && tts.getVoices()!=null) {
            Voice selected=tts.getVoices().stream()
                    .filter(v -> "es".equals(v.getLocale().getLanguage()) && !v.isNetworkConnectionRequired())
                    .filter(v -> v.getFeatures()==null || !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))
                    .sorted(Comparator.comparingInt((Voice v) -> ("US".equals(v.getLocale().getCountry())?0:20)
                            +(v.getName().contains("local")?0:10)+(v.getName().contains("esd")?0:1))
                            .thenComparing(Voice::getName)).findFirst().orElse(null);
            if(selected!=null && tts.setVoice(selected)==TextToSpeech.SUCCESS) {
                voiceName=selected.getName(); ttsReady=true;
                if(!getPreferences(MODE_PRIVATE).getBoolean("reference_voice_requested_v1",false)) {
                    getPreferences(MODE_PRIVATE).edit().putInt("voice_style",3).putBoolean("reference_voice_requested_v1",true).apply();
                }
                voiceStyle=Math.max(0,Math.min(3,getPreferences(MODE_PRIVATE).getInt("voice_style",3)));
                applyVoiceStyle();
                tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            }
        }
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            public void onStart(String id) { if(id.equals("voice-sample")) return; ui.post(() -> { ttsStatus="Reproduciendo"; diagnostics(); if(resumed&&!sleeping) setFaceMood("speaking"); }); }
            public void onDone(String id) { if(id.equals("voice-sample")) return; ui.post(() -> { ttsStatus="Reproducción completada"; diagnostics(); finishSpeaking(); }); }
            public void onError(String id) { if(id.equals("voice-sample")) return; ui.post(() -> { ttsStatus="Error de reproducción"; diagnostics(); finishSpeaking(); notice("No pude reproducir la voz"); }); }
        }); diagnostics(); scheduleWake();
    }
    private void applyVoiceStyle() {
        float[] pitch={1.45f,1.25f,1.0f}, rate={1.04f,.9f,1.0f};
        int nativeStyle=Math.min(2,voiceStyle);
        tts.setPitch(pitch[nativeStyle]); tts.setSpeechRate(rate[nativeStyle]);
    }
    private void chooseVoice() {
        if(!ttsReady) { notice("No hay voz española local disponible"); return; }
        new AlertDialog.Builder(this).setTitle("Prueba una voz para BMO")
                .setSingleChoiceItems(VOICE_STYLES,voiceStyle,(dialog,which)-> {
                    voiceStyle=which; getPreferences(MODE_PRIVATE).edit().putInt("voice_style",which).apply();
                    applyVoiceStyle(); diagnostics(); dialog.dismiss();
                    speak("¡Hola! Soy BMO. ¿Qué aventura vamos a vivir hoy?");
                }).setNegativeButton("Cancelar",null).show();
    }
    private void finishSpeaking() {
        speaking=false;
        face.clearAudio();
        audio.abandonAudioFocusRequest(focus);
        if(resumed&&!sleeping&&!busy&&!listening) setFaceMood("idle");
        if((awaitingQuestion||conversationOpen)&&resumed&&voiceAllowed()) {
            awaitingQuestion=false; conversationOpen=true;
            followupUntil=SystemClock.elapsedRealtime()+15500;
            ui.postDelayed(retryFollowup,500);
        } else scheduleWake();
        diagnostics();
    }
    private void speak(String text) {
        if(isMuted()) {notice("Silencio temporal · puedes leer la respuesta en opciones");finishSpeaking();return;}
        if(!resumed||sleeping||!ttsReady||!voiceAllowed()) { awaitingQuestion=false; scheduleWake(); return; }
        if(wakeListener!=null) wakeListener.stop();
        if(voiceStyle==3) { speakReference(text); return; }
        speakNative(text);
    }
    private void speakNative(String text) {
        if(audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            speaking=true;
            if(tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"reply-"+generation)==TextToSpeech.ERROR) finishSpeaking();
        } else { speaking=false; conversationOpen=false; awaitingQuestion=false; scheduleWake(); }
    }
    private void speakReference(String text) {
        final List<String> parts=new ArrayList<>();
        int request=beginReference();
        for(String part:SpeechParts.split(text)) enqueueReference(request,parts,part);
        endReference(request,parts);
    }
    private int beginReference() {
        final int request=++audioGeneration;
        speechPartsTotal=0; speechPartsPlayed=0;
        clearPreparedSpeech(); speechDownloadsDone=false; firstSpeechPlayed=false; speechFaultFrom=-1;
        speaking=true; ttsStatus="Generando voz de referencia"; diagnostics(); setFaceMood("thinking");
        return request;
    }
    private void enqueueReference(int request,List<String> parts,String text) {
        if(request!=audioGeneration) return;
        final int partIndex=parts.size();parts.add(text);speechPartsTotal=parts.size();
        if(speechFaultFrom>=0) return;
        voiceWorker.execute(()-> {
                if(request!=audioGeneration||speechFaultFrom>=0) return;
                if(partIndex==0&&responseStartedMs>0&&conversationOpen&&!awaitingQuestion)
                    speechRequestStartedMs=SystemClock.elapsedRealtime();
                long started=SystemClock.elapsedRealtime();
                try {
                HttpURLConnection conn=(HttpURLConnection)URI.create(endpoint+"/speech").toURL().openConnection();
                voiceConnection=conn;
                byte[] bytes;
                try {
                    conn.setConnectTimeout(5000); conn.setReadTimeout(240000); conn.setRequestMethod("POST");
                    conn.setInstanceFollowRedirects(false); conn.setDoOutput(true);
                    conn.setRequestProperty("Authorization","Bearer "+token);
                    conn.setRequestProperty("Content-Type","application/json; charset=utf-8");
                    byte[] body=new JSONObject().put("text",text).toString().getBytes(StandardCharsets.UTF_8);
                    conn.setFixedLengthStreamingMode(body.length);
                    try(var out=conn.getOutputStream()) { out.write(body); }
                    if(conn.getResponseCode()!=200) throw new IOException("Voz no disponible");
                    try(var in=conn.getInputStream(); var buffer=new ByteArrayOutputStream()) {
                        byte[] chunk=new byte[8192]; int n;
                        while((n=in.read(chunk))!=-1) { buffer.write(chunk,0,n); if(buffer.size()>4000000) throw new IOException("Audio demasiado largo"); }
                        bytes=buffer.toByteArray();
                    }
                } finally { conn.disconnect(); if(voiceConnection==conn) voiceConnection=null; }
                File file=File.createTempFile("bmo-voice-",".wav",getCacheDir());
                pendingSpeechFiles.add(file);
                try {Files.write(file.toPath(),bytes);} catch(Exception e) {
                    pendingSpeechFiles.remove(file);file.delete();throw e;
                }
                if(request!=audioGeneration) {pendingSpeechFiles.remove(file);file.delete();return;}
                final long preparedMs=SystemClock.elapsedRealtime()-started;
                AudioEnvelope parsed;
                try {parsed=AudioEnvelope.read(bytes);} catch(IOException ignored) {parsed=null;}
                final AudioEnvelope envelope=parsed;
                ui.post(()-> {
                    pendingSpeechFiles.remove(file);
                    if(request!=audioGeneration||!resumed||sleeping||!voiceAllowed()||(speechFaultFrom>=0&&partIndex>=speechFaultFrom)) { file.delete(); return; }
                    if(partIndex==0) lastSpeechPrepareMs=preparedMs;
                    preparedSpeech.addLast(new SpeechPiece(file,partIndex,envelope));
                    playNextSpeech(request,parts);
                });
                } catch(Exception e) {
                    ui.post(()-> {
                        if(request!=audioGeneration||!resumed||sleeping) return;
                        speechFaultFrom=speechFaultFrom<0?partIndex:Math.min(speechFaultFrom,partIndex);
                        playNextSpeech(request,parts);
                    });
                }
        });
    }
    private void endReference(int request,List<String> parts) {
        voiceWorker.execute(()-> {
            ui.post(()-> { if(request==audioGeneration) { speechDownloadsDone=true; playNextSpeech(request,parts); } });
        });
    }
    private void playNextSpeech(int request,List<String> parts) {
        if(request!=audioGeneration||!resumed||sleeping||!voiceAllowed()||referencePlayer!=null) return;
        SpeechPiece piece=preparedSpeech.pollFirst();
        if(piece==null) {
            if(!speechDownloadsDone) {
                ttsStatus="Generando voz de referencia"; setFaceMood("thinking"); face.persistentNotice("Estoy preparando mi voz…"); return;
            }
            if(speechFaultFrom>=0) {
                String tail=String.join(" ",parts.subList(speechFaultFrom,parts.size()));speechFaultFrom=-1;
                ttsStatus="Referencia no disponible; voz del teléfono"; diagnostics();
                notice("No pude completar mi voz; seguiré con la voz del teléfono"); speakNative(tail); return;
            }
            ttsStatus="Reproducción de referencia completada"; diagnostics(); finishSpeaking(); return;
        }
        try {
            playbackFile=piece.file; referencePlayer=new MediaPlayer();
            referencePlayer.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            referencePlayer.setDataSource(piece.file.getAbsolutePath());
            referencePlayer.setOnPreparedListener(player-> {
                if(request!=audioGeneration||!resumed||sleeping||!voiceAllowed()) { stopAudio(); return; }
                if(audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                    if(!firstSpeechPlayed) {
                        firstSpeechPlayed=true;
                        if(responseStartedMs>0&&conversationOpen&&!awaitingQuestion) lastFirstAudioMs=SystemClock.elapsedRealtime()-responseStartedMs;
                    }
                    ttsStatus="Reproduciendo voz de referencia"; face.audio(piece.envelope,player::getCurrentPosition);
                    diagnostics(); face.notice(""); setFaceMood("speaking"); player.start();
                } else { stopAudio(); conversationOpen=false; scheduleWake(); }
            });
            referencePlayer.setOnCompletionListener(player-> {
                if(request!=audioGeneration||player!=referencePlayer) return;
                speechPartsPlayed++;
                clearReferencePlayer(); playNextSpeech(request,parts);
            });
            referencePlayer.setOnErrorListener((player,what,extra)-> {
                if(request!=audioGeneration||player!=referencePlayer) return true;
                fallbackSpeech(parts,piece.index); return true;
            });
            referencePlayer.prepareAsync();
        } catch(Exception e) { fallbackSpeech(parts,piece.index); }
    }
    private void fallbackSpeech(List<String> parts,int from) {
        speechFaultFrom=speechFaultFrom<0?from:Math.min(speechFaultFrom,from);
        HttpURLConnection conn=voiceConnection; if(conn!=null) conn.disconnect();
        clearReferencePlayer(); clearPreparedSpeech();
        playNextSpeech(audioGeneration,parts);
    }
    private void clearPreparedSpeech() {
        while(!preparedSpeech.isEmpty()) preparedSpeech.removeFirst().file.delete();
    }
    private void clearReferencePlayer() {
        face.clearAudio();
        if(referencePlayer!=null) { referencePlayer.release(); referencePlayer=null; }
        if(playbackFile!=null) { playbackFile.delete(); playbackFile=null; }
    }
    private void scheduleWake() { ui.removeCallbacks(resumeWake); ui.postDelayed(resumeWake,900); }
    private void maybeStartWake() {
        if(wakeListener==null||!resumed||!windowFocused||!wakeEnabled||busy||listening||speaking||awaitingQuestion||conversationOpen||!ttsReady
                ||checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED||!voiceAllowed()) return;
        if(wakeListener.start()) { wakeStatus="Esperando Hola BMO"; diagnostics(); }
    }
    private void toggleWake() {
        wakeEnabled=!wakeEnabled; getPreferences(MODE_PRIVATE).edit().putBoolean("wake_enabled",wakeEnabled).apply();
        if(!wakeEnabled&&wakeListener!=null) wakeListener.stop();
        wakeStatus=wakeEnabled?"Activación habilitada":"Activación pausada"; diagnostics();
        notice(wakeEnabled?"Di Hola BMO (Bimo), espera el saludo y luego habla":"Activación por voz pausada"); scheduleWake();
    }
    private boolean voiceAllowed() {
        if(checkSelfPermission(Manifest.permission.READ_PHONE_STATE)!=PackageManager.PERMISSION_GRANTED) return false;
        try { return !callActive && telephony.getCallState()==TelephonyManager.CALL_STATE_IDLE && audio.getMode()==AudioManager.MODE_NORMAL; }
        catch(SecurityException e) { return false; }
    }
    private Intent speechIntent() {
        Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,speechLanguage);
        intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
        return intent;
    }
    private void probeRecognition() {
        if(!onDeviceAvailable || Build.VERSION.SDK_INT<33) return;
        SpeechRecognizer probe=SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
        probe.checkRecognitionSupport(speechIntent(),getMainExecutor(),new RecognitionSupportCallback() {
            public void onSupportResult(RecognitionSupport support) {
                speechSupport="Instalados: "+support.getInstalledOnDeviceLanguages()+"; pendientes: "+support.getPendingOnDeviceLanguages();
                for(String language:support.getInstalledOnDeviceLanguages()) {
                    if(language.toLowerCase(Locale.ROOT).startsWith("es")) { speechLanguage=language; break; }
                }
                diagnostics(); probe.destroy();
            }
            public void onError(int error) { speechSupport="Consulta no disponible ("+error+")"; diagnostics(); probe.destroy(); }
        });
    }
    private void tap() {
        if(sleeping) wake(); touch();
        if(busy) { notice("Estoy pensando; un momento"); return; }
        if(speaking&&ttsStatus.equals("Generando voz de referencia")) { face.persistentNotice("Estoy preparando mi voz…"); return; }
        if(listening) { conversationOpen=false; stopAudio(); setFaceMood("idle"); scheduleWake(); return; }
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.READ_PHONE_STATE)!=PackageManager.PERMISSION_GRANTED) {
            new AlertDialog.Builder(this).setTitle("Conversar por voz")
                    .setMessage("BMO necesita el micrófono para escucharte y el estado de llamadas para detenerse cuando entre una llamada. El dictado será solo en el teléfono. También puedes conversar por texto.")
                    .setPositiveButton("Continuar",(d,n)->requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO,Manifest.permission.READ_PHONE_STATE},8))
                    .setNegativeButton("Usar texto",(d,n)->write()).show(); return;
        }
        monitorCalls(); if(!voiceAllowed()) { notice("La voz está pausada durante llamadas"); return; }
        if(!onDeviceAvailable) { notice("Dictado local no disponible; puedes escribir y oír la respuesta"); write(); return; }
        stopAudio();
        if(!conversationOpen) { conversationOpen=true; recognitionBusyRetries=0;followupUntil=SystemClock.elapsedRealtime()+15000; }
        if(SystemClock.elapsedRealtime()>=followupUntil) { conversationOpen=false; scheduleWake(); return; }
        final int epoch=++recognitionGeneration;
        final SpeechRecognizer session=SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
        recognizer=session;
        recognitionListener=new RecognitionListener() {
                private boolean current() {return resumed&&recognitionGeneration==epoch&&recognizer==session&&listening;}
                public void onReadyForSpeech(Bundle p) {
                    if(!current())return;recognitionBusyRetries=0;recognitionReadyCount++;
                    recognitionStatus="Escuchando";status="Te escucho"; diagnostics();setFaceMood("listening");notice("Te escucho");
                }
                public void onBeginningOfSpeech() {
                    if(!current())return;
                    // A question begun within the window may finish after the deadline.
                    ui.removeCallbacks(recognitionTimeout); ui.postDelayed(recognitionTimeout,30000);
                }
                public void onRmsChanged(float v) { }
                public void onBufferReceived(byte[] b) { }
                public void onEndOfSpeech() {if(current()) {recognitionStatus="Procesando audio local";diagnostics();setFaceMood("thinking");}}
                public void onError(int error) {
                    if(!current())return;
                    listening=false;releaseRecognition(false);ui.removeCallbacks(recognitionTimeout);recognitionStatus="Error de reconocimiento "+error;
                    if(error==SpeechRecognizer.ERROR_RECOGNIZER_BUSY&&recognitionBusyRetries<2&&conversationOpen&&resumed&&windowFocused&&SystemClock.elapsedRealtime()<followupUntil) {
                        recognitionBusyRetries++;recognitionRecoveries++;recognitionStatus="Recuperando micrófono ocupado";
                        setFaceMood("listening");notice("Un momento; estoy recuperando el micrófono");diagnostics();
                        ui.removeCallbacks(retryFollowup);ui.postDelayed(retryFollowup,450L*recognitionBusyRetries);return;
                    }
                    if((error==SpeechRecognizer.ERROR_SPEECH_TIMEOUT||error==SpeechRecognizer.ERROR_NO_MATCH)
                            &&conversationOpen&&SystemClock.elapsedRealtime()<followupUntil&&resumed&&windowFocused) {
                        recognitionStatus="Esperando tu siguiente pregunta"; diagnostics();
                        ui.postDelayed(retryFollowup,350); return;
                    }
                    conversationOpen=false;
                    diagnostics(); setFaceMood(sleeping?"sleep":"idle");
                    if(resumed&&!sleeping)notice(error==SpeechRecognizer.ERROR_RECOGNIZER_BUSY?"El micrófono sigue ocupado. Di Hola BMO para volver a intentar.":"No pude escucharte ("+error+"). Puedes escribir desde opciones.");
                    scheduleWake();
                }
                public void onResults(Bundle results) {
                    if(!current())return;
                    listening=false;releaseRecognition(false);ui.removeCallbacks(recognitionTimeout);recognitionStatus="Texto recibido";diagnostics();
                    ArrayList<String> values=results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(resumed&&!sleeping&&voiceAllowed()&&values!=null&&!values.isEmpty()) ask(values.get(0));
                    else setFaceMood("idle");
                }
                public void onPartialResults(Bundle b) { }
                public void onEvent(int t,Bundle b) { }
            };
        session.setRecognitionListener(recognitionListener);
        listening=true;recognitionStatus="Preparando micrófono local";diagnostics();setFaceMood("listening");
        recognitionStart=()-> {
            recognitionStart=null;
            if(!resumed||!windowFocused||!listening||recognitionGeneration!=epoch||recognizer!=session)return;
            ui.postDelayed(recognitionTimeout,Math.max(1,followupUntil-SystemClock.elapsedRealtime()));
            try {session.startListening(speechIntent());}
            catch(RuntimeException e) {listening=false;releaseRecognition(true);conversationOpen=false;setFaceMood("idle");notice("Dictado local no disponible");scheduleWake();}
        };
        // cancel/destroy son mensajes asíncronos hacia Android. No reutilizar esa sesión de inmediato.
        ui.postDelayed(recognitionStart,350);
    }
    private void releaseRecognition(boolean cancel) {
        recognitionGeneration++;
        if(recognitionStart!=null) {ui.removeCallbacks(recognitionStart);recognitionStart=null;}
        SpeechRecognizer previous=recognizer;recognizer=null;recognitionListener=null;
        if(previous!=null) {if(cancel)previous.cancel();previous.destroy();}
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results); monitorCalls(); diagnostics();
        if(code==8) {
            notice("Toca para hablar; también puedes usar texto");
            if(results.length==2 && results[0]==PackageManager.PERMISSION_GRANTED && results[1]==PackageManager.PERMISSION_GRANTED)
                ui.postDelayed(()-> { if(resumed) tap(); },500);
        }
    }
    private final class CallMonitor extends TelephonyCallback implements TelephonyCallback.CallStateListener {
        public void onCallStateChanged(int state) {
            callActive=state!=TelephonyManager.CALL_STATE_IDLE;
            if(callActive) { conversationOpen=false; stopAudio(); setFaceMood("sleep"); notice("Voz pausada por llamada"); }
            else if(resumed&&!sleeping&&!busy) { setFaceMood("idle"); scheduleWake(); }
        }
    }
    private void monitorCalls() {
        if(callMonitor==null&&resumed&&checkSelfPermission(Manifest.permission.READ_PHONE_STATE)==PackageManager.PERMISSION_GRANTED) {
            callMonitor=new CallMonitor(); telephony.registerTelephonyCallback(getMainExecutor(),callMonitor);
        }
    }
    private JSONObject message(String role,String content) throws Exception { return new JSONObject().put("role",role).put("content",content); }
    private JSONObject http(String path,JSONObject body) throws Exception {
        HttpURLConnection conn=(HttpURLConnection)URI.create(endpoint+path).toURL().openConnection(); connection=conn;
        try {
            conn.setConnectTimeout(5000); conn.setReadTimeout(110000); conn.setRequestProperty("Authorization","Bearer "+token);
            conn.setInstanceFollowRedirects(false);
            if(body!=null) {
                conn.setRequestMethod("POST"); conn.setDoOutput(true); conn.setRequestProperty("Content-Type","application/json; charset=utf-8");
                byte[] data=body.toString().getBytes(StandardCharsets.UTF_8); conn.setFixedLengthStreamingMode(data.length);
                try(var out=conn.getOutputStream()) { out.write(data); }
            }
            int code=conn.getResponseCode();
            if(code!=200) throw new Exception("Conexión fallida: "+code);
            try(var in=conn.getInputStream()) {
                ByteArrayOutputStream buffer=new ByteArrayOutputStream();
                byte[] chunk=new byte[1024]; int count;
                while((count=in.read(chunk))!=-1) {
                    buffer.write(chunk,0,count);
                    if(buffer.size()>32000) throw new Exception("Respuesta demasiado larga");
                }
                byte[] data=buffer.toByteArray();
                return new JSONObject(new String(data,StandardCharsets.UTF_8));
            }
        } finally { conn.disconnect(); if(connection==conn) connection=null; }
    }
    private void checkConnection() {
        if(endpoint.isEmpty()) { diagnostics(); return; }
        worker.execute(()-> {
            boolean ok; try { ok="ok".equals(http("/health",null).getString("status")); } catch(Exception e) { ok=false; }
            final boolean connected=ok;
            ui.post(()-> { status=connected?"Laptop conectada por USB":"Laptop sin conexión";
                if(resumed&&!connected&&!sleeping)face.express(Expression.WORRIED,.7f,"none",5000);diagnostics(); });
        });
    }
    private void ask(String text) {
        if(!resumed||busy||sleeping) return; text=text.trim(); if(text.isEmpty()) return;
        if(text.length()>1000) { notice("Escribe un mensaje más corto"); return; }
        if(toolCommand(text))return;
        if(endpoint.isEmpty()) { notice("Conecta BMO con la laptop primero"); return; }
        stopAudio(); conversationOpen=true; touch(); behavior.interaction(SystemClock.elapsedRealtime());
        face.express(Expression.NEUTRAL,.5f,"none",0);busy=true; setFaceMood("thinking"); notice("Estoy pensando…");
        responseStartedMs=SystemClock.elapsedRealtime(); lastChatMs=-1; lastSpeechPrepareMs=-1; lastFirstAudioMs=-1;
        firstTextMs=-1;speechRequestStartedMs=0;parallelSpeech=false;
        final int request=++generation; final JSONArray pending=new JSONArray();
        try {
            int size=0,begin=history.length();
            for(int i=history.length()-2;i>=0;i-=2) {
                int pair=history.getJSONObject(i).getString("content").length()+history.getJSONObject(i+1).getString("content").length();
                if(size+pair>3500||history.length()-i>6) break; size+=pair; begin=i;
            }
            for(int i=begin;i<history.length();i++) pending.put(history.getJSONObject(i));
            pending.put(message("user",text));
        } catch(Exception e) { busy=false; setFaceMood("error"); return; }
        final String userText=text;
        if(voiceStyle==3&&ttsReady&&voiceAllowed()&&!isMuted()) {
            askStream(request,pending,userText);
            return;
        }
        worker.execute(()-> {
            try {
                JSONObject result=http("/chat",new JSONObject().put("messages",pending)); String reply=result.getString("reply");
                ui.post(()-> {
                    if(!resumed||request!=generation) return;
                    busy=false; lastReply=reply;
                    lastReplyTruncated=result.optBoolean("truncated");
                    lastChatMs=SystemClock.elapsedRealtime()-responseStartedMs;
                    try { history.put(message("user",userText)); history.put(message("assistant",reply));
                        while(history.length()>8) history.remove(0); } catch(Exception ignored) { }
                    status="Respuesta recibida"; setFaceMood("idle"); applyExpression(result.optJSONObject("expression")); touch();
                    notice(result.optBoolean("truncated")?"Respuesta recortada; consulta opciones":"Respuesta lista · mantén pulsado para leer");
                    diagnostics(); speak(reply);
                });
            } catch(Exception e) {
                ui.post(()-> {
                    if(!resumed||request!=generation) return;
                    busy=false; conversationOpen=false; status="Sin respuesta de la laptop"; setFaceMood("error");
                    notice("No pude conectar; revisa el cable y el servidor"); diagnostics();
                    scheduleWake();
                });
            }
        });
    }
    private void askStream(int request,JSONArray pending,String userText) {
        final List<String> parts=new ArrayList<>();
        final int voiceRequest=beginReference();
        face.persistentNotice("Estoy pensando…");
        worker.execute(()-> {
            boolean complete=false;
            try {
                HttpURLConnection conn=(HttpURLConnection)URI.create(endpoint+"/chat_stream").toURL().openConnection();
                connection=conn;
                try {
                    conn.setConnectTimeout(5000);conn.setReadTimeout(110000);conn.setRequestMethod("POST");conn.setDoOutput(true);
                    conn.setInstanceFollowRedirects(false);conn.setRequestProperty("Authorization","Bearer "+token);
                    conn.setRequestProperty("Content-Type","application/json; charset=utf-8");
                    byte[] body=new JSONObject().put("messages",pending).toString().getBytes(StandardCharsets.UTF_8);
                    conn.setFixedLengthStreamingMode(body.length);
                    try(var out=conn.getOutputStream()) {out.write(body);}
                    if(conn.getResponseCode()!=200) throw new IOException("Texto no disponible");
                    try(var in=new BufferedReader(new InputStreamReader(conn.getInputStream(),StandardCharsets.UTF_8))) {
                        String line;int expected=0;
                        while((line=in.readLine())!=null) {
                            if(line.length()>32000) throw new IOException("Respuesta demasiado larga");
                            JSONObject event=new JSONObject(line);String type=event.optString("type");
                            if(type.equals("error")) throw new IOException("Respuesta interrumpida");
                            if(type.equals("part")) {
                                if(event.getInt("index")!=expected++) throw new IOException("Orden de voz inválido");
                                String part=event.getString("text");
                                if(part.isBlank()||part.length()>500) throw new IOException("Fragmento inválido");
                                ui.post(()-> {
                                    if(!resumed||request!=generation||voiceRequest!=audioGeneration) return;
                                    if(firstTextMs<0) {firstTextMs=SystemClock.elapsedRealtime()-responseStartedMs;face.persistentNotice("Estoy preparando mi voz…");}
                                    enqueueReference(voiceRequest,parts,part);
                                });
                            } else if(type.equals("done")) {
                                complete=true;String reply=event.getString("reply");boolean truncated=event.optBoolean("truncated");
                                ui.post(()-> {
                                    if(!resumed||request!=generation) return;
                                    busy=false;lastReply=reply;lastReplyTruncated=truncated;lastChatMs=SystemClock.elapsedRealtime()-responseStartedMs;
                                    parallelSpeech=speechRequestStartedMs>0&&speechRequestStartedMs-responseStartedMs<lastChatMs;
                                    try {history.put(message("user",userText));history.put(message("assistant",reply));
                                        while(history.length()>8)history.remove(0);} catch(Exception ignored) { }
                                    status="Respuesta recibida";applyExpression(event.optJSONObject("expression"));touch();diagnostics();
                                    if(truncated)notice("Respuesta recortada; consulta la última respuesta en opciones");
                                    if(voiceRequest==audioGeneration) endReference(voiceRequest,parts);
                                    else if(!speaking) scheduleWake();
                                });
                                break;
                            }
                        }
                    }
                    if(!complete) throw new IOException("Respuesta incompleta");
                } finally {conn.disconnect();if(connection==conn)connection=null;}
            } catch(Exception e) {
                ui.post(()-> {
                    if(!resumed||request!=generation) return;
                    busy=false;conversationOpen=false;stopAudio();status="Respuesta interrumpida";
                    setFaceMood("error");notice("No pude completar la respuesta; revisa la conexión y vuelve a intentarlo");diagnostics();scheduleWake();
                });
            }
        });
    }
    private void write() {
        if(busy) { notice("Espera a que termine la respuesta"); return; } stopAudio();
        EditText input=new EditText(this); input.setHint("Escribe a BMO…"); input.setSingleLine(false); input.setMaxLines(4);
        new AlertDialog.Builder(this).setTitle("Hablar con BMO").setView(input)
                .setPositiveButton("Enviar",(d,n)->ask(input.getText().toString())).setNegativeButton("Cancelar",null).show();
    }
    private void menu() {
        if(sleeping)wake();touch();conversationOpen=false;stopAudio();setFaceMood("idle");
        BmoMenu menu=new BmoMenu(this,(windowsContent!=null&&windowsContent.connected?"Laptop conectada":"Sin conexión con la laptop")+" · Reacciones silenciosas",()-> {
            if(resumed&&!sleeping&&!busy&&!speaking)setFaceMood("idle");scheduleWake();
        });
        menu.section(true,"TU ESPACIO");
        menu.mode("Automático","Según tu actividad",displayMode.equals("auto"),()->setDisplayMode("auto"));
        menu.mode("Música","Volver a tu música",displayMode.equals("music"),()->setDisplayMode("music"));
        menu.mode("Concentración","Estudio y descanso",displayMode.equals("study"),this::studySettings);
        menu.mode("Monitoreo","Datos de la laptop",displayMode.equals("monitor"),()->setDisplayMode("monitor"));
        menu.mode("Reloj","Hora y fecha",displayMode.equals("clock"),()->setDisplayMode("clock"));
        menu.mode("Programación","Sesión del editor",displayMode.equals("programming"),()->setDisplayMode("programming"));
        menu.section(false,"CONVERSACIÓN");
        menu.item(false,"↗","Escribir a BMO","",false,()->menuAction(0));
        menu.item(false,"≡","Leer última respuesta","",false,()->menuAction(1));
        menu.item(false,"↻","Nueva conversación","",false,()->menuAction(5));
        menu.section(false,"PREFERENCIAS");
        menu.item(false,"✧","Comportamiento y pantalla","Animaciones automáticas y ahorro",false,()->menuAction(9));
        menu.item(false,"♪","Voz personalizada","",false,()->menuAction(2));
        menu.item(false,"○",wakeEnabled?"Pausar Hola BMO":"Activar Hola BMO","",false,()->menuAction(3));
        menu.item(false,"◷","Recordatorios locales","",false,()->menuAction(11));
        menu.item(false,"⋯","Herramientas y estado","Conexión, diagnóstico y laboratorio",false,this::moreTools);
        menu.item(false,"☾","Descansar","",false,()->menuAction(6));
        menu.item(false,"×","Cerrar BMO","",false,()->menuAction(7));
        openedMenu=menu;menu.show();
    }
    private void moreTools() {
        BmoMenu tools=new BmoMenu(this,"Herramientas locales",this::scheduleWake);
        tools.section(true,"DIAGNÓSTICO");
        tools.item(true,"◎","Estado y conexión","",false,()->menuAction(4));
        tools.item(true,"⌁","Diagnóstico de Windows","",false,()->menuAction(12));
        tools.item(true,"◌","Estados internos","",false,()->menuAction(10));
        tools.section(false,"LABORATORIO");
        tools.item(false,"✧","Laboratorio de expresiones","Opcional; BMO se anima por sí mismo",false,()->menuAction(8));
        tools.item(false,"◴","Registro de estudio","Sesiones completadas en este dispositivo",false,this::studyHistory);
        openedMenu=tools;tools.show();
    }
    private void menuAction(int n) {
                    switch(n) {
                        case 0 -> write();
                        case 1 -> new AlertDialog.Builder(this).setTitle("BMO dice").setMessage(lastReply+(lastReplyTruncated?"\n\nEsta respuesta quedó recortada.":"")).setPositiveButton("Listo",null).show();
                        case 2 -> chooseVoice();
                        case 3 -> toggleWake();
                        case 4 -> { checkConnection(); new AlertDialog.Builder(this).setTitle("Estado")
                                .setMessage(status+"\n\nDictado local: "+(onDeviceAvailable?"servicio disponible; español por comprobar":"no disponible")
                                        +"\n"+recognitionStatus+"\n"+speechSupport+"\n"+wakeStatus
                                        +"\nVoz española sin conexión: "+(ttsReady?"disponible":"no disponible")
                                        +"\n\nDi Hola BMO (Bimo) con la app abierta. Espera el saludo y luego haz tu pregunta.\nSin cámara ni memoria permanente.")
                                .setPositiveButton("Listo",null).show(); }
                        case 5 -> { if(!busy) { while(history.length()>0) history.remove(0); lastReply="Nueva conversación."; notice("Empecemos de nuevo"); } }
                        case 6 -> sleep(); case 7 -> finish();
                        case 8 -> startActivity(new Intent(this,ExpressionLabActivity.class));
                        case 9 -> behaviorSettings();
                        case 10 -> activitySettings();
                        case 11 -> reminderSettings();
                        case 12 -> startActivity(new Intent(this,ActivityDiagnosticActivity.class));
                    }
    }
    private void setDisplayMode(String value) {
        if(!Set.of("auto","clock","monitor","programming","study","music").contains(value))return;
        displayMode=value;face.mode(value);getPreferences(MODE_PRIVATE).edit().putString("display_mode",value).apply();
        refreshVisibleContent();
        if(sleeping)wake();touch();diagnostics();
    }
    private void restoreStudy() {
        var prefs=getPreferences(MODE_PRIVATE);
        study.restore(prefs.getString("study_phase","idle"),prefs.getString("study_topic","Estudio"),prefs.getInt("study_focus",25),prefs.getInt("study_break",5),
            prefs.getInt("study_completed",0),prefs.getLong("study_deadline",0),prefs.getLong("study_pause",0),SystemClock.elapsedRealtime(),System.currentTimeMillis());
    }
    private void saveStudy() {
        getPreferences(MODE_PRIVATE).edit().putString("study_phase",study.phase).putString("study_topic",study.topic)
            .putInt("study_focus",study.focusMinutes).putInt("study_break",study.breakMinutes).putInt("study_completed",study.completed)
            .putLong("study_deadline",study.savedDeadline()).putLong("study_pause",study.savedPause()).apply();
    }
    private void recordStudy() {
        try {
            JSONArray history=new JSONArray(getPreferences(MODE_PRIVATE).getString("study_history","[]"));
            history.put(new JSONObject().put("topic",study.topic).put("minutes",study.focusMinutes).put("at",System.currentTimeMillis()));
            while(history.length()>30)history.remove(0);
            getPreferences(MODE_PRIVATE).edit().putString("study_history",history.toString()).apply();
        }catch(JSONException ignored) { }
    }
    private void studyHistory() {
        StringBuilder message=new StringBuilder();
        try {
            JSONArray list=new JSONArray(getPreferences(MODE_PRIVATE).getString("study_history","[]"));
            var date=java.time.format.DateTimeFormatter.ofPattern("d MMM · HH:mm",java.util.Locale.forLanguageTag("es-GT")).withZone(ClockModel.ZONE);
            for(int i=list.length()-1;i>=0;i--) {JSONObject item=list.getJSONObject(i);message.append(date.format(java.time.Instant.ofEpochMilli(item.getLong("at")))).append("  ").append(item.optString("topic")).append(" · ").append(item.optInt("minutes")).append(" min\n\n");}
        }catch(JSONException ignored) { }
        new AlertDialog.Builder(this).setTitle("Sesiones completadas").setMessage(message.length()==0?"Todavía no has completado una sesión de concentración.":message.toString()).setPositiveButton("Listo",null).show();
    }
    private void studySettings() {
        setDisplayMode("study");
        if(study.active()) {
            new AlertDialog.Builder(this).setTitle(study.topic).setMessage("Sesión de "+study.focusMinutes+" minutos · descanso de "+study.breakMinutes+" minutos")
                .setPositiveButton(study.phase.startsWith("paused_")?"Continuar":"Pausar",(d,n)-> {
                    if(study.phase.startsWith("paused_"))study.resume(SystemClock.elapsedRealtime(),System.currentTimeMillis());else study.pause(SystemClock.elapsedRealtime());saveStudy();
                }).setNeutralButton("Terminar sesión",(d,n)-> {study.stop();saveStudy();})
                .setNegativeButton("Volver",null).show();return;
        }
        android.widget.LinearLayout form=new android.widget.LinearLayout(this);form.setOrientation(android.widget.LinearLayout.VERTICAL);form.setPadding(32,8,32,8);
        EditText topic=new EditText(this);topic.setHint("Tema de estudio");topic.setText(study.topic);topic.setSingleLine(true);form.addView(topic);
        android.widget.TextView label=new android.widget.TextView(this);label.setText("Concentración (1–180 minutos)");form.addView(label);
        EditText focus=new EditText(this);focus.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);focus.setText(Integer.toString(study.focusMinutes));form.addView(focus);
        android.widget.TextView restLabel=new android.widget.TextView(this);restLabel.setText("Descanso (1–60 minutos)");form.addView(restLabel);
        EditText restMinutes=new EditText(this);restMinutes.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);restMinutes.setText(Integer.toString(study.breakMinutes));form.addView(restMinutes);
        new AlertDialog.Builder(this).setTitle("Tu siguiente sesión").setView(form).setPositiveButton("Comenzar",(d,n)-> {
            try {
                int f=Integer.parseInt(focus.getText().toString()),b=Integer.parseInt(restMinutes.getText().toString());
                if(f<1||f>180||b<1||b>60)throw new NumberFormatException();
                study.start(topic.getText().toString(),f,b,SystemClock.elapsedRealtime(),System.currentTimeMillis());saveStudy();touch();
            }catch(NumberFormatException e) {notice("Elige concentración de 1–180 min y descanso de 1–60 min");}
        }).setNeutralButton("Ver registro",(d,n)->studyHistory()).setNegativeButton("Volver",null).show();
    }
    private boolean toolCommand(String raw) {
        String text=java.text.Normalizer.normalize(raw,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).replaceAll("[¿?¡!.,]","").trim();
        String mode=switch(text) {
            case "modo reloj","muestra el reloj","pon el reloj" -> "clock";
            case "modo monitoreo","muestra el monitor","muestra el monitoreo" -> "monitor";
            case "modo programacion" -> "programming";
            case "modo musica","muestra la musica","vuelve a la musica","volver a musica","volver a la musica" -> "music";
            case "modo automatico" -> "auto";
            case "modo estudio","modo concentracion" -> "study";
            default -> "";
        };
        String reply="";
        if(!mode.isEmpty()) {setDisplayMode(mode);reply="Listo. Ya cambié el modo.";}
        else if(text.equals("iniciar estudio")||text.equals("empezar estudio")||text.startsWith("estudiar ")) {
            if(study.active())reply="Ya tienes una sesión de estudio. Puedes pausarla o terminarla.";
            else {String topic=text.startsWith("estudiar ")?raw.substring(raw.indexOf(' ')+1):study.topic;study.start(topic,study.focusMinutes,study.breakMinutes,SystemClock.elapsedRealtime(),System.currentTimeMillis());saveStudy();setDisplayMode("study");reply="Listo. Comenzamos tu sesión de estudio.";}
        }else if(text.equals("pausar estudio")) {if(study.active()) {study.pause(SystemClock.elapsedRealtime());saveStudy();reply="La sesión de estudio quedó en pausa.";}else reply="Todavía no tienes una sesión de estudio activa.";}
        else if(text.equals("continuar estudio")) {if(study.active()) {study.resume(SystemClock.elapsedRealtime(),System.currentTimeMillis());saveStudy();setDisplayMode("study");reply="Listo. Continuamos.";}else reply="Todavía no tienes una sesión de estudio activa.";}
        else if(text.equals("terminar estudio")) {study.stop();saveStudy();reply="Listo. Terminamos la sesión de estudio.";}
        else return false;
        stopAudio();conversationOpen=true;lastReply=reply;lastReplyTruncated=false;touch();behavior.interaction(SystemClock.elapsedRealtime());setFaceMood("idle");
        face.express(Expression.HAPPY,.45f,"nod",1800);speak(reply);return true;
    }
    private void setFaceMood(String value) {face.mood(value);face.conversation(busy||speaking||listening||conversationOpen||!windowFocused);activityBehavior.phase(value);}
    private void notice(String text) { face.notice(text); }
    private boolean isMuted() {return SystemClock.elapsedRealtime()<mutedUntil;}
    private void faceGesture(String gesture) {
        if(gesture.equals("mute")) {
            mutedUntil=SystemClock.elapsedRealtime()+600000;conversationOpen=false;stopAudio();setFaceMood("idle");
            notice("En silencio durante 10 minutos · desliza arriba para volver a oír");scheduleWake();
        } else if(gesture.equals("unmute")) {mutedUntil=0;notice("Ya puedes escucharme");}
        else {
            if(sleeping)wake();behavior.interaction(SystemClock.elapsedRealtime());touch();
            if(gesture.equals("play"))face.express(Expression.LAUGHING,.75f,"bounce",2500);
        }
    }
    private void applyExpression(JSONObject object) {
        Expression value=Expression.NEUTRAL;float intensity=.5f;String animation="none";
        if(object!=null) {
            String id=object.optString("emotion","");double amount=object.optDouble("intensity",Double.NaN);
            String suggestion=object.optString("animation","");Expression candidate=Expression.parse(id);
            if(candidate.id().equals(id)&&Double.isFinite(amount)&&amount>=0&&amount<=1&&BmoFace.isAnimation(suggestion)) {
                value=candidate;intensity=(float)amount;animation=suggestion;
            }
        }
        behavior.emotion(value,intensity);face.express(value,intensity,animation,object==null?5000:Math.max(500,Math.min(30000,object.optLong("duration_ms",5000))));
    }
    private void refreshPower() {
        if(powerManager==null)return;
        Intent battery=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(battery!=null)batteryTemperature=battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,-10)/10f;
        boolean automatic=powerManager.isPowerSaveMode()||thermalStatus>=PowerManager.THERMAL_STATUS_MODERATE||batteryTemperature>=40;
        face.power(lowPower||automatic,oledDark);
        face.heat(thermalStatus>=PowerManager.THERMAL_STATUS_MODERATE||batteryTemperature>=40);
        int localHour=java.time.ZonedDateTime.now(ClockModel.ZONE).getHour();boolean night=localHour>=22||localHour<7;
        if(resumed)brightness(sleeping?.06f:night?.09f:lowPower||automatic?.12f:oledDark?.18f:.35f);
        if(batteryTemperature>=43&&!heatNotified&&resumed&&!sleeping&&!busy&&!speaking) {
            heatNotified=true;reactToEvent("alert");notice("La batería está caliente; reduje el brillo y las animaciones");
        }
        if(batteryTemperature<40)heatNotified=false;
    }
    private void reactToEvent(String event) {
        if(!Set.of("reminder","alert").contains(event))return;
        lastBehaviorEvent=event;behavior.activity("alert");behavior.interaction(SystemClock.elapsedRealtime());
        face.express(event.equals("reminder")?Expression.CURIOUS:Expression.WORRIED,.8f,"nod",7000);
    }
    private void reminderSettings() {
        new AlertDialog.Builder(this).setTitle("Recordatorios locales")
            .setMessage("Se avisan con BMO abierto. Si cierras la app, el aviso pendiente aparecerá al volver a abrirla. No son alarmas del sistema.")
            .setPositiveButton("Crear",(d,n)-> {
                EditText text=new EditText(this);text.setHint("Qué quieres recordar (máximo 160 caracteres)");
                new AlertDialog.Builder(this).setTitle("Recordatorio").setView(text).setPositiveButton("Siguiente",(a,b)-> {
                    String value=text.getText().toString().trim();
                    if(value.isEmpty()||value.length()>160) {notice("Escribe entre 1 y 160 caracteres");return;}
                    EditText minutes=new EditText(this);minutes.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);minutes.setText("5");
                    new AlertDialog.Builder(this).setTitle("Dentro de cuántos minutos (1–180)").setView(minutes)
                        .setPositiveButton("Guardar",(c,e)-> {
                            try {
                                int delay=Integer.parseInt(minutes.getText().toString());if(delay<1||delay>180)throw new NumberFormatException();
                                getPreferences(MODE_PRIVATE).edit().putString("reminder_text",value).putLong("reminder_at",System.currentTimeMillis()+delay*60000L).apply();
                                notice("Recordatorio guardado; mantén BMO abierto");
                            }catch(NumberFormatException ignored) {notice("Elige entre 1 y 180 minutos");}
                        }).setNegativeButton("Cancelar",null).show();
                }).setNegativeButton("Cancelar",null).show();
            })
            .setNeutralButton("Ver pendiente",(d,n)->new AlertDialog.Builder(this).setTitle("Recordatorio pendiente")
                .setMessage(getPreferences(MODE_PRIVATE).getString("reminder_text","No tienes recordatorios pendientes."))
                .setPositiveButton("Listo",null).setNegativeButton("Eliminar",(a,b)->getPreferences(MODE_PRIVATE).edit().remove("reminder_at").remove("reminder_text").apply()).show())
            .setNegativeButton("Listo",null).show();
    }
    private void checkReminder() {
        long due=getPreferences(MODE_PRIVATE).getLong("reminder_at",0);
        if(due<=0||System.currentTimeMillis()<due||busy||speaking||listening||!windowFocused)return;
        String text=getPreferences(MODE_PRIVATE).getString("reminder_text","");
        getPreferences(MODE_PRIVATE).edit().remove("reminder_at").remove("reminder_text").apply();
        if(sleeping)wake();reactToEvent("reminder");
        new AlertDialog.Builder(this).setTitle("BMO te recuerda").setMessage(text).setPositiveButton("Gracias",null).show();
    }
    private void behaviorSettings() {
        new AlertDialog.Builder(this).setTitle("Comportamiento y pantalla")
            .setItems(new String[]{"Gestos espontáneos: "+new String[]{"apagados","tranquilos","normales","juguetones"}[behavior.frequency],
                "Ahorro de batería y calor: "+(lowPower?"activado":"automático"),"Pantalla OLED oscura: "+(oledDark?"sí":"no"),
                isMuted()?"Quitar silencio temporal":"Silenciar durante 10 minutos"},(d,n)-> {
                if(n==0)new AlertDialog.Builder(this).setTitle("Frecuencia · sin voz espontánea")
                    .setSingleChoiceItems(new String[]{"Apagados","Tranquilos (45–63 s)","Normales (25–43 s)","Juguetones (12–30 s)"},behavior.frequency,(dialog,choice)-> {
                        behavior.configure(choice,SystemClock.elapsedRealtime());getPreferences(MODE_PRIVATE).edit().putInt("spontaneity",choice).apply();dialog.dismiss();
                    }).show();
                if(n==1) {lowPower=!lowPower;getPreferences(MODE_PRIVATE).edit().putBoolean("low_power",lowPower).apply();refreshPower();}
                if(n==2) {oledDark=!oledDark;getPreferences(MODE_PRIVATE).edit().putBoolean("oled_dark",oledDark).apply();refreshPower();}
                if(n==3)faceGesture(isMuted()?"unmute":"mute");
            }).setPositiveButton("Listo",null).show();
    }
    private void activitySettings() {
        String[] ids={"auto","game","music","movie","programming","conversation"};
        String[] labels={"Automática · solo señales detectables","Estoy jugando","Estoy escuchando música","Estoy viendo una película","Estoy programando","Estoy conversando"};
        float[] v=behavior.values();
        String activity=switch(activeContext) {
            case "programming" -> "Programación";case "game" -> "Videojuego";case "music" -> "Música";
            case "movie","video" -> "Video";case "media" -> "Multimedia";
            case "music_app" -> "Aplicación de música abierta";case "conversation" -> "Conversación";
            default -> "Sin actividad identificada";
        };
        String source=switch(activeContextSource) {
            case "foreground_process","windows_media" -> "Actividad real de Windows";
            case "android_media_active" -> "Reproducción señalada por Android";
            case "user_declared" -> "Elegida por ti";default -> "Sin señal identificada";
        };
        String states=String.format(Locale.ROOT,"Estados simulados\nEnergía %.0f · Ánimo %.0f · Curiosidad %.0f\nAtención %.0f · Entusiasmo %.0f · Sociabilidad %.0f\n\nActividad: %s\nFuente: %s\nTemperatura batería: %.1f °C\n\nUna actividad elegida aquí es declarada por ti. No ve la pantalla ni escucha el sonido de otras aplicaciones.",v[0]*100,v[1]*100,v[2]*100,v[3]*100,v[4]*100,v[5]*100,activity,source,batteryTemperature);
        new AlertDialog.Builder(this).setTitle("Actividad y estados").setMessage(states)
            .setPositiveButton("Elegir actividad",(d,n)->new AlertDialog.Builder(this).setTitle("Lo que estoy haciendo")
                .setItems(labels,(dialog,choice)-> {manualContext=ids[choice];behavior.activity(manualContext);notice(labels[choice]);}).show())
            .setNegativeButton("Listo",null).show();
    }
    private void startActivityFeed() {
        if(endpoint.isEmpty())return;
        activityClient=new ActivityClient(endpoint,token,new ActivityClient.Listener() {
            public void state(ContextContent content,JSONObject raw) {
                if(!resumed)return;
                boolean restored=windowsEvent.equals("CONNECTION_LOST")&&content.connected;
                windowsContent=content;contextObservedAt=SystemClock.elapsedRealtime();
                try {
                    windowsMusic=new ContextContent(new JSONObject().put("connected",raw.optBoolean("connected")).put("primary",raw.optJSONObject("media"))
                        .put("media",raw.optJSONObject("media")).put("audio",raw.optJSONObject("audio")).put("event",content.event).put("event_id",content.eventId));
                }catch(JSONException ignored) {windowsMusic=null;}
                refreshVisibleContent();
                face.information(raw);
                if(face.importantTelemetry()&&SystemClock.elapsedRealtime()-lastTelemetryAlert>60000&&!busy&&!speaking&&!listening&&!sleeping) {
                    lastTelemetryAlert=SystemClock.elapsedRealtime();face.express(Expression.WORRIED,.5f,"nod",2500);
                }
                detectedContext=content.visible()?content.kind:"none";contextSource="windows_media";
                activityError=raw.optString("error");windowsEvent=content.event;
                if(windowsDiagnosticId!=content.eventId) {
                    windowsDiagnosticId=content.eventId;windowsEventObservedAt=raw.optLong("event_at_ms");windowsEventReceivedAt=System.currentTimeMillis();
                    ui.removeCallbacks(activityDiagnostic);ui.postDelayed(activityDiagnostic,700);
                }
                activityBehavior.accept(content);
                if(content.visible()&&sleeping&&(content.state.equals("playing")||content.kind.equals("game")||content.kind.equals("programming")))wake();
                face.conversation(busy||speaking||listening||conversationOpen||!windowFocused);
                if(restored)notice("Conexión con la laptop restablecida");
            }
            public void image(String id,android.graphics.Bitmap image) {if(resumed) {face.artwork(id,image);diagnostics();}}
            public void disconnected() {
                if(!resumed)return;windowsContent=null;windowsMusic=null;detectedContext="none";contextSource="none";face.contextual(null);face.information(new JSONObject());
                if(!windowsEvent.equals("CONNECTION_LOST")) {
                    face.persistentNotice("Sin conexión con la laptop · reintentando automáticamente");
                    if(!busy&&!speaking&&!listening)face.express(Expression.WORRIED,.6f,"none",4000);
                }
                activityBehavior.disconnected();windowsDiagnosticId=-2;windowsEvent="CONNECTION_LOST";activityError="Sin conexión con Windows";diagnostics();
            }
        });
    }
    private void refreshVisibleContent() {
        ContextContent selected=displayMode.equals("music")?windowsMusic:windowsContent;
        face.contextual(selected);
        if(activityClient!=null)activityClient.requestArtwork(selected!=null&&selected.visible()?selected.cover:"");
    }
    private void touch() { ui.removeCallbacks(rest); ui.postDelayed(rest,90000); }
    private void sleep() {
        if(study.active()) {touch();return;}
        if(windowsContent!=null&&windowsContent.visible()&&(windowsContent.state.equals("playing")||windowsContent.kind.equals("game")||windowsContent.kind.equals("programming"))) {touch();return;}
        if(busy||speaking||listening) { touch(); return; } sleeping=true; conversationOpen=false; stopAudio(); setFaceMood("sleep"); brightness(.06f);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        scheduleWake();
    }
    private void wake() {
        sleeping=false; refreshPower(); setFaceMood("idle"); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); touch();
    }
    private void stopAudio() {
        audioGeneration++; clearReferencePlayer();
        clearPreparedSpeech(); speechFaultFrom=-1; speechDownloadsDone=true;
        for(File file:pendingSpeechFiles) {file.delete();pendingSpeechFiles.remove(file);}
        HttpURLConnection voiceConn=voiceConnection; if(voiceConn!=null) voiceConn.disconnect();
        listening=false; speaking=false; awaitingQuestion=false;
        ui.removeCallbacks(recognitionTimeout); ui.removeCallbacks(resumeWake); ui.removeCallbacks(retryFollowup);
        if(wakeListener!=null) wakeListener.stop();
        releaseRecognition(true);if(tts!=null)tts.stop();
        if(audio!=null&&focus!=null) audio.abandonAudioFocusRequest(focus);
        diagnostics();
    }
    private void diagnostics() {
        try {
            JSONObject data=new JSONObject().put("status",status).put("on_device_recognition",onDeviceAvailable)
                    .put("recognition_status",recognitionStatus).put("speech_support",speechSupport)
                    .put("recognition_generation",recognitionGeneration).put("recognition_ready_count",recognitionReadyCount).put("recognition_busy_recoveries",recognitionRecoveries)
                    .put("listening",listening).put("window_focused",windowFocused).put("wake_running",wakeListener!=null&&wakeListener.isRunning())
                    .put("speech_language",speechLanguage).put("tts_status",ttsStatus)
                    .put("voice_style",VOICE_STYLES[voiceStyle])
                    .put("expression",face.expressionId()).put("behavior_states",new JSONArray(behavior.values()))
                    .put("animation_owner",face.motion().owner).put("animation_clip",face.motion().clip)
                    .put("animation_x",face.motion().x).put("animation_y",face.motion().y).put("animation_rotation",face.motion().rotation).put("animation_scale",face.motion().scale)
                    .put("autonomous_sequences",face.autonomousCount()).put("context_reactions",face.contextReactionCount())
                    .put("music_frames",face.musicalFrames()).put("conversation_frames",face.conversationalFrames()).put("double_blinks",face.doubleBlinkCount())
                    .put("spontaneity",behavior.frequency).put("animation_frame_ms",face.frameDelay())
                    .put("oled_dark",oledDark).put("thermal_status",thermalStatus).put("battery_temperature_c",batteryTemperature)
                    .put("muted",isMuted()).put("context",activeContext).put("context_source",activeContextSource)
                    .put("mouth_sync",face.hasEnvelope()?"pcm_rms":"none")
                    .put("mouth_audio_samples",face.audioSamples()).put("mouth_max_level",face.maxAudioLevel())
                    .put("last_behavior_event",lastBehaviorEvent)
                    .put("windows_event",windowsEvent).put("activity_error",activityError)
                    .put("context_panel_visible",windowsContent!=null&&windowsContent.visible()).put("context_layout_mix",face.layoutMix())
                    .put("activity_comments",false).put("music_mouth_animation",false).put("behavior_event",activityBehavior.lastEvent).put("conversation_phase",activityBehavior.conversation)
                    .put("information_mode",face.informationMode()).put("clock_zone",ClockModel.ZONE.getId()).put("clock_time",face.clockText())
                    .put("study_phase",study.phase).put("study_completed",study.completed)
                    .put("context_artwork_loaded",face.hasContextArtwork()).put("context_cover",windowsContent==null?"":windowsContent.cover)
                    .put("windows_event_id",windowsDiagnosticId).put("windows_event_observed_at_ms",windowsEventObservedAt).put("windows_event_received_at_ms",windowsEventReceivedAt)
                    .put("chat_ms",lastChatMs).put("speech_prepare_ms",lastSpeechPrepareMs).put("first_audio_ms",lastFirstAudioMs)
                    .put("first_text_ms",firstTextMs).put("speech_started_before_text_done",parallelSpeech)
                    .put("reply_truncated",lastReplyTruncated)
                    .put("voice_speaking",speaking).put("speech_parts_total",speechPartsTotal).put("speech_parts_played",speechPartsPlayed)
                    .put("wake_enabled",wakeEnabled).put("wake_status",wakeStatus).put("wake_count",wakeCount)
                    .put("conversation_open",conversationOpen).put("followup_remaining_ms",Math.max(0,followupUntil-SystemClock.elapsedRealtime()))
                    .put("offline_spanish_tts",ttsReady).put("voice",voiceName)
                    .put("microphone_granted",checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)
                    .put("call_state_granted",checkSelfPermission(Manifest.permission.READ_PHONE_STATE)==PackageManager.PERMISSION_GRANTED);
            Files.write(new File(getFilesDir(),"diagnostics.json").toPath(),data.toString(2).getBytes(StandardCharsets.UTF_8));
        } catch(Exception ignored) { }
    }
    @Override protected void onResume() {
        super.onResume();resumed=true;face.animate(true);wake();monitorCalls();scheduleWake();
        powerManager.addThermalStatusListener(getMainExecutor(),thermalListener);
        thermalStatus=powerManager.getCurrentThermalStatus();ui.removeCallbacks(behaviorTick);ui.post(behaviorTick);
        startActivityFeed();
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus); windowFocused=hasFocus;
        if(wakeListener!=null) { if(!hasFocus) wakeListener.stop(); else scheduleWake(); }
    }
    @Override protected void onPause() {
        resumed=false; generation++; busy=false; conversationOpen=false; stopAudio(); HttpURLConnection conn=connection; if(conn!=null) conn.disconnect();
        ui.removeCallbacks(rest); face.animate(false);
        ui.removeCallbacks(behaviorTick);powerManager.removeThermalStatusListener(thermalListener);
        ui.removeCallbacks(activityDiagnostic);
        if(activityClient!=null) {activityClient.close();activityClient=null;}
        if(callMonitor!=null) { telephony.unregisterTelephonyCallback(callMonitor); callMonitor=null; } super.onPause();
    }
    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null); if(recognizer!=null) recognizer.destroy(); if(tts!=null) tts.shutdown();
        if(wakeListener!=null) wakeListener.close();
        worker.shutdownNow(); voiceWorker.shutdownNow(); super.onDestroy();
    }
}
