package local.bmo.companion;

import java.util.ArrayList;
import java.util.List;

/** Fragmentos acotados, conservando puntuación y evitando cortar palabras. */
public final class SpeechParts {
    private SpeechParts() { }
    public static List<String> split(String text) {
        List<String> result=new ArrayList<>();
        String rest=text.trim();
        while(!rest.isEmpty()) {
            int limit=result.isEmpty()?110:140;
            if(rest.length()<=limit) { result.add(rest); break; }
            int cut=-1;
            for(int i=40;i<=limit;i++) {
                char previous=rest.charAt(i-1);
                if(".!?…;".indexOf(previous)>=0&&Character.isWhitespace(rest.charAt(i))) cut=i;
            }
            if(cut<0) {
                cut=rest.lastIndexOf(' ',limit);
                if(cut<1) { cut=limit; if(Character.isHighSurrogate(rest.charAt(cut-1))) cut--; }
            }
            result.add(rest.substring(0,cut).trim());
            rest=rest.substring(cut).trim();
        }
        return result;
    }
}
