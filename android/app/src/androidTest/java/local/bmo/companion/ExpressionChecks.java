package local.bmo.companion;

import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.os.SystemClock;
import org.json.*;
import java.io.*;
import java.lang.reflect.*;

/** Render del Canvas real, cancelación, validación de metadatos y aislamiento del laboratorio. */
public final class ExpressionChecks {
    private static void require(boolean value,String message) {if(!value)throw new AssertionError(message);}
    private static Object field(Object object,String name) throws Exception {
        Field field=object.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(object);
    }
    private static void invoke(Object object,String name,Class<?>[] types,Object... args) throws Exception {
        Method method=object.getClass().getDeclaredMethod(name,types);method.setAccessible(true);method.invoke(object,args);
    }
    public static String run(Instrumentation test,Activity activity) throws Exception {
        Throwable[] error={null};JSONObject report=new JSONObject();
        test.runOnMainSync(()-> {
            try {
                invoke(activity,"stopAudio",new Class<?>[]{});
                BmoFace main=(BmoFace)field(activity,"face");
                invoke(activity,"applyExpression",new Class<?>[]{JSONObject.class},new JSONObject().put("emotion","evil").put("intensity",9).put("animation","execute"));
                require(main.expressionId().equals("neutral"),"Metadatos inválidos deben ser neutrales");
                invoke(activity,"faceGesture",new Class<?>[]{String.class},"mute");
                require((long)field(activity,"mutedUntil")>SystemClock.elapsedRealtime(),"Silencio temporal");
                invoke(activity,"faceGesture",new Class<?>[]{String.class},"unmute");
                require((long)field(activity,"mutedUntil")==0,"Restaurar voz");
                invoke(activity,"reactToEvent",new Class<?>[]{String.class},"reminder");
                require(main.expressionId().equals("curious"),"Reacción a recordatorio real");
                invoke(activity,"reactToEvent",new Class<?>[]{String.class},"alert");
                require(main.expressionId().equals("worried"),"Reacción a alerta real");
                invoke(activity,"reactToEvent",new Class<?>[]{String.class},"invented");
                require(main.expressionId().equals("worried"),"Ignorar sucesos desconocidos");
                Bitmap gallery=Bitmap.createBitmap(2000,1400,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(gallery);
                Paint label=new Paint(Paint.ANTI_ALIAS_FLAG);label.setTextSize(21);label.setColor(Color.WHITE);
                canvas.drawColor(Color.rgb(25,40,36));int index=0;
                for(Expression expression:Expression.values()) {
                    BmoFace face=new BmoFace(activity);face.layout(0,0,500,250);face.express(expression,1,"none",0);
                    canvas.save();canvas.translate(index%4*500,index/4*280);
                    canvas.save();canvas.clipRect(0,0,500,250);face.draw(canvas);canvas.restore();
                    canvas.drawText(expression.label,12,273,label);canvas.restore();index++;
                }
                File file=new File(activity.getFilesDir(),"expressions-contact.png");
                try(var out=new FileOutputStream(file)) {gallery.compress(Bitmap.CompressFormat.PNG,100,out);}gallery.recycle();
                Bitmap comparison=Bitmap.createBitmap(1000,280,Bitmap.Config.ARGB_8888);Canvas pair=new Canvas(comparison);pair.drawColor(Color.rgb(25,40,36));
                OriginalFace original=new OriginalFace(activity);original.layout(0,0,500,250);
                BmoFace neutral=new BmoFace(activity);neutral.layout(0,0,500,250);
                pair.save();pair.clipRect(0,0,500,250);original.draw(pair);pair.restore();
                pair.save();pair.translate(500,0);pair.clipRect(0,0,500,250);neutral.draw(pair);pair.restore();
                pair.drawText("Rostro previo",12,273,label);pair.drawText("Neutral actual",512,273,label);
                try(var out=new FileOutputStream(new File(activity.getFilesDir(),"face-neutral-comparison.png"))) {comparison.compress(Bitmap.CompressFormat.PNG,100,out);}comparison.recycle();
                BmoFace testFace=new BmoFace(activity);testFace.layout(0,0,1000,500);
                testFace.power(true,false);require(testFace.frameDelay()>=160,"Bajo consumo");
                testFace.mood("sleep");require(testFace.frameDelay()>=500,"Sueño ligero");
                testFace.animate(true);testFace.animate(false);require(!testFace.isAnimating(),"Detener fotogramas en pausa");
                report.put("expressions",index).put("invalid_metadata_neutral",true).put("mute_restore",true).put("frame_limits",true);
            }catch(Throwable e) {error[0]=e;}
        });
        if(error[0]!=null)throw new AssertionError(error[0]);
        Activity lab=test.startActivitySync(new Intent(test.getTargetContext(),ExpressionLabActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        SystemClock.sleep(500);
        test.runOnMainSync(()-> {
            try {
                require(!(boolean)field(activity,"resumed"),"BMO debe pausar mientras se usa el laboratorio");
                invoke(lab,"voice",new Class<?>[]{});
            }catch(Throwable e) {error[0]=e;}
        });
        if(error[0]!=null)throw new AssertionError(error[0]);
        long deadline=SystemClock.elapsedRealtime()+20000;boolean[] sampled={false};
        while(SystemClock.elapsedRealtime()<deadline&&!sampled[0]) {
            test.runOnMainSync(()-> {try {sampled[0]=((BmoFace)field(lab,"face")).maxAudioLevel()>.05f;}catch(Exception e) {error[0]=e;}});
            SystemClock.sleep(100);
        }
        require(sampled[0],"El laboratorio debe reproducir audio real y leer su envolvente");
        test.runOnMainSync(lab::finish);SystemClock.sleep(500);
        test.runOnMainSync(()-> {
            try {require((boolean)field(activity,"resumed"),"Volver a BMO");report.put("lab_audio_pcm",true).put("lab_isolation",true);}
            catch(Throwable e) {error[0]=e;}
        });
        if(error[0]!=null)throw new AssertionError(error[0]);
        return report.toString();
    }
}
