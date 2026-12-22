package local.bmo.companion;

import java.util.Random;

/** Director local, sin Android, red ni entrada táctil. Reloj y azar inyectables. */
public final class AnimationEngine {
    public static final class Frame {
        public float x,y,rotation,scale=1,gazeX,gazeY,blink=1,music,beat;
        public Expression expression=Expression.NEUTRAL;
        public float intensity=.65f,yawn;
        public String clip="quiet",owner="idle";
    }
    private final Random random;
    public final Frame frame=new Frame();
    private String phase="idle",kind="",key="",state="",clip="quiet",pending="";
    private long previous=-1,started,ends,nextIdle,nextGaze,nextBlink,blinkAt=-10000,pendingUntil,explicitUntil,wakeAt=-10000;
    private boolean conversation,asleep,doubleBlink,visible,lowPower;
    private int frequency=1,previousChoice=-1;
    private float energy=.8f,curiosity=.75f,enthusiasm=.6f,emotion=.7f;
    private float gazeX,gazeY,targetX,targetY;
    private Expression explicit=Expression.NEUTRAL;
    private float explicitIntensity=.65f;
    private String explicitAnimation="none";
    private String environment="";
    private boolean informationVisible;
    private long explicitAt;
    private long lookUntil;
    private float lookX,lookY;
    private long beatAt=-10000;
    private boolean previousBeat;
    private float danceSide=1;
    public long autonomousCount,contextCount,doubleBlinkCount,musicFrames,conversationFrames;

