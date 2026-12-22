package local.bmo.companion;

import android.app.*;
import android.os.*;
import android.speech.*;
import org.json.*;
import java.lang.reflect.*;
import java.util.ArrayList;

/** Micrófono y servicio Android reales. Solo BUSY y callbacks antiguos se inyectan como fallos de QA. */
public final class RecognitionRecoveryChecks {
    private static Object field(Object a,String name) throws Exception {Field f=a.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(a);}
    private static void set(Object a,String name,Object value) throws Exception {Field f=a.getClass().getDeclaredField(name);f.setAccessible(true);f.set(a,value);}
    private static void call(Object a,String name,Class<?>[] types,Object... values) throws Exception {Method m=a.getClass().getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(a,values);}
    private static void require(boolean value,String message) {if(!value)throw new AssertionError(message);}
    private static int ready(Instrumentation test,Activity activity) throws Exception {
        int[] out={0};test.runOnMainSync(()-> {try {out[0]=(int)field(activity,"recognitionReadyCount");}catch(Exception e) {throw new RuntimeException(e);}});return out[0];
    }
    private static void waitReady(Instrumentation test,Activity activity,int before) throws Exception {
        long until=SystemClock.elapsedRealtime()+12000;
        while(SystemClock.elapsedRealtime()<until) {if(ready(test,activity)>before)return;SystemClock.sleep(50);}
        throw new AssertionError("El servicio Android no abrió el micrófono: "+field(activity,"recognitionStatus"));
    }
    private static void stop(Activity activity) throws Exception {set(activity,"conversationOpen",false);call(activity,"stopAudio",new Class<?>[]{});call(activity,"setFaceMood",new Class<?>[]{String.class},"idle");}
    public static String run(Instrumentation test,Activity activity) throws Exception {
        int initial=ready(test,activity);JSONObject report=new JSONObject();Object[] old={null},firstRecognizer={null};Throwable[] error={null};
        for(int i=0;i<3;i++) {
            int before=ready(test,activity);
            test.runOnMainSync(()-> {try {stop(activity);call(activity,"tap",new Class<?>[]{});}catch(Throwable e) {error[0]=e;}});
            if(error[0]!=null)throw new AssertionError(error[0]);waitReady(test,activity,before);
            test.runOnMainSync(()-> {try {
                require((boolean)field(activity,"listening"),"Escucha real activa");require(!((WakeListener)field(activity,"wakeListener")).isRunning(),"Vosk no debe capturar durante dictado Android");
                if(old[0]==null) {old[0]=field(activity,"recognitionListener");firstRecognizer[0]=field(activity,"recognizer");}
                else {
                    Object current=field(activity,"recognizer");require(current!=firstRecognizer[0],"Una nueva sesión real por intento");
                    RecognitionListener stale=(RecognitionListener)old[0];stale.onError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY);
                    Bundle result=new Bundle();ArrayList<String> values=new ArrayList<>();values.add("STALE_TEST_MUST_NOT_BE_SENT");result.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION,values);stale.onResults(result);
                    require(field(activity,"recognizer")==current&&(boolean)field(activity,"listening")&&!(boolean)field(activity,"busy"),"Callbacks antiguos ignorados");
                }
            }catch(Throwable e) {error[0]=e;}});
            if(error[0]!=null)throw new AssertionError(error[0]);
        }
        int before=ready(test,activity);
        test.runOnMainSync(()-> {try {((RecognitionListener)field(activity,"recognitionListener")).onError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY);}catch(Throwable e) {error[0]=e;}});
        if(error[0]!=null)throw new AssertionError(error[0]);waitReady(test,activity,before);
        report.put("real_microphone_ready_events",ready(test,activity)-initial).put("stale_callbacks_ignored",true).put("busy_fault_injected",true).put("busy_reopened_real_microphone",true);
        before=ready(test,activity);
        test.runOnMainSync(()-> {try {
            stop(activity);set(activity,"awaitingQuestion",true);call(activity,"speak",new Class<?>[]{String.class},"¡Aquí estoy! Te escucho.");
        }catch(Throwable e) {error[0]=e;}});
        if(error[0]!=null)throw new AssertionError(error[0]);waitReady(test,activity,before);
        report.put("real_greeting_to_real_microphone",true).put("physical_wake_phrase_tested",false).put("user_speech_transcription_tested",false);
        test.runOnMainSync(()-> {try {stop(activity);call(activity,"scheduleWake",new Class<?>[]{});}catch(Throwable e) {error[0]=e;}});
        SystemClock.sleep(1700);
        test.runOnMainSync(()-> {try {require(((WakeListener)field(activity,"wakeListener")).isRunning(),"Volver al activador real");report.put("wake_restored",true);}catch(Throwable e) {error[0]=e;}});
        if(error[0]!=null)throw new AssertionError(error[0]);return report.toString();
    }
}
