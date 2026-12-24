package mo.shunlu;

import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import java.util.*;

final class SmsImport {
    static boolean allowed(Context c){
        return c.checkSelfPermission(android.Manifest.permission.READ_SMS)==PackageManager.PERMISSION_GRANTED;
    }
    static List<Shipment> scan(Context c,int days,boolean archiveOld){
        ArrayList<Shipment> found=new ArrayList<>();
        long now=System.currentTimeMillis();
        long since=now-days*Shipment.DAY;
        Uri inbox=Uri.parse("content://sms/inbox");
        String[] projection={"body","date"};
        String selection="date >= ?";
        String[] args={String.valueOf(since)};
        try(Cursor cursor=c.getContentResolver().query(inbox,projection,selection,args,"date DESC")){
            if(cursor==null)return found;
            int rows=0;
            while(cursor.moveToNext()&&rows<800){
                rows++;
                String body=cursor.getString(0);
                long date=cursor.getLong(1);
                if(body==null||body.isEmpty())continue;
                List<Shipment> parsed=Parser.parse(body,"短信",true);
                for(Shipment s:parsed){
                    Shipment.classifyHistorical(s,date>0?date:now,now,archiveOld);
                    Shipment.merge(found,s);
                    if(found.size()>=120)return found;
                }
            }
        }
        return found;
    }
}
