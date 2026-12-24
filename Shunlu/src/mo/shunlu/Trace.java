package mo.shunlu;

import java.util.*;
import java.util.regex.*;

final class Trace {
    static final int LIMIT=40;
    private static final Pattern DATE=Pattern.compile(
        "^(20\\d\\d)[年./-](\\d{1,2})[月./-](\\d{1,2})日?\\s+(\\d{1,2}):(\\d{2})(?::(\\d{2}))?$");
    static String clean(String value){
        String t=Cainiao.field(value,260).replaceAll("\\s+"," ")
            .replaceAll("(?i)https?://\\S+","")
            .replaceAll("(?:\\+?86[- ]?)?1[3-9][0-9](?:[- ]?\\d){8}(?!\\d)","[电话已隐藏]")
            .replaceAll("0\\d{2,3}[- ]?\\d{7,8}(?!\\d)","[电话已隐藏]");
        return t.trim();
    }
    static String summary(String text){
        String t=clean(text);
        return t.matches("(?:运输中|运送中|在途|待揽收|派送中|配送中|已发货|已揽收|待收货|物流更新|暂无物流信息|无)")?"":t;
    }
    static String point(String when,String message){
        String stamp=Cainiao.field(when,32);
        String desc=clean(message);
        if(desc.isEmpty()||desc.equals("暂无物流信息"))return "";
        if(!stamp.matches("[0-9年/月.日时分秒周星期一二三四五六今昨前天 :\\-]+"))stamp="";
        return stamp+"\n"+desc;
    }
    static String when(String event){int p=event.indexOf('\n');return p<0?"":event.substring(0,p);}
    static String description(String event){return event.substring(event.indexOf('\n')+1);}
    static long order(String event){
        Matcher m=DATE.matcher(when(event));
        if(!m.matches())return 0;
        long key=0;
        for(int i=1;i<=6;i++)key=key*100+(m.group(i)==null?0:Integer.parseInt(m.group(i)));
        return key;
    }
    // Keep the source order for time labels that omit a year or use relative dates.
    static List<String> normalized(List<String> source){
        List<String> result=new ArrayList<>();
        for(String event:source)if(event!=null&&!event.isEmpty()&&!result.contains(event)){
            result.add(event);if(result.size()>=LIMIT)break;
        }
        boolean sortable=true;
        for(String event:result)if(order(event)==0){sortable=false;break;}
        if(sortable)result.sort((a,b)->Long.compare(order(b),order(a)));
        return result;
    }
    static boolean attach(Shipment s,String bill,List<String> entries,long now){
        if(s==null||s.status==Shipment.DONE||!Parser.validBill(bill)||!s.waybill.equalsIgnoreCase(bill))return false;
        List<String> list=normalized(entries);
        if(list.isEmpty())return false;
        if(!s.events.isEmpty()){
            long old=order(s.events.get(0)),fresh=order(list.get(0));
            if(old>0&&fresh>0&&fresh<old)return false;
            // "12-24 08:20" has no year. An already known older entry must not replace the latest one.
            if(!when(list.get(0)).isEmpty()&&s.events.indexOf(list.get(0))>0&&!list.contains(s.events.get(0)))return false;
            if(list.get(0).equals(s.events.get(0))&&s.events.containsAll(list)){
                s.checked=now;return true;
            }
            if(fresh>0&&old>0){
                for(String e:s.events)if(order(e)>0&&!list.contains(e)&&order(e)<fresh&&list.size()<LIMIT)list.add(e);
                list=normalized(list);
            }
        }
        if(!s.events.equals(list))s.updated=Math.max(s.updated,now);
        s.events=list;s.checked=now;
        String desc=description(list.get(0));
        if(s.status==Shipment.MOVING){
            if(desc.matches(".*(?:驿站代签收|已入柜|已放入.{0,20}快递柜|请.{0,24}(?:取件|取货)|已放至.{0,20}驿站|取件码[:：为]).*")){
                s.status=Shipment.READY;s.stage="待取件";
                if(s.place.isEmpty())s.place=Parser.place(desc);
                for(Shipment part:Parser.parse(desc,"菜鸟",true))if(!part.code.isEmpty()&&s.code.isEmpty())s.code=part.code;
            }else if(desc.matches(".*(?:派送中|派件中|正在派送|正在配送|正在为您派件|正在为您派送).*"))s.stage="派送中";
            else if(desc.matches(".*(?:已离开|已到达|已揽收|已发往).*")&&!"派送中".equals(s.stage))s.stage="运输中";
        }
        return true;
    }
}
