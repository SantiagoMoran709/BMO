package local.bmo.companion;

import android.os.SystemClock;
import org.json.*;

/** Estado real recibido del observador Windows. Sin datos de demostración. */
public final class ContextContent {
    public final String kind,title,artist,platform,cover,state,event,secondary;
    public final int background,accent,eventId;
    public final double duration,position,gameSeconds;
    public final boolean connected,musicPlaying,beat,silence,audioAvailable;
    public final float rms,bass,mid,treble;
    public final long received=SystemClock.elapsedRealtime();
    public ContextContent(JSONObject root) {
        JSONObject p=root.optJSONObject("primary"),m=root.optJSONObject("media"),audio=root.optJSONObject("audio");
        if(p==null)p=new JSONObject();if(m==null)m=new JSONObject();if(audio==null)audio=new JSONObject();
        connected=root.optBoolean("connected");kind=p.optString("kind","");title=shorten(p.optString("title",""),500);
        artist=shorten(p.optString("artist",""),300);platform=shorten(p.optString("platform","Windows"),100);
        String id=p.optString("cover","");cover=id.matches("[a-f0-9]{64}")?id:"";
        state=p.optString("state","");event=root.optString("event","");eventId=root.optInt("event_id",-1);
        duration=Math.max(0,p.optDouble("duration",0));position=Math.max(0,p.optDouble("position",0));gameSeconds=Math.max(0,p.optDouble("elapsed",0));
        JSONArray color=p.optJSONArray("background");int bg=android.graphics.Color.rgb(153,214,170);
        if(color!=null&&color.length()==3)bg=android.graphics.Color.rgb(clamp(color.optInt(0)),clamp(color.optInt(1)),clamp(color.optInt(2)));
        background=bg;
        JSONArray palette=p.optJSONArray("palette"),dominant=palette==null?null:palette.optJSONArray(0);
        accent=dominant!=null&&dominant.length()==3?android.graphics.Color.rgb(clamp(dominant.optInt(0)),clamp(dominant.optInt(1)),clamp(dominant.optInt(2))):bg;
        musicPlaying=m.optString("kind").equals("music")&&m.optString("state").equals("playing");
        secondary=kind.equals("game")&&musicPlaying?shorten(m.optString("title")+" · "+m.optString("artist"),500):"";
        rms=level(audio,"rms");bass=level(audio,"bass");mid=level(audio,"mid");treble=level(audio,"treble");
        audioAvailable=audio.optBoolean("available");beat=audio.optBoolean("beat");silence=audio.optBoolean("silence",true);
    }
    private static String shorten(String value,int max) {return value.length()>max?value.substring(0,max):value;}
    private static int clamp(int v) {return Math.max(0,Math.min(255,v));}
    private static float level(JSONObject object,String key) {double v=object.optDouble(key,0);return Double.isFinite(v)?(float)Math.max(0,Math.min(1,v)):0;}
    public boolean visible() {return connected&&!kind.isEmpty()&&!title.isBlank();}
    public double progress() {return Math.min(duration,position+(state.equals("playing")?(SystemClock.elapsedRealtime()-received)/1000.0:0));}
    public boolean rhythm() {return connected&&musicPlaying&&audioAvailable&&!silence&&SystemClock.elapsedRealtime()-received<600;}
}
