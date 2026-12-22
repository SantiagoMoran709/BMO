package local.bmo.companion;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import org.json.JSONObject;
import java.io.File;
import java.nio.file.Files;
import java.lang.reflect.*;

/** Prueba de integración con una petición sintética; no lee ni guarda conversación del usuario. */
public final class VoiceSmokeInstrumentation extends Instrumentation {
    private String testCase="story";
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);if(arguments!=null)testCase=arguments.getString("case","story");start();
    }
    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            Intent intent=new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Activity activity=startActivitySync(intent);
            Field ready=MainActivity.class.getDeclaredField("ttsReady");ready.setAccessible(true);
            boolean[] initialized={false};
            long deadline=SystemClock.elapsedRealtime()+20000;
            while(SystemClock.elapsedRealtime()<deadline&&!initialized[0]) {
                runOnMainSync(()-> { try { initialized[0]=ready.getBoolean(activity); } catch(Exception e) { throw new RuntimeException(e); } });
                SystemClock.sleep(200);
            }
            if(!initialized[0]) throw new AssertionError("TTS no preparado");
            if(testCase.equals("recognition")) {result.putString("recognition",RecognitionRecoveryChecks.run(this,activity));finish(Activity.RESULT_OK,result);return;}
            if(testCase.equals("expressions")) {
                result.putString("expressions",ExpressionChecks.run(this,activity));finish(Activity.RESULT_OK,result);return;
            }
            if(testCase.equals("dashboard")) {result.putString("dashboard",DashboardChecks.run(this,activity));finish(Activity.RESULT_OK,result);return;}
            if(testCase.equals("autonomy"))result.putString("autonomy",AutonomyChecks.run(this,activity));
            if(testCase.equals("activity_cycle")||testCase.equals("idle")) {
                result.putString(testCase,testCase.equals("idle")?ActivityCycleChecks.idle(this,activity):ActivityCycleChecks.cycle(this,activity));
                finish(Activity.RESULT_OK,result);return;
            }
            if(testCase.equals("windows"))WindowsContentChecks.actualContent(this,activity);
            Method ask=MainActivity.class.getDeclaredMethod("ask",String.class);ask.setAccessible(true);
            String question=testCase.equals("greeting")?"¿Cómo estás?":testCase.equals("autonomy")?"15 más 27":testCase.equals("short")||testCase.equals("windows")?"¿Cuántos días tiene una semana?":"Cuéntame una historia de un robot que ayuda a una estrella.";
            runOnMainSync(()-> { try { ask.invoke(activity,question); } catch(Exception e) { throw new RuntimeException(e); } });
            File state=new File(getTargetContext().getFilesDir(),"diagnostics.json");
            if(testCase.equals("cancel")) {
                long cancelDeadline=SystemClock.elapsedRealtime()+30000;
                boolean started=false;
                while(SystemClock.elapsedRealtime()<cancelDeadline) {
                    JSONObject status;
                    try {status=new JSONObject(Files.readString(state.toPath()));} catch(Exception e) {SystemClock.sleep(100);continue;}
                    if(status.optLong("first_text_ms",-1)>=0) {started=true;break;}
                    SystemClock.sleep(100);
                }
                if(!started)throw new AssertionError("La transmisión no llegó a empezar");
                runOnMainSync(activity::finish);
                SystemClock.sleep(9000);
                JSONObject status=new JSONObject(Files.readString(state.toPath()));
                File[] leftovers=getTargetContext().getCacheDir().listFiles(f->f.getName().startsWith("bmo-voice-"));
                if(status.optBoolean("voice_speaking",true)||leftovers==null||leftovers.length!=0)
                    throw new AssertionError("Cancelación incompleta o WAV pendiente");
                result.putString("stream","CANCEL_OK "+status);finish(Activity.RESULT_OK,result);return;
            }
            deadline=SystemClock.elapsedRealtime()+180000;
            JSONObject last=null;
            boolean[] conversationPriority={false};
            while(SystemClock.elapsedRealtime()<deadline) {
                if(testCase.equals("autonomy"))runOnMainSync(()-> {try {
                    BmoFace f=WindowsContentChecks.face(activity);
                    if(f.motion().owner.equals("conversation")&&f.motion().music<.001f&&f.hasEnvelope()&&f.audioLevel()>.05f)conversationPriority[0]=true;
                }catch(Exception e) {throw new RuntimeException(e);}});
                try { last=new JSONObject(Files.readString(state.toPath())); } catch(Exception ignored) { }
                if(last!=null&&last.optLong("first_audio_ms",-1)>=0&&last.optInt("speech_parts_total")>0
                        &&last.optInt("speech_parts_played")==last.optInt("speech_parts_total")
                        &&!last.optBoolean("voice_speaking",true)
                        &&last.optString("tts_status").equals("Reproducción de referencia completada")) {
                    if(testCase.equals("story")&&!last.optBoolean("speech_started_before_text_done"))
                        throw new AssertionError("La voz no empezó a prepararse antes de terminar el texto");
                    Field replyField=MainActivity.class.getDeclaredField("lastReply");replyField.setAccessible(true);
                    String[] synthetic={""};runOnMainSync(()-> {try {synthetic[0]=(String)replyField.get(activity);}catch(Exception e) {throw new RuntimeException(e);}});
                    result.putString("synthetic_reply",synthetic[0]);
                    if(last.optLong("mouth_audio_samples")==0||last.optDouble("mouth_max_level")==0)
                        throw new AssertionError("No se muestreó el PCM de la voz real");
                    if(testCase.equals("windows")||testCase.equals("autonomy")) {
                        if(!last.optBoolean("context_panel_visible")||(!last.optString("context_cover").isEmpty()&&!last.optBoolean("context_artwork_loaded")))throw new AssertionError("Se perdió el contenido durante la conversación");
                        runOnMainSync(()->WindowsContentChecks.capture(activity,"windows-after-voice-phone.png"));
                    }
                    if(testCase.equals("autonomy")) {
                        if(!conversationPriority[0])throw new AssertionError("No se observó prioridad conversacional con PCM real");
                        result.putBoolean("conversation_priority_with_real_voice",true);
                    }
                    result.putString("stream",last.toString()); finish(Activity.RESULT_OK,result); return;
                }
                SystemClock.sleep(250);
            }
            throw new AssertionError("No terminó la secuencia de voz: "+last);
        } catch(Throwable e) {
            result.putString("stream",e.toString()); finish(Activity.RESULT_CANCELED,result);
        }
    }
}
