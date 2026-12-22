package local.bmo.companion;

import android.graphics.*;
import android.os.SystemClock;
import org.json.*;

/** Panel informativo local; dibuja solo medidas recibidas o tiempo real del dispositivo. */
final class DashboardRenderer {
    final UiTheme ui=new UiTheme();
    final DigitalClock clock=new DigitalClock();
    private final Path chart=new Path();
    StudyTimer study=new StudyTimer();
    boolean enabled,connected;
    String selected="auto",shown="clock";
    private String desired="clock";
    private long transition=-1000,received;
    private JSONObject telemetry=new JSONObject(),programming=new JSONObject();
    void accept(JSONObject raw) {
        received=SystemClock.elapsedRealtime();connected=raw.optBoolean("connected");
        telemetry=raw.optJSONObject("telemetry");programming=raw.optJSONObject("programming");
        if(telemetry==null)telemetry=new JSONObject();if(programming==null)programming=new JSONObject();
    }
    String resolve(ContextContent content,long now) {
        String next=selected;
        if(next.equals("auto"))next=study.active()?"study":content!=null&&content.visible()&&!content.kind.equals("programming")?"media":programming.optBoolean("active")&&fresh()?"programming":"clock";
        if(next.equals("music"))next=content!=null&&content.visible()?"media":"music_empty";
        if(!next.equals(desired)) {desired=next;transition=next.equals(shown)?-1000:now;}
        if(now-transition>=170)shown=desired;
        return shown;
    }
    float opacity(long now) {return transition<0?1:!shown.equals(desired)?Math.max(0,1-(now-transition)/170f):Math.min(1,Math.max(0,(now-transition-170)/210f));}
    boolean fresh() {return connected&&SystemClock.elapsedRealtime()-received<5000;}
    boolean sensorFresh() {return fresh()&&System.currentTimeMillis()-telemetry.optLong("sample_at_ms",0)<12000;}
    boolean important() {
        if(!sensorFresh())return false;
        JSONObject gpu=telemetry.optJSONObject("gpu"),battery=telemetry.optJSONObject("battery"),storage=telemetry.optJSONObject("storage");
        return gpu!=null&&gpu.optDouble("temperature_c",0)>=85||battery!=null&&battery.optDouble("percent",100)<15&&!battery.optBoolean("charging")||storage!=null&&storage.optDouble("percent",0)>95;
    }
    void background(Canvas c,float w,float h,float mix,int palette,boolean dim) {
        if(mix<.001f)return;
        ui.p.setShader(null);ui.p.setStyle(Paint.Style.FILL);ui.p.setColor(UiTheme.BASE);ui.p.setAlpha((int)(mix*255));
        c.drawRect(w*.5f,0,w,h,ui.p);
        // Ambiente mínimo en el borde derecho; ningún fondo blanco intenso en OLED.
        if(!dim&&shown.equals("media")) {ui.p.setColor(palette);ui.p.setAlpha((int)(mix*17));c.drawRect(w*.51f,0,w,h,ui.p);}
        ui.p.setAlpha(255);
    }
    void draw(Canvas c,float w,float h,float u,long now,boolean dim) {
        if(shown.equals("media"))return;
        c.save();c.clipRect(w*.505f,0,w,h);
        float fade=opacity(now);
        float alpha=(dim?.55f:1)*fade;
        // Desplazamiento OLED compartido por todos los módulos, sin alterar sus datos.
        c.translate((float)Math.sin(now/57000.0)*2*u+(1-fade)*12*u,(float)Math.cos(now/71000.0)*u);
        float left=shown.equals("monitor")?w*.53f:w*.55f,width=shown.equals("monitor")?w*.44f:w*.4f;
        switch(shown) {
            case "monitor" -> monitor(c,left,width,h,u,alpha);
            case "programming" -> programming(c,left,width,h,u,alpha);
            case "study" -> study(c,left,width,h,u,alpha);
            case "music_empty" -> {heading(c,"MÚSICA","Tu música, aquí",left,width,h,u,alpha);ui.label(c,"Reproduce una canción en la laptop",left,h*.45f,21*u,width,UiTheme.WHITE,alpha,false);ui.label(c,"La portada aparecerá automáticamente",left,h*.54f,15*u,width,UiTheme.MUTED,alpha,false);}
            default -> clock(c,left,width,h,u,alpha);
        }
        c.restore();
    }
    private void heading(Canvas c,String title,String detail,float x,float width,float h,float u,float a) {
        ui.label(c,title,x,h*.13f,12*u,width,UiTheme.ACCENT,a,true);
        ui.label(c,detail,x,h*.205f,24*u,width,UiTheme.WHITE,a,true);
    }
    private void clock(Canvas c,float x,float width,float h,float u,float a) {
        long wall=System.currentTimeMillis();clock.model.update(wall);if(clock.model.night)a*=.72f;
        ui.label(c,"AMERICA / GUATEMALA",x,h*.19f,10*u,width,UiTheme.MUTED,a,true);
        clock.draw(c,x,h*.29f,width,a,wall);
        ui.label(c,clock.model.day.toUpperCase(java.util.Locale.forLanguageTag("es-GT")),x,h*.73f,12*u,width,UiTheme.ACCENT,a,true);
        ui.label(c,clock.model.date,x,h*.805f,18*u,width,UiTheme.WHITE,a,false);
        ui.label(c,"HORA LOCAL  ·  UTC−6",x,h*.91f,10*u,width,UiTheme.MUTED,a,false);
    }
    private void monitor(Canvas c,float x,float width,float h,float u,float a) {
        boolean live=sensorFresh();heading(c,"MONITOREO","Tu laptop",x,width,h,u,a);
        if(!live) {ui.label(c,"Esperando datos de Windows",x,h*.45f,18*u,width,UiTheme.MUTED,a,false);return;}
        JSONObject gpu=telemetry.optJSONObject("gpu");
        float gap=width*.06f,col=(width-gap*2)/3;
        indicator(c,"CPU",telemetry.optDouble("cpu_percent",Double.NaN),x,h*.31f,col,u,a,"cpu");
        indicator(c,"GPU",gpu==null?Double.NaN:gpu.optDouble("usage",Double.NaN),x+col+gap,h*.31f,col,u,a,"gpu");
        indicator(c,"RAM",telemetry.optDouble("ram_percent",Double.NaN),x+(col+gap)*2,h*.31f,col,u,a,"ram");
        String ram=number(telemetry.optDouble("ram_used_gb"))+" / "+number(telemetry.optDouble("ram_total_gb"))+" GB RAM";
        ui.label(c,ram,x,h*.70f,18*u,width,UiTheme.WHITE,a,false);
        ui.label(c,"CPU  ·  Temperatura no disponible",x,h*.93f,14*u,width,UiTheme.MUTED,a,false);
        double temperature=gpu==null?Double.NaN:gpu.optDouble("temperature_c",Double.NaN);
        ui.label(c,"GPU  "+(Double.isFinite(temperature)?Math.round(temperature)+" °C":"—"),x+width*.62f,h*.70f,18*u,width*.38f,temperature>=85?UiTheme.WARNING:UiTheme.WHITE,a,false);
        JSONObject battery=telemetry.optJSONObject("battery"),storage=telemetry.optJSONObject("storage");
        if(battery!=null)ui.label(c,"Batería  "+Math.round(battery.optDouble("percent"))+" %  ·  "+(battery.optBoolean("charging")?"Corriente":"En batería"),x,h*.85f,17*u,width,UiTheme.MUTED,a,false);
        if(storage!=null)ui.label(c,storage.optString("volume","C:")+"  "+number(storage.optDouble("free_gb"))+" GB libres",x,h*.78f,17*u,width,storage.optDouble("percent")>95?UiTheme.WARNING:UiTheme.WHITE,a,false);
    }
    private void indicator(Canvas c,String name,double value,float x,float y,float width,float u,float a,String key) {
        ui.label(c,name,x,y,16*u,width,UiTheme.ACCENT,a,true);
        ui.label(c,Double.isFinite(value)?Math.round(value)+"%":"—",x,y+62*u,value>=100?43*u:52*u,width,UiTheme.WHITE,a,true);
        ui.line(c,x,y+80*u,width,(float)(value/100),value>=95?UiTheme.WARNING:UiTheme.ACCENT,a,u);
        JSONArray history=telemetry.optJSONArray("history");if(history==null||history.length()<2)return;
        chart.reset();boolean begun=false;float cy=y+138*u;
        for(int i=0;i<history.length();i++) {
            JSONObject p=history.optJSONObject(i);double v=p==null?Double.NaN:p.optDouble(key,Double.NaN);
            if(!Double.isFinite(v)) {begun=false;continue;}
            float px=x+width*i/(history.length()-1),py=cy-(float)Math.max(0,Math.min(100,v))*.43f*u;
            if(!begun)chart.moveTo(px,py);else chart.lineTo(px,py);begun=true;
        }
        ui.p.setColor(UiTheme.ACCENT);ui.p.setAlpha((int)(110*a));ui.p.setStrokeWidth(1.5f*u);ui.p.setStyle(Paint.Style.STROKE);c.drawPath(chart,ui.p);ui.p.setStyle(Paint.Style.FILL);ui.p.setAlpha(255);
    }
    private void programming(Canvas c,float x,float width,float h,float u,float a) {
        boolean active=fresh()&&programming.optBoolean("active");heading(c,"PROGRAMACIÓN",active?programming.optString("editor"):"Modo programación",x,width,h,u,a);
        ui.label(c,"PROYECTO",x,h*.35f,10*u,width,UiTheme.MUTED,a,true);
        ui.label(c,active&&!programming.isNull("project")?programming.optString("project"):"Proyecto no identificado",x,h*.425f,21*u,width,UiTheme.WHITE,a,true);
        ui.label(c,"LENGUAJE",x,h*.55f,10*u,width,UiTheme.MUTED,a,true);
        ui.label(c,active&&!programming.isNull("language")?programming.optString("language"):"Sin archivo identificado",x,h*.62f,17*u,width,UiTheme.WHITE,a,false);
        ui.label(c,"TIEMPO EN EL EDITOR",x,h*.74f,10*u,width,UiTheme.MUTED,a,true);
        ui.label(c,active?duration((long)programming.optDouble("elapsed")):"—",x,h*.82f,25*u,width,UiTheme.WHITE,a,true);
        ui.label(c,active?"●  Editor en primer plano":"Abre tu editor para detectar la sesión",x,h*.93f,11*u,width,UiTheme.ACCENT,a,false);
    }
    private void study(Canvas c,float x,float width,float h,float u,float a) {
        String phase=study.phase;
        String label=phase.startsWith("paused_")?"EN PAUSA":phase.equals("break")?"DESCANSO":phase.equals("done")?"COMPLETADO":"CONCENTRACIÓN";
        float center=x+width*.5f;
        ui.label(c,study.topic,x,h*.16f,18*u,width,UiTheme.WHITE,a,true);
        float chipW=150*u,chipY=h*.25f;
        ui.p.setShader(null);ui.p.setStyle(Paint.Style.FILL);ui.p.setColor(Color.argb((int)(215*a),246,241,225));
        c.drawRoundRect(center-chipW/2,chipY-18*u,center+chipW/2,chipY+8*u,15*u,15*u,ui.p);
        ui.label(c,label,center-chipW/2+13*u,chipY,11*u,chipW-26*u,Color.rgb(56,50,39),a,true);
        String value=duration(study.active()?((study.remaining(SystemClock.elapsedRealtime())+999)/1000):study.phase.equals("done")?0:study.focusMinutes*60L);
        ui.text.setTextSize(83*u);float tw=ui.text.measureText(value);
        ui.label(c,value,center-tw/2,h*.48f,83*u,width,Color.WHITE,a,true);
        float progress=study.active()?1-study.fraction(SystemClock.elapsedRealtime()):study.phase.equals("done")?1:0;
        ui.line(c,center-width*.34f,h*.58f,width*.68f,progress,Color.WHITE,a*.8f,u);
        ui.label(c,study.active()?(phase.startsWith("paused_")?"A tu ritmo. Continúa cuando quieras.":phase.equals("break")?"Un respiro también cuenta.":"Un momento para concentrarte."):"Tu espacio para concentrarte",x,h*.70f,17*u,width,UiTheme.WHITE,a,false);
        ui.label(c,study.completed+" sesiones completadas  ·  "+study.focusMinutes+" / "+study.breakMinutes+" min",x,h*.79f,14*u,width,UiTheme.WHITE,a*.8f,false);
    }
    static String duration(long seconds) {seconds=Math.max(0,seconds);return seconds/60+":"+(seconds%60<10?"0":"")+seconds%60;}
    private static String number(double value) {return Double.isFinite(value)?String.format(java.util.Locale.ROOT,"%.1f",value):"—";}
}
