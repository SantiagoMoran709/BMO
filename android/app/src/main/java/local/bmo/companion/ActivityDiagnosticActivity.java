package local.bmo.companion;

import android.app.Activity;
import android.graphics.Bitmap;
import android.os.*;
import android.widget.*;
import org.json.*;
import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;

/** Panel separado del rostro: fuente real, sesiones, audio, eventos y recursos. */
public final class ActivityDiagnosticActivity extends Activity {
    private ActivityClient client;
    private TextView text;
    private long updated;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        Button back=new Button(this);back.setText("Volver a BMO");back.setOnClickListener(v->finish());root.addView(back);
        ScrollView scroll=new ScrollView(this);text=new TextView(this);text.setTextSize(15);text.setPadding(24,12,24,12);scroll.addView(text);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
    }
    @Override protected void onResume() {
        super.onResume();
        try {
            JSONObject config=new JSONObject(new String(Files.readAllBytes(new File(getFilesDir(),"connection.json").toPath()),StandardCharsets.UTF_8));
            String endpoint=config.getString("endpoint");if(!endpoint.equals("http://127.0.0.1:8765"))throw new IllegalArgumentException();
            client=new ActivityClient(endpoint,config.getString("token"),new ActivityClient.Listener() {
                public void state(ContextContent c,JSONObject raw) {
                    if(SystemClock.elapsedRealtime()-updated<750)return;updated=SystemClock.elapsedRealtime();
                    try {
                        JSONObject phone=new JSONObject(new String(Files.readAllBytes(new File(getFilesDir(),"diagnostics.json").toPath()),StandardCharsets.UTF_8));
                        text.setText("DATOS REALES DE WINDOWS · sin simulación\n\nConexión: "+(c.connected?"conectado":"desconectado")+
                            "\nActividad: "+c.kind+"\nTítulo: "+c.title+"\nArtista: "+c.artist+"\nPlataforma: "+c.platform+
                            "\nReproducción: "+c.state+"\nPortada: "+(c.cover.isEmpty()?"respaldo representativo":c.cover.substring(0,12))+
                            "\nÚltimo evento: "+c.event+" #"+c.eventId+"\nExpresión al salir de BMO: "+phone.optString("expression")+
                            "\n\nAudio: mezcla general de Windows, no aislado por proceso. No se guarda.\n"+raw.optJSONObject("audio")+
                            "\n\nRecursos del observador (no incluyen Ollama ni voz):\n"+raw.optJSONObject("resources")+
                            "\n\nColor de ambiente: #"+Integer.toHexString(c.background)+"\n\nErrores: "+raw.optString("error")+
                            "\n\nEstado completo recibido:\n"+raw.toString(2));
                    }catch(Exception ignored) {text.setText("No pude leer el diagnóstico.");}
                }
                public void image(String id,Bitmap image) { }
                public void disconnected() {text.setText("Sin conexión con Windows. Reintentando automáticamente…");}
            },true);
        }catch(Exception e) {text.setText("Conecta BMO con la laptop primero.");}
    }
    @Override protected void onPause() {if(client!=null) {client.close();client=null;}super.onPause();}
}
