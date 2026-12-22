package local.bmo.companion;

import android.app.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.SystemClock;
import android.view.WindowInsets;
import java.io.*;
import java.lang.reflect.Field;

/** Aceptación solamente contra el observador real; no inyecta títulos, imágenes ni procesos. */
public final class WindowsContentChecks {
    public static BmoFace face(Activity activity) throws Exception {
        Field field=MainActivity.class.getDeclaredField("face");field.setAccessible(true);return (BmoFace)field.get(activity);
    }
    public static void capture(Activity activity,String name) {
        try {
            BmoFace face=face(activity);Bitmap image=Bitmap.createBitmap(face.getWidth(),face.getHeight(),Bitmap.Config.ARGB_8888);
            face.draw(new Canvas(image));
            try(var out=new FileOutputStream(new File(activity.getFilesDir(),name))) {image.compress(Bitmap.CompressFormat.PNG,100,out);}image.recycle();
        }catch(Exception e) {throw new RuntimeException(e);}
    }
    public static void actualContent(Instrumentation test,Activity activity) throws Exception {
        long deadline=SystemClock.elapsedRealtime()+25000;boolean[] ready={false};Throwable[] error={null};
        while(SystemClock.elapsedRealtime()<deadline&&!ready[0]) {
            test.runOnMainSync(()-> {try {
                BmoFace face=face(activity);ready[0]=face.layoutMix()>.98f&&!face.contentTitle().isBlank()&&(face.hasContextArtwork()||face.contextCoverId().isEmpty());
            }catch(Throwable e) {error[0]=e;}});SystemClock.sleep(100);
        }
        if(error[0]!=null)throw new AssertionError(error[0]);
        if(!ready[0])throw new AssertionError("No hay actividad real de Windows o su imagen no llegó. No se sustituye con datos simulados.");
        test.runOnMainSync(()-> {
            if(activity.getResources().getConfiguration().orientation!=Configuration.ORIENTATION_LANDSCAPE)throw new AssertionError("No está horizontal");
            WindowInsets insets=activity.getWindow().getDecorView().getRootWindowInsets();
            if(insets!=null&&insets.isVisible(WindowInsets.Type.statusBars()))throw new AssertionError("Barra de estado visible");
            capture(activity,"windows-content-phone.png");
        });
    }
}
