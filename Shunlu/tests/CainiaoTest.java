package mo.shunlu;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class CainiaoTest {
    static int count;
    static void ok(boolean result,String why){if(!result)throw new AssertionError(why);count++;}
    public static void main(String[] args){
        ok(Cainiao.list(Cainiao.URL),"home");
        ok(Cainiao.list(Cainiao.URL+"?from=taobao#list"),"fragment");
        ok(Cainiao.identity(Cainiao.IDENTITY),"identity url");
        ok(Cainiao.navigation(Cainiao.IDENTITY),"identity allowed");
        ok(Cainiao.navigation("https://page.cainiao.com/cn/docs#/content/TBGuoGuoMiniApp_identity_code"),"identity agreement docs");
        ok(!Cainiao.identity(Cainiao.URL),"list is not identity");
        ok(!Cainiao.identity("https://example.com/cn-app-web/identity-code/index.html"),"foreign identity rejected");
        ok(Cainiao.navigation("https://login.m.taobao.com/login.htm"),"login");
        ok(!Cainiao.list("https://login.m.taobao.com/login.htm"),"never parse login");
        for(String other:new String[]{null,"http://page.cainiao.com/guoguo/app-myexpress-taobao/",
              "https://page.cainiao.com/guoguo/other/","https://example.com/","file:///sdcard/test",
              "https://page.cainiao.com.example.org/guoguo/app-myexpress-taobao/",
              "https://example.org@page.cainiao.com/guoguo/app-myexpress-taobao/",
              "https://page.cainiao.com:8888/guoguo/app-myexpress-taobao/","intent:abcd","about:blank"}){
            ok(!Cainiao.navigation(other),"outside");
        }
        String bill="sf123456789012";
        Shipment s=Cainiao.read(bill,"顺丰速运","陶瓷碗","运输中");
        ok(s.status==1&&s.waybill.equals("SF123456789012")&&s.label.equals("陶瓷碗"),"ordinary");
        ok(Cainiao.read(bill,"","","正在派送").stage.equals("派送中"),"delivery");
        ok(Cainiao.read("13800138000","","","")==null,"phone");
        ok(Cainiao.read("SF****0203","","","")==null,"hidden");
        ok(Cainiao.read("{{item.mailNo}}","","","")==null,"template");
        ok(Cainiao.read(bill,"","","本人签收")==null,"closed");
        Shipment pickup=Cainiao.read(bill,"","","已由东门菜鸟驿站代签收，取件码：1-22-8");
        ok(pickup.status==0&&pickup.code.equals("1-22-8")&&pickup.place.equals("东门菜鸟驿站"),"pickup");
        List<Shipment> saved=new ArrayList<>();
        ok(Shipment.merge(saved,s),"first");
        ok(!Shipment.merge(saved,s),"repeat");
        s.label="我的备注";s.custom=true;
        ok(Shipment.merge(saved,pickup)&&s.status==0&&saved.size()==1,"status");
        ok(s.label.equals("我的备注"),"keep local");
        s.finish();ok(!Shipment.merge(saved,pickup)&&s.status==2,"no resurrection");
        ok(Cainiao.read(bill,"","","待揽收").stage.equals("待揽收"),"not sent");
        Shipment rec=Cainiao.readReceived(bill,"顺丰速运","书","本人签收");
        ok(rec!=null&&rec.status==Shipment.DONE&&rec.fromWeb&&rec.waybill.equals("SF123456789012")&&rec.label.equals("书"),"readReceived");
        List<Shipment> hist=new ArrayList<>();
        ok(Shipment.merge(hist,rec)&&hist.size()==1&&hist.get(0).status==Shipment.DONE,"add received as done");
        List<Shipment> activeList=new ArrayList<>();
        Shipment activeReady=Cainiao.read("YT123456789012","圆通速递","","待取件");
        Shipment.merge(activeList,activeReady);
        Shipment recSame=Cainiao.readReceived("YT123456789012","圆通速递","历史商品名","本人签收");
        ok(Shipment.merge(activeList,recSame)&&activeReady.status==Shipment.READY&&activeReady.label.equals("历史商品名"),"received does not demote active parcel");
        List<Shipment> doneSmsList=new ArrayList<>();
        Shipment oldSms=Parser.parse("【丰巢】尾号9012包裹已入柜，取件码667788","短信",true).get(0);
        long now=System.currentTimeMillis();
        Shipment.classifyHistorical(oldSms,now-5*Shipment.DAY,now,true);
        ok(oldSms.status==Shipment.DONE,"5-day old sms archived");
        Shipment.merge(doneSmsList,oldSms);
        Shipment recMatch=Cainiao.readReceived("YT123456789012","圆通速递","咖啡豆","本人签收");
        recMatch.updated=now-4*Shipment.DAY;
        ok(Shipment.merge(doneSmsList,recMatch)&&doneSmsList.size()==1&&oldSms.status==Shipment.DONE&&oldSms.waybill.equals("YT123456789012")&&oldSms.label.equals("咖啡豆"),"received enriches done sms via tail");
        Shipment oldKeep=Parser.parse("【丰巢】取件码112233","短信",true).get(0);
        Shipment.classifyHistorical(oldKeep,now-5*Shipment.DAY,now,false);
        ok(oldKeep.status==Shipment.READY,"archiveOld=false keeps ready");
        Shipment recent=Parser.parse("【丰巢】取件码445566","短信",true).get(0);
        Shipment.classifyHistorical(recent,now-Shipment.DAY,now,true);
        ok(recent.status==Shipment.READY,"1-day old sms stays ready");
        long tMin=Cainiao.parseSignedTime("2026-12-20 14:32");
        ok(tMin>1_500_000_000_000L,"parseSignedTime yyyy-MM-dd HH:mm");
        long tSec=Cainiao.parseSignedTime("2026-12-20 14:32:05");
        ok(tSec>1_500_000_000_000L,"parseSignedTime yyyy-MM-dd HH:mm:ss");
        ok(Cainiao.parseSignedTime("")==0L,"parseSignedTime empty");
        ok(Cainiao.parseSignedTime("not-a-date")==0L,"parseSignedTime invalid");
        Shipment recTimed=Cainiao.readReceived("SF123456789012","","书","签收时间 2026-12-20 14:32","2026-12-20 14:32");
        ok(recTimed!=null&&recTimed.carrier.equals("顺丰速运")&&recTimed.updated==tMin,"readReceived infers carrier and parses signedTime");
        String twentyDaysAgo=LocalDateTime.now().minusDays(20).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm",Locale.ROOT));
        long ts20=Cainiao.parseSignedTime(twentyDaysAgo);
        ok(ts20>1_500_000_000_000L,"twentyDaysAgo parsed");
        List<Shipment> oldList=new ArrayList<>();
        Shipment sms20=Parser.parse("【丰巢】尾号9012包裹已入柜，取件码556677","短信",true).get(0);
        Shipment.classifyHistorical(sms20,ts20-Shipment.DAY,now,true);
        ok(sms20.status==Shipment.DONE,"20-day old sms archived");
        Shipment.merge(oldList,sms20);
        Shipment rec20=Cainiao.readReceived("YT123456789012","","茶杯","签收时间 "+twentyDaysAgo,twentyDaysAgo);
        ok(Shipment.merge(oldList,rec20)&&oldList.size()==1&&sms20.status==Shipment.DONE&&sms20.waybill.equals("YT123456789012")&&sms20.label.equals("茶杯"),"20-day old sms merges with signedTime received");
        System.out.println(count+" Cainiao checks passed");
    }
}
