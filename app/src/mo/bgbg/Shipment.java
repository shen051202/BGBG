package mo.bgbg;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

final class Shipment {
    static final int READY=0, MOVING=1, DONE=2;
    static final long DAY=86_400_000L;
    String id=UUID.randomUUID().toString();
    String code="", place="", waybill="", waybillTail="", carrier="", label="", source="", stage="";
    int status=MOVING, previous=MOVING;
    long updated=System.currentTimeMillis();
    boolean custom;
    boolean fromWeb;
    String description="";
    List<String> events=new ArrayList<>();
    long checked;
    boolean traceFailed;
    void resetTracking(){events.clear();checked=0;traceFailed=false;waybillTail="";description="";fromWeb=false;}

    String title() {
        if (!label.isEmpty()) return label;
        if (!carrier.isEmpty()) return carrier;
        return source.isEmpty() ? "快递" : source+"包裹";
    }
    String stop(){return place.isEmpty()?"未注明取件点":place;}
    String tail(){
        if(!waybill.isEmpty())return "尾号 "+waybill.substring(Math.max(0,waybill.length()-4));
        return waybillTail.isEmpty()?"":"尾号 "+waybillTail;
    }
    String hint() {
        if (!label.isEmpty() && !carrier.isEmpty()) return carrier;
        if (!waybill.isEmpty()) return tail();
        return source.isEmpty()?"手动添加":source;
    }
    void finish(){
        if(status!=DONE)previous=status;
        status=DONE;
        updated=System.currentTimeMillis();
    }
    void restore(){status=previous;updated=System.currentTimeMillis();}
    static String doneBucket(long updated,long now){
        if(now-updated<=7*DAY&&updated<=now+DAY)return "最近 7 天";
        ZoneId zone=ZoneId.systemDefault();
        LocalDate d=Instant.ofEpochMilli(updated).atZone(zone).toLocalDate();
        LocalDate n=Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        if(d.getYear()==n.getYear())return d.getMonthValue()+"月";
        return d.getYear()+"年"+d.getMonthValue()+"月";
    }
    boolean matchesQuery(String raw){
        String q=raw==null?"":raw.trim().toLowerCase(Locale.ROOT);
        if(q.isEmpty())return true;
        return contains(title(),q)||contains(label,q)||contains(carrier,q)||contains(place,q)||
            contains(code,q)||contains(waybill,q)||contains(waybillTail,q)||contains(source,q)||
            contains(description,q);
    }
    private static boolean contains(String field,String q){
        return field!=null&&!field.isEmpty()&&field.toLowerCase(Locale.ROOT).contains(q);
    }

    static int transitRank(Shipment s){
        if(s!=null&&s.stage!=null){
            if(s.stage.matches(".*(?:派送|配送|派件).*"))return 0;
            if(s.stage.matches(".*(?:待揽收|等待揽收|尚未揽收|未揽收).*"))return 2;
        }
        return 1;
    }
    static void sortMoving(List<Shipment> list){
        list.sort((a,b)->{
            int rank=Integer.compare(transitRank(a),transitRank(b));
            if(rank!=0)return rank;
            int time=Long.compare(b.updated,a.updated);
            if(time!=0)return time;
            return Boolean.compare(a.events.isEmpty(),b.events.isEmpty());
        });
    }

