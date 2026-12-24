package mo.bgbg;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure Java version comparison and URL allowlist for GitHub Releases update checks. */
final class UpdateCheck {
    static final String REPO="shen051202/BGBG";
    static final String API_URL="https://api.github.com/repos/"+REPO+"/releases?per_page=5";
    static final String RELEASES_URL="https://github.com/"+REPO+"/releases";
    static String httpError(int code){
        if(code==200)return null;
        if(code==404)return "暂时无法获取版本信息，请稍后重试";
        return "检查更新失败（HTTP "+code+"）";
    }
    private static final Pattern VER=Pattern.compile(
        "^(\\d+)\\.(\\d+)(?:\\.(\\d+))?(?:-(alpha|beta|rc|[a-z]+)(?:\\.(\\d+))?)?$",
        Pattern.CASE_INSENSITIVE);

    static String normalizeTag(String raw){
        if(raw==null)return "";
        String t=raw.trim();
        if(t.startsWith("v")||t.startsWith("V"))t=t.substring(1).trim();
        return t;
    }

    private static int[] parse(String raw){
        String norm=normalizeTag(raw);
        Matcher m=VER.matcher(norm);
        if(!m.matches())return null;
        try{
            int major=Integer.parseInt(m.group(1));
            int minor=Integer.parseInt(m.group(2));
            int patch=m.group(3)==null?0:Integer.parseInt(m.group(3));
            String stage=m.group(4);
            int stageRank=3;
            int preNum=0;
            if(stage!=null){
                String s=stage.toLowerCase(Locale.ROOT);
                if("alpha".equals(s))stageRank=0;
                else if("beta".equals(s))stageRank=1;
                else if("rc".equals(s))stageRank=2;
                else stageRank=1;
                preNum=m.group(5)==null?0:Integer.parseInt(m.group(5));
            }
            return new int[]{major,minor,patch,stageRank,preNum};
        }catch(NumberFormatException e){
            return null;
        }
    }

    static int compareVersion(String a,String b){
        int[] pa=parse(a),pb=parse(b);
        if(pa==null||pb==null)return 0;
        for(int i=0;i<pa.length;i++){
            if(pa[i]!=pb[i])return Integer.compare(pa[i],pb[i]);
        }
        return 0;
    }

    static boolean isNewer(String current,String candidate){
        return parse(candidate)!=null&&compareVersion(candidate,current)>0;
    }

    static boolean trustedUrl(String raw){
        URI u=Cainiao.https(raw);
        if(u==null)return false;
        String host=u.getHost().toLowerCase(Locale.ROOT);
        return "github.com".equals(host)||
            "objects.githubusercontent.com".equals(host)||
            "release-assets.githubusercontent.com".equals(host);
    }

    static String cleanNotes(String raw){
        if(raw==null)return "";
        String s=raw.replace("\r\n","\n").replace('\r','\n');
        s=s.replaceAll("[\\p{Cntrl}&&[^\\n]]"," ").trim();
        if(s.codePointCount(0,s.length())>1200){
            s=s.substring(0,s.offsetByCodePoints(0,1200));
        }
        return s;
    }
}
