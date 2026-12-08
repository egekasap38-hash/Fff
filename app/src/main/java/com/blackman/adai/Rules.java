package com.blackman.adai;
import java.util.Locale;
import java.util.regex.Pattern;
final class Rules {
 static String norm(CharSequence s){return s==null?"":s.toString().trim().toLowerCase(Locale.ROOT).replace('ı','i');}
 static final Pattern COUNT=Pattern.compile("(?i)(?:skip|close|kapat|geç|gec|reward|ödül|reklam|ad|remaining|kalan)[^0-9]{0,24}[1-9][0-9]?\\s*(?:s(?:ec(?:ond)?s?)?|sn|saniye)?\\b|\\b[1-9][0-9]?\\s*(?:seconds?|secs?|saniye|sn)\\b|^0[0-9]:[0-5][0-9]$");
 static boolean countdown(String s){return COUNT.matcher(s).find()&&!s.equals("00:00");}
 static boolean adMarker(String s){return s.equals("advertisement")||s.equals("reklam")||s.equals("ad")||s.equals("sponsored")||s.equals("sponsorlu")||s.equals("rewarded ad")||s.equals("video ad")||s.equals("test ad")||s.equals("test reklami")||s.contains("reward granted")||s.contains("ödül kazanildi")||s.contains("ad will close")||s.contains("reklam kapanacak")||s.contains("skip ad in")||s.contains("close ad in");}
 static boolean closeLabel(String s){return s.equals("close ad")||s.equals("dismiss ad")||s.equals("skip ad")||s.equals("reklami kapat")||s.equals("reklami geç")||s.equals("close")||s.equals("dismiss")||s.equals("kapat")||s.equals("done")||s.equals("bitti")||s.equals("×")||s.equals("✕")||s.equals("x");}
 static boolean adId(String s){return s.contains("ad_container")||s.contains("ad_overlay")||s.contains("rewarded_ad")||s.contains("interstitial_ad")||s.contains("ad_countdown")||s.contains("ad_view");}
 static boolean closeId(String s){return s.endsWith("/ad_close_button")||s.endsWith("/ad_close")||s.endsWith("/close_ad")||s.endsWith("/close_ad_button")||s.endsWith("/interstitial_close_button");}
 static boolean redirect(String p){return p.equals("com.android.vending")||p.equals("com.android.chrome")||p.equals("org.mozilla.firefox")||p.equals("com.sec.android.app.sbrowser")||p.equals("com.microsoft.emmx")||p.equals("com.brave.browser")||p.equals("com.opera.browser")||p.equals("com.mi.globalbrowser")||p.equals("com.android.browser");}
 static boolean eligible(boolean marker,boolean countdown,boolean candidate,int stable,long since){return marker&&!countdown&&candidate&&stable>=2&&since>=1500;}
}