    static String realCarrier(String c){
        if(c==null||c.isEmpty()||c.contains("兔喜")||c.contains("丰巢")||c.contains("菜鸟驿站"))return "";
        return c;
    }
    static boolean carriersConflict(Shipment a,Shipment b){
        String ca=realCarrier(a.carrier),cb=realCarrier(b.carrier);
        return !ca.isEmpty()&&!cb.isEmpty()&&!ca.equals(cb);
    }
    private String knownTail(){
        return waybill.isEmpty()?waybillTail:waybill.substring(Math.max(0,waybill.length()-4));
    }
    private static boolean billConflict(Shipment a,Shipment b){
        if(!a.waybill.isEmpty()&&!b.waybill.isEmpty())return !a.waybill.equalsIgnoreCase(b.waybill);
        String x=a.knownTail(),y=b.knownTail();
        return !x.isEmpty()&&!y.isEmpty()&&!x.equalsIgnoreCase(y);
    }
    private static boolean codeConflict(Shipment a,Shipment b){
        return !a.code.isEmpty()&&!b.code.isEmpty()&&!a.code.equalsIgnoreCase(b.code);
    }
    static boolean sharesStationContext(Shipment billed,Shipment coded){
        // Only a specific pickup location is evidence. Carrier/locker brand alone is not.
        if(billed.status!=READY||coded.status!=READY||coded.place.isEmpty())return false;
        String place=billed.place;
        if(place.isEmpty())place=Parser.place(billed.description);
        if(place.isEmpty()&&!billed.events.isEmpty())place=Parser.place(Trace.description(billed.events.get(0)));
        return placeCore(normalizePlace(place)).length()>=2&&placeCore(normalizePlace(coded.place)).length()>=2
            &&sameStation(place,coded.place);
    }
    static boolean canCombine(Shipment a,Shipment b){
        if(a==null||b==null||a==b||a.id.equals(b.id)||a.status==DONE||b.status==DONE)return false;
        return !billConflict(a,b)&&!codeConflict(a,b);
    }
    static boolean isComplementary(Shipment a,Shipment b){
        if(!canCombine(a,b)||carriersConflict(a,b)||Math.abs(a.updated-b.updated)>7*DAY)return false;
        Shipment billed=a.waybill.isEmpty()?b:a,coded=billed==a?b:a;
        if(billed.waybill.isEmpty()||!billed.code.isEmpty()||!coded.waybill.isEmpty()||coded.code.isEmpty())return false;
        if(locationConflict(a.place,b.place))return false;
        return !coded.waybillTail.isEmpty()||
            (Math.abs(a.updated-b.updated)<=DAY&&sharesStationContext(billed,coded));
    }
    static boolean combine(Shipment target,Shipment other){
        if(!canCombine(target,other))return false;
        if(target.waybill.isEmpty()&&!other.waybill.isEmpty())target.waybill=other.waybill;
        if(!target.waybill.isEmpty())target.waybillTail="";
        else if(target.waybillTail.isEmpty())target.waybillTail=other.waybillTail;
        if(target.code.isEmpty()&&!other.code.isEmpty())target.code=other.code;
        if(target.place.isEmpty()||(other.place.length()>target.place.length()&&!other.place.isEmpty()&&target.place.length()<6))
            target.place=other.place;
        if(target.label.isEmpty()||(!target.custom&&other.custom&&!other.label.isEmpty()))target.label=other.label;
        target.custom|=other.custom;
        String tc=realCarrier(target.carrier),oc=realCarrier(other.carrier);
        if(tc.isEmpty()&&!oc.isEmpty())target.carrier=oc;
        else if(target.carrier.isEmpty())target.carrier=other.carrier;
        target.fromWeb|=other.fromWeb;
        if(target.fromWeb&&"菜鸟".equals(other.source))target.source="菜鸟";
        if(target.description.isEmpty()&&!other.description.isEmpty())target.description=other.description;
        if(!other.events.isEmpty()){
            if(target.events.isEmpty()){
                target.events=new ArrayList<>(other.events);
                target.checked=Math.max(target.checked,other.checked);
                target.traceFailed=other.traceFailed;
            }else if(Parser.validBill(target.waybill)){
                Trace.attach(target,target.waybill,other.events,Math.max(target.checked,other.checked));
            }
        }else target.checked=Math.max(target.checked,other.checked);
        if(target.status==READY||other.status==READY||!target.code.isEmpty()){
            target.status=READY;target.stage="待取件";
        }else if("派送中".equals(other.stage)&&!"派送中".equals(target.stage)){
            target.stage="派送中";
        }else if(target.stage.isEmpty()){
            target.stage=other.stage;
        }
        target.updated=Math.max(target.updated,other.updated);
        return true;
    }

