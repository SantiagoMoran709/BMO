package local.bmo.companion;

/** Temporizador monotónico; el plazo civil se usa solo para restaurar tras cerrar la app. */
public final class StudyTimer {
    public String topic="Estudio",phase="idle";
    public int focusMinutes=25,breakMinutes=5,completed;
    private long deadline,wallDeadline,pausedRemaining;
    public void start(String value,int focus,int rest,long elapsed,long wall) {
        topic=value==null||value.isBlank()?"Estudio":value.strip().substring(0,Math.min(80,value.strip().length()));
        focusMinutes=Math.max(1,Math.min(180,focus));breakMinutes=Math.max(1,Math.min(60,rest));
        phase="focus";deadline=elapsed+focusMinutes*60000L;wallDeadline=wall+focusMinutes*60000L;pausedRemaining=0;
    }
    public boolean active() {return phase.equals("focus")||phase.equals("break")||phase.startsWith("paused_");}
    public long remaining(long elapsed) {return phase.startsWith("paused_")?pausedRemaining:active()?Math.max(0,deadline-elapsed):0;}
    public float fraction(long elapsed) {return (float)Math.min(1,remaining(elapsed)/(double)((phase.contains("break")?breakMinutes:focusMinutes)*60000L));}
    /** Devuelve un evento una sola vez, sin hablar ni crear una consulta a un modelo. */
    public String tick(long elapsed,long wall) {
        if(!active()||phase.startsWith("paused_")||elapsed<deadline)return "";
        String event="";
        if(phase.equals("focus")) {completed++;phase="break";deadline+=breakMinutes*60000L;event="FOCUS_COMPLETED";}
        if(phase.equals("break")&&elapsed>=deadline) {phase="done";event=event.isEmpty()?"BREAK_COMPLETED":"SESSION_COMPLETED";}
        wallDeadline=wall+Math.max(0,deadline-elapsed);return event;
    }
    public void pause(long elapsed) {if(phase.equals("focus")||phase.equals("break")) {pausedRemaining=remaining(elapsed);phase="paused_"+phase;}}
    public void resume(long elapsed,long wall) {if(phase.startsWith("paused_")) {phase=phase.substring(7);deadline=elapsed+pausedRemaining;wallDeadline=wall+pausedRemaining;}}
    public void stop() {phase="idle";pausedRemaining=0;}
    public long savedDeadline() {return wallDeadline;}
    public long savedPause() {return pausedRemaining;}
    public void restore(String savedPhase,String value,int focus,int rest,int count,long end,long pause,long elapsed,long wall) {
        start(value,focus,rest,elapsed,wall);completed=Math.max(0,count);
        phase=java.util.Set.of("idle","focus","break","paused_focus","paused_break","done").contains(savedPhase)?savedPhase:"idle";
        wallDeadline=end;pausedRemaining=Math.max(0,Math.min(Math.max(focusMinutes,breakMinutes)*60000L,pause));
        // Puede ser negativo: tick contabiliza una sesión que terminó con la app cerrada.
        deadline=elapsed+Math.min(focusMinutes*60000L+breakMinutes*60000L,end-wall);
    }
}
