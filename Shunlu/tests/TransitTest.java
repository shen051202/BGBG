package mo.shunlu;

import java.util.*;

public final class TransitTest {
    static int count;
    static void ok(boolean b,String reason){if(!b)throw new AssertionError(reason);count++;}
    public static void main(String[] args){
        String a="YT123456789012",b="YT123456789013";
        String url=Cainiao.detailUrl(a);
        ok(Cainiao.detailMatches(url,a),"correct detail");
        ok(Cainiao.detailMatches(url+"&cpCode=YTO",a),"carrier");
        ok(!Cainiao.detailMatches(url+"&mailNo="+b,a),"duplicate parameters");
        ok(!Cainiao.detailMatches(url,b),"different shipment");
        ok(!Cainiao.detailMatches(Cainiao.URL,a),"list cannot be detail");
        ok(!Cainiao.detail(url.replace("page.cainiao.com","page.cainiao.com.example.com")),"wrong host");
        ok(!Cainiao.detail(url.replace("https","http")),"plain HTTP");
        ok(!Cainiao.detailMatches(Cainiao.DETAIL+"?mailNo=13800138000","13800138000"),"no phone");
        boolean rejected=false;
        try{Cainiao.detailUrl(a+"#");}catch(IllegalArgumentException expected){rejected=true;}
        ok(rejected,"invalid id");
        Shipment item=Cainiao.read(a,"圆通速递","书签","快件已离开杭州转运中心，发往上海");
        ok(item.description.contains("杭州")&&item.fromWeb,"keep station");
        List<Shipment> saved=new ArrayList<>();
        Shipment legacy=new Shipment();legacy.waybill=a;legacy.label="白瓷碗";legacy.custom=true;
        saved.add(legacy);ok(Shipment.merge(saved,item)&&legacy.fromWeb&&saved.size()==1,"upgrade existing");
        ok(legacy.label.equals("白瓷碗")&&legacy.description.equals(item.description),"local name");
        String first=Trace.point("2026-12-23 16:02","快件已揽收");
        String next=Trace.point("2026-12-23 20:04","已离开杭州");
        String last=Trace.point("2026-12-24 08:20:10","快件已到达上海转运中心");
        String extra=Trace.point("2026年12月24日 12:20","快递员正在派送，联系电话 13800138000");
        ok(Trace.when(next).equals("2026-12-23 20:04"),"time");
        ok(!extra.contains("13800138000")&&extra.contains("电话已隐藏"),"phone");
        ok(Trace.attach(legacy,a,Arrays.asList(first,last,next,first),1000),"first sync");
        ok(legacy.events.size()==3&&legacy.events.get(0).equals(last),"newest on top and dedup");
        ok(!Trace.attach(legacy,a,Arrays.asList(first,next),2000),"ignore stale");
        ok(!Trace.attach(legacy,b,Arrays.asList(extra),3000),"cross shipment");
        ok(!Trace.attach(legacy,a,Collections.emptyList(),4000),"ignore empty");
        ok(legacy.events.get(0).equals(last)&&legacy.checked==1000,"failed query keeps cache and timestamp");
        ok(Trace.attach(legacy,a,Arrays.asList(extra),5000)&&legacy.stage.equals("派送中"),"delivery");
        ok(legacy.events.size()==4&&legacy.events.get(0).equals(extra),"merge partial history");
        ok(!Shipment.merge(saved,Cainiao.read(a,"圆通速递","书签","运输中"))&&legacy.events.size()==4,"coarse list data");
        String locker=Trace.point("2026-12-24 17:30","已放入东门丰巢柜，取件码：3-0-58");
        ok(Trace.attach(legacy,a,Arrays.asList(locker),6000)&&legacy.status==0&&legacy.code.equals("3-0-58"),"locker");
        legacy.finish();ok(!Trace.attach(legacy,a,Arrays.asList(extra),7000)&&legacy.status==2,"completed");
        legacy.resetTracking();ok(legacy.checked==0&&!legacy.fromWeb&&legacy.events.isEmpty(),"bill edit clears cache");
        ok(Trace.summary("运输中").isEmpty(),"no repeated stage");
        ok(Trace.normalized(Arrays.asList(Trace.point("今天 13:12","到达A"),Trace.point("昨天 13:13","离开B"))).get(0).contains("A"),"unknown date format keeps order");
        Shipment partial=Cainiao.read(b,"圆通速递","书","运输中");
        String morning=Trace.point("12-24 08:10","出发"),evening=Trace.point("12-24 18:05","到站");
        ok(Trace.attach(partial,b,Arrays.asList(evening,morning),7000),"source order without year");
        ok(!Trace.attach(partial,b,Collections.singletonList(morning),8000)&&partial.checked==7000,"no year, ignore known stale head");
        ok(Trace.attach(partial,b,Collections.singletonList(evening),9000)&&partial.events.size()==2&&partial.checked==9000,"keep existing detail on partial response");
        ok(Trace.when(Trace.point("昨天 12:44","派件中")).equals("昨天 12:44"),"relative date");
        Pull p=new Pull(8,60);
        p.start(50,10,true);ok(p.move(51,84,true)==1&&p.finish(),"pull and release");
        ok(!p.finish(),"fire once");
        p.start(0,0,false);p.move(0,120,true);ok(!p.finish(),"not at top");
        p.start(0,0,true);p.move(4,50,true);ok(!p.finish(),"too short");
        p.start(0,0,true);p.move(0,120,true);p.move(0,15,true);ok(!p.finish(),"slide back");
        p.start(0,0,true);p.move(0,100,true);p.reset();ok(!p.finish(),"cancel");
        p.start(0,0,true);p.move(40,15,true);p.move(40,160,true);ok(!p.finish(),"horizontal");
        p.start(0,90,true);p.move(0,20,true);p.move(0,170,true);ok(!p.finish(),"upward first");
        p.start(0,0,true);p.move(0,100,false);ok(!p.finish(),"scroll won");
        Shipment wait=new Shipment();wait.stage="待揽收";wait.updated=5000;
        Shipment transNoEvt=new Shipment();transNoEvt.stage="运输中";transNoEvt.updated=3000;
        Shipment transWithEvt=new Shipment();transWithEvt.stage="运输中";transWithEvt.updated=3000;transWithEvt.events.add(first);
        Shipment transNew=new Shipment();transNew.stage="运输中";transNew.updated=4000;
        Shipment deliver=new Shipment();deliver.stage="派送中";deliver.updated=1000;
        ok(Shipment.transitRank(deliver)==0,"delivery rank 0");
        ok(Shipment.transitRank(transNew)==1,"transit rank 1");
        ok(Shipment.transitRank(wait)==2,"awaiting pickup rank 2");
        List<Shipment> movingList=new ArrayList<>(Arrays.asList(wait,transNoEvt,transNew,deliver,transWithEvt));
        Shipment.sortMoving(movingList);
        ok(movingList.get(0)==deliver,"delivery sorts first");
        ok(movingList.get(1)==transNew,"newer transit sorts next");
        ok(movingList.get(2)==transWithEvt,"same-time transit with events sorts before empty");
        ok(movingList.get(3)==transNoEvt,"same-time transit without events");
        ok(movingList.get(4)==wait,"awaiting pickup sorts last");
        System.out.println(count+" transit and pull checks passed");
    }
}
