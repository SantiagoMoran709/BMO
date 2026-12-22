package local.bmo.companion;

import android.graphics.*;

/** Siete segmentos biselados y ligeramente inclinados, inspirados en la referencia. */
final class DigitalClock {
    private static final int[] MASK={0x3f,0x06,0x5b,0x4f,0x66,0x6d,0x7d,0x07,0x7f,0x6f};
    private final Path[] segments=new Path[7];
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final ClockModel model=new ClockModel();
    DigitalClock() {
        segments[0]=horizontal(8);segments[6]=horizontal(88);segments[3]=horizontal(168);
        segments[5]=vertical(5,18);segments[1]=vertical(75,18);segments[4]=vertical(5,98);segments[2]=vertical(75,98);
    }
    private static Path horizontal(float y) {
        Path p=new Path();p.moveTo(16,y-6);p.lineTo(64,y-6);p.lineTo(71,y);p.lineTo(64,y+6);p.lineTo(16,y+6);p.lineTo(9,y);p.close();return p;
    }
    private static Path vertical(float x,float y) {
        Path p=new Path();p.moveTo(x,y);p.lineTo(x+6,y-6);p.lineTo(x+12,y);p.lineTo(x+12,y+53);p.lineTo(x+6,y+60);p.lineTo(x,y+53);p.close();return p;
    }
    void draw(Canvas c,float x,float y,float width,float alpha,long wall) {
        model.update(wall);float size=width/416f;
        c.save();c.translate(x+8*size,y);c.scale(size,size);c.skew(-.075f,0);
        float at=0;int color=Color.rgb(237,243,237);p.setStyle(Paint.Style.FILL);p.setColor(color);
        for(int i=0;i<model.time.length();i++) {
            char ch=model.time.charAt(i);
            if(ch==':') {
                float pulse=.5f+.5f*(float)Math.pow(Math.sin((wall%2000)/2000.0*Math.PI),2);
                p.setAlpha((int)(255*alpha*pulse));c.drawCircle(at+12,63,5,p);c.drawCircle(at+12,116,5,p);at+=38;continue;
            }
            int mask=MASK[ch-'0'];c.save();c.translate(at,0);
            for(int s=0;s<7;s++)if((mask&(1<<s))!=0) {
                p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);p.setAlpha((int)(20*alpha));c.drawPath(segments[s],p);
                p.setStyle(Paint.Style.FILL);p.setAlpha((int)(255*alpha));c.drawPath(segments[s],p);
            }
            c.restore();at+=94;
        }
        p.setAlpha(255);c.restore();
    }
}
