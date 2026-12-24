package mo.shunlu;

import java.net.URI;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

final class Cainiao {
    static final String URL="https://page.cainiao.com/guoguo/app-myexpress-taobao/";
    static final String DETAIL=URL+"express-detail.html";
    static final String IDENTITY="https://page.cainiao.com/cn-app-web/identity-code/index.html#/?source=&bizEntry=TAOBAO_GUOGUO";
    private static final String PATH="/guoguo/app-myexpress-taobao";
    private static final String IDENTITY_PATH="/cn-app-web/identity-code/index.html";
    private static final DateTimeFormatter SIGNED_MIN=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm",Locale.ROOT);
    private static final DateTimeFormatter SIGNED_SEC=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss",Locale.ROOT);
    static URI https(String value) {
        if(value==null)return null;
        try{
            URI u=URI.create(value);
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getRawUserInfo()!=null||
                (u.getPort()!=-1&&u.getPort()!=443))return null;
            return u;
        }catch(IllegalArgumentException e){return null;}
    }
    static boolean list(String url) {
        URI u=https(url);
        return u!=null&&"page.cainiao.com".equalsIgnoreCase(u.getHost())&&
            (PATH.equals(u.getRawPath())||(PATH+"/").equals(u.getRawPath()));
    }
    static boolean detail(String url){
        URI u=https(url);
        return u!=null&&"page.cainiao.com".equalsIgnoreCase(u.getHost())&&
            (PATH+"/express-detail.html").equals(u.getRawPath());
    }
    static boolean identity(String url){
        URI u=https(url);
        return u!=null&&"page.cainiao.com".equalsIgnoreCase(u.getHost())&&
            (IDENTITY_PATH.equals(u.getRawPath())||"/cn-app-web/identity-code/".equals(u.getRawPath()));
    }
    static String detailUrl(String bill){
        if(!Parser.validBill(bill))throw new IllegalArgumentException("Bad waybill");
        return DETAIL+"?mailNo="+bill;
    }
    static String detailBill(String url){
        if(!detail(url))return "";
        String query=https(url).getRawQuery();
        if(query==null)return "";
        String found="";
        for(String field:query.split("&")){
            if(field.startsWith("mailNo=")||field.startsWith("mail_no=")){
                String val=field.substring(field.indexOf('=')+1);
                if(!Parser.validBill(val)||!found.isEmpty())return "";
                found=val.toUpperCase(Locale.ROOT);
            }
        }
        return found;
    }
    static boolean detailMatches(String url,String bill){
        return !bill.isEmpty()&&bill.equalsIgnoreCase(detailBill(url));
    }
    static boolean navigation(String url) {
        if(list(url)||detail(url)||identity(url))return true;
        URI u=https(url);
        if(u==null)return false;
        String host=u.getHost().toLowerCase(Locale.ROOT);
        String path=u.getRawPath()==null?"":u.getRawPath();
        return (host.equals("page.cainiao.com")&&path.startsWith("/cn/docs"))||
            host.equals("login.m.taobao.com")||host.equals("login.taobao.com")||
            host.equals("passport.taobao.com")||host.equals("sec.taobao.com")||
            host.equals("h5.m.taobao.com")&&(path.startsWith("/login")||path.startsWith("/mlapp/login"));
    }
    static String field(String v,int max) {
        if(v==null)return "";
        String t=v.replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").trim();
        if(t.equalsIgnoreCase("null")||t.equalsIgnoreCase("undefined")||t.contains("{{"))return "";
        if(t.codePointCount(0,t.length())>max)t=t.substring(0,t.offsetByCodePoints(0,max));
        return t;
    }
    static Shipment read(String bill,String carrier,String label,String status){
        String num=field(bill,36).toUpperCase(Locale.ROOT);
        if(!Parser.validBill(num))return null;
        String state=field(status,96);
        if(state.matches(".*(?:已退回|本人签收|已领取|已取件|已取出|取件成功|已撤销|订单关闭).*"))return null;
        boolean ready=state.matches(".*(?:待取件|待提货|待领取|待取货|待自提|凭码|请取件|请取货|已入柜|已入库|已存入|代签收|已代收|驿站代收|已到站|取件码|快递柜|自提柜|驿站签收).*");
        if(!ready&&state.contains("已签收"))return null;
        Shipment s=new Shipment();
        s.fromWeb=true;s.description=Trace.summary(state);
        s.source="菜鸟";s.waybill=num;s.label=field(label,40);s.carrier=field(carrier,24);
        if(s.carrier.isEmpty())s.carrier=Parser.carrier("",num);
        if(ready) {
            s.status=Shipment.READY;
            s.stage="待取件";
            for(Shipment part:Parser.parse(state,"菜鸟",true)){
                if(!part.code.isEmpty()){s.code=part.code;break;}
            }
            s.place=Parser.place(state);
        }else{
            s.status=Shipment.MOVING;
            s.stage=state.matches(".*(?:派送|配送中|派件中|正在配送).*")?"派送中":
                state.matches(".*(?:待揽收|等待揽收|尚未揽收).*")?"待揽收":"运输中";
        }
        return s;
    }
    static long parseSignedTime(String raw){
        String s=field(raw,24).replace('/','-').replaceAll("\\s+"," ");
        if(s.isEmpty())return 0L;
        LocalDateTime dt=null;
        try{dt=LocalDateTime.parse(s,SIGNED_MIN);}catch(DateTimeParseException ignored){}
        if(dt==null){
            try{dt=LocalDateTime.parse(s,SIGNED_SEC);}catch(DateTimeParseException ignored){}
        }
        if(dt==null)return 0L;
        long ts=dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        if(ts<=1_500_000_000_000L||ts>System.currentTimeMillis()+Shipment.DAY)return 0L;
        return ts;
    }
    static Shipment readReceived(String bill,String carrier,String label,String status){
        return readReceived(bill,carrier,label,status,"");
    }
    static Shipment readReceived(String bill,String carrier,String label,String status,String signedTime){
        String num=field(bill,36).toUpperCase(Locale.ROOT);
        if(!Parser.validBill(num))return null;
        Shipment s=new Shipment();
        s.fromWeb=true;s.source="菜鸟";s.waybill=num;s.label=field(label,40);s.carrier=field(carrier,24);
        if(s.carrier.isEmpty())s.carrier=Parser.carrier("",num);
        s.status=Shipment.DONE;s.previous=Shipment.READY;s.stage="已签收";
        s.description=Trace.summary(field(status,96));
        long ts=parseSignedTime(signedTime);
        if(ts>0)s.updated=ts;
        return s;
    }
}
