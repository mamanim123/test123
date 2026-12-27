package app.glasses.voice;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayDeque;
import java.util.HashSet;

/** 사용자가 켠 경우에만 명시적인 한 번의 지도 조작을 수행한다. 화면 이벤트는 수집하지 않는다. */
public final class MapControl extends AccessibilityService {
    private static volatile MapControl instance;
    @Override protected void onServiceConnected(){instance=this;}
    @Override public void onInterrupt(){}
    @Override public void onAccessibilityEvent(AccessibilityEvent event){}
    @Override public void onDestroy(){if(instance==this)instance=null;super.onDestroy();}

    static String perform(String spoken){
        String command=MapPlan.screenCommand(spoken);
        if(command.isEmpty())return "지도에서 원하는 동작을 한 가지 말씀해 주세요.";
        MapControl service=instance;
        if(service==null)return "기기 탭에서 네이버 지도 음성 조작을 켜 주세요.";
        try{return service.act(command);}
        catch(RuntimeException e){return "지도 화면이 바뀌어 동작을 확인할 수 없어요.";}
    }
    /** 접근성이 켜져 있으면 네이버 지도 안내 종료 버튼 클릭을 시도한 뒤 홈 화면으로 이동한다. */
    static String goHomeOrStopNav(){
        MapControl service=instance;
        if(service==null)return null;
        try{
            AccessibilityNodeInfo root=service.getRootInActiveWindow();
            boolean stoppedNav=false;
            if(service.onMap(root)){
                for(String label:new String[]{"안내종료","안내취소","경로취소","종료"}){
                    String res=service.act(label);
                    if(res.contains("접수됐어요")){stoppedNav=true;break;}
                }
            }
            boolean wentHome=service.performGlobalAction(GLOBAL_ACTION_HOME);
            if(stoppedNav&&wentHome)return "내비 안내를 종료하고 홈 화면으로 이동했어요.";
            if(wentHome)return "홈 화면으로 이동했어요.";
            if(stoppedNav)return "내비 안내 종료를 요청했어요.";
        }catch(RuntimeException ignored){}
        return null;
    }
    static String readScreen(){
        MapControl service=instance;
        if(service==null)return "기기 탭에서 네이버 지도 음성 조작을 켜 주세요.";
        try{return service.read();}
        catch(RuntimeException e){return "지도 화면을 읽을 수 없어요.";}
    }
    private String read(){
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(!onMap(root))return "네이버 지도 앱이 화면에 있을 때만 읽을 수 있어요.";
        var queue=new ArrayDeque<AccessibilityNodeInfo>();
        var seen=new HashSet<String>();
        var sb=new StringBuilder();
        queue.add(root);
        int remaining=300,count=0;
        while(!queue.isEmpty()&&remaining-->0&&count<40){
            var node=queue.removeFirst();
            if(!onMap(node)||node.isPassword())continue;
            if(node.isVisibleToUser()){
                CharSequence t=node.getText();
                CharSequence d=node.getContentDescription();
                String s=(t!=null&&t.length()>0?t:d!=null?d:"").toString().trim();
                if(!s.isEmpty()&&seen.add(s)){
                    if(sb.length()>0)sb.append(" | ");
                    sb.append(s);
                    count++;
                }
            }
            for(int i=0;i<node.getChildCount()&&queue.size()<300;i++){
                var child=node.getChild(i);
                if(child!=null)queue.add(child);
            }
        }
        return sb.length()==0?"지도 화면에서 읽을 수 있는 항목이 없어요.":sb.toString();
    }
    private boolean onMap(AccessibilityNodeInfo n){
        return n!=null&&MapPlan.NAVER_PACKAGE.contentEquals(n.getPackageName()==null?"":n.getPackageName());
    }
    private static boolean matches(CharSequence label,String command){
        return label!=null&&label.toString().replace(" ","").equals(command);
    }
    private String act(String command){
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(!onMap(root))return "네이버 지도 앱이 화면에 있을 때만 조작할 수 있어요.";
        if(command.equals("back"))return performGlobalAction(GLOBAL_ACTION_BACK)?"뒤로 가기를 요청했어요.":"뒤로 갈 수 없어요.";
        boolean scroll=command.equals("up")||command.equals("down");
        var queue=new ArrayDeque<AccessibilityNodeInfo>();
        var targets=new HashSet<AccessibilityNodeInfo>();
        queue.add(root);
        int remaining=300;
        while(!queue.isEmpty()&&remaining-->0){
            var node=queue.removeFirst();
            if(!onMap(node)||node.isPassword()||node.isEditable())continue;
            if(node.isVisibleToUser()&&node.isEnabled()){
                if(scroll&&node.isScrollable())targets.add(node);
                if(!scroll&&(matches(node.getText(),command)||matches(node.getContentDescription(),command))){
                    var button=node.isClickable()?node:node.getParent();
                    if(onMap(button)&&button.isClickable()&&button.isEnabled()&&button.isVisibleToUser()
                        &&!button.isEditable()&&!button.isPassword())targets.add(button);
                }
            }
            for(int i=0;i<node.getChildCount()&&queue.size()<300;i++){
                var child=node.getChild(i);
                if(child!=null)queue.add(child);
            }
        }
        if(targets.isEmpty())return "현재 지도에서 해당 항목을 찾지 못했어요.";
        if(targets.size()!=1||!queue.isEmpty())return "조작할 항목을 하나로 구분하지 못했어요.";
        var target=targets.iterator().next();
        if(!target.refresh()||!onMap(getRootInActiveWindow())||!target.isVisibleToUser())return "지도 화면이 바뀌었어요.";
        int action=!scroll?AccessibilityNodeInfo.ACTION_CLICK:command.equals("down")?
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
        return target.performAction(action)?"지도 조작 요청이 접수됐어요.":"지도에서 요청을 처리하지 못했어요.";
    }
}
