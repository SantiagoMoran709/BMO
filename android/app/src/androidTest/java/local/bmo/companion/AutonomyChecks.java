package local.bmo.companion;

import android.app.*;
import android.os.SystemClock;
import org.json.*;
import java.util.*;

/** Observa 75 s de actividad REAL sin tocar la cara ni inyectar estados o audio. */
public final class AutonomyChecks {
    public static String run(Instrumentation test,Activity activity) throws Exception {
        // Precondición del escenario musical: no dejar seleccionado el modo de estudio tranquilo.
        test.runOnMainSync(()-> {try {
            java.lang.reflect.Method mode=MainActivity.class.getDeclaredMethod("setDisplayMode",String.class);mode.setAccessible(true);mode.invoke(activity,"auto");
            activity.getPreferences(android.content.Context.MODE_PRIVATE).edit().putString("display_mode","auto").commit();
        }catch(Exception e) {throw new RuntimeException(e);}});
        WindowsContentChecks.actualContent(test,activity);
        long until=SystemClock.elapsedRealtime()+75000;
        Set<String> clips=new HashSet<>(),owners=new HashSet<>();
        float[] range={100,-100,100,-100,0};long[] counts={0,0,0};boolean[] image={false},captured={false,false};Throwable[] error={null};
        while(SystemClock.elapsedRealtime()<until) {
            test.runOnMainSync(()-> {try {
                BmoFace face=WindowsContentChecks.face(activity);AnimationEngine.Frame f=face.motion();
                if(!face.contentTitle().isBlank()) {
                    clips.add(f.clip);owners.add(f.owner);image[0]|=face.hasContextArtwork();
                    range[0]=Math.min(range[0],f.x);range[1]=Math.max(range[1],f.x);
                    range[2]=Math.min(range[2],f.y);range[3]=Math.max(range[3],f.y);range[4]=Math.max(range[4],f.gazeX);
                    counts[0]=face.autonomousCount();counts[1]=face.contextReactionCount();counts[2]=face.musicalFrames();
                    if(Math.abs(f.x)>.041||Math.abs(f.y)>.031||f.scale<.959||f.scale>1.041)throw new AssertionError("Límites del rostro");
                    if(!captured[0]&&f.owner.equals("context")&&f.gazeX>6) {WindowsContentChecks.capture(activity,"phase21-look-at-cover.png");captured[0]=true;}
                    if(!captured[1]&&f.owner.equals("autonomous")) {WindowsContentChecks.capture(activity,"phase21-autonomous.png");captured[1]=true;}
                }
            }catch(Throwable e) {error[0]=e;}});
            if(error[0]!=null)throw new AssertionError(error[0]);
            SystemClock.sleep(120);
        }
        if(counts[0]==0||counts[1]==0||counts[2]==0||!owners.contains("autonomous")||range[4]<6)
            throw new AssertionError("Faltan autonomía, mirada a portada o audio REAL: "+Arrays.toString(counts)+" "+owners);
        JSONObject result=new JSONObject().put("source","real_windows_audio_and_sessions").put("input_injection",false)
            .put("observation_ms",75000).put("autonomous_sequences",counts[0]).put("context_reactions",counts[1]).put("music_frames",counts[2])
            .put("clips",new JSONArray(clips)).put("owners",new JSONArray(owners)).put("image_received",image[0])
            .put("min_x",range[0]).put("max_x",range[1]).put("min_y",range[2]).put("max_y",range[3]).put("max_gaze_toward_cover",range[4]);
        test.runOnMainSync(()->WindowsContentChecks.capture(activity,"phase21-real-music.png"));
        return result.toString();
    }
}