    public AnimationEngine(long now,Random random) {
        this.random=random;nextIdle=now+4500+random.nextInt(3500);
        nextGaze=now+1500;nextBlink=now+2000+random.nextInt(2500);
    }
    private static float clamp(float v,float min,float max) {return Math.max(min,Math.min(max,v));}
    private static float smooth(float v,float target,float dt,float seconds) {return v+(target-v)*(1-(float)Math.exp(-dt/seconds));}
    private static float envelope(float t) {return (float)Math.pow(Math.sin(Math.PI*clamp(t,0,1)),2);}
    public void phase(String value,long now) {
        boolean sleeping=value.equals("sleep");
        if(asleep&&!sleeping)wakeAt=now;
        asleep=sleeping;phase=value;
    }
    public void conversation(boolean value) {conversation=value;}
    public void power(boolean value) {lowPower=value;}
    public void environment(String value,boolean visible,long now) {
        if(!environment.equals(value)&&visible)queue(value.equals("study")?"focus":"inspect",now);
        environment=value;informationVisible=visible;
    }
    public void look(float x,float y,long now) {lookX=clamp(x,-15,15);lookY=clamp(y,-10,10);lookUntil=now+1200;}
    public void states(float en,float mood,float curious,float excited,int rate,long now) {
        energy=clamp(en,0,1);emotion=clamp(mood,0,1);curiosity=clamp(curious,0,1);enthusiasm=clamp(excited,0,1);
        int chosen=Math.max(0,Math.min(3,rate));
        if(chosen!=frequency) {frequency=chosen;schedule(now);if(chosen==0)ends=now;}
    }
    public void express(Expression value,float amount,String animation,long duration,long now) {
        explicit=value==null?Expression.NEUTRAL:value;
        explicitIntensity=Float.isFinite(amount)?clamp(amount,0,1):.5f;
        explicitAnimation=animation==null?"none":animation;explicitAt=now;
        explicitUntil=duration<=0?Long.MAX_VALUE:now+duration;
    }
    public Expression expression(long now) {return now<explicitUntil?explicit:frame.expression;}
    public void context(String newKind,String newKey,String newState,boolean shown,long now) {
        boolean changed=shown&&(!visible||!key.equals(newKey));
        boolean removed=visible&&!shown;
        boolean paused=shown&&state.equals("playing")&&newState.equals("paused");
        kind=newKind;key=newKey;state=newState;visible=shown;
        if(changed)queue("inspect",now);
        else if(removed)queue("farewell",now);
        else if(paused)queue("relax",now);
    }
    private void queue(String value,long now) {pending=value;pendingUntil=now+8000;}
    private void schedule(long now) {nextIdle=now+(frequency==3?12000:frequency==2?25000:45000)+random.nextInt(18000);}
    private void start(String value,long now,boolean context) {
        clip=value;started=now;ends=now+3000+random.nextInt(1800);
        if(value.equals("explore"))ends=now+5500+random.nextInt(1500);
        if(context)contextCount++;else autonomousCount++;
        schedule(ends);
    }
    private void idle(long now) {
        if(energy<.4f) {start(random.nextBoolean()?"yawn":"drowsy",now,false);return;}
        if((visible||informationVisible)&&curiosity>.45f&&random.nextFloat()<.3f) {start("inspect",now,false);return;}
        String[] choices=environment.equals("study")||environment.equals("programming")?new String[]{"focus","ponder","soft_smile","relax","left","up"}:
            kind.equals("game")?new String[]{"focus","curious","smile","explore","double_take","happy_hop"}:
            new String[]{"left","right","up","down","curious","smile","relax","explore","confused","laugh","excited","scan","peek","stretch","soft_smile","double_take","happy_hop","settle"};
        int pick=random.nextInt(choices.length);if(pick==previousChoice)pick=(pick+1)%choices.length;previousChoice=pick;
        String selected=choices[pick];if(selected.equals("excited")&&(enthusiasm<.55f||emotion<.5f))selected="smile";
        start(selected,now,false);
    }
    /** Audio ya validado/fresco por el adaptador. No se inventan pulsos ni tempo. */
    public Frame tick(long now,boolean audioFresh,float rms,float bass,float treble,boolean beat) {
        float dt=previous<0?.066f:clamp((now-previous)/1000f,0,.25f);previous=now;
        boolean occupied=conversation||!phase.equals("idle");
        boolean explicitActive=now<explicitUntil;
        if(occupied||asleep)ends=now; // No reanudar un gesto antiguo a mitad de una frase.
        if(!occupied&&!explicitActive&&!asleep) {
            if(!pending.isEmpty()) {
                if(now<pendingUntil)start(pending,now,true);
                pending="";
            }else if(frequency>0&&now>=nextIdle&&now>=ends)idle(now);
        }
        Frame f=frame;
        f.clip="quiet";f.owner=asleep?"sleep":occupied?"conversation":"idle";
        f.expression=explicitActive?explicit:Expression.NEUTRAL;f.intensity=explicitActive?explicitIntensity:.6f;f.yawn=0;
        float x=0,y=0,rotation=0,scale=1;
        float gx=0,gy=0;
        if(now>=nextGaze) {
            targetX=(random.nextFloat()-.5f)*7;targetY=(random.nextFloat()-.5f)*5;
            nextGaze=now+2200+random.nextInt(6000);
        }
        gx=targetX;gy=targetY;
        if(now<lookUntil) {gx=lookX;gy=lookY;}
        if(!occupied&&!explicitActive&&!asleep&&now<ends) {
            float t=(now-started)/(float)(ends-started),a=envelope(t);
            f.clip=clip;f.owner=clip.equals("inspect")||clip.equals("farewell")?"context":"autonomous";
            switch(clip) {
                case "left" -> {gx=-13*a;x=-.014f*a;}
                case "right" -> {gx=13*a;x=.014f*a;}
                case "up" -> {gy=-10*a;y=-.009f*a;}
                case "down" -> {gy=9*a;y=.009f*a;}
                case "inspect" -> {gx=15*a;gy=-2*a;x=.018f*a;rotation=3*a;scale+=.025f*a;f.expression=Expression.CURIOUS;}
                case "farewell" -> {gx=14*a;rotation=2*a;f.expression=Expression.THOUGHTFUL;}
                case "curious" -> {gx=7*a;gy=-6*a;rotation=-3*a;scale+=.02f*a;f.expression=Expression.CURIOUS;}
                case "smile" -> {f.expression=Expression.HAPPY;f.intensity=.3f+.5f*a;}
                case "laugh" -> {f.expression=Expression.LAUGHING;y=-.005f*a*Math.abs((float)Math.sin(t*Math.PI*5));rotation=(float)Math.sin(t*Math.PI*4)*a*1.5f;}
                case "excited" -> {f.expression=Expression.EXCITED;y=-.018f*a*Math.abs((float)Math.sin(t*Math.PI*3));}
                case "confused" -> {f.expression=Expression.CONFUSED;rotation=-3*a;gx=-6*a;}
                case "focus" -> {f.expression=Expression.FOCUSED;gy=4*a;scale+=.015f*a;}
                case "relax" -> {f.expression=Expression.HAPPY;f.intensity=.25f;rotation=(float)Math.sin(t*Math.PI*2)*a;scale-=.015f*a;}
                case "yawn" -> {f.expression=Expression.TIRED;f.yawn=30*a;gy=-3*a;}
                case "drowsy" -> {f.expression=Expression.TIRED;y=.006f*a;rotation=2*a;}
                case "explore" -> {x=(visible?-.017f:.035f)*a;gy=-7*a;y=-.012f*a;gx=(visible?-10:10)*a;scale+=.02f*a;f.expression=Expression.CURIOUS;}
                case "scan" -> {gx=(float)Math.sin(t*Math.PI*2)*12*a;gy=-4*a;rotation=(float)Math.sin(t*Math.PI*2)*2*a;f.expression=Expression.CURIOUS;}
                case "peek" -> {gx=14*a;gy=-4*a;x=.014f*a;scale+=.035f*a;f.expression=Expression.CURIOUS;}
                case "stretch" -> {y=-.014f*a;scale+=.025f*a;gy=-5*a;rotation=(float)Math.sin(t*Math.PI*2)*2*a;f.expression=Expression.HAPPY;}
                case "soft_smile" -> {f.expression=Expression.HAPPY;f.intensity=.2f+.35f*a;gy=2*a;}
                case "double_take" -> {gx=12*a;rotation=(float)Math.sin(t*Math.PI*3)*3*a;f.expression=t<.4f?Expression.SURPRISED:Expression.CURIOUS;f.intensity=.4f;}
                case "happy_hop" -> {y=-.022f*Math.abs((float)Math.sin(t*Math.PI*2))*a;rotation=2*a;f.expression=Expression.CELEBRATING;f.intensity=.45f;}
                case "ponder" -> {f.expression=Expression.THOUGHTFUL;gx=6*a;gy=-7*a;rotation=1.5f*a;}
                case "settle" -> {f.expression=Expression.HAPPY;f.intensity=.3f;scale-=.02f*a;y=.006f*a;}
            }
        }
        boolean music=audioFresh&&!occupied&&!asleep&&!environment.equals("study")&&!environment.equals("programming");
        float target=music?clamp(rms,0,1):0;
        f.music=smooth(f.music,target,dt,music?.16f:.08f);
        f.beat=music?smooth(f.beat,beat?1:0,dt,beat?.045f:.15f):0;
        if(music) {
            musicFrames++;
            float energetic=clamp((target-.07f)*4+bass*.5f,0,1);
            if(beat&&!previousBeat) {beatAt=now;danceSide=-danceSide;}
            float accent=envelope((now-beatAt)/650f),drive=clamp(f.music*3.5f,0,1);
            // Cada paso se dispara por un transitorio observado; no por un tempo aleatorio.
            x+=(bass-treble)*.023f+danceSide*accent*.026f*drive;
            rotation+=(bass-treble)*11+danceSide*accent*4*drive;
            y-=(drive*.012f+accent*.026f*(.4f+.6f*energetic));
            if(!explicitActive&&f.clip.equals("quiet")) {f.expression=energetic>.55f?Expression.EXCITED:Expression.HAPPY;f.intensity=energetic>.55f?.3f:.22f;}
        }
        previousBeat=music&&beat;
        if(explicitActive) {
            float t=(now-explicitAt)/1000f,a=envelope((now-explicitAt)/(float)Math.min(4000,Math.max(1,explicitUntil-explicitAt)));
            switch(explicitAnimation) {
                case "bounce" -> y-=Math.abs((float)Math.sin(t*6))*a*.012f*explicitIntensity;
                case "nod" -> y+=(float)Math.sin(t*5)*a*.006f*explicitIntensity;
                case "sway" -> rotation+=(float)Math.sin(t*3)*a*2*explicitIntensity;
                case "shake" -> x+=(float)Math.sin(t*10)*a*.004f*explicitIntensity;
                case "yawn" -> f.yawn=30*a;
                case "wake" -> {y-=a*.01f;scale+=a*.015f;}
                case "sleep" -> {if(now-explicitAt<4000)f.expression=Expression.ASLEEP;}
                default -> { }
            }
            f.owner="expression";f.clip=explicitAnimation;
        }
        if(occupied) {
            conversationFrames++;x=0;y=phase.equals("speaking")?y*.35f:0;rotation=phase.equals("speaking")?rotation*.35f:0;scale=1;gx=0;gy=0;f.owner="conversation";
            if(phase.equals("listening")) {scale=1.012f;gy=-1;}
            else if(phase.equals("thinking")) {gx=6;gy=-7;rotation=1.5f;}
            if(!explicitActive) {f.expression=phase.equals("thinking")?Expression.THOUGHTFUL:Expression.NEUTRAL;f.intensity=.4f;}
        }
        if(asleep) {f.expression=Expression.ASLEEP;f.intensity=1;gx=gy=0;}
        float waking=envelope((now-wakeAt)/1100f);if(now-wakeAt<1100&&now>=wakeAt) {y-=waking*.012f;scale+=waking*.012f;f.clip="wake";}
        float power=lowPower?(music?.8f:.4f):1;
        // Respiración/OLED no son sincronización musical. Amplitud deliberadamente mínima.
        x+=(float)Math.sin(now/18000.0)*.002f;y+=(float)Math.cos(now/21000.0)*.002f+(float)Math.sin(now/2200.0)*.0012f;
        f.x=smooth(f.x,clamp(x*power,-.04f,.04f),dt,.22f);
        f.y=smooth(f.y,clamp(y*power,-.03f,.03f),dt,.18f);
        f.rotation=smooth(f.rotation,clamp(rotation*power,-4,4),dt,.2f);
        f.scale=smooth(f.scale,clamp(1+(scale-1)*power,.96f,1.04f),dt,.24f);
        gazeX=smooth(gazeX,gx,dt,.28f);gazeY=smooth(gazeY,gy,dt,.28f);f.gazeX=gazeX;f.gazeY=gazeY;
        if(now>=nextBlink&&!asleep) {
            blinkAt=now;doubleBlink=random.nextFloat()<.22f;
            if(doubleBlink)doubleBlinkCount++;
            nextBlink=now+(doubleBlink?500:220)+2600+random.nextInt(4000);
        }
        long blinkAge=now-blinkAt;
        float close=blinkAge>=0&&blinkAge<160?(float)Math.sin(blinkAge/160.0*Math.PI):
            doubleBlink&&blinkAge>=260&&blinkAge<420?(float)Math.sin((blinkAge-260)/160.0*Math.PI):0;
        f.blink=asleep?1:1-close; // Cierre de sueño interpolado por el canal de expresión.
        return f;
    }
    /** Evita saltos temporales al reanudar; no crea un temporizador propio. */
    public void resume(long now) {
        boolean first=previous<0;previous=-1;ends=now;pending="";nextBlink=now+1500+random.nextInt(3000);
        if(first)nextIdle=now+4500+random.nextInt(3500);else schedule(now);
    }
}
