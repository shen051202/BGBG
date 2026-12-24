package mo.bgbg;

import android.content.*;
import org.json.*;
import java.util.*;

final class Book {
    static final String KEY="shipments_v1";
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("local",Context.MODE_PRIVATE);}
    // All reads and writes occur on the main looper, including notification callbacks.
    static List<Shipment> load(Context c) {
        List<Shipment> result=new ArrayList<>();
        try{
            JSONArray array=new JSONArray(prefs(c).getString(KEY,"[]"));
            for(int i=0;i<array.length();i++) {
                JSONObject o=array.optJSONObject(i);
                if(o==null)continue;
                Shipment s=new Shipment();
                s.id=o.optString("id",s.id);s.label=o.optString("label");s.place=o.optString("place");
                s.waybill=o.optString("bill");s.waybillTail=o.optString("tail");s.carrier=o.optString("carrier");s.code=o.optString("code");
                s.status=o.optInt("state",1);s.previous=o.optInt("previous",1);
                s.source=o.optString("source");s.updated=o.optLong("updated",s.updated);
                s.stage=o.optString("stage");s.custom=o.optBoolean("custom",false);
                s.description=o.optString("description");s.fromWeb=o.optBoolean("fromWeb",false);
                s.checked=o.optLong("checked",0);
                s.traceFailed=o.optBoolean("traceFailed",false);
                JSONArray history=o.optJSONArray("events");
                if(history!=null)for(int n=0;n<Math.min(history.length(),Trace.LIMIT);n++){
                    String row=history.optString(n);
                    if(!row.isEmpty())s.events.add(row);
                }
                result.add(s);
            }
        }catch(JSONException e){throw new IllegalStateException("本地包裹记录无法读取",e);}
        return result;
    }
    static void write(Context c,List<Shipment> rows) {
        JSONArray array=new JSONArray();
        try{
            for(Shipment s:rows)array.put(new JSONObject()
                .put("id",s.id).put("label",s.label).put("place",s.place).put("bill",s.waybill).put("tail",s.waybillTail)
                .put("carrier",s.carrier).put("code",s.code).put("state",s.status)
                .put("previous",s.previous).put("source",s.source).put("updated",s.updated)
                .put("stage",s.stage).put("custom",s.custom).put("fromWeb",s.fromWeb)
                .put("description",s.description).put("checked",s.checked).put("traceFailed",s.traceFailed)
                .put("events",new JSONArray(s.events)));
        }catch(JSONException e){throw new IllegalArgumentException(e);}
        prefs(c).edit().putString(KEY,array.toString()).apply();
        ParcelWidget.update(c);
    }
    static int ingest(Context c,List<Shipment> additions) {
        List<Shipment> current=load(c);
        int changed=0;
        for(Shipment s:additions)if(Shipment.merge(current,s))changed++;
        if(changed>0)write(c,current);
        return changed;
    }
    static Shipment byId(Context c,String id){
        for(Shipment s:load(c))if(s.id.equals(id))return s;
        return null;
    }
    static boolean track(Context c,String id,String bill,List<String> history){
        List<Shipment> all=load(c);
        for(Shipment s:all)if(s.id.equals(id)&&Trace.attach(s,bill,history,System.currentTimeMillis())){
            write(c,all);return true;
        }
        return false;
    }
    static void noteTraceFailure(Context c,Shipment target){
        List<Shipment> all=load(c);
        for(Shipment s:all)if(s.id.equals(target.id)&&s.waybill.equals(target.waybill)
                &&s.fromWeb&&s.status!=Shipment.DONE&&!s.traceFailed&&s.checked<=target.checked){
            s.traceFailed=true;
            write(c,all);return;
        }
    }
    static boolean combine(Context c,String keepId,String dropId){
        List<Shipment> all=load(c);
        Shipment keep=null,drop=null;
        for(Shipment s:all){
            if(s.id.equals(keepId))keep=s;
            else if(s.id.equals(dropId))drop=s;
        }
        if(keep==null||drop==null||!Shipment.combine(keep,drop))return false;
        all.remove(drop);
        write(c,all);
        return true;
    }
}
