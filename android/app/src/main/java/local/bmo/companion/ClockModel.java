package local.bmo.companion;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Reloj del dispositivo, sin red, independiente de su zona horaria configurada. */
public final class ClockModel {
    public static final ZoneId ZONE=ZoneId.of("America/Guatemala");
    private static final Locale ES=Locale.forLanguageTag("es-GT");
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("HH:mm",ES),DAY=DateTimeFormatter.ofPattern("EEEE",ES),DATE=DateTimeFormatter.ofPattern("d 'de' MMMM 'de' uuuu",ES);
    public String time="",day="",date="";
    public boolean night;
    private long second=Long.MIN_VALUE;
    public void update(long wall) {
        if(wall/1000==second)return;second=wall/1000;
        ZonedDateTime now=Instant.ofEpochMilli(wall).atZone(ZONE);
        time=TIME.format(now);day=DAY.format(now);date=DATE.format(now);night=now.getHour()>=22||now.getHour()<7;
    }
}
