package app.glasses.voice;

import java.util.regex.Pattern;

final class VoiceRequest {
    private static final Pattern HERE=Pattern.compile(
        "^(?:현재위치|내위치|지금위치|내가있는곳|(?:여기|여기가|지금|현재|내가|내가지금|지금내가)?어디(?:야|인지|에?있(?:어|는지)|요)?)"
        +"(?:를|가)?(?:확인해|알려|말해)?(?:줘|주세요|요)?$");
    private static final Pattern PLACE=Pattern.compile(
        "^(.+?)(?:은|는|이|가)?어디(?:야|인지|에?있(?:어|는지))"
        +"(?:확인해|알려|말해)?(?:줘|주세요|요)?$");
    static boolean here(String q){
        return HERE.matcher(q.replaceAll("[ ?!.,]","")).matches();
    }
    static String place(String q){
        if(here(q))return "";
        var m=PLACE.matcher(q.replaceAll("[ ?!.,]",""));
        return m.matches()?m.group(1):"";
    }
    static String song(String q){
        String key=q.trim().replaceFirst("^(?:삼성\\s*뮤직|음악|노래|뮤직)(?:을|를)?(?:\\s*(?:틀어|재생해|들려)(?:줘|주세요)?)?$","");
        return key.replaceFirst("(?:을|를)? *(?:틀어|재생해|들려) *(?:줘|주세요)?$","").trim();
    }
    static String distance(float meters){
        if(meters<1000)return Math.round(meters/10)*10+"미터";
        return String.format(java.util.Locale.KOREAN,"%.1f킬로미터",meters/1000);
    }
}
