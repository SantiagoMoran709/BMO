package local.bmo.companion;

import java.io.IOException;

/** RMS cada 20 ms de PCM16 RIFF, no reconocimiento, fonemas ni modificación de la voz. */
public final class AudioEnvelope {
    private final float[] levels;
    private AudioEnvelope(float[] levels) {this.levels=levels;}
    private static int u16(byte[] b,int p) {return (b[p]&255)|((b[p+1]&255)<<8);}
    private static long u32(byte[] b,int p) {return (u16(b,p)&65535L)|((long)u16(b,p+2)<<16);}
    private static String tag(byte[] b,int p) {return new String(b,p,4,java.nio.charset.StandardCharsets.US_ASCII);}
    public static AudioEnvelope read(byte[] data) throws IOException {
        if(data.length<44||data.length>8000000||!tag(data,0).equals("RIFF")||!tag(data,8).equals("WAVE"))throw new IOException("WAV inválido");
        int channels=0,rate=0,offset=-1,length=0;
        for(int p=12;p+8<=data.length;) {
            long size=u32(data,p+4);if(size>data.length-p-8)throw new IOException("WAV incompleto");
            if(tag(data,p).equals("fmt ")) {
                if(size<16||u16(data,p+8)!=1||u16(data,p+22)!=16)throw new IOException("Se requiere PCM16");
                channels=u16(data,p+10);rate=(int)u32(data,p+12);
            } else if(tag(data,p).equals("data")) {offset=p+8;length=(int)size;}
            p+=8+(int)size+((int)size&1);
        }
        if(offset<0||channels<1||channels>2||rate<8000||rate>96000||length%(channels*2)!=0)throw new IOException("Formato WAV incompatible");
        int stride=Math.max(1,rate/50)*channels*2;
        float[] levels=new float[(length+stride-1)/stride];
        for(int i=0;i<levels.length;i++) {
            int end=Math.min(offset+length,offset+(i+1)*stride),count=0;double sum=0;
            for(int p=offset+i*stride;p+1<end;p+=2) {double sample=(short)u16(data,p)/32768.0;sum+=sample*sample;count++;}
            levels[i]=count==0?0:(float)Math.min(1,Math.sqrt(sum/count)*4.5);
        }
        return new AudioEnvelope(levels);
    }
    public float at(int positionMs) {int i=positionMs/20;return positionMs<0||i>=levels.length?0:levels[i];}
    public int frames() {return levels.length;}
}
