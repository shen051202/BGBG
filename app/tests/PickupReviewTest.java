package mo.bgbg;

import java.util.*;

/** Regression checks for parcel identity, pickup readiness and partial tracking updates. */
public final class PickupReviewTest {
    static int total, failures;
    static final String BILL="73456789011234";
    static void check(boolean ok,String title) {
        ++total;
        if(!ok) failures++;
        if(!ok)System.err.println("FAIL "+title);
    }
    static Shipment transit(){
        return Cainiao.read(BILL,"中通快递","示例文具","运输中");
    }
    static Shipment code(String tail){
        return Parser.parse("【中通快递】运单尾号"+tail+"的快递已放入南门菜鸟驿站，取件码667788","短信",true).get(0);
    }
    static List<Shipment> merge(Shipment a, Shipment b){
        List<Shipment> all=new ArrayList<>();
        Shipment.merge(all,a);
        Shipment.merge(all,b);
        return all;
    }
    static Shipment update(String desc){
        Shipment s=transit();
        Trace.attach(s,BILL,Collections.singletonList(Trace.point("12-21 15:00",desc)),s.updated+1000);
        return s;
    }
    public static void main(String[] args){
        List<Shipment> good=merge(transit(),code("1234"));
        check(good.size()==1&&good.get(0).code.equals("667788")&&good.get(0).status==Shipment.READY,"valid matching tail");
        for(boolean first:new boolean[]{true,false}){
            Shipment a=transit(),b=code("5678");
            List<Shipment> all=first?merge(a,b):merge(b,a);
            check(all.size()==2&&a.status==Shipment.MOVING&&a.code.isEmpty()&&b.code.equals("667788"),
                "mismatched tail, "+(first?"list first":"SMS first"));
        }
        check(!Shipment.isComplementary(transit(),code("5678")),"do not recommend merging conflicting tails");
        Shipment old=Cainiao.readReceived(BILL,"中通快递","上一件","已签收");
        old.updated-=Shipment.DAY;
        List<Shipment> collision=merge(old,code("1234"));
        check(collision.size()==2&&old.status==Shipment.DONE&&collision.stream().anyMatch(s->s.status==Shipment.READY&&s.code.equals("667788")),
            "new code survives possible tail collision with archived parcel");
        check(update("快件已放入东门快递柜，取件码：889900").status==Shipment.READY,"actual locker deposit");
        check(update("快件派送中，请耐心等待取件通知").status==Shipment.MOVING,"waiting for pickup notice");
        check(Cainiao.read(BILL,"中通快递","示例文具","快件派送中，如需放入快递柜请联系快递员").status==Shipment.MOVING,
            "hypothetical locker delivery");
        Shipment one=code("1111"),two=code("2222");
        one.place="青禾花园1号楼丰巢柜";two.place="青禾花园2号楼丰巢柜";
        check(Shipment.groupReady(Arrays.asList(one,two)).size()==2,"different buildings stay separate");
        Shipment p=transit();
        String collected=Trace.point("12-21 13:00","快件已揽收");
        String arrived=Trace.point("12-21 15:00","快件已到达杭州转运中心");
        String left=Trace.point("12-21 16:00","快件已离开杭州转运中心");
        Trace.attach(p,BILL,Arrays.asList(arrived,collected),p.updated+1000);
        Trace.attach(p,BILL,Collections.singletonList(left),p.updated+1000);
        check(p.events.containsAll(Arrays.asList(left,arrived,collected))&&p.events.get(0).equals(left),
            "partial update without year retains earlier stops");
        check(!Shipment.canCombine(transit(),code("5678")),"manual merge refuses mismatched tail");
        Shipment noId=Parser.parse("【中通快递】快件已放入南门菜鸟驿站，取件码667788","短信",true).get(0);
        check(merge(transit(),noId).size()==2,"same carrier and day alone are insufficient");
        check(merge(code("1111"),code("2222")).size()==2,"a recycled pickup code cannot override different tails");
        Shipment sameCode=code("1234");
        sameCode.finish();
        Shipment replay=code("1234");
        replay.updated=sameCode.updated-1000;
        check(merge(sameCode,replay).size()==1&&sameCode.status==Shipment.DONE,"replayed old SMS stays archived");
        Shipment courier=transit();
        courier.finish();
        check(merge(courier,transit()).size()==1&&courier.status==Shipment.DONE,"exact full bill stays archived");
        Shipment delayed=Parser.parse("【中通快递】运单号"+BILL+"派送中，请耐心等待取件通知","短信",true).get(0);
        check(delayed.status==Shipment.MOVING&&delayed.stage.equals("派送中"),"delivery notice via SMS");
        check(update("请等待取件码短信，快递员正在派送").status==Shipment.MOVING,"wait for SMS");
        check(update("快件已放入南门菜鸟驿站，请等待取件码短信").status==Shipment.READY,"confirmed deposit remains ready");
        check(update("快件已入柜等待您取件").status==Shipment.READY,"confirmed deposit without punctuation");
        check(update("正在派送，将由菜鸟驿站代收").status==Shipment.MOVING,"future station receipt");
        check(update("请等待取件通知").status==Shipment.MOVING,"waiting is not a pickup invitation");
        check(update("请您尽快到东门菜鸟驿站取件").status==Shipment.READY,"explicit pickup invitation");
        check(update("快件由东门菜鸟驿站代签收").status==Shipment.READY,"station receives parcel");
        check(!Shipment.sameStation("青禾花园3栋1单元丰巢柜","青禾花园3栋2单元丰巢柜"),"different units");
        Shipment shortPlace=code("0000");
        shortPlace.place="青禾花园丰巢柜";
        check(Shipment.groupReady(Arrays.asList(shortPlace,one,two)).size()==2,"short name cannot bridge different buildings");
        Shipment yearEnd=transit();
        String december=Trace.point("12-31 23:58","已揽收"),january=Trace.point("01-01 00:03","已发往下一站");
        Trace.attach(yearEnd,BILL,Collections.singletonList(december),10);
        Trace.attach(yearEnd,BILL,Collections.singletonList(january),20);
        check(yearEnd.events.equals(Arrays.asList(january,december)),"cross-year short dates");
        check(!Trace.attach(yearEnd,BILL,Collections.singletonList(Trace.point("12-31 11:20","旧消息")),30)
            &&yearEnd.checked==20,"stale short date does not replace latest");
        yearEnd.traceFailed=true;
        check(Trace.attach(yearEnd,BILL,Collections.singletonList(january),40)
            &&!yearEnd.traceFailed&&yearEnd.events.size()==2,"unchanged success clears retry flag");
        Shipment mixed=transit();
        String full=Trace.point("2026-12-21 15:00","已揽收");
        Trace.attach(mixed,BILL,Collections.singletonList(full),10);
        Trace.attach(mixed,BILL,Collections.singletonList(left),20);
        check(mixed.events.equals(Arrays.asList(left,full)),"missing year does not discard full date");
        Shipment bounded=transit();
        for(int i=0;i<Trace.LIMIT+4;i++){
            String point=Trace.point(String.format(Locale.ROOT,"12-21 16:%02d",i),"在途 "+i);
            Trace.attach(bounded,BILL,Collections.singletonList(point),i+1);
        }
        check(bounded.events.size()==Trace.LIMIT&&bounded.events.get(0).endsWith("在途 43"),"bounded incremental history");
        System.out.println("Pickup checks "+total+", passed "+(total-failures)+", failed "+failures);
        if(failures!=0) throw new AssertionError(failures+" scenarios need review");
    }
}
