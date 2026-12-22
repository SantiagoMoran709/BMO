package local.bmo.companion;

/** Parámetros de los mismos ojos y sonrisa originales. IDs compartidos con el puente. */
public enum Expression {
    NEUTRAL("Neutral",1,1,65,0,0,0), HAPPY("Feliz",1,.8f,90,0,0,0),
    EXCITED("Muy emocionado",1.12f,1.12f,90,30,0,0), SAD("Triste",1,.72f,-52,0,-12,0),
    WORRIED("Preocupado",1,.85f,-25,0,-17,0), ANGRY("Enojado",1,.62f,-40,0,20,0),
    SURPRISED("Sorprendido",1.25f,1.2f,0,30,0,0), SCARED("Asustado",1.1f,1.25f,-10,24,-20,0),
    THOUGHTFUL("Pensativo",1,.75f,5,0,0,12), CONFUSED("Confundido",1,.8f,-12,0,0,-13),
    BORED("Aburrido",1,.4f,3,0,0,0), TIRED("Cansado",1,.28f,0,0,0,0),
    ASLEEP("Dormido",1,0,0,0,0,0), LAUGHING("Riendo",1,.12f,95,24,0,0),
    SINGING("Cantando",1,.7f,65,22,0,0), EMBARRASSED("Avergonzado",1,.65f,30,0,0,8),
    BLUSHING("Sonrojado",1,.9f,72,0,0,0), FOCUSED("Concentrado",.85f,.8f,10,0,9,0),
    CURIOUS("Curioso",1.1f,1,48,0,0,-9), CELEBRATING("Celebrando",1,.15f,95,25,0,0);
    public final String label;
    public final float width, eyes, curve, open, brow, tilt;
    Expression(String label,float width,float eyes,float curve,float open,float brow,float tilt) {
        this.label=label;this.width=width;this.eyes=eyes;this.curve=curve;this.open=open;this.brow=brow;this.tilt=tilt;
    }
    public String id() {return name().toLowerCase(java.util.Locale.ROOT);}
    public static Expression parse(String id) {
        try {return valueOf(id.toUpperCase(java.util.Locale.ROOT));} catch(RuntimeException e) {return NEUTRAL;}
    }
}