    // Return an unambiguous match. A code can be recycled and is never a permanent id.
    static Shipment match(List<Shipment> all, Shipment incoming) {
        if(!incoming.waybill.isEmpty())
            for(Shipment s: all)if(s.waybill.equals(incoming.waybill))return s;
        // Never let an archived record swallow an active code based on a partial number.
        // A replay of the same, older notification should still stay archived.
        if(!incoming.knownTail().isEmpty()){
            Shipment found=null;
            for(Shipment s:all){
                if(s.waybill.isEmpty()==incoming.waybill.isEmpty()||s.knownTail().isEmpty())continue;
                if((s.status==DONE)!=(incoming.status==DONE))continue;
                if(billConflict(s,incoming)||codeConflict(s,incoming)||carriersConflict(s,incoming))continue;
                if(Math.abs(s.updated-incoming.updated)>7*DAY||locationConflict(s.place,incoming.place))continue;
                if(found!=null)return null;
                found=s;
            }
            if(found!=null)return found;
        }
        if(!incoming.code.isEmpty()){
            Shipment result=null;
            boolean ambiguous=false;
            for(Shipment s:all) {
                if(!s.code.equalsIgnoreCase(incoming.code) || Math.abs(s.updated-incoming.updated)>2*DAY)continue;
                if(billConflict(s,incoming))continue;
                if((s.status==DONE)!=(incoming.status==DONE)
                        &&!(s.status==DONE&&incoming.updated<=s.updated))continue;
                if(!s.place.isEmpty()&&!incoming.place.isEmpty()&&!s.place.equals(incoming.place))continue;
                if(carriersConflict(s,incoming))continue;
                if(result!=null){ambiguous=true;break;}
                result=s;
            }
            if(!ambiguous&&result!=null)return result;
        }
        if(incoming.status!=READY)return null;
        boolean incomingCoded=incoming.waybill.isEmpty()&&!incoming.code.isEmpty();
        boolean incomingBilled=!incoming.waybill.isEmpty()&&incoming.code.isEmpty();
        if(incomingCoded||incomingBilled){
            Shipment candidate=null;
            for(Shipment s:all){
                if(s.status!=READY||Math.abs(s.updated-incoming.updated)>DAY||carriersConflict(s,incoming))continue;
                boolean pair=incomingCoded
                    ?(!s.waybill.isEmpty()&&s.code.isEmpty())
                    :(s.waybill.isEmpty()&&!s.code.isEmpty()&&s.status==READY);
                if(!pair||billConflict(s,incoming))continue;
                Shipment billed=incomingBilled?incoming:s;
                Shipment coded=incomingCoded?incoming:s;
                if(!sharesStationContext(billed,coded))continue;
                if(candidate!=null)return null;
                candidate=s;
            }
            if(candidate!=null)return candidate;
        }
        return null;
    }
    static void classifyHistorical(Shipment s,long timestamp,long now,boolean archiveOld){
        s.updated=timestamp;
        if(archiveOld&&s.status!=DONE&&now-timestamp>3*DAY){
            s.previous=s.status;
            s.status=DONE;
            s.stage="已取件";
        }
    }
    static boolean merge(List<Shipment> all,Shipment item) {
        Shipment s=match(all,item);
        if(s==null){all.add(0,item);return true;}
        if(s.status==DONE&&item.status!=DONE)return false;
        String before=s.key();
        if(s.status==DONE&&item.status==DONE){
            if(s.waybill.isEmpty())s.waybill=item.waybill;
            if(!s.waybill.isEmpty())s.waybillTail="";
            else if(s.waybillTail.isEmpty())s.waybillTail=item.waybillTail;
            if(realCarrier(s.carrier).isEmpty()&&!realCarrier(item.carrier).isEmpty())s.carrier=realCarrier(item.carrier);
            else if(s.carrier.isEmpty())s.carrier=item.carrier;
            if(s.place.isEmpty())s.place=item.place;
            if(s.label.isEmpty())s.label=item.label;
            if(s.code.isEmpty())s.code=item.code;
            if(item.fromWeb)s.fromWeb=true;
            if(s.description.isEmpty()&&!item.description.isEmpty())s.description=item.description;
            return !before.equals(s.key());
        }
        if(s.status!=DONE&&item.status==DONE){
            if(s.waybill.isEmpty())s.waybill=item.waybill;
            if(!s.waybill.isEmpty())s.waybillTail="";
            if(realCarrier(s.carrier).isEmpty()&&!realCarrier(item.carrier).isEmpty())s.carrier=realCarrier(item.carrier);
            else if(s.carrier.isEmpty())s.carrier=item.carrier;
            if(s.label.isEmpty())s.label=item.label;
            if(item.fromWeb)s.fromWeb=true;
            return !before.equals(s.key());
        }
        if(s.waybill.isEmpty())s.waybill=item.waybill;
        if(!s.waybill.isEmpty())s.waybillTail="";
        else if(s.waybillTail.isEmpty())s.waybillTail=item.waybillTail;
        if(realCarrier(s.carrier).isEmpty()&&!realCarrier(item.carrier).isEmpty())s.carrier=realCarrier(item.carrier);
        else if(s.carrier.isEmpty())s.carrier=item.carrier;
        if(s.place.isEmpty())s.place=item.place;
        if(s.label.isEmpty())s.label=item.label;
        if(item.fromWeb)s.fromWeb=true;
        if(!item.description.isEmpty()&&(s.description.isEmpty()||item.updated>=s.updated))s.description=item.description;
        if(s.events.isEmpty()&&!item.events.isEmpty()){
            s.events=new ArrayList<>(item.events);
            s.checked=Math.max(s.checked,item.checked);
        }
        if(!item.code.isEmpty()&&(s.code.isEmpty()||(!s.custom&&item.updated>=s.updated)))s.code=item.code;
        if(item.status==READY&&s.status==MOVING) {
            s.status=READY;
            s.stage=item.stage;
        } else if(item.status==s.status&&item.updated>=s.updated&&!item.stage.isEmpty()&&
                !(s.stage.equals("派送中")&&item.stage.equals("运输中"))) {
            s.stage=item.stage;
        }
        if(before.equals(s.key()))return false;
        s.updated=Math.max(s.updated,item.updated);
        return true;
    }
    private static final String[] STATION_BRANDS={
        "菜鸟驿站","菜鸟裹裹站","兔喜生活","兔喜快递柜",
        "丰巢智能快递柜","丰巢快递柜","丰巢智能柜","丰巢柜",
        "妈妈驿站","近邻宝","速递易","小兵驿站","熊猫快收","快宝驿站"};
    private static final String[] STATION_GENERIC={
        "智能快递柜","快递柜","自提柜","快递超市","快递服务站","快递站","快递点","自提点","代收点","驿站"};
    private static final java.util.regex.Pattern STATION_STRIP=java.util.regex.Pattern.compile(
        "(?:菜鸟驿站|菜鸟裹裹站|兔喜生活|兔喜快递柜|丰巢智能快递柜|丰巢快递柜|丰巢智能柜|丰巢柜|妈妈驿站|近邻宝|速递易|小兵驿站|熊猫快收|快宝驿站|智能快递柜|快递柜|自提柜|快递超市|快递服务站|快递站|快递点|自提点|代收点|驿站)");
    private static String normalizePlace(String place){
        return place==null?"":place.replaceAll("[\\s()（）【】\\[\\]·,，。;；:：]+","").trim();
    }
    private static String stationBrand(String place){
        if(place.contains("菜鸟"))return "菜鸟";
        if(place.contains("兔喜"))return "兔喜";
        if(place.contains("丰巢"))return "丰巢";
        if(place.contains("妈妈驿站"))return "妈妈驿站";
        if(place.contains("近邻宝"))return "近邻宝";
        if(place.contains("速递易"))return "速递易";
        if(place.contains("小兵"))return "小兵";
        if(place.contains("熊猫快收"))return "熊猫快收";
        if(place.contains("快宝"))return "快宝";
        return "";
    }
    private static String stationSuffix(String place){
        if(place==null)return "";
        for(String s:STATION_BRANDS)if(place.contains(s))return s;
        for(String s:STATION_GENERIC)if(place.contains(s))return s;
        return "";
    }
    private static String placeCore(String norm){
        return STATION_STRIP.matcher(norm).replaceAll("").trim();
    }
    private static int commonPrefix(String a,String b){
        int i=0,n=Math.min(a.length(),b.length());
        while(i<n&&a.charAt(i)==b.charAt(i))i++;
        return i;
    }
    private static char firstDirection(String s){
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            if(c=='东'||c=='西'||c=='南'||c=='北')return c;
        }
        return 0;
    }
    private static boolean opposingGates(String a,String b){
        int p=commonPrefix(a,b);
        char da=firstDirection(a.substring(p)),db=firstDirection(b.substring(p));
        return da!=0&&db!=0&&da!=db;
    }
    // Building and unit numbers identify different stops. Adjacent locker numbers in
    // one building intentionally remain grouped.
    private static final java.util.regex.Pattern BUILDING=java.util.regex.Pattern.compile(
        "([0-9零〇一二三四五六七八九十百]+|[A-Za-z])(?:号)?(?:楼|栋|幢|座)");
    private static final java.util.regex.Pattern UNIT=java.util.regex.Pattern.compile(
        "([0-9零〇一二三四五六七八九十百]+|[A-Za-z])(?:号)?单元");
    private static boolean differentNumber(String a,String b,java.util.regex.Pattern pattern){
        java.util.regex.Matcher x=pattern.matcher(a),y=pattern.matcher(b);
        return x.find()&&y.find()&&!x.group(1).equalsIgnoreCase(y.group(1));
    }
    private static boolean locationConflict(String a,String b){
        if(a.isEmpty()||b.isEmpty()||a.equals(b))return false;
        return differentNumber(a,b,BUILDING)||differentNumber(a,b,UNIT)||opposingGates(a,b);
    }
    static boolean sameStation(String rawA,String rawB){
        String a=normalizePlace(rawA),b=normalizePlace(rawB);
        if(a.isEmpty()||"未注明取件点".equals(a))return b.isEmpty()||"未注明取件点".equals(b);
        if(b.isEmpty()||"未注明取件点".equals(b))return false;
        if(a.equals(b))return true;
        String ba=stationBrand(a),bb=stationBrand(b);
        if(!ba.isEmpty()&&!bb.isEmpty()&&!ba.equals(bb))return false;
        String ca=placeCore(a),cb=placeCore(b);
        if(ca.isEmpty()||cb.isEmpty())return false;
        if(locationConflict(ca,cb))return false;
        if(ca.equals(cb))return true;
        if(Math.min(ca.length(),cb.length())>=3&&(ca.contains(cb)||cb.contains(ca)))return true;
        if(Math.min(a.length(),b.length())>=4&&(a.startsWith(b)||b.startsWith(a)))return true;
        return commonPrefix(ca,cb)>=4;
    }
    static String groupTitle(List<Shipment> group){
        ArrayList<String> places=new ArrayList<>();
        String longest="";
        for(Shipment s:group){
            if(s.place==null||s.place.isEmpty())continue;
            if(!places.contains(s.place))places.add(s.place);
            if(s.place.length()>longest.length())longest=s.place;
        }
        if(places.isEmpty())return "未注明取件点";
        if(places.size()==1)return places.get(0);
        String longestNorm=normalizePlace(longest);
        boolean allInside=true;
        for(String p:places){
            String core=placeCore(normalizePlace(p));
            if(!core.isEmpty()&&!longestNorm.contains(core)){allInside=false;break;}
        }
        if(allInside)return longest;
        String prefix=places.get(0);
        for(int i=1;i<places.size();i++){
            prefix=prefix.substring(0,commonPrefix(prefix,places.get(i)));
        }
        String trimmed=prefix.replaceAll("[\\s\\d号#()（）【】\\[\\]·,，。;；:：-]+$","").trim();
        if(trimmed.length()<4)return longest;
        String suffix=stationSuffix(places.get(0));
        if(!suffix.isEmpty()&&!trimmed.endsWith(suffix))trimmed=trimmed+suffix;
        return trimmed;
    }
    static LinkedHashMap<String,List<Shipment>> groupReady(List<Shipment> ready){
        ArrayList<List<Shipment>> buckets=new ArrayList<>();
        ArrayList<Shipment> unnamed=new ArrayList<>();
        for(Shipment s:ready){
            if(s.place==null||s.place.isEmpty()){unnamed.add(s);continue;}
            List<Shipment> target=null;
            for(List<Shipment> b:buckets){
                if(!sameStation(b.get(0).place,s.place))continue;
                boolean conflict=false;
                for(Shipment member:b)if(locationConflict(member.place,s.place)){conflict=true;break;}
                if(!conflict){target=b;break;}
            }
            if(target!=null)target.add(s);
            else{
                ArrayList<Shipment> fresh=new ArrayList<>();
                fresh.add(s);
                buckets.add(fresh);
            }
        }
        LinkedHashMap<String,List<Shipment>> result=new LinkedHashMap<>();
        for(List<Shipment> b:buckets){
            String title=groupTitle(b);
            List<Shipment> existing=result.get(title);
            if(existing!=null)existing.addAll(b);
            else result.put(title,b);
        }
        if(!unnamed.isEmpty())result.put("未注明取件点",unnamed);
        return result;
    }
    private String key(){return status+"|"+code+"|"+waybill+"|"+waybillTail+"|"+place+"|"+label+"|"+stage+"|"+carrier+"|"+description+"|"+fromWeb;}
    static List<Shipment> examples(){
        ArrayList<Shipment> all=new ArrayList<>();
        for(String[] row:new String[][]{
            {"3-2-08","南门菜鸟驿站（1号架）","白瓷花盆","中通快递","菜鸟"},
            {"7-1-16","南门菜鸟驿站（2号架）","植物标签","圆通速递","淘宝"},
            {"629048","东门丰巢柜","亚麻书衣","顺丰速运","菜鸟"},
            {"","","手冲滤纸","京东物流","京东"},
            {"","","园艺剪刀","申通快递","拼多多"}}){
            Shipment s=new Shipment();
            s.code=row[0];s.place=row[1];s.label=row[2];s.carrier=row[3];s.source=row[4];
            s.status=s.code.isEmpty()?MOVING:READY;
            s.stage=s.status==READY?"待取件":s.source.equals("京东")?"派送中":"运输中";
            if(s.status==MOVING){
                s.events.add(Trace.point(s.source.equals("京东")?"今天 15:20":"今天 16:08",
                    s.source.equals("京东")?"快递员正在派送，请留意来电":"快件已离开杭州转运中心，发往上海"));
                s.events.add(Trace.point("今天 12:04",s.source.equals("京东")?"快件已到达上海配送站":"快件已到达杭州转运中心"));
                s.events.add(Trace.point("昨天 18:20","快件已揽收"));
            }
            all.add(s);
        }
        return all;
    }
}
