package local.bmo.companion;

import android.app.*;
import android.os.SystemClock;
import org.json.JSONObject;

/** Observación del movimiento con audio real: no inyecta ritmo, amplitud ni una animación. */
public final class MusicMotionChecks {
    public static JSONObject sample(Instrumentation test,Activity activity) throws Exception {
        long end=SystemClock.elapsedRealtime()+14000;float[] ranges={10,-10,10,-10,10,-10};long[] frames={0,0};
        Throwable[] error={null};
        test.runOnMainSync(()-> {try {frames[0]=WindowsContentChecks.face(activity).musicalFrames();}catch(Exception e) {error[0]=e;}});
        while(SystemClock.elapsedRealtime()<end) {
            test.runOnMainSync(()-> {try {
                BmoFace face=WindowsContentChecks.face(activity);AnimationEngine.Frame f=face.motion();
                ranges[0]=Math.min(ranges[0],f.x);ranges[1]=Math.max(ranges[1],f.x);ranges[2]=Math.min(ranges[2],f.y);ranges[3]=Math.max(ranges[3],f.y);ranges[4]=Math.min(ranges[4],f.rotation);ranges[5]=Math.max(ranges[5],f.rotation);frames[1]=face.musicalFrames();
            }catch(Throwable e) {error[0]=e;}});if(error[0]!=null)throw new AssertionError(error[0]);SystemClock.sleep(60);
        }
        JSONObject result=new JSONObject().put("source","real_windows_audio").put("observed_ms",14000).put("musical_frames",frames[1]-frames[0]).put("x_range",ranges[1]-ranges[0]).put("y_range",ranges[3]-ranges[2]).put("rotation_range",ranges[5]-ranges[4]);
        if(frames[1]-frames[0]>10) {
            if(ranges[1]-ranges[0]<.001f&&ranges[3]-ranges[2]<.001f)throw new AssertionError("La señal musical no movió el rostro");
            test.runOnMainSync(()->WindowsContentChecks.capture(activity,"music-real-dance.png"));result.put("movement_observed",true);
        }else result.put("movement_observed",false).put("reason","No había audio real suficiente durante esta observación");
        return result;
    }
}
