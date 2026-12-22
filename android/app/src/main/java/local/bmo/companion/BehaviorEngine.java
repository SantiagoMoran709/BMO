package local.bmo.companion;

import java.util.Random;

/** Estados simulados [0,1]. No usa red, sensores privados, audio ni Ollama. Reloj inyectable. */
public final class BehaviorEngine {
    public float energy=.8f, mood=.7f, curiosity=.75f, attention=.6f, enthusiasm=.6f, sociability=.7f;
    private final Random random;
    private long previous, lastInteraction, nextSpontaneous;
    public int frequency=1; // 0 apagado, 1 tranquilo, 2 normal, 3 juguetón
    public BehaviorEngine(long now,Random random) {this.random=random;previous=lastInteraction=now;schedule(now);}
    private static float clamp(float v) {return Math.max(0,Math.min(1,v));}
    private static float approach(float v,float target,float amount) {return clamp(v+(target-v)*Math.min(1,amount));}
    public void interaction(long now) {
        lastInteraction=now; attention=clamp(attention+.2f); sociability=clamp(sociability+.08f);
        curiosity=clamp(curiosity+.1f);mood=clamp(mood+.04f);schedule(now);
    }
    public void activity(String context) {
        if(context.equals("programming")||context.equals("game")) attention=clamp(attention+.02f);
        if(context.equals("music")) enthusiasm=clamp(enthusiasm+.02f);
        if(context.equals("alert")) attention=clamp(attention+.15f);
    }
    public void emotion(Expression expression,float intensity) {
        if(expression==Expression.HAPPY||expression==Expression.CELEBRATING||expression==Expression.LAUGHING)
            mood=clamp(mood+.08f*intensity);
        if(expression==Expression.CURIOUS) curiosity=clamp(curiosity+.1f*intensity);
        enthusiasm=approach(enthusiasm,intensity,.12f);
    }
    private void schedule(long now) {nextSpontaneous=now+(frequency==3?12000:frequency==2?25000:45000)+random.nextInt(18000);}
    public void configure(int value,long now) {frequency=Math.max(0,Math.min(3,value));schedule(now);}
    public Expression tick(long now,int hour,boolean occupied,boolean asleep) {
        float seconds=Math.max(0,Math.min(60,(now-previous)/1000f));previous=now;
        boolean night=hour>=22||hour<7;
        energy=approach(energy,asleep?.95f:night?.28f:.75f,seconds/900);
        attention=approach(attention,occupied?.9f:.3f,seconds/180);
        curiosity=approach(curiosity,occupied?.8f:.5f,seconds/300);
        mood=approach(mood,.65f,seconds/600);enthusiasm=approach(enthusiasm,occupied?.7f:.35f,seconds/180);
        sociability=approach(sociability,now-lastInteraction<60000?.8f:.45f,seconds/600);
        if(frequency==0||occupied||asleep||now<nextSpontaneous)return null;
        schedule(now);
        if(night||energy<.4f)return Expression.TIRED;
        if(now-lastInteraction>70000)return Expression.BORED;
        float choice=random.nextFloat();
        if(attention>.7f)return Expression.FOCUSED;
        if(choice<curiosity*.35f)return Expression.CURIOUS;
        if(choice<.5f&&mood>.55f)return Expression.HAPPY;
        if(choice<.7f&&enthusiasm>.6f)return Expression.EXCITED;
        if(choice>.8f&&sociability>.65f)return Expression.BLUSHING;
        return Expression.THOUGHTFUL;
    }
    public float[] values() {return new float[]{energy,mood,curiosity,attention,enthusiasm,sociability};}
}
