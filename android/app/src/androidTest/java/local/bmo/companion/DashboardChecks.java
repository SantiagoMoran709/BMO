package local.bmo.companion;

import android.app.*;
import android.graphics.Bitmap;
import android.os.SystemClock;
import org.json.*;
import java.lang.reflect.*;
import java.io.*;

/** Paneles sobre reloj del dispositivo y sensores Windows reales, sin datos de demostración. */
public final class DashboardChecks {
    private static Object field(Object target,String name) throws Exception {Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}
    private static void mode(Activity a,String mode) throws Exception {Method m=MainActivity.class.getDeclaredMethod("setDisplayMode",String.class);m.setAccessible(true);m.invoke(a,mode);}
    private static void require(boolean value,String message) {if(!value)throw new AssertionError(message);}
    public static String run(Instrumentation test,Activity activity) throws Exception {
        String original=(String)field(activity,"displayMode");JSONObject report=new JSONObject();Throwable[] error={null};
        long deadline=SystemClock.elapsedRealtime()+20000;boolean[] ready={false};
        while(!ready[0]&&SystemClock.elapsedRealtime()<deadline) {
            test.runOnMainSync(()-> {try {DashboardRenderer info=(DashboardRenderer)field(WindowsContentChecks.face(activity),"dashboard");ready[0]=info.sensorFresh();}catch(Throwable e) {error[0]=e;}});SystemClock.sleep(150);
        }
        if(error[0]!=null)throw new AssertionError(error[0]);require(ready[0],"No llegaron sensores reales de Windows");
        try {
            for(String name:new String[]{"clock","monitor","programming","study"}) {
                test.runOnMainSync(()-> {try {mode(activity,name);}catch(Throwable e) {error[0]=e;}});SystemClock.sleep(1700);
                test.runOnMainSync(()-> {try {
                    BmoFace face=WindowsContentChecks.face(activity);require(face.informationMode().equals(name),"Cambiar panel sin reiniciar el rostro");require(face.isAnimating(),"Animaciones siguen activas");
                    if(name.equals("clock")) {ClockModel real=new ClockModel();real.update(System.currentTimeMillis());require(face.clockText().equals(real.time),"Hora actual de Guatemala");report.put("real_clock",real.time).put("date",real.date);}
                    if(name.equals("study")) {require(face.photoEnvironment(),"La foto real debe ocupar todo el entorno de concentración");report.put("full_photo_environment",true);}
                    WindowsContentChecks.capture(activity,"dashboard-"+name+".png");
                }catch(Throwable e) {error[0]=e;}});
                if(error[0]!=null)throw new AssertionError(error[0]);
            }
            test.runOnMainSync(()-> {try {mode(activity,"music");}catch(Throwable e) {error[0]=e;}});SystemClock.sleep(1700);
            test.runOnMainSync(()-> {try {
                BmoFace face=WindowsContentChecks.face(activity);require(face.informationMode().equals("media")||face.informationMode().equals("music_empty"),"Volver directamente a Música desde Concentración");
                WindowsContentChecks.capture(activity,"dashboard-music.png");report.put("direct_music_return",true);
            }catch(Throwable e) {error[0]=e;}});
            report.put("music_motion",MusicMotionChecks.sample(test,activity));
            test.runOnMainSync(()-> {try {mode(activity,"study");}catch(Throwable e) {error[0]=e;}});SystemClock.sleep(1700);
            StudyTimer timer=(StudyTimer)field(activity,"study");
            if(timer.active()) {
                // Una sesión personal nunca se cancela, reemplaza ni registra como prueba.
                report.put("personal_study_preserved",true);
                test.runOnMainSync(()->WindowsContentChecks.capture(activity,"dashboard-study-running.png"));
            }else {
                String topic=timer.topic,phase=timer.phase;int focus=timer.focusMinutes,rest=timer.breakMinutes,count=timer.completed;long end=timer.savedDeadline(),pause=timer.savedPause();
                test.runOnMainSync(()->timer.start("Verificación local",1,1,SystemClock.elapsedRealtime(),System.currentTimeMillis()));
                long[] remaining={0,0};test.runOnMainSync(()->remaining[0]=timer.remaining(SystemClock.elapsedRealtime()));SystemClock.sleep(2100);
                test.runOnMainSync(()-> {remaining[1]=timer.remaining(SystemClock.elapsedRealtime());WindowsContentChecks.capture(activity,"dashboard-study-running.png");timer.restore(phase,topic,focus,rest,count,end,pause,SystemClock.elapsedRealtime(),System.currentTimeMillis());});
                require(remaining[0]-remaining[1]>=1900,"El temporizador real avanza");report.put("timer_decreased_ms",remaining[0]-remaining[1]);
            }
            test.runOnMainSync(()-> {try {Method menu=MainActivity.class.getDeclaredMethod("menu");menu.setAccessible(true);menu.invoke(activity);}catch(Throwable e) {error[0]=e;}});SystemClock.sleep(600);
            // Solo dibujar nuestro menú: excluir notificaciones de otras apps y cualquier contenido ajeno.
            test.runOnMainSync(()-> {try {
                BmoMenu menu=(BmoMenu)field(activity,"openedMenu");Bitmap screenshot=Bitmap.createBitmap(menu.root.getWidth(),menu.root.getHeight(),Bitmap.Config.ARGB_8888);
                require(hasText(menu.root,"Música"),"Acceso Música visible en el menú");
                menu.root.draw(new android.graphics.Canvas(screenshot));
                try(var out=new FileOutputStream(new File(activity.getFilesDir(),"dashboard-menu.png"))) {screenshot.compress(Bitmap.CompressFormat.PNG,100,out);}screenshot.recycle();
            }catch(Throwable e) {error[0]=e;}});
            report.put("source","real_device_clock_and_windows_sensors").put("panels",4).put("animation_active",true).put("study_test_session_saved",false);
        }finally {test.runOnMainSync(()-> {try {
            mode(activity,original);activity.getPreferences(android.content.Context.MODE_PRIVATE).edit().putString("display_mode",original).commit();
        }catch(Exception ignored) {}});}
        if(error[0]!=null)throw new AssertionError(error[0]);return report.toString();
    }
    private static boolean hasText(android.view.View view,String value) {
        if(view instanceof android.widget.TextView text&&text.getText().toString().equals(value))return true;
        if(view instanceof android.view.ViewGroup group)for(int i=0;i<group.getChildCount();i++)if(hasText(group.getChildAt(i),value))return true;
        return false;
    }
}
