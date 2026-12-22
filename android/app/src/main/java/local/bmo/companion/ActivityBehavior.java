package local.bmo.companion;

/** Actividad y conversación independientes. Las reacciones a actividades son silenciosas. */
public final class ActivityBehavior {
    private int event=-2;
    public String conversation="idle",lastEvent="STARTED";
    public Expression accept(ContextContent c) {
        if(c.eventId==event)return null;event=c.eventId;lastEvent=c.event;
        return switch(c.event) {
            case "GAME_STARTED" -> Expression.EXCITED;
            case "MEDIA_STARTED","MEDIA_RESUMED","MEDIA_CHANGED" -> c.musicPlaying?Expression.HAPPY:Expression.CURIOUS;
            case "MEDIA_PAUSED" -> Expression.THOUGHTFUL;
            case "GAME_STOPPED","MEDIA_STOPPED" -> Expression.NEUTRAL;
            case "CONNECTION_LOST" -> Expression.WORRIED;
            default -> null;
        };
    }
    public void disconnected() {event=-2;lastEvent="CONNECTION_LOST";}
    public void phase(String value) {
        if(conversation.equals(value))return;conversation=value;
        lastEvent=switch(value) {case "listening" -> "USER_SPEAKING";case "thinking" -> "BMO_THINKING";case "speaking" -> "BMO_SPEAKING";case "sleep" -> "USER_IDLE";default -> "USER_RETURNED";};
    }
}
