package com.blackman.adai;
import java.util.Locale;
import java.util.regex.Pattern;

final class Rules {
    private Rules(){}
    static String norm(CharSequence s){
        return s==null?"":s.toString().trim().toLowerCase(Locale.ROOT).replace('ı','i')
            .replace('ş','s').replace('ğ','g').replace('ü','u').replace('ö','o').replace('ç','c');
    }
    private static final Pattern SECONDS=Pattern.compile("(?i)^(?:(?:skip(?: ad| video)?|close(?: ad)?|atla|kapat|reklami gec|kalan|remaining|reward in|odul icin)\\s*(?:in|after|:)?\\s*)?([0-9]{1,3})\\s*(?:s|sec|secs|seconds?|sn|saniye|秒)\\b(?:\\s*(?:remaining|left|kalan|sonra))?\\s*$");
    private static final Pattern ACTION_NUMBER=Pattern.compile("(?i)^(?:skip(?: ad| video)?|close(?: ad)?|atla|kapat|reklami gec|kalan|remaining)\\s*(?:in|after|:)?\\s*([0-9]{1,2})\\s*$");
    private static final Pattern CLOCK=Pattern.compile("^(?:(?:skip(?: ad)?|close(?: ad)?|remaining|kalan)\\s*(?:in|:)?\\s*)?([0-9]{1,2}):([0-5][0-9])$");
    static int countdownSeconds(String raw){
        if(raw==null)return -1;
        int max=-1;
        for(String line:raw.split("\\n")){
            String s=norm(line).replaceAll("\\s+"," ");
            java.util.regex.Matcher m=CLOCK.matcher(s);
            if(m.matches()){max=Math.max(max,Integer.parseInt(m.group(1))*60+Integer.parseInt(m.group(2)));continue;}
            m=SECONDS.matcher(s);if(!m.matches())m=ACTION_NUMBER.matcher(s);
            if(m.matches())max=Math.max(max,Integer.parseInt(m.group(1)));
        }
        return max;
    }
    static boolean countdown(String s){return countdownSeconds(s)>0;}
    static boolean rewardWarning(String raw){
        String s=dialogNorm(raw);
        return s.contains("you will not be rewarded")||s.contains("you wont be rewarded")
            ||s.contains("no reward after closing")||s.contains("lose your reward")
            ||s.contains("reward will be lost")||s.contains("odul kazanamayacaksiniz")
            ||s.contains("odul alamayacaksiniz")||s.contains("odulunu kaybed");
    }
    static boolean explicitAdAction(String raw){
        String s=dialogNorm(raw);
        return s.equals("skip ad")||s.equals("skip video")||s.equals("close ad")||s.equals("dismiss ad")
            ||s.equals("reklami gec")||s.equals("reklami kapat")||s.equals("reklami atla");
    }
    static boolean adMarker(String raw){
        String s=norm(raw);
        return s.equals("advertisement")||s.equals("reklam")||s.equals("ad")||s.equals("sponsored")
            ||s.equals("sponsorlu")||s.equals("rewarded ad")||s.equals("video ad")||s.equals("test ad")
            ||s.equals("reklamli")||s.contains("reward granted")||s.contains("odul kazanildi")
            ||s.contains("ad will close")||s.contains("reklam kapanacak")||s.contains("skip ad in")
            ||s.contains("close ad in")||s.equals("广告");
    }
    static boolean skipLabel(String raw){
        String s=dialogNorm(raw);
        if(s.length()>24)return false;
        return s.equals("skip")||s.equals("skip ad")||s.equals("skip video")
            ||s.equals("skip now")||s.equals("skip this ad")||s.equals("skip advertisement")
            ||s.equals("atla")||s.equals("gec")||s.equals("reklami gec")
            ||s.equals("videoyu gec")||s.equals("reklami atla")||s.equals("reklami kapat")
            ||s.equals("跳过")||s.equals("跳过广告");
    }
    static boolean skipIconLabel(String raw){
        if(raw==null)return false;
        String s=raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+","");
        return s.equals("»")||s.equals("››")||s.equals(">>")||s.equals("❯❯")
            ||s.equals("⏭")||s.equals("⏩")||s.equals("⏭️")||s.equals("⏩️");
    }
    static boolean closeLabel(String raw){
        String s=norm(raw);
        return s.equals("close ad")||s.equals("dismiss ad")||s.equals("skip ad")||s.equals("skip video")
            ||s.equals("reklami kapat")||s.equals("reklami gec")||s.equals("atla")||s.equals("skip")
            ||s.equals("close")||s.equals("close it")||s.equals("skip now")||s.equals("dismiss")||s.equals("kapat")||s.equals("done")||s.equals("bitti")
            ||s.equals("x")||s.equals("×")||s.equals("✕")||s.equals("✖")
            ||s.equals("跳过")||s.equals("关闭")||s.equals("跳过广告")||s.equals("关闭广告");
    }
    private static String dialogNorm(String raw){
        return norm(raw).replaceAll("[^a-z0-9\\u4e00-\\u9fff]+"," ").replaceAll("\\s+"," ").trim();
    }
    static boolean closeConfirmationPrompt(String raw){
        String s=dialogNorm(raw);
        return s.contains("confirm to close")||s.contains("confirm closing")
            ||s.contains("are you sure you want to close")||s.contains("do you want to close")
            ||s.contains("you will not be rewarded")||s.contains("you wont be rewarded")
            ||s.contains("no reward after closing")||(s.contains("closing this window")&&s.contains("reward"))
            ||s.contains("close this window")||s.contains("kapatmak istiyor musunuz")
            ||s.contains("kapatirsan odul")||s.contains("odul kazanamayacaksiniz")
            ||s.contains("odul alamayacaksiniz");
    }
    static boolean closeConfirmationButton(String raw){
        String s=dialogNorm(raw);
        return s.equals("close it")||s.equals("close anyway")||s.equals("close window")
            ||s.equals("close this window")||s.equals("yes close")||s.equals("yes close it")
            ||s.equals("exit")||s.equals("leave")||s.equals("kapat")||s.equals("evet kapat")
            ||s.equals("pencereyi kapat")||s.equals("cikis yap")||s.equals("odulsuz kapat");
    }
    static boolean stayLabel(String raw){
        String s=dialogNorm(raw);
        return s.equals("continue")||s.equals("continue watching")||s.equals("keep watching")
            ||s.equals("stay")||s.equals("cancel")||s.equals("resume")
            ||s.equals("devam et")||s.equals("izlemeye devam et")||s.equals("vazgec")||s.equals("iptal");
    }
    static boolean dangerousLabel(String raw){
        String s=norm(raw);
        return s.contains("install")||s.contains("download")||s.contains("buy")||s.contains("purchase")
            ||s.contains("open now")||s.equals("open")||s.contains("get app")||s.contains("play now")
            ||s.contains("yukle")||s.contains("indir")||s.contains("satin")||s.contains("satin al")
            ||s.contains("devam et")||s.equals("continue")||s.contains("continue watching")
            ||s.contains("keep watching")||s.equals("stay")||s.equals("oyna")
            ||s.equals("allow")||s.equals("accept");
    }
    static boolean adId(String raw){
        String s=norm(raw);
        return s.contains("ad_container")||s.contains("ad_overlay")||s.contains("rewarded_ad")
            ||s.contains("interstitial_ad")||s.contains("ad_countdown")||s.contains("ad_view")
            ||s.contains("ad_close")||s.contains("tt_splash")||s.contains("pangle")||s.contains("gdt")
            ||s.contains("ksad")||s.contains("mbridge")||s.contains("unityads")||s.contains("applovin")
            ||s.contains("admob")||s.contains("vungle")||s.contains("ironsource")||s.contains("mintegral")
            ||s.contains("byted")||s.contains("csj")||s.contains("com.google.android.gms.ads");
    }
    static boolean closeId(String raw){
        String s=norm(raw);
        return s.endsWith("/ad_close_button")||s.endsWith("/ad_close")||s.endsWith("/close_ad")
            ||s.endsWith("/close_ad_button")||s.endsWith("/interstitial_close_button")
            ||s.endsWith("/tt_splash_skip_btn")||s.endsWith("/iv_close")||s.endsWith("/btn_skip")
            ||s.endsWith("/skip_btn")||s.endsWith("/tv_skip")||s.endsWith("/layout_skip")
            ||s.endsWith("/btn_close")||s.endsWith("/tv_close")||s.endsWith("/img_close")
            ||s.endsWith("/mjumpbtn")||s.endsWith("/close_button");
    }
    static boolean sdkMarker(String id,String className){
        String a=norm(id),b=norm(className);
        return adId(a)||b.contains("adactivity")||b.contains("splashad")||b.contains("interstitial")
            ||b.contains("rewardedad")||b.contains("adview")||b.contains("pangle")||b.contains("mbridge")
            ||b.contains("applovin")||b.contains("unityads")||b.contains("ksad")||b.contains("admob")
            ||b.contains("vungle")||b.contains("ironsource")||b.contains("mintegral")||b.contains("byted")
            ||b.contains("csj")||b.contains("com.google.android.gms.ads");
    }
    static boolean redirect(String p){
        return p.equals("com.android.vending")||p.equals("com.android.chrome")||p.equals("org.mozilla.firefox")
            ||p.equals("com.sec.android.app.sbrowser")||p.equals("com.microsoft.emmx")||p.equals("com.brave.browser")
            ||p.equals("com.opera.browser")||p.equals("com.mi.globalbrowser")||p.equals("com.android.browser");
    }
    static boolean eligible(boolean marker,boolean countdown,boolean candidate,int stable,long since){
        return marker&&!countdown&&candidate&&stable>=2&&since>=1200;
    }
}
