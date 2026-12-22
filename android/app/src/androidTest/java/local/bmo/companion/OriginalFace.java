package local.bmo.companion;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;

/** Cara local, sin recursos externos. */
public final class OriginalFace extends View {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mouth = new Path();
    private final Runnable tapAction;
    private final GestureDetector gestures;
    private String mood = "idle", notice = "";
    private long noticeUntil, nextBlink = SystemClock.uptimeMillis() + 2400;
    private boolean active;
    private final Runnable frame = new Runnable() {
        public void run() { if (active) { invalidate(); postDelayed(this, mood.equals("speaking") ? 40 : 90); } }
    };
    public OriginalFace(Context context) { this(context, () -> {}, () -> {}); }
    public OriginalFace(Context context, Runnable tap, Runnable longPress) {
        super(context);
        tapAction=tap;
        setContentDescription("Cara de BMO. Toca para hablar. Mantén pulsado para abrir opciones.");
        setFocusable(true);
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            public boolean onDown(MotionEvent e) { return true; }
            public boolean onSingleTapUp(MotionEvent e) { performClick(); return true; }
            public void onLongPress(MotionEvent e) { longPress.run(); }
        });
    }
    public void mood(String value) { mood = value; invalidate(); }
    public void notice(String value) { notice = value; noticeUntil = SystemClock.uptimeMillis() + 6000; invalidate(); }
    public void persistentNotice(String value) { notice=value; noticeUntil=Long.MAX_VALUE; invalidate(); }
    public void animate(boolean value) { active = value; removeCallbacks(frame); if (active) post(frame); }
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    public boolean onTouchEvent(MotionEvent e) { return gestures.onTouchEvent(e); }
    public boolean performClick() { super.performClick(); tapAction.run(); return true; }
    protected void onDetachedFromWindow() { animate(false); super.onDetachedFromWindow(); }
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        long now = SystemClock.uptimeMillis();
        float w = getWidth(), h = getHeight(), u = Math.min(w / 1000f, h / 500f);
        boolean sleep = mood.equals("sleep");
        c.drawColor(sleep ? Color.rgb(43,72,64) : Color.rgb(153,214,170));
        c.save();
        c.translate((float)Math.sin(now / 18000.0) * 3*u, (float)Math.cos(now / 21000.0) * 2*u);
        ink.setColor(Color.rgb(22,53,43)); ink.setStrokeCap(Paint.Cap.ROUND); ink.setStrokeWidth(15*u);
        boolean blink = now >= nextBlink && now <= nextBlink + 150;
        if (now > nextBlink + 150) nextBlink = now + 2600 + (long)(Math.random() * 2300);
        float y = h*.38f;
        for (int eye=0; eye<2; eye++) {
            float x=w*(eye==0?.33f:.67f);
            if (sleep || blink) {
                ink.setStyle(Paint.Style.STROKE); c.drawLine(x-24*u,y,x+24*u,y,ink);
            } else {
                ink.setStyle(Paint.Style.FILL);
                float rx = mood.equals("listening") ? 24 : 19;
                c.drawRoundRect(x-rx*u,y-30*u,x+rx*u,y+30*u,18*u,18*u,ink);
            }
        }
        float mx=w*.5f, my=h*.64f;
        ink.setStyle(Paint.Style.STROKE);
        if (mood.equals("speaking")) {
            ink.setStyle(Paint.Style.FILL);
            float open=(float)(14+24*Math.abs(Math.sin(now/115.0)));
            c.drawOval(mx-39*u,my-open*u,mx+39*u,my+open*u,ink);
        } else if (mood.equals("thinking") || mood.equals("listening")) {
            c.drawOval(mx-17*u,my-21*u,mx+17*u,my+21*u,ink);
        } else if (sleep) c.drawLine(mx-25*u,my,mx+25*u,my,ink);
        else {
            mouth.reset(); mouth.moveTo(mx-66*u,my-8*u);
            mouth.quadTo(mx,my+(mood.equals("error") ? -38 : 65)*u,mx+66*u,my-8*u); c.drawPath(mouth,ink);
        }
        c.restore();
        if (now < noticeUntil) {
            ink.setStyle(Paint.Style.FILL); ink.setTextAlign(Paint.Align.CENTER); ink.setTextSize(18*u);
            c.drawText(notice,w/2f,h*.91f,ink);
        }
    }
}
