package app.glasses.voice;

import java.text.Normalizer;
import java.util.regex.Pattern;

/** Converts explicit Korean countdown requests into Android timer seconds. */
final class LocalTimer {
    private static final String NATIVE="스물|서른|마흔|쉰|예순|일흔|여든|아흔";
    private static final String ONES="한|두|세|네|다섯|여섯|일곱|여덟|아홉";
    private static final String NUMBER="(?:[0-9]{1,6}|[일이삼사오육칠팔구십백천]+|(?:(?:"+NATIVE+"|열)(?:"+ONES+")?|"+ONES+"))";
    private static final String DURATION="(?:"+NUMBER+"시간)?(?:"+NUMBER+"분)?(?:"+NUMBER+"초)?";
    private static final String POLITE="(?:줘|주세요|주십시오|요)?";
    private static final Pattern REQUEST=Pattern.compile("^(?:지금부터)?("+DURATION+")(?:(?:후|뒤)(?:에)?(?:알려"+POLITE+"|(?:타이머|알람)(?:을|를)?(?:설정해|맞춰|켜|해|울려)?"+POLITE+")|(?:타이머|알람)(?:을|를)?(?:설정해|맞춰|켜|해)?"+POLITE+")$");
    private static final Pattern REMINDER=Pattern.compile("^(?:지금부터)?\\s*("+DURATION+")\\s*(?:후|뒤)(?:에)?\\s+(.+?)\\s*(?:라고|하라고)?\\s*(?:알려|기억해|메모해|리마인드해|알림(?:을|를)?(?:설정해|맞춰|켜|해|울려))\\s*"+POLITE+"[.!]?$");
    private static final Pattern PART=Pattern.compile("("+NUMBER+")(시간|분|초)");

    static final class Reminder {
        final int seconds;
        final String message;
        Reminder(int seconds, String message){ this.seconds=seconds; this.message=message; }
    }

    static Reminder parseReminder(String raw){
        if(raw==null)return null;
        String text=Normalizer.normalize(raw,Normalizer.Form.NFKC).trim();
        var compact=Pattern.compile("^(?:지금부터)?\\s*((?:[0-9]{1,6}|[일이삼사오육칠팔구십백천한두세네다섯여섯일곱여덟아홉스물서른마흔쉰예순일흔여든아흔열\\s]+)(?:시간|분|초)(?:\\s*(?:[0-9]{1,6}|[일이삼사오육칠팔구십백천한두세네다섯여섯일곱여덟아홉스물서른마흔쉰예순일흔여든아흔열\\s]+)(?:시간|분|초))*)\\s*(?:후|뒤)(?:에)?\\s+(.+?)(?:라고|하라고)?\\s*(?:알려|기억해|메모해|리마인드해|알림(?:을|를)?(?:설정해|맞춰|켜|해|울려))\\s*(?:줘|주세요|주십시오|요)?[.!]?$").matcher(text);
        if(!compact.matches())return null;
        int sec=parseDuration(compact.group(1).replaceAll("[\\s\\p{Z}]+",""));
        String msg=compact.group(2).trim();
        if(sec<=0||msg.isEmpty())return null;
        return new Reminder(sec,msg);
    }

    private static int parseDuration(String duration){
        if(duration.isEmpty())return 0;
        var part=PART.matcher(duration);
        long total=0;
        while(part.find()){
            int value=number(part.group(1));
            if(value<0)return 0;
            total+=value*(switch(part.group(2)){case "시간"->3600L;case "분"->60L;default->1L;});
        }
        return total>86400?0:(int)total;
    }

    // null: not a timer request; 0: recognized, but invalid or outside Android's range.
    static Integer seconds(String raw){
        String text=Normalizer.normalize(raw,Normalizer.Form.NFKC).replaceAll("[\\s\\p{Z}]+","").replaceFirst("[.!?。！？]+$","");
        var request=REQUEST.matcher(text);
        if(!request.matches()||request.group(1).isEmpty())return null;
        var part=PART.matcher(request.group(1));
        long total=0;
        while(part.find()){
            int value=number(part.group(1));
            if(value<0)return 0;
            total+=value*(switch(part.group(2)){case "시간"->3600L;case "분"->60L;default->1L;});
        }
        return total>86400?0:(int)total;
    }

    private static int number(String text){
        if(text.charAt(0)>='0'&&text.charAt(0)<='9')return Integer.parseInt(text);
        String[] tens=("열|"+NATIVE).split("\\|");
        String[] ones=ONES.split("\\|");
        for(int i=0;i<ones.length;i++)if(text.equals(ones[i]))return i+1;
        for(int i=0;i<tens.length;i++)if(text.startsWith(tens[i])){
            String tail=text.substring(tens[i].length());
            if(tail.isEmpty())return (i+1)*10;
            for(int j=0;j<ones.length;j++)if(tail.equals(ones[j]))return (i+1)*10+j+1;
            return -1;
        }
        int pending=0,total=0,lastUnit=10000;
        for(char ch:text.toCharArray()){
            int digit="일이삼사오육칠팔구".indexOf(ch)+1;
            if(digit>0){if(pending!=0)return -1;pending=digit;continue;}
            int unit=switch(ch){case '십'->10;case '백'->100;case '천'->1000;default->0;};
            if(unit==0||unit>=lastUnit)return -1;
            total+=(pending==0?1:pending)*unit;pending=0;lastUnit=unit;
        }
        return total+pending;
    }
}
