package local.bmo.companion;

import android.graphics.*;
import android.os.*;
import android.util.LruCache;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.*;

/** HTTP NDJSON persistente con autenticación, reconexión y descarga separada de imágenes. */
public final class ActivityClient implements AutoCloseable {
    public interface Listener {void state(ContextContent content,JSONObject diagnostic);void image(String id,Bitmap image);void disconnected();}
    private final String endpoint,token;
    private final boolean diagnostic;
    private final Listener listener;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService reader=Executors.newSingleThreadExecutor(),images=Executors.newSingleThreadExecutor();
    private final LruCache<String,Bitmap> cache=new LruCache<>(4*1024*1024) {
        protected int sizeOf(String id,Bitmap value) {return value.getByteCount();}
    };
    private volatile boolean closed;
    private volatile HttpURLConnection connection,imageConnection;
    private String requested="";
    public ActivityClient(String endpoint,String token,Listener listener) {
        this(endpoint,token,listener,false);
    }
    public ActivityClient(String endpoint,String token,Listener listener,boolean diagnostic) {
        this.endpoint=endpoint;this.token=token;this.listener=listener;this.diagnostic=diagnostic;
        reader.execute(this::read);
    }
    private HttpURLConnection open(String path) throws IOException {
        HttpURLConnection c=(HttpURLConnection)URI.create(endpoint+path).toURL().openConnection();
        c.setConnectTimeout(2500);c.setReadTimeout(6000);c.setInstanceFollowRedirects(false);c.setRequestProperty("Authorization","Bearer "+token);return c;
    }
    private void read() {
        int retry=500;
        while(!closed) {
            try {
                HttpURLConnection conn=open(diagnostic?"/activity/diagnostic_stream":"/activity/stream");connection=conn;
                try {
                    if(conn.getResponseCode()!=200)throw new IOException();
                    try(var input=new BufferedReader(new InputStreamReader(conn.getInputStream(),StandardCharsets.UTF_8))) {
                        String line;
                        while(!closed&&(line=input.readLine())!=null) {
                            if(line.length()>128000)throw new IOException("Actividad inválida");
                            JSONObject raw=new JSONObject(line);ContextContent state=new ContextContent(raw);retry=500;
                            ui.post(()-> {if(!closed)listener.state(state,raw);});
                        }
                        if(!closed)throw new IOException();
                    }
                }finally {conn.disconnect();if(connection==conn)connection=null;}
            }catch(Exception error) {
                if(closed)return;ui.post(()-> {if(!closed)listener.disconnected();});
                try {Thread.sleep(retry);}catch(InterruptedException interrupted) {Thread.currentThread().interrupt();return;}
                retry=Math.min(5000,retry*2);
            }
        }
    }
    public void requestArtwork(String id) {
        if(closed||id.equals(requested))return;requested=id;
        if(id.isEmpty())return;
        Bitmap known=cache.get(id);if(known!=null) {listener.image(id,known);return;}
        images.execute(()-> {
            try {
                HttpURLConnection conn=open("/activity/art/"+id);imageConnection=conn;byte[] raw;
                try {
                    if(conn.getResponseCode()!=200)throw new IOException();
                    try(var input=conn.getInputStream();var out=new ByteArrayOutputStream()) {
                        byte[] buffer=new byte[4096];int n;
                        while((n=input.read(buffer))!=-1) {out.write(buffer,0,n);if(out.size()>400000)throw new IOException();}
                        raw=out.toByteArray();
                    }
                }finally {conn.disconnect();if(imageConnection==conn)imageConnection=null;}
                StringBuilder digest=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(raw))digest.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
                if(!id.contentEquals(digest))throw new IOException();
                BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(raw,0,raw.length,bounds);
                if(bounds.outWidth<1||bounds.outHeight<1||bounds.outWidth>1024||bounds.outHeight>1024)throw new IOException();
                Bitmap bitmap=BitmapFactory.decodeByteArray(raw,0,raw.length);if(bitmap==null)throw new IOException();
                ui.post(()-> {if(!closed) {cache.put(id,bitmap);if(requested.equals(id))listener.image(id,bitmap);}});
            }catch(Exception ignored) {ui.post(()-> {if(!closed&&requested.equals(id))requested="";});}
        });
    }
    public void close() {
        closed=true;HttpURLConnection c=connection;if(c!=null)c.disconnect();c=imageConnection;if(c!=null)c.disconnect();
        reader.shutdownNow();images.shutdownNow();cache.evictAll();
    }
}
