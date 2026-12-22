package local.bmo.companion;

import android.content.Context;
import android.graphics.*;

/** Fotografía original como entorno completo. No crea una placa de color detrás del rostro. */
final class StudyScene {
    private Bitmap photo;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF target=new RectF();
    private Shader shade;
    private float lastWidth;
    private boolean attempted;
    void draw(Canvas c,Context context,float w,float h,float alpha,boolean dim) {
        if(!attempted) {
            attempted=true;
            try(var in=context.getAssets().open("focus_scene.jpg")) {photo=BitmapFactory.decodeStream(in);}catch(java.io.IOException ignored) { }
        }
        if(photo==null)return;
        float scale=Math.max(w/photo.getWidth(),h/photo.getHeight());
        float pw=photo.getWidth()*scale,ph=photo.getHeight()*scale;
        // Encuadre inferior: conserva a los personajes y el cruce de la foto original.
        target.set((w-pw)/2,h-ph,(w+pw)/2,h);
        paint.setShader(null);paint.setColor(Color.WHITE);paint.setAlpha((int)(255*alpha));c.drawBitmap(photo,null,target,paint);
        if(shade==null||lastWidth!=w) {
            lastWidth=w;shade=new LinearGradient(0,0,w,0,new int[]{0x15000000,0x08000000,0x65000000},new float[]{0,.40f,1},Shader.TileMode.CLAMP);
        }
        paint.setShader(shade);paint.setAlpha((int)(255*alpha));c.drawRect(0,0,w,h,paint);paint.setShader(null);
        if(dim) {paint.setColor(Color.BLACK);paint.setAlpha((int)(80*alpha));c.drawRect(0,0,w,h,paint);}
        paint.setAlpha(255);
    }
    boolean loaded() {return photo!=null;}
}
