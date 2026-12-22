package app.glasses.voice;

public class VoiceRequestTest {
    static void expect(String expected,String actual){
        if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);
    }
    public static void main(String[] args){
        for(String s:new String[]{"어디 있는지 확인해줘","내가 지금 어디야","내 위치 알려 주세요","여기 어디야","지금 어디에 있어?"})
            if(!VoiceRequest.here(s))throw new AssertionError(s);
        for(String s:new String[]{"군산시청 어디 있어","주변 약국이 어디 있는지 확인해 줘","메가커피 어디야","날씨","내 위치 근처 카페"})
            if(VoiceRequest.here(s))throw new AssertionError(s);
        expect("군산시 삼학동",VoiceRequest.weatherPlace("오늘 군산시 삼학동 날씨 알려줘"));
        expect("서울",VoiceRequest.weatherPlace("서울의 현재 기온"));
        expect("",VoiceRequest.weatherPlace("지금 내가 있는 곳 날씨는 어때"));
        expect("",VoiceRequest.weatherPlace("여기 추워"));
        expect("군산시청",VoiceRequest.place("군산시청 어디 있어"));
        expect("주변약국",VoiceRequest.place("주변 약국이 어디 있는지 확인해 줘"));
        expect("",VoiceRequest.place("내가 지금 어디야"));
        expect("",VoiceRequest.song("음악 틀어줘"));
        expect("봄날",VoiceRequest.song("봄날을 틀어줘"));
        expect("1.5킬로미터",VoiceRequest.distance(1501));
        expect("250미터",VoiceRequest.distance(246));
        expect("이게뭐야",StopWord.wakeQuestion("마마 야 이 게 뭐야","마마"));
        expect("이게뭐야",StopWord.wakeQuestion("마마 이 게 뭐야","마마"));
        expect("어디있는지확인해줘",StopWord.wakeQuestion("마마 해 어디 있는지 확인 해 줘","마마"));
        expect("",StopWord.wakeQuestion("마마 야 마마 야","마마"));
        expect("",StopWord.wakeQuestion("아니 마마 야","마마"));
        expect("음악틀어줘",StopWord.wakeQuestion("마마 야 음악 틀어 줘","마마"));
        for(String s:new String[]{"엄마야","마마 앞에","마마 음악","오늘 마마야","비서야","아마","마마마"})
            if(StopWord.wakeQuestion(s,"마마")!=null)throw new AssertionError(s);
        System.out.println("VoiceRequest OK");
    }
}
