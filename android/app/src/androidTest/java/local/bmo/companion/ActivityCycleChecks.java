package local.bmo.companion;

import android.app.*;
import android.os.SystemClock;
import org.json.*;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.io.File;
import java.util.*;

/** Solo observa. Las acciones reales se realizan en Spotify, no sobre el motor visual. */
public final class ActivityCycleChecks {
    public static String idle(Instrumentation test,Activity activity) throws Exception {
        long deadline=SystemClock.elapsedRealtime()+20000;Throwable[] error={null};boolean[] moved={false};
        float[] ranges={100,-100,100,-100};
        while(SystemClock.elapsedRealtime()<deadline) {
            test.runOnMainSync(()-> {try {
                BmoFace face=WindowsContentChecks.face(activity);AnimationEngine.Frame f=face.motion();
                if(!face.contentTitle().isEmpty()||face.musicalFrames()!=0)throw new AssertionError("Reposo requiere ausencia REAL de actividad multimedia");
                moved[0]|=face.autonomousCount()>0;
                ranges[0]=Math.min(ranges[0],f.x);ranges[1]=Math.max(ranges[1],f.x);ranges[2]=Math.min(ranges[2],f.y);ranges[3]=Math.max(ranges[3],f.y);
            }catch(Throwable e) {error[0]=e;}});
            if(error[0]!=null)throw new AssertionError(error[0]);SystemClock.sleep(120);
        }
        if(!moved[0])throw new AssertionError("No hubo secuencia autónoma en reposo");
        test.runOnMainSync(()->WindowsContentChecks.capture(activity,"phase21-idle-green.png"));
        return new JSONObject().put("source","real_idle_no_activity").put("input_injection",false).put("autonomous",true).put("duration_ms",20000)
            .put("min_x",ranges[0]).put("max_x",ranges[1]).put("min_y",ranges[2]).put("max_y",ranges[3]).toString();
    }
    public static String cycle(Instrumentation test,Activity activity) throws Exception {
        WindowsContentChecks.actualContent(test,activity);
        Field field=MainActivity.class.getDeclaredField("windowsContent");field.setAccessible(true);
        Set<String> titles=new HashSet<>();boolean[] flags={false,false,false,false};Throwable[] error={null};
        // paused, resumed, recentered, pause no dance
        long deadline=SystemClock.elapsedRealtime()+150000;
        while(SystemClock.elapsedRealtime()<deadline&&!flags[2]) {
            test.runOnMainSync(()-> {try {
                BmoFace face=WindowsContentChecks.face(activity);ContextContent content=(ContextContent)field.get(activity);
                if(content!=null&&content.visible()) {
                    titles.add(content.title);
                    if(content.state.equals("paused")) {flags[0]=true;if(face.motion().music<.001f) {flags[3]=true;WindowsContentChecks.capture(activity,"phase21-paused.png");}}
                    if(flags[0]&&content.state.equals("playing"))flags[1]=true;
                }else if(flags[1]&&face.layoutMix()<.01f) {flags[2]=true;WindowsContentChecks.capture(activity,"phase21-recentered.png");}
                JSONObject status=new JSONObject().put("titles",new JSONArray(titles)).put("paused",flags[0]).put("resumed",flags[1]).put("recentered",flags[2]).put("pause_stops_dance",flags[3]);
                Files.writeString(new File(activity.getFilesDir(),"phase21-cycle-live.json").toPath(),status.toString());
            }catch(Throwable e) {error[0]=e;}});
            if(error[0]!=null)throw new AssertionError(error[0]);SystemClock.sleep(180);
        }
        if(!flags[0]||!flags[1]||!flags[2]||!flags[3]||titles.size()<2)
            throw new AssertionError("Ciclo real incompleto: "+Arrays.toString(flags)+" titles="+titles);
        // Dejar que la ambientación termine de recuperar el verde.
        SystemClock.sleep(1800);test.runOnMainSync(()->WindowsContentChecks.capture(activity,"phase21-recentered.png"));
        return new JSONObject().put("source","real_spotify_actions").put("titles",new JSONArray(titles)).put("input_injection",false)
            .put("pause_stops_dance",true).put("resumed",true).put("recentered",true).toString();
    }
}
