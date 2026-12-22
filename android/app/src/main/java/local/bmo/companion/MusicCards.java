package local.bmo.companion;

import android.graphics.*;
import java.util.ArrayDeque;

/** Cristal y portadas en abanico. El historial contiene solo imágenes recibidas de reproducciones reales. */
final class MusicCards {
    private static final class Cover {
        final String key,title,artist;
        Bitmap image;
        BitmapShader shader;
        final Matrix matrix=new Matrix();
        Cover(ContextContent c) {key=identity(c);title=c.title;artist=c.artist;}
    }
    private final ArrayDeque<Cover> recent=new ArrayDeque<>();
    private Cover front;
    private ContextContent content;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final UiTheme ui=new UiTheme();
    private final RectF r=new RectF();
    private Shader ambient;
    private int palette;
    private int wash;
    private float lastW,lastH;
    private long changed;
    static String identity(ContextContent c) {return c.kind+"\n"+c.title+"\n"+c.artist;}
    void content(ContextContent value,long now) {
        if(front==null||!front.key.equals(identity(value))) {
            if(front!=null&&front.image!=null) {recent.addFirst(front);while(recent.size()>4)recent.removeLast();}
            recent.removeIf(c->c.key.equals(identity(value)));front=new Cover(value);changed=now;
        }
        if(value.accent!=palette||value.background!=wash) {palette=value.accent;wash=value.background;ambient=null;}
        content=value;
    }
    void artwork(String id,Bitmap image) {
        if(content==null||!content.cover.equals(id)||front.image==image)return;
        front.image=image;front.shader=new BitmapShader(image,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
    }
    void draw(Canvas c,float w,float h,float u,float opacity,long now,boolean dim,AnimationEngine.Frame motion) {
        if(content==null||opacity<.005f)return;
        c.save();c.clipRect(w*.505f,0,w,h);
        float fade=Math.min(1,(now-changed)/450f),a=opacity*(dim?.65f:1);
        float cx=w*.755f,top=h*.075f,cw=w*.278f,ch=h*.66f;
        Cover[] history=recent.toArray(new Cover[0]);
        // Fichas laterales: reproducciones recientes; nunca una cola futura inventada.
        for(int i=Math.min(3,history.length-1);i>=0;i--) {
            float side=i%2==0?-1:1,offset=(i<2?.42f:.65f)*cw;
            c.save();c.translate(cx+side*offset,top+ch*.5f+14*u);c.rotate(side*(i<2?7:12));c.scale(i<2?.82f:.69f,i<2?.88f:.78f);
            r.set(-cw/2,-ch/2,cw/2,ch/2);card(c,history[i],r,u,a*(i<2?.72f:.43f),false);c.restore();
        }
        c.save();c.translate(0,(1-fade)*12*u);r.set(cx-cw/2,top,cx+cw/2,top+ch);
        card(c,front,r,u,a*fade,true);
        float cardX=r.left+18*u,cardWidth=r.width()-36*u;
        p.setColor(Color.argb((int)(125*a*fade),9,15,12));c.drawRoundRect(cardX-7*u,r.top+10*u,cardX+Math.min(cardWidth,175*u),r.top+38*u,14*u,14*u,p);
        ui.label(c,content.platform+(content.state.equals("paused")?" · En pausa":""),cardX,r.top+28*u,12*u,cardWidth,UiTheme.WHITE,a*fade,true);
        ui.label(c,content.title,cardX,r.bottom-46*u,23*u,cardWidth,UiTheme.WHITE,a*fade,true);
        ui.label(c,content.artist,cardX,r.bottom-20*u,15*u,cardWidth,UiTheme.WHITE,a*fade,false);c.restore();
        if(history.length>0)ui.label(c,"REPRODUCCIONES RECIENTES",w*.55f,h*.785f,9*u,w*.40f,UiTheme.MUTED,a*.75f,false);
        // Banda de cristal: información y progreso reales, sin botones decorativos que no funcionen.
        float left=w*.535f,width=w*.43f,y=h*.83f,height=h*.13f;
        p.setStyle(Paint.Style.FILL);p.setColor(Color.argb((int)(125*a),13,19,16));c.drawRoundRect(left,y,left+width,y+height,25*u,25*u,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(u);p.setColor(Color.argb((int)(50*a),239,245,235));c.drawRoundRect(left,y,left+width,y+height,25*u,25*u,p);p.setStyle(Paint.Style.FILL);
        float textX=left+18*u,available=width-130*u;
        ui.label(c,content.state.equals("paused")?"EN PAUSA":"EN REPRODUCCIÓN",textX,y+23*u,10*u,available,UiTheme.ACCENT,a,true);
        ui.label(c,content.title,textX,y+47*u,16*u,available,UiTheme.WHITE,a,true);
        if(content.duration>0) {
            String elapsed=DashboardRenderer.duration((long)content.progress()),remaining="−"+DashboardRenderer.duration((long)Math.max(0,content.duration-content.progress()));
            ui.label(c,elapsed+"  /  "+remaining,left+width-106*u,y+27*u,11*u,100*u,UiTheme.WHITE,a,false);
            ui.line(c,textX,y+height-10*u,width-36*u,(float)(content.progress()/content.duration),UiTheme.WHITE,a,u);
        }
        if(motion.music>.004f&&content.musicPlaying) {
            p.setColor(UiTheme.WHITE);p.setAlpha((int)(180*a));p.setStrokeWidth(3*u);p.setStrokeCap(Paint.Cap.ROUND);
            for(int i=0;i<9;i++) {float band=i%3==0?content.bass:i%3==1?content.mid:content.treble;float x=left+width-100*u+i*7*u;float bar=(band*22+motion.music*6)*u;c.drawLine(x,y+47*u,x,y+47*u-bar,p);}
        }
        p.setShader(null);p.setAlpha(255);c.restore();
    }
    void background(Canvas c,float w,float h,float alpha,boolean dim) {
        if(content==null)return;
        if(ambient==null||lastW!=w||lastH!=h) {
            lastW=w;lastH=h;
            int center=blend(palette,wash,.72f),edge=blend(palette,wash,.52f);
            ambient=new RadialGradient(w*.57f,h*.35f,w*.8f,new int[]{center,edge},null,Shader.TileMode.CLAMP);
        }
        p.setShader(ambient);p.setAlpha((int)(255*alpha));c.drawRect(0,0,w,h,p);p.setShader(null);
        if(dim) {p.setColor(Color.BLACK);p.setAlpha((int)(70*alpha));c.drawRect(0,0,w,h,p);}p.setAlpha(255);
    }
    private static int blend(int a,int b,float t) {return Color.rgb((int)(Color.red(a)*(1-t)+Color.red(b)*t),(int)(Color.green(a)*(1-t)+Color.green(b)*t),(int)(Color.blue(a)*(1-t)+Color.blue(b)*t));}
    private void card(Canvas c,Cover cover,RectF box,float u,float a,boolean hero) {
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(Color.argb((int)(75*a),0,0,0));
        c.drawRoundRect(box.left-5*u,box.top+7*u,box.right+5*u,box.bottom+11*u,32*u,32*u,p);
        if(cover.shader!=null) {
            float s=Math.max(box.width()/cover.image.getWidth(),box.height()/cover.image.getHeight());
            cover.matrix.reset();cover.matrix.setScale(s,s);cover.matrix.postTranslate(box.centerX()-cover.image.getWidth()*s/2,box.centerY()-cover.image.getHeight()*s/2);cover.shader.setLocalMatrix(cover.matrix);
            p.setShader(cover.shader);p.setAlpha((int)(255*a));c.drawRoundRect(box,30*u,30*u,p);p.setShader(null);
        }else {
            p.setColor(Color.argb((int)(220*a),36,48,40));c.drawRoundRect(box,30*u,30*u,p);
            ui.label(c,"♫",box.centerX()-25*u,box.centerY(),60*u,70*u,UiTheme.ACCENT,a,false);
            ui.label(c,"Imagen no disponible",box.left+18*u,box.centerY()+28*u,12*u,box.width()-36*u,UiTheme.MUTED,a,false);
        }
        p.setColor(Color.argb((int)(hero?150*a:180*a),8,14,11));
        // Banda inferior translúcida, recortada a la misma ficha.
        c.save();c.clipRect(box.left,box.bottom-107*u,box.right,box.bottom);c.drawRoundRect(box,30*u,30*u,p);c.restore();
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.2f*u);p.setColor(Color.argb((int)(105*a),246,245,230));c.drawRoundRect(box,30*u,30*u,p);p.setStyle(Paint.Style.FILL);
        if(!hero) {
            ui.label(c,cover.title,box.left+13*u,box.bottom-34*u,15*u,box.width()-26*u,UiTheme.WHITE,a,true);
            ui.label(c,cover.artist,box.left+13*u,box.bottom-14*u,11*u,box.width()-26*u,UiTheme.WHITE,a,false);
        }
    }
}
