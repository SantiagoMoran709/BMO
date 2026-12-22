package local.bmo.companion;

import android.graphics.*;
import android.text.*;

/** Componentes Canvas compartidos. Sin imágenes decorativas ni fuentes descargadas. */
final class UiTheme {
    static final int BASE=Color.rgb(9,15,13),WHITE=Color.rgb(231,242,235),MUTED=Color.rgb(139,161,149),ACCENT=Color.rgb(161,218,184),WARNING=Color.rgb(233,181,116);
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface regular=Typeface.create("sans-serif",Typeface.NORMAL),medium=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    void label(Canvas c,String value,float x,float y,float size,float width,int color,float alpha,boolean bold) {
        text.setTypeface(bold?medium:regular);text.setTextSize(size);text.setColor(color);text.setAlpha((int)(255*alpha));text.setTextAlign(Paint.Align.LEFT);
        c.drawText(TextUtils.ellipsize(value,text,width,TextUtils.TruncateAt.END).toString(),x,y,text);
    }
    void line(Canvas c,float x,float y,float width,float value,int color,float alpha,float u) {
        p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3*u);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(MUTED);p.setAlpha((int)(35*alpha));c.drawLine(x,y,x+width,y,p);
        if(Float.isFinite(value)) {p.setColor(color);p.setAlpha((int)(190*alpha));c.drawLine(x,y,x+width*Math.max(0,Math.min(1,value)),y,p);}p.setAlpha(255);p.setStyle(Paint.Style.FILL);
    }
}
