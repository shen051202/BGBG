package mo.bgbg;

public final class UpdateTest {
    static int count;
    static void ok(boolean result,String why){if(!result)throw new AssertionError(why);count++;}
    public static void main(String[] args){
        ok(UpdateCheck.httpError(200)==null,"parse successful response");
        ok(UpdateCheck.httpError(404)!=null,"missing release list is not proof of latest version");
        ok(UpdateCheck.httpError(503)!=null,"temporary outage");
        ok("0.6.0-beta.4".equals(UpdateCheck.normalizeTag("v0.6.0-beta.4")),"strip lowercase v");
        ok("0.6.0".equals(UpdateCheck.normalizeTag(" V0.6.0 ")),"strip uppercase V and spaces");
        ok(UpdateCheck.isNewer("0.6.0-beta.4","v0.6.0-beta.5"),"newer beta");
        ok(UpdateCheck.isNewer("0.6.0-beta.4","0.6.0-beta.10"),"numeric beta 10 > 4");
        ok(UpdateCheck.isNewer("0.6.0-beta.9","0.6.0-rc.1"),"rc > beta");
        ok(UpdateCheck.isNewer("0.6.0-beta.9","0.6.0"),"stable > beta");
        ok(UpdateCheck.isNewer("0.6.0-alpha.9","0.6.0-beta.1"),"beta > alpha");
        ok(UpdateCheck.isNewer("0.6.0","0.7"),"two-part version 0.7 > 0.6.0");
        ok(!UpdateCheck.isNewer("0.6.0-beta.4","0.6.0-beta.4"),"same version not newer");
        ok(!UpdateCheck.isNewer("0.6.0-beta.4","0.6.0-beta.3"),"older beta not newer");
        ok(!UpdateCheck.isNewer("0.6.0","0.6.0-beta.9"),"beta not newer than stable");
        ok(!UpdateCheck.isNewer("0.6.0-beta.4","nightly"),"invalid tag rejected");
        ok(!UpdateCheck.isNewer("0.6.0-beta.4",""),"empty tag rejected");
        ok(UpdateCheck.trustedUrl("https://github.com/shen051202/BGBG/releases"),"github releases allowed");
        ok(UpdateCheck.trustedUrl("https://github.com/shen051202/BGBG/releases/download/v0.6.0-beta.5/BGBG.apk"),"github asset allowed");
        ok(UpdateCheck.trustedUrl("https://objects.githubusercontent.com/some-path/BGBG.apk"),"objects host allowed");
        ok(UpdateCheck.trustedUrl("https://release-assets.githubusercontent.com/some-path/BGBG.apk"),"release-assets host allowed");
        ok(!UpdateCheck.trustedUrl("http://github.com/shen051202/BGBG/releases"),"http rejected");
        ok(!UpdateCheck.trustedUrl("https://example.com/BGBG.apk"),"foreign host rejected");
        ok(!UpdateCheck.trustedUrl("javascript:alert(1)"),"javascript url rejected");
        ok("line1\nline2".equals(UpdateCheck.cleanNotes("line1\r\nline2\u0007")),"cleanNotes normalizes newlines and strips ctrl");
        StringBuilder longBody=new StringBuilder();
        for(int i=0;i<1500;i++)longBody.append('a');
        ok(UpdateCheck.cleanNotes(longBody.toString()).length()==1200,"cleanNotes capped at 1200");
        System.out.println(count+" update checks passed");
    }
}
