package local.bmo.companion;

import android.app.*;
import android.content.Intent;
import android.graphics.Color;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.*;

/** Vista independiente: no modifica la voz, preferencias ni conversación de MainActivity. */
public final class ExpressionLabActivity extends Activity {
    private BmoFace face;
    private TextView status;
    private Spinner choices;
    private SeekBar intensity;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile HttpURLConnection connection;
    private MediaPlayer player;
    private File sample;
    private boolean resumed;
    private int generation;
    private AudioManager audio;
    private AudioFocusRequest focus;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).build())
            .setOnAudioFocusChangeListener(change->{if(change<0)stop();},new Handler(getMainLooper())).build();
        WindowManager.LayoutParams params=getWindow().getAttributes();params.screenBrightness=.25f;getWindow().setAttributes(params);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.rgb(25,40,36));
        face=new BmoFace(this,()->face.express(Expression.CURIOUS,.8f,"nod",2000),()->{});
        root.addView(face,new LinearLayout.LayoutParams(-1,0,1));
        status=new TextView(this);status.setTextColor(Color.WHITE);status.setPadding(18,3,18,3);
        status.setText("Laboratorio independiente · muestra de voz actual y gestos · no consulta Ollama");root.addView(status);
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);
        choices=new Spinner(this);String[] labels=new String[Expression.values().length];
        for(int i=0;i<labels.length;i++)labels[i]=Expression.values()[i].label;
        choices.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));
        controls.addView(choices,new LinearLayout.LayoutParams(0,-2,1));
        intensity=new SeekBar(this);intensity.setMax(100);intensity.setProgress(85);intensity.setContentDescription("Intensidad de expresión");
        controls.addView(intensity,new LinearLayout.LayoutParams(0,-2,1));
        Button wake=new Button(this);wake.setText("Despertar");wake.setOnClickListener(v->{face.mood("idle");face.express(Expression.HAPPY,.8f,"wake",2000);});controls.addView(wake);
        Button sleep=new Button(this);sleep.setText("Dormir");sleep.setOnClickListener(v->face.mood("sleep"));controls.addView(sleep);
        root.addView(controls);
        LinearLayout sounds=new LinearLayout(this);
        button(sounds,"Escuchar voz actual",this::voice);
        button(sounds,"Ritmo de WAV local",()-> {stop();startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE),42);});
        button(sounds,"Parar",this::stop);button(sounds,"Volver",this::finish);root.addView(sounds);
        setContentView(root);
        choices.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> parent,View view,int pos,long id) {preview();}
            public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        intensity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar,int value,boolean user) {preview();}
            public void onStartTrackingTouch(SeekBar b) { }public void onStopTrackingTouch(SeekBar b) { }
        });
    }
    private void button(LinearLayout row,String text,Runnable action) {
        Button b=new Button(this);b.setText(text);b.setOnClickListener(v->action.run());row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
    }
    private void preview() {
        face.mood(player==null?"idle":"speaking");
        Expression expression=Expression.values()[Math.max(0,choices.getSelectedItemPosition())];
        face.express(expression,intensity.getProgress()/100f,expression==Expression.TIRED?"yawn":expression==Expression.CELEBRATING?"bounce":"none",0);
    }
    private void voice() {
        stop();final int request=++generation;status.setText("Preparando la voz que ya elegiste…");
        worker.execute(()-> {
            try {
                JSONObject config=new JSONObject(new String(Files.readAllBytes(new File(getFilesDir(),"connection.json").toPath()),StandardCharsets.UTF_8));
                URI endpoint=URI.create(config.getString("endpoint"));
                if(!endpoint.toString().equals("http://127.0.0.1:8765"))throw new IOException("Conexión local inválida");
                HttpURLConnection conn=(HttpURLConnection)URI.create(endpoint+"/speech").toURL().openConnection();connection=conn;
                byte[] bytes;
                try {
                    conn.setConnectTimeout(3000);conn.setReadTimeout(120000);conn.setRequestMethod("POST");conn.setDoOutput(true);
                    conn.setInstanceFollowRedirects(false);conn.setRequestProperty("Authorization","Bearer "+config.getString("token"));
                    conn.setRequestProperty("Content-Type","application/json");
                    byte[] body=new JSONObject().put("text","Hola. Me alegra escucharte.").toString().getBytes(StandardCharsets.UTF_8);
                    conn.setFixedLengthStreamingMode(body.length);try(var out=conn.getOutputStream()) {out.write(body);}
                    if(conn.getResponseCode()!=200)throw new IOException("Voz no disponible");
                    try(var in=conn.getInputStream()) {bytes=bounded(in);}
                }finally {conn.disconnect();if(connection==conn)connection=null;}
                prepare(bytes,request,false);
            }catch(Exception e) {runOnUiThread(()-> {if(resumed&&request==generation)status.setText("No pude preparar la voz. Revisa la conexión USB.");});}
        });
    }
    private byte[] bounded(InputStream input) throws IOException {
        try(var out=new ByteArrayOutputStream()) {
            byte[] buffer=new byte[8192];int n;
            while((n=input.read(buffer))!=-1) {out.write(buffer,0,n);if(out.size()>8000000)throw new IOException("Máximo 8 MB");}
            return out.toByteArray();
        }
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=42||resultCode!=RESULT_OK||data==null||data.getData()==null)return;
        final int request=++generation;status.setText("Leyendo WAV PCM16 local (máximo 8 MB)…");
        worker.execute(()-> {
            try(var in=getContentResolver().openInputStream(data.getData())) {if(in==null)throw new IOException();prepare(bounded(in),request,true);}
            catch(Exception e) {runOnUiThread(()-> {if(resumed&&request==generation)status.setText("Selecciona WAV PCM16 mono o estéreo, máximo 8 MB. No se modifica el original.");});}
        });
    }
    private void prepare(byte[] bytes,int request,boolean music) throws IOException {
        AudioEnvelope envelope=AudioEnvelope.read(bytes);
        File file=File.createTempFile("bmo-lab-",".wav",getCacheDir());
        try {Files.write(file.toPath(),bytes);}catch(IOException error) {file.delete();throw error;}
        runOnUiThread(()-> {
            if(!resumed||request!=generation) {file.delete();return;}
            sample=file;
            try {
                player=new MediaPlayer();player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).build());
                player.setDataSource(file.getAbsolutePath());
                player.setOnPreparedListener(p->{
                    if(!resumed||p!=player)return;
                    if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {stop();return;}
                    face.context(music?"music":"none");face.mood("speaking");face.audio(envelope,p::getCurrentPosition);p.start();
                    status.setText(music?"Movimiento según la energía real del WAV · sin análisis de canciones externas":"Voz actual intacta · boca según PCM real cada 20 ms");
                });
                player.setOnCompletionListener(p-> {stop();status.setText("Reproducción terminada · puedes comparar otra expresión");});
                player.setOnErrorListener((p,w,e)-> {stop();status.setText("No pude reproducir el WAV");return true;});player.prepareAsync();
            }catch(Exception e) {stop();status.setText("No pude reproducir el WAV");}
        });
    }
    private void stop() {
        generation++;HttpURLConnection conn=connection;if(conn!=null)conn.disconnect();
        face.clearAudio();face.context("none");face.mood("idle");
        if(player!=null) {player.release();player=null;}if(sample!=null) {sample.delete();sample=null;}
        audio.abandonAudioFocusRequest(focus);
    }
    @Override protected void onResume() {
        super.onResume();resumed=true;face.animate(true);
        PowerManager power=(PowerManager)getSystemService(POWER_SERVICE);
        boolean low=power.isPowerSaveMode()||power.getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_MODERATE;
        face.power(low,false);
    }
    @Override protected void onPause() {resumed=false;stop();face.animate(false);super.onPause();}
    @Override protected void onDestroy() {worker.shutdownNow();super.onDestroy();}
}
