package app.glasses.voice;

import java.util.List;

public class MapPlanTest {
    private static void check(boolean ok,String test){
        if(!ok)throw new AssertionError(test);
    }
    public static void main(String[] args){
        for(String s:new String[]{"지도","네이버 지도","네이버맵","Google Maps","구글맵","카카오맵"})
            check(MapPlan.mapApp(s),s);
        for(String s:new String[]{"지도 열어","가까운 곳으로","구글 지도 말고 네이버로","구글에서 검색","구글 지도 대신",""})
            check(MapPlan.provider(s)==MapPlan.Provider.NAVER,s);
        for(String s:new String[]{"구글 지도에서 찾아","Google Maps","구글맵으로 안내해"})
            check(MapPlan.provider(s)==MapPlan.Provider.GOOGLE,s);
        check(MapPlan.provider("카카오맵에서")==MapPlan.Provider.KAKAO,"Kakao");
        check("근처카페".equals(MapPlan.mapSearch("네이버 지도 앱 열어서 근처 카페 좀 찾아줄래?")),"map search");
        check("약국".equals(MapPlan.mapSearch("구글 지도에서 약국 검색해 줘")),"google");
        check("군산시청".equals(MapPlan.destination("네이버 지도로 군산시청까지 길안내해 줘")),"named");
        check("두번째".equals(MapPlan.destination("두 번째로 도보 길찾기 해 줘")),"walk");
        check("여기".equals(MapPlan.destination("여기로 길 찾기 해 줄래")),"here");
        check(MapPlan.destination("군산시청 어디 있어")==null,"query only");
        var plan=new MapPlan();
        var near=new MapPlan.Place("카페 A","카페 A 주소",37,126,110);
        var far=new MapPlan.Place("카페 B","카페 B 주소",38,127,170);
        plan.remember(List.of(far,near),100);
        check(plan.pick("가장 가까운 곳",101)==near,"distance");
        check(plan.pick("두 번째",102)==far,"second");
        check(plan.pick("거기",103)==far,"remember selection");
        check(plan.pick("세 번째",104)==null,"no third");
        check(plan.links(105).contains("https://map.naver.com/p/search/"),"links");
        check(plan.pick("여기",300100)==null,"expired");
        check(plan.links(300101).isEmpty(),"expired links");
        check(MapPlan.wantsResultsSaved("검색 결과 저장해 줘"),"save");
        check(!MapPlan.wantsResultsSaved("검색 결과 저장하지 마"),"negative");
        check("down".equals(MapPlan.screenCommand("목록 내려 줘")),"down");
        check("거리순".equals(MapPlan.screenCommand("거리순 눌러 줘")),"sort");
        for(String s:new String[]{"결제 눌러","도착 눌러 주지 마","삭제","카카오톡 보내","거기로 전화해"})
            check(MapPlan.screenCommand(s).isEmpty(),s);
        check(MapPlan.transit("선유도까지 가는 버스 어디서 타"),"transit bus");
        check(!MapPlan.transit("군산시청 길안내"),"non transit");
        System.out.println("MapPlan OK");
    }
}
