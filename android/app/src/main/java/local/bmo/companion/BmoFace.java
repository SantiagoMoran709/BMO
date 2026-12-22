package local.bmo.companion;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import java.util.Random;
import java.util.function.IntSupplier;

/** Conserva la geometría neutral original: ojos .33/.67 x .38, sonrisa .5 x .64. */
public final class BmoFace extends View {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final android.text.TextPaint textInk=new android.text.TextPaint();
    private final Path mouth=new Path();
    private final Runnable tapAction;
    private final GestureDetector gestures;
    private final AnimationEngine director=new AnimationEngine(SystemClock.uptimeMillis(),new Random());
    private final ContextRenderer panel=new ContextRenderer();
    private final DashboardRenderer dashboard=new DashboardRenderer();
    private final StudyScene studyScene=new StudyScene();
    private float studyMix;
    private float musicMix,focusPose;
    private String mood="idle",notice="",context="none";
    private float eyeWidth=1,eyeHeight=1,curve=65,opening,brow,tilt,blush,gazeX,gazeY,level;
    private long noticeUntil,previousFrame;
    private boolean active,lowPower,dark,hot;
    private AudioEnvelope envelope;
    private long audioSamples;
    private float maxAudioLevel;
    private IntSupplier position;
    private ContextContent content;
    private Bitmap artwork;
    private float layoutMix;
    private int ambient=Color.rgb(153,214,170);
    private boolean contentVisible,rhythmAllowed=true;
    private AnimationEngine.Frame motion=director.frame;
    public interface GestureAction {void run(String gesture);}
    private final Runnable frame=new Runnable() {
        public void run() {if(active) {invalidate();postDelayed(this,frameDelay());}}
    };
    public BmoFace(Context context) {this(context,()->{},()->{});}
    public BmoFace(Context context,Runnable tap,Runnable longPress) {this(context,tap,longPress,g->{});}
    public BmoFace(Context context,Runnable tap,Runnable longPress,GestureAction action) {
        super(context);tapAction=tap;setFocusable(true);
        setContentDescription("Cara de BMO. Toca para hablar, doble toque para jugar. Desliza abajo para silenciar, arriba para volver a oír. Mantén pulsado para opciones.");
        gestures=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener() {
            public boolean onDown(MotionEvent e) {
                director.look((e.getX()/Math.max(1,getWidth())-.5f)*12,(e.getY()/Math.max(1,getHeight())-.5f)*7,SystemClock.uptimeMillis());
                action.run("touch");return true;
            }
            public boolean onSingleTapConfirmed(MotionEvent e) {performClick();return true;}
            public boolean onDoubleTap(MotionEvent e) {express(Expression.HAPPY,.85f,"bounce",2400);action.run("play");return true;}
            public void onLongPress(MotionEvent e) {longPress.run();}
            public boolean onFling(MotionEvent a,MotionEvent b,float vx,float vy) {
                if(a==null||b==null)return false;
                float dy=b.getY()-a.getY(),dx=b.getX()-a.getX();
                if(Math.abs(dy)>80*getResources().getDisplayMetrics().density&&Math.abs(dy)>Math.abs(dx)*1.4f) {
                    action.run(dy>0?"mute":"unmute");return true;
                }return false;
            }
        });
    }
    public void mood(String value) {mood=value;director.phase(value,SystemClock.uptimeMillis());redraw();}
    public void conversation(boolean value) {director.conversation(value);rhythmAllowed=!value;}
    public void behavior(float energy,float mood,float curiosity,float enthusiasm,int frequency) {director.states(energy,mood,curiosity,enthusiasm,frequency,SystemClock.uptimeMillis());}
    public void tools(StudyTimer study) {dashboard.enabled=true;dashboard.study=study;panel.professional=true;redraw();}
    public void mode(String value) {dashboard.selected=value;redraw();}
    public void information(org.json.JSONObject raw) {dashboard.accept(raw);redraw();}
    public String informationMode() {return dashboard.shown;}
    public String clockText() {dashboard.clock.model.update(System.currentTimeMillis());return dashboard.clock.model.time;}
    public boolean importantTelemetry() {return dashboard.important();}
    public boolean photoEnvironment() {return studyMix>.98f&&studyScene.loaded();}
    public void express(Expression value,float amount,String gesture,long duration) {
        director.express(value,amount,isAnimation(gesture)?gesture:"none",duration,SystemClock.uptimeMillis());
        redraw();
    }
    public static boolean isAnimation(String value) {return value!=null&&java.util.Set.of("none","nod","bounce","sway","shake","yawn","wake","sleep").contains(value);}
    public void context(String value) {context=value==null?"none":value;redraw();}
    public void contextual(ContextContent value) {
        contentVisible=value!=null&&value.visible();
        director.context(contentVisible?value.kind:"",contentVisible?value.kind+"\n"+value.title+"\n"+value.artist:"",contentVisible?value.state:"",contentVisible,SystemClock.uptimeMillis());
        if(contentVisible) {
            if(content==null||!content.cover.equals(value.cover))artwork=null;
            content=value;
            panel.content(value,SystemClock.uptimeMillis());
        }
        redraw();
    }
    public void artwork(String id,Bitmap value) {if(content!=null&&content.cover.equals(id)) {artwork=value;panel.artwork(id,value,SystemClock.uptimeMillis());redraw();}}
    public void rhythmAllowed(boolean value) {rhythmAllowed=value;}
    public float layoutMix() {return layoutMix;}
    public String contentTitle() {return contentVisible&&content!=null?content.title:"";}
    public boolean hasContextArtwork() {return contentVisible&&artwork!=null;}
    public String contextCoverId() {return contentVisible&&content!=null?content.cover:"";}
    public void power(boolean low,boolean oledDark) {lowPower=low;dark=oledDark;director.power(low);redraw();}
    public void heat(boolean value) {hot=value;}
    public long frameDelay() {
        if(mood.equals("sleep"))return 500;if(hot)return 166;
        boolean dancing=contentVisible&&content!=null&&content.rhythm()&&rhythmAllowed;
        return lowPower?(dancing||mood.equals("speaking")?83:166):mood.equals("speaking")?33:dancing?41:66;
    }
    public String expressionId() {return director.expression(SystemClock.uptimeMillis()).id();}
    public AnimationEngine.Frame motion() {return motion;}
    public long autonomousCount() {return director.autonomousCount;}
    public long contextReactionCount() {return director.contextCount;}
    public long musicalFrames() {return director.musicFrames;}
    public long conversationalFrames() {return director.conversationFrames;}
    public long doubleBlinkCount() {return director.doubleBlinkCount;}
    public void audio(AudioEnvelope audio,IntSupplier clock) {envelope=audio;position=clock;level=0;}
    public void clearAudio() {envelope=null;position=null;level=0;}
    public float audioLevel() {return level;}
    public boolean hasEnvelope() {return envelope!=null;}
    public long audioSamples() {return audioSamples;}
    public float maxAudioLevel() {return maxAudioLevel;}
    public void notice(String value) {notice=value;noticeUntil=SystemClock.uptimeMillis()+6000;redraw();}
    public void persistentNotice(String value) {notice=value;noticeUntil=Long.MAX_VALUE;redraw();}
    public void animate(boolean value) {active=value;removeCallbacks(frame);previousFrame=0;if(active) {director.resume(SystemClock.uptimeMillis());post(frame);}}
    public boolean isAnimating() {return active;}
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    public boolean onTouchEvent(MotionEvent e) {return gestures.onTouchEvent(e);}
    public boolean performClick() {super.performClick();tapAction.run();return true;}
    protected void onDetachedFromWindow() {animate(false);clearAudio();super.onDetachedFromWindow();}
    private float lerp(float a,float b,float speed) {return a+(b-a)*speed;}
    private void redraw() {if(!active)invalidate();} // Un solo reloj incluso si llegan diez muestras/s.
    protected void onDraw(Canvas c) {
        super.onDraw(c);long now=SystemClock.uptimeMillis();
        float blend=previousFrame==0?1:1-(float)Math.exp(-Math.min(250,now-previousFrame)/140.0);previousFrame=now;
        String mode=dashboard.resolve(contentVisible?content:null,now);
        boolean focus=dashboard.enabled&&mode.equals("study");
        studyMix=lerp(studyMix,focus?1:0,blend*.65f);
        focusPose=lerp(focusPose,focus?1:0,blend*.65f);
        boolean musicScene=dashboard.enabled&&mode.equals("media")&&contentVisible&&content!=null&&!content.kind.equals("game")&&!content.kind.equals("programming");
        musicMix=lerp(musicMix,musicScene?1:0,blend*.65f);
        layoutMix=lerp(layoutMix,contentVisible||dashboard.enabled?1:0,blend*.65f);
        if(dashboard.enabled)director.environment(mode,true,now);
        boolean sleep=mood.equals("sleep"),speaking=mood.equals("speaking");
        boolean rhythmic=contentVisible&&content!=null&&content.rhythm()&&rhythmAllowed&&!speaking&&!sleep;
        motion=director.tick(now,rhythmic,rhythmic?content.rms:0,rhythmic?content.bass:0,rhythmic?content.treble:0,rhythmic&&content.beat);
        Expression e=motion.expression;float strength=motion.intensity;
        float targetHeight=sleep?0:1+(e.eyes-1)*strength;
        if(!sleep&&e==Expression.ASLEEP)targetHeight=0;
        eyeHeight=lerp(eyeHeight,targetHeight,blend);eyeWidth=lerp(eyeWidth,1+(e.width-1)*strength,blend);
        curve=lerp(curve,65+(e.curve-65)*strength,blend);opening=lerp(opening,e.open*strength,blend);
        brow=lerp(brow,e.brow*strength,blend);tilt=lerp(tilt,e.tilt*strength,blend);
        blush=lerp(blush,(e==Expression.BLUSHING||e==Expression.EMBARRASSED)?strength:0,blend);
        gazeX=motion.gazeX;gazeY=motion.gazeY;
        float measured=0;
        if(speaking&&envelope!=null&&position!=null)try {
            measured=envelope.at(position.getAsInt());audioSamples++;maxAudioLevel=Math.max(maxAudioLevel,measured);
        }catch(RuntimeException ignored) { }
        level=lerp(level,measured,measured>level?.85f:.65f);
        float w=getWidth(),h=getHeight(),u=Math.min(w/1000f,h/500f);
        int bg=Color.rgb(153,214,170);
        if(mood.equals("thinking")||context.equals("programming"))bg=Color.rgb(155,202,207);
        else if(mood.equals("listening"))bg=Color.rgb(159,218,184);
        else if(context.equals("music"))bg=Color.rgb(183,201,218);
        else if(context.equals("game"))bg=Color.rgb(179,217,150);
        else if(context.equals("movie"))bg=Color.rgb(162,190,205);
        else if(mood.equals("error")||context.equals("alert"))bg=Color.rgb(218,190,151);
        int target=contentVisible&&content!=null?content.background:bg;
        ambient=blendColor(ambient,target,blend*.5f);bg=ambient;
        if(sleep||dark)bg=Color.rgb(43,72,64);
        boolean musicEmpty=dashboard.enabled&&mode.equals("music_empty");
        c.drawColor(musicEmpty?Color.rgb(44,62,52):bg);
        if(musicMix>.001f)panel.musicBackground(c,w,h,musicMix,sleep||dark);
        if(studyMix>.001f)studyScene.draw(c,getContext(),w,h,studyMix,sleep||dark);
        if(dashboard.enabled)dashboard.background(c,w,h,musicEmpty?0:layoutMix*(1-studyMix)*(1-musicMix),bg,sleep||dark);else panel.background(c,w,h,layoutMix,sleep||dark);
        c.save();
        // Una única escala uniforme conserva todas las proporciones de la cara original.
        float scale=(1-.22f*layoutMix)*(1-focusPose)+.32f*focusPose;
        c.translate(w*((.5f-.25f*layoutMix)*(1-focusPose)+.105f*focusPose),h*(.5f-.35f*focusPose));c.scale(scale,scale);c.translate(-w*.5f,-h*.5f);
        c.translate(motion.x*w,motion.y*h);c.scale(motion.scale,motion.scale,w*.5f,h*.5f);
        c.rotate(Math.max(-6,Math.min(6,tilt*.45f+motion.rotation)),w*.5f,h*.5f);
        int faceInk=(sleep||dark)?Color.rgb(133,177,151):Color.rgb(22,53,43);
        if(musicEmpty)faceInk=Color.rgb(226,237,224);
        if(focusPose>.5f)faceInk=Color.rgb(247,237,215);
        int edge=Color.argb((int)(studyMix*150),18,28,22);
        ink.setColor(faceInk);
        ink.setStrokeCap(Paint.Cap.ROUND);ink.setStrokeWidth(15*u);
        float y=h*.38f;
        for(int eye=0;eye<2;eye++) {
            float x=w*(eye==0?.33f:.67f)+gazeX*u,ey=y+gazeY*u;
            float height=30*eyeHeight*motion.blink;
            if(height<3) {
                ink.setStyle(Paint.Style.STROKE);
                if(studyMix>.01f) {ink.setColor(edge);ink.setStrokeWidth(19*u);c.drawLine(x-24*u,ey,x+24*u,ey,ink);ink.setColor(faceInk);ink.setStrokeWidth(15*u);}
                c.drawLine(x-24*u,ey,x+24*u,ey,ink);
            }
            else {
                ink.setStyle(Paint.Style.FILL);float rx=(mood.equals("listening")?24:19)*eyeWidth;
                float asym=e==Expression.CONFUSED&&eye==1?.6f:1;
                if(studyMix>.01f) {ink.setColor(edge);c.drawRoundRect(x-(rx+1.5f)*u,ey-(height*asym+1.5f)*u,x+(rx+1.5f)*u,ey+(height*asym+1.5f)*u,19*u,19*u,ink);ink.setColor(faceInk);}
                c.drawRoundRect(x-rx*u,ey-height*u*asym,x+rx*u,ey+height*u*asym,18*u,18*u,ink);
            }
            if(Math.abs(brow)>1) {ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(8*u);
                float direction=eye==0?1:-1;c.drawLine(x-27*u,ey-46*u-direction*brow*u,x+27*u,ey-46*u+direction*brow*u,ink);ink.setStrokeWidth(15*u);}
        }
        float mx=w*.5f,my=h*.64f;ink.setStyle(Paint.Style.STROKE);
        float open=sleep?0:Math.max(opening,motion.yawn);
        // La música mueve el rostro, nunca la boca como si BMO cantara.
        if(contentVisible&&content!=null&&content.musicPlaying&&!speaking)open=0;
        if(speaking)open=envelope==null?0:level*37;
        if((speaking&&open>1)||(!speaking&&open>2)) {ink.setStyle(Paint.Style.FILL);c.drawOval(mx-39*u,my-open*u,mx+39*u,my+open*u,ink);}
        else if(mood.equals("thinking")||mood.equals("listening"))c.drawOval(mx-17*u,my-21*u,mx+17*u,my+21*u,ink);
        else if(sleep||e==Expression.ASLEEP)c.drawLine(mx-25*u,my,mx+25*u,my,ink);
        else {mouth.reset();mouth.moveTo(mx-66*u,my-8*u);mouth.quadTo(mx,my+curve*u,mx+66*u,my-8*u);
            if(studyMix>.01f) {ink.setColor(edge);ink.setStrokeWidth(19*u);c.drawPath(mouth,ink);ink.setColor(faceInk);ink.setStrokeWidth(15*u);}
            c.drawPath(mouth,ink);}
        if(blush>.01f) {ink.setStyle(Paint.Style.FILL);ink.setColor(Color.argb((int)(100*blush),222,127,130));
            c.drawOval(w*.24f-30*u,h*.53f-12*u,w*.24f+30*u,h*.53f+12*u,ink);
            c.drawOval(w*.76f-30*u,h*.53f-12*u,w*.76f+30*u,h*.53f+12*u,ink);}
        c.restore();
        if(dashboard.enabled&&!mode.equals("media"))dashboard.draw(c,w,h,u,now,sleep||dark);
        else if(dashboard.enabled)panel.draw(c,w,h,u,layoutMix*dashboard.opacity(now),now,sleep||dark,motion);
        else drawContext(c,w,h,u,now,sleep||dark);
        if(now<noticeUntil&&!(focus&&notice.startsWith("Toca para hablar"))) {ink.setColor(focus?Color.WHITE:(sleep||dark)?Color.rgb(133,177,151):Color.rgb(22,53,43));ink.setStyle(Paint.Style.FILL);
            ink.setTextAlign(Paint.Align.CENTER);ink.setTextSize(18*u);
            textInk.set(ink);CharSequence text=android.text.TextUtils.ellipsize(notice,textInk,w*(1-.55f*layoutMix),android.text.TextUtils.TruncateAt.END);
            c.drawText(text.toString(),w*(.5f-.25f*layoutMix),h*.91f,ink);}
    }
    private static int blendColor(int a,int b,float t) {
        return Color.rgb((int)(Color.red(a)+(Color.red(b)-Color.red(a))*t),(int)(Color.green(a)+(Color.green(b)-Color.green(a))*t),(int)(Color.blue(a)+(Color.blue(b)-Color.blue(a))*t));
    }
    private void drawContext(Canvas c,float w,float h,float u,long now,boolean dim) {
        panel.draw(c,w,h,u,layoutMix,now,dim,motion);
    }
}
