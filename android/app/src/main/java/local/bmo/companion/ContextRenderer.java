package local.bmo.companion;

import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;

/** Presentación Canvas sin controles. Dos portadas como máximo durante una transición. */
final class ContextRenderer {
    boolean professional;
    private final MusicCards music=new MusicCards();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path rounded=new Path();
    private final RectF rect=new RectF();
    private final Typeface regular=Typeface.create("sans-serif",Typeface.NORMAL),medium=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    private ContextContent current,previous;
    private Bitmap art,oldArt;
    private long changedAt,imageAt;
    void musicBackground(Canvas c,float w,float h,float alpha,boolean dim) {music.background(c,w,h,alpha,dim);}
    private int palette;
    private Shader gradient;
    private float gradientW,gradientH;

    void content(ContextContent value,long now) {
        if(value==null||!value.visible())return;
        if(current==null||!identity(current).equals(identity(value))) {
            previous=current;oldArt=art;changedAt=now;
            if(current==null||!current.cover.equals(value.cover))art=null;
        }
        if(current!=null&&!current.cover.equals(value.cover))art=null;
        if(palette!=value.background) {palette=value.background;gradient=null;}
        current=value;
        if(musical(value)) {music.content(value,now);if(art!=null)music.artwork(value.cover,art);}
    }
    private static String identity(ContextContent c) {return c.kind+"\n"+c.title+"\n"+c.artist;}
    void artwork(String id,Bitmap bitmap,long now) {
        if(current!=null&&current.cover.equals(id)&&art!=bitmap) {art=bitmap;imageAt=now;}
        if(current!=null&&musical(current))music.artwork(id,bitmap);
    }
    void background(Canvas c,float w,float h,float mix,boolean dim) {
        if(current==null||mix<.005f||dim)return;
        if(gradient==null||gradientW!=w||gradientH!=h) {
            gradientW=w;gradientH=h;
            int hue=Color.rgb((int)(Color.red(palette)*.8),(int)(Color.green(palette)*.8),(int)(Color.blue(palette)*.8));
            gradient=new LinearGradient(w*.4f,h,w,0,new int[]{Color.TRANSPARENT,Color.argb(65,Color.red(hue),Color.green(hue),Color.blue(hue))},null,Shader.TileMode.CLAMP);
        }
        paint.setStyle(Paint.Style.FILL);paint.setShader(gradient);paint.setAlpha((int)(255*mix));c.drawRect(0,0,w,h,paint);paint.setShader(null);paint.setAlpha(255);
    }
    void draw(Canvas c,float w,float h,float u,float mix,long now,boolean dim,AnimationEngine.Frame motion) {
        if(current==null||mix<.005f)return;
        if(professional&&musical(current)) {music.draw(c,w,h,u,mix,now,dim,motion);return;}
        c.save();c.clipRect(w*.505f,0,w,h);c.translate((1-mix)*w*.075f,(1-mix)*h*.025f);
        float transition=Math.min(1,Math.max(0,(now-changedAt)/420f));
        // La portada anterior y sus textos salen juntos; nunca se asigna su imagen al título nuevo.
        if(previous!=null&&transition<1) {
            c.save();c.translate(-transition*14*u,0);panel(c,previous,oldArt,w,h,u,mix*(1-transition),1,dim,now,motion);c.restore();
        }
        c.save();c.translate((1-transition)*14*u,0);
        panel(c,current,art,w,h,u,mix*transition,Math.min(1,Math.max(0,(now-imageAt)/250f)),dim,now,motion);c.restore();
        if(transition>=1) {previous=null;oldArt=null;}
        c.restore();
    }
    private static boolean musical(ContextContent c) {return c.kind.equals("music")||c.kind.equals("media")||c.kind.equals("video");}
    private void panel(Canvas c,ContextContent item,Bitmap bitmap,float w,float h,float u,float alpha,float imageFade,boolean dim,long now,AnimationEngine.Frame motion) {
        if(alpha<.005f)return;
        int color=dim?Color.rgb(133,177,151):professional?UiTheme.WHITE:Color.rgb(22,53,43);
        float left=w*.545f,width=w*.395f,top=h*.075f,areaH=h*.555f;
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);
        if(bitmap!=null) {
            float ratio=Math.min(width/bitmap.getWidth(),areaH/bitmap.getHeight());
            float iw=bitmap.getWidth()*ratio,ih=bitmap.getHeight()*ratio;
            rect.set(left+(width-iw)/2,top+(areaH-ih)/2,left+(width+iw)/2,top+(areaH+ih)/2);
            // Sombras geométricas ligeras, sin blur ni capas fuera de pantalla por fotograma.
            for(int i=3;i>=1;i--) {
                paint.setColor(Color.argb((int)(alpha*imageFade*(i==1?14:5)),12,35,29));
                c.drawRoundRect(rect.left-i*2*u,rect.top+i*u,rect.right+i*2*u,rect.bottom+i*3*u,(12+i)*u,(12+i)*u,paint);
            }
            rounded.reset();rounded.addRoundRect(rect,12*u,12*u,Path.Direction.CW);
            c.save();c.clipPath(rounded);paint.setColor(Color.WHITE);paint.setAlpha((int)(255*alpha*imageFade));c.drawBitmap(bitmap,null,rect,paint);c.restore();
        }else {
            paint.setColor(color);paint.setAlpha((int)(alpha*55));paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2*u);
            c.drawRoundRect(left+width*.29f,top+areaH*.18f,left+width*.71f,top+areaH*.82f,16*u,16*u,paint);
            label(c,item.kind.equals("game")?"✦":item.kind.equals("programming")?"{ }":item.kind.equals("music")?"♫":"▶",left+width*.5f,top+areaH*.59f,width,60*u,color,alpha*.65f,true,false);
            label(c,"Imagen no disponible",left+width*.5f,top+areaH*.94f,width,11*u,color,alpha*.65f,true,false);
        }
        String detail=item.platform+(item.state.equals("paused")?" · En pausa":"");
        if(item.kind.equals("game"))detail+=" · "+time(item.gameSeconds)+" abierto";
        label(c,detail,left,h*.695f,width,11*u,color,alpha*.72f,false,true);
        // Dos líneas para el título, sin marquee perpetuo ni textos encima de la portada.
        text.setTypeface(medium);text.setTextSize(24*u);
        String title=item.title;int count=text.breakText(title,true,width,null);
        String first=title,second="";
        if(count<title.length()) {
            int space=title.lastIndexOf(' ',count);int split=space>count/2?space:count;
            if(split>0&&split<title.length()&&Character.isLowSurrogate(title.charAt(split)))split--;
            first=title.substring(0,split);second=title.substring(split).stripLeading();
        }
        label(c,first,left,h*.759f,width,24*u,color,alpha,false,true);
        boolean two=!second.isEmpty();
        if(two)label(c,second,left,h*.759f+28*u,width,24*u,color,alpha,false,true);
        float artistY=h*.759f+(two?53:31)*u;
        if(!item.artist.isBlank())label(c,item.artist,left,artistY,width,15*u,color,alpha*.85f,false,false);
        float py=h*.925f;
        if(!item.secondary.isBlank())label(c,"♫ "+item.secondary,left,h*.964f,width,11*u,color,alpha*.7f,false,false);
        else if(item.duration>0) {
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2*u);paint.setStrokeCap(Paint.Cap.ROUND);paint.setColor(color);paint.setAlpha((int)(alpha*35));
            c.drawLine(left,py,left+width,py,paint);paint.setAlpha((int)(alpha*170));
            c.drawLine(left,py,left+width*(float)(item.progress()/item.duration),py,paint);
            label(c,time(item.progress())+" / "+time(item.duration),left,py+16*u,width,10*u,color,alpha*.6f,false,false);
        }
        // Tres bandas medidas, repetidas de forma simétrica; no representan nueve frecuencias distintas.
        if(motion.music>.004f&&item.musicPlaying) {
            float center=left+width*.5f,base=top-9*u;
            paint.setColor(color);paint.setAlpha((int)(alpha*95));paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(3*u);
            for(int i=-4;i<=4;i++) {
                int band=Math.abs(i)%3;float value=band==0?item.bass:band==1?item.mid:item.treble;
                float height=(value*13+motion.music*4)*u;
                c.drawLine(center+i*7*u,base,center+i*7*u,base-height,paint);
            }
            paint.setStyle(Paint.Style.FILL);paint.setAlpha((int)(alpha*motion.beat*40));
            for(int i=0;i<3;i++)c.drawCircle(left+width*(i+1)/4,top+areaH*.55f-motion.beat*12*u,2*u,paint);
        }
        paint.setAlpha(255);paint.setStyle(Paint.Style.FILL);
    }
    private void label(Canvas c,String value,float x,float y,float width,float size,int color,float alpha,boolean center,boolean bold) {
        text.setTypeface(bold?medium:regular);text.setTextAlign(center?Paint.Align.CENTER:Paint.Align.LEFT);text.setColor(color);text.setAlpha((int)(255*alpha));text.setTextSize(size);
        CharSequence fitted=TextUtils.ellipsize(value,text,width,TextUtils.TruncateAt.END);c.drawText(fitted.toString(),x,y,text);
    }
    private static String time(double value) {int seconds=(int)Math.max(0,value);return seconds/60+":"+(seconds%60<10?"0":"")+seconds%60;}
}
