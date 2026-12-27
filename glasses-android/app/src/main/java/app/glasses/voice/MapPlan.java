package app.glasses.voice;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 한 대화의 후보만 잠시 보관한다. 지도 앱 선택은 매 명령의 실제 발화로 결정한다. */
final class MapPlan {
    enum Provider { NAVER, GOOGLE, KAKAO }
    static final String GOOGLE_PACKAGE="com.google.android.apps.maps";
    static final String NAVER_PACKAGE="com.nhn.android.nmap";
    private static String compact(String value){
        return value==null?"":value.toLowerCase(Locale.ROOT).replaceAll("[\\s.,!?]","");
    }
    static boolean mapApp(String app){
        return compact(app).matches("(?:(?:구글|google|네이버|naver|카카오|kakao)?(?:지도|맵|maps?)|nmap)(?:앱|어플)?");
    }
    static Provider provider(String spoken){
        String s=compact(spoken);
        if(s.matches(".*(?:구글|google)(?:지도|맵|maps?).*")&&!s.matches(".*(?:구글|google)(?:지도|맵|maps?)(?:은|는|을|를|으로|로)?(?:말고|빼고|대신|제외|하지마|쓰지마).*"))
            return Provider.GOOGLE;
        if(s.contains("카카오맵")||s.contains("kakaomap"))return Provider.KAKAO;
        return Provider.NAVER;
    }
    static String stripProvider(String input){
        return input.replaceFirst("(?i)^(?:(?:구글|google|네이버|naver|카카오|kakao) *(?:지도|맵|maps?)|지도|nmap) *(?:앱|어플)? *(?:에서|으로|로|에)? *","").trim();
    }
    static String mapSearch(String raw){
        String s=compact(raw);
        var m=java.util.regex.Pattern.compile("^(?:(?:구글|google|네이버|naver|카카오|kakao)?(?:지도|맵|maps?))(?:앱)?(?:에서|에|으로|로)?(?:열어서|켜서|열고|켜고)?(.+?)(?:좀|을|를)?(?:찾아|검색해|검색)(?:줘|주세요|줄래|줄래요)?$").matcher(s);
        return m.matches()?m.group(1):"";
    }
    static String destination(String raw){
        String q=stripProvider(compact(raw));
        var m=java.util.regex.Pattern.compile("^(.+?)(?:까지|으로|로)?(?:도보로?|걸어서)?(?:길찾기|길찾아|길안내|내비게이션|내비|안내해)(?:해|시작해)?(?:줘|주세요|줄래|줄래요)?$").matcher(q);
        if(!m.matches())return null;
        return m.group(1).replaceFirst("^(도보로|걸어서)","");
    }
    static boolean walking(String spoken){
        return compact(spoken).matches(".*(걸어|도보|걸어서|걷는).*");
    }
    static boolean transit(String spoken){
        return compact(spoken).matches(".*(버스|지하철|대중교통|환승|정류장|전철|열차).*");
    }
    static final class Place {
        final String title,description;
        final double lat,lon;
        final float distance;
        Place(String title,String description,double lat,double lon,float distance){
            this.title=title;this.description=description;this.lat=lat;this.lon=lon;this.distance=distance;
        }
    }
    private final List<Place> places=new ArrayList<>();
    private long saved;
    private int selected;
    synchronized void remember(List<Place> fresh,long now){
        places.clear();
        places.addAll(fresh);
        places.sort((a,b)->Float.compare(a.distance,b.distance));
        saved=now;
        selected=0;
    }
    static int index(String text){
        String s=compact(text).replaceFirst("(?:으로|로|까지)$","");
        if(s.matches("여기|거기|저기|그곳|이곳|그쪽|방금찾은곳|첫(?:째|번째)(?:곳)?|1번(?:째)?|(?:제일|가장)?가까운(?:데|곳|거|것|대로)?"))return 0;
        if(s.matches("두번째(?:곳)?|둘째|2번(?:째)?"))return 1;
        if(s.matches("세번째(?:곳)?|셋째|3번(?:째)?"))return 2;
        return -1;
    }
    synchronized Place pick(String text,long now){
        if(now<saved||now-saved>=300000){places.clear();return null;}
        int i=index(text);
        String ref=compact(text).replaceFirst("(?:으로|로|까지)$","");
        if(ref.matches("여기|거기|저기|그곳|이곳|그쪽|방금찾은곳"))i=selected;
        if(i>=places.size())return null;
        if(i>=0){
            if(ref.contains("가까운")&&!Float.isFinite(places.get(i).distance))return null;
            selected=i;
            return places.get(i);
        }
        for(Place p:places)if(compact(p.title).equals(compact(text))){selected=places.indexOf(p);return p;}
        return null;
    }
    static String screenCommand(String input){
        String s=compact(input).replaceFirst("^(?:네이버)?지도(?:앱)?(?:에서|화면)?","");
        if(s.matches("(?:목록|화면|조금|좀)?(?:아래로|밑으로)?(?:내려|스크롤해)(?:줘|주세요)?"))return "down";
        if(s.matches("(?:목록|화면|조금|좀)?(?:위로)?올려(?:줘|주세요)?"))return "up";
        if(s.matches("(?:이전으로|뒤로)(?:가|가줘|가기|가주세요)?"))return "back";
        for(String key:new String[]{"길찾기","도보","자동차","대중교통","거리순","목록보기","지도보기","출발","도착"}){
            if(s.matches(key+"(?:버튼|탭)?(?:을|를)?(?:눌러|선택해|터치해)(?:줘|주세요)?"))return key;
        }
        return "";
    }
    static boolean wantsResultsSaved(String text){
        return compact(text).matches("(?:방금|지금)?(?:찾은|검색한|검색|지도|장소)(?:장소|곳|결과|링크|세곳|목록){1,3}(?:을|를)?(?:내기억에)?(?:저장해|기억해|메모해)(?:줘|주세요)?");
    }
    private static String encode(String term){
        try{return java.net.URLEncoder.encode(term,"UTF-8").replace("+","%20");}
        catch(java.io.UnsupportedEncodingException e){throw new AssertionError(e);}
    }
    synchronized String links(long now){
        if(now<saved||now-saved>=300000)return "";
        StringBuilder note=new StringBuilder();
        for(int i=0;i<Math.min(3,places.size());i++){
            Place p=places.get(i);
            String term=p.description.split(" [(]직선",2)[0];
            note.append(i+1).append(". ").append(p.description).append("\nhttps://map.naver.com/p/search/")
                    .append(encode(term)).append("\n");
        }
        return note.toString().trim();
    }
    synchronized String describe(int count){
        StringBuilder result=new StringBuilder();
        for(int i=0;i<Math.min(count,places.size());i++){
            if(i>0)result.append(", ");
            result.append(i+1).append("번 ").append(places.get(i).description);
        }
        return result.toString();
    }
}
