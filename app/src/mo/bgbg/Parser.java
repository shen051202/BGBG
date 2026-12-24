package mo.bgbg;

import java.util.*;
import java.util.regex.*;
import java.text.Normalizer;

// Pickup code rules adapted from Halo0sama/ExpressAssistant, GoodsPresentation.kt (MIT).
final class Parser {
    static final String[][] BRANDS={{"顺丰","顺丰速运"},{"中通","中通快递"},{"圆通","圆通速递"},
        {"申通","申通快递"},{"韵达","韵达快递"},{"京东","京东物流"},{"极兔","极兔速递"},
        {"邮政","中国邮政"},{"EMS","中国邮政"},{"德邦","德邦快递"},{"菜鸟速递","菜鸟速递"},
        {"京东快递","京东快递"},{"跨越","跨越速运"},{"百世","百世快递"}};
    static final String TOKEN="[A-Za-z0-9]+(?:-[A-Za-z0-9]+){0,4}";
    private static final Pattern PICK=Pattern.compile(
        "(?:取件码|取货码|提货码|取包码|自提码|驿站码|取件验证码|取件号|提取码|开柜码)(?:\\s*[是为])?[\\s:【\\[(]+("+TOKEN+")(?![a-zA-Z0-9-])"
        +"|(?:取件码|取货码|自提码|取件号|开柜码)(?:是|为)?("+TOKEN+")(?![a-zA-Z0-9-])"
        +"|凭[\\s:【\\[(]*("+TOKEN+")[】\\])\\s]*(?:(?:前往|到|至|去|在)[^。!，,\\n]{1,36})?(?:取件|取货|提货|取快递|领取|取出)"
        +"|[【\\[]("+TOKEN+")[】\\]]\\s*(?:取件|取货|至|到)");
    private static final Pattern BILL=Pattern.compile(
        "(?:运单(?:号|编号)?|快递单号|物流单号|包裹单号|(?<!订)(?<!账)单号|中通(?:快递)?|圆通(?:速递)?|申通(?:快递)?|顺丰(?:速运)?|韵达(?:快递)?|京东(?:物流|快递)|极兔(?:速递)?|邮政|EMS)"
        +"[\\s:为#【(\\[]*([A-Za-z0-9]{8,30})(?![A-Za-z0-9_*])|(?<![a-zA-Z0-9])((?:SF|JDVA|JD|JT|YT|ZTO|JDX|JDL)[0-9]{8,22})(?![A-Za-z0-9_*])",Pattern.CASE_INSENSITIVE);
    private static final Pattern TAIL=Pattern.compile(
        "(?<!手机)(?<!电话)(?<!号码)(?:(?:运单|快递单|物流单|包裹|单号)?(?:尾号|后四位|后4位|末四位|末4位)(?:\\s*[是为:])?\\s*|\\*{2,})(\\d{4})(?!\\d)");
    private static final String STATION="(?:菜鸟驿站|菜鸟裹裹站|驿站|快递超市|快递服务站|快递站|快递点|丰巢(?:智能快递柜|快递柜|智能柜|柜)?|智能快递柜|快递柜|自提柜|自提点|代收点|兔喜生活|妈妈驿站|门卫室|便利店)";
    private static final Pattern SPOT=Pattern.compile("(?:取件(?:地点|地址|点)|存放(?:地点|地址)|代收点|地址)\\s*[:为]\\s*([^,。;!\\n【】]{2,36})");
    private static final Pattern AT=Pattern.compile("(?:已放入|已放至|已送至|已到达|已到|已入库|已存入|存放在|已存放至|已投递至|已投放至|代收点|前往|放在|存入|送达|至|到|在|由)[\\s:【\\[(]*([^,。;:!\\n【】\\[\\]]{0,25}?"+STATION+")(?:[】\\]\\s,。!;:)]|取|代|已|领|$)");
    private static final Pattern ANY_STATION=Pattern.compile(STATION);
    private static final Pattern OTP=Pattern.compile("验证码|校验码|动态码|动态口令|登录|密码|付款码|支付码|安全码|激活码|勿泄露|退款|优惠券|满减|立减|直播间|红包|领券|寄件码|取餐码|核销码");
    private static final Pattern DEPOSITED=Pattern.compile(
        "已入柜|已入库|已到站|已放入|已存入|已代收|已代签收"
        +"|(?:已放至|已送至|已投递至|已到达|已存放至|已送达|已到|已放在|已投放至).{0,36}"+STATION);
    private static final Pattern READY=Pattern.compile(
        "待取件(?!码|通知)|待提货|待取货|待领取|待自提|代签收|"+STATION+".{0,8}(?:代收|签收)"
        +"|(?:请|可)您?(?:尽快|及时)?(?:前往.{1,25}|到.{1,25}|凭码|自行|直接|来|去)?(?:取件|取货|领取)(?!码|通知)");
    private static final Pattern NOT_YET=Pattern.compile(
        "等待|等候|待收到|尚未|暂未|还未|未入柜|未入库|未到站|未签收|请勿|稍后|即将|预计|计划|若需|如需|如果|是否|希望放入|将放入|将由|放入失败|入柜失败");
    private static final Pattern FINISHED=Pattern.compile("本人签收|已取出|已取件|已领取|已完成取件|取件成功|已出库.*本人|包裹已退回");
    private static final Pattern DELIVERY=Pattern.compile("正在派送|派送中|为您派件|正在配送|配送中|派件中|派送员正在");
    private static final Pattern SHIPPING=Pattern.compile("已发货|运输中|在途|已揽收|转运中心|发往|物流更新|快递已到达|物流信息|已寄出|正在运输");
    static String clean(String text){
        return Normalizer.normalize(text,Normalizer.Form.NFKC).replaceAll("[—–－﹣‐‑]","-")
            .replaceAll("[\\u200B-\\u200F\\uFEFF]","").trim();
    }
    static boolean validCode(String t) {
        return t.length()>=2&&t.length()<=16&&t.matches(TOKEN)&&t.matches(".*\\d.*")
                && !t.replace("-","").matches("\\d{10,}")&&!t.matches("\\d{4}-\\d\\d?-\\d\\d?")
                && !t.matches("(?i)[a-z]{1,4}\\d{10,}");
    }
    static boolean validBill(String t) {
        return t.matches("(?i)[a-z0-9]{8,30}")&&t.matches(".*\\d{5,}.*")&&!t.matches("1[3-9]\\d{9}");
    }
    static String firstGroup(Matcher m) {
        for(int i=1;i<=m.groupCount();i++)if(m.group(i)!=null)return m.group(i);
        return "";
    }
    static String place(String t) {
        Matcher m=SPOT.matcher(t);
        if(m.find())return m.group(1).split("(?:请|凭|取件码|联系电话|电话|手机|\\d{7})",2)[0].trim();
        m=AT.matcher(t);
        if(m.find())return m.group(1).trim();
        m=ANY_STATION.matcher(t);
        return m.find()?m.group():"";
    }
    static String tail(String t){
        Matcher m=TAIL.matcher(t);
        return m.find()?m.group(1):"";
    }
    // Shared by web cards, timeline events and message parsing. A possible future
    // drop-off or a request to wait for a notification is not evidence of arrival.
    static boolean pickupReady(String text){
        for(String clause:text.split("[,，。;；!！\\n]")){
            Matcher deposit=DEPOSITED.matcher(clause);
            if(deposit.find()&&!NOT_YET.matcher(clause.substring(0,deposit.start())).find())return true;
            if(!NOT_YET.matcher(clause).find()&&READY.matcher(clause).find())return true;
        }
        return false;
    }
    private static Set<String> pickupCodes(String text){
        Set<String> codes=new LinkedHashSet<>();
        Matcher p=PICK.matcher(text);
        while(p.find()&&codes.size()<12){
            String code=firstGroup(p);
            if(validCode(code))codes.add(code);
        }
        return codes;
    }
    static String singlePickupCode(String text){
        String t=clean(text);
        if(OTP.matcher(t.replace("取件验证码","")).find()||FINISHED.matcher(t).find())return "";
        Set<String> codes=pickupCodes(t);
        return codes.size()==1?codes.iterator().next():"";
    }
    static String carrier(String t,String no) {
        for(String[] b:BRANDS) if(!b[0].equals("京东")&&t.contains(b[0]))return b[1];
        if(no.startsWith("SF"))return "顺丰速运";
        if(no.startsWith("JD")||t.contains("京东物流"))return "京东物流";
        if(no.startsWith("YT"))return "圆通速递";
        if(no.startsWith("JT"))return "极兔速递";
        return "";
    }
    // Discard the original message. Only the parsed, bounded fields leave this function.
    static List<Shipment> parse(String text,String from,boolean automatic) {
        List<Shipment> out=new ArrayList<>();
        if(text==null||text.length()>12000)return out;
        String t=clean(text);
        if(t.isEmpty())return out;
        String[] lines=t.split("\\r?\\n+");
        if(lines.length>1) {
            int coded=0,billed=0;
            for(String line:lines){
                if(PICK.matcher(line).find()||(!automatic&&validCode(line.trim())))coded++;
                if(BILL.matcher(line).find()||(!automatic&&validBill(line.trim())))billed++;
            }
            if(coded>1||billed>1){
                String spot="";
                for(String line:lines) {
                    if(out.size()>=40)break;
                    if(line.length()<=30&&line.matches(".+"+STATION+"|"+STATION)){spot=line;continue;}
                    for(Shipment s:one(line,from,automatic)){
                        if(s.place.isEmpty())s.place=spot;
                        out.add(s);
                    }
                }
                return out;
            }
        }
        return one(t.replace('\n',' '),from,automatic);
    }
    static List<Shipment> one(String t,String from,boolean automatic) {
        ArrayList<Shipment> found=new ArrayList<>();
        if(t.length()>2000||OTP.matcher(t.replace("取件验证码","")).find()||FINISHED.matcher(t).find())return found;
        if(automatic&&from.equals("短信")&&!t.matches(".*(?:快递|物流|驿站|包裹|丰巢|自提柜|菜鸟|兔喜|邮政|顺丰|中通|圆通|极兔|申通|韵达|EMS).*"))return found;
        String no="";
        Matcher b=BILL.matcher(t);
        while(b.find()){
            String value=firstGroup(b).toUpperCase(Locale.ROOT);
            if(validBill(value)){no=value;break;}
        }
        if(!automatic&&validBill(t)&&(!validCode(t)||t.matches("(?i)(SF|JD|JT|YT|ZTO|EMS)[0-9]{6,}")))no=t.toUpperCase(Locale.ROOT);
        Set<String> codes=pickupCodes(t);
        if(!automatic&&validCode(t)&&no.isEmpty())codes.add(t);
        String where=place(t);
        boolean ready=!codes.isEmpty()||pickupReady(t);
        boolean delivering=DELIVERY.matcher(t).find();
        if(codes.isEmpty()&&(no.isEmpty()||(automatic&&!ready&&!delivering&&!SHIPPING.matcher(t).find())))return found;
        if(!ready&&t.contains("已签收"))return found;
        if(codes.isEmpty())codes.add("");
        for(String code:codes) {
            Shipment s=new Shipment();
            s.code=code;s.place=ready?where:"";s.source=from;s.waybill=codes.size()==1?no:"";s.carrier=carrier(t,no);
            if(no.isEmpty()&&codes.size()==1)s.waybillTail=tail(t);
            s.status=ready?Shipment.READY:Shipment.MOVING;
            s.stage=ready?"待取件":delivering?"派送中":SHIPPING.matcher(t).find()?"运输中":"已录入单号";
            found.add(s);
        }
        return found;
    }
}
