package app.glasses.voice;

import java.util.regex.Pattern;

final class VoiceRequest {
    private static final Pattern HERE=Pattern.compile(
        "^(?:현재위치|내위치|지금위치|내가있는곳|(?:여기|여기가|지금|현재|내가|내가지금|지금내가)?어디(?:야|인지|에?있(?:어|는지)|요)?)"
        +"(?:를|가)?(?:확인해|알려|말해)?(?:줘|주세요|요)?$");
    private static final Pattern PLACE=Pattern.compile(
        "^(.+?)(?:은|는|이|가)?어디(?:야|인지|에?있(?:어|는지))"
        +"(?:확인해|알려|말해)?(?:줘|주세요|요)?$");
    static String weatherPlace(String raw){
        String prefix=raw.trim().replaceFirst("^(오늘|지금|현재) *","")
            .replaceFirst("(날씨|기온|더워|추워|춥).*$","").trim()
            .replaceFirst("(에서|의|은|는|에)? *(지금|오늘|현재)?$","").trim();
        if(prefix.matches("(여기|거기|주변|근처|우리|내 |지금|현재|오늘|내일|모레|어제|이번|주말|밖|내가|현지|내위치|이곳|우리동네|이 동네|많이|얼마나|너무|좀).*"))return "";
        return prefix.matches("[가-힣]{2,12}( +[가-힣]{2,12}){0,2}")?prefix:"";
    }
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
