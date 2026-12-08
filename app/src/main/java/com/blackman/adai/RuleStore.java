package com.blackman.adai;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Per-application selectors and optional normalized screen coordinates. */
final class RuleStore {
    private static final String KEY = "custom_rules_v1";
    static final class Rule {
        final String packageName,id,text;
        final float x,y;
        final boolean hasCoordinate;
        Rule(String p,String i,String t,float x,float y,boolean c){packageName=p;id=i;text=t;this.x=x;this.y=y;hasCoordinate=c;}
        String label(){
            StringBuilder b=new StringBuilder(packageName);
            if(!id.isEmpty())b.append(" | ID: ").append(id);
            if(!text.isEmpty())b.append(" | Yazı: ").append(text);
            if(hasCoordinate)b.append(String.format(java.util.Locale.US," | Konum: %.1f%%, %.1f%%",x*100f,y*100f));
            return b.toString();
        }
    }
    private RuleStore(){}
    static List<Rule> all(Context c){
        ArrayList<Rule> out=new ArrayList<>();
        try{
            JSONArray a=new JSONArray(prefs(c).getString(KEY,"[]"));
            for(int i=0;i<a.length();i++){
                JSONObject o=a.optJSONObject(i);if(o==null)continue;
                String p=o.optString("package","").trim();if(p.isEmpty())continue;
                boolean has=o.has("x")&&o.has("y");
                out.add(new Rule(p,o.optString("id","").trim(),o.optString("text","").trim(),
                    (float)o.optDouble("x",-1),(float)o.optDouble("y",-1),has));
            }
        }catch(Exception ignored){}
        return out;
    }
    static List<Rule> forPackage(Context c,String pkg){
        ArrayList<Rule> out=new ArrayList<>();for(Rule r:all(c))if(r.packageName.equals(pkg))out.add(r);return out;
    }
    static int count(Context c,String pkg){return forPackage(c,pkg).size();}
    static boolean matches(Context c,String pkg,String id,String text,String desc){
        return matches(forPackage(c,pkg),id,text,desc);
    }
    static boolean matches(List<Rule> rules,String id,String text,String desc){
        String ni=Rules.norm(id),nt=Rules.norm(text),nd=Rules.norm(desc);
        for(Rule r:rules){
            String ri=Rules.norm(r.id),rt=Rules.norm(r.text);
            if(!ri.isEmpty()&&(ni.equals(ri)||ni.endsWith("/"+ri)))return true;
            if(!rt.isEmpty()&&(nt.equals(rt)||nd.equals(rt)||nt.contains(rt)||nd.contains(rt)))return true;
        }
        return false;
    }
    static float[] coordinate(Context c,String pkg){return coordinate(forPackage(c,pkg));}
    static float[] coordinate(List<Rule> rules){
        for(int i=rules.size()-1;i>=0;i--){Rule r=rules.get(i);if(r.hasCoordinate&&r.x>=0f&&r.x<=1f&&r.y>=0f&&r.y<=1f)return new float[]{r.x,r.y};}
        return null;
    }
    static void add(Context c,String pkg,String id,String text,Float xPercent,Float yPercent){
        if(pkg==null||pkg.trim().isEmpty())throw new IllegalArgumentException("Hedef uygulama seçilmedi.");
        String cleanId=id==null?"":id.trim(),cleanText=text==null?"":text.trim();
        boolean has=xPercent!=null&&yPercent!=null;
        if(cleanId.isEmpty()&&cleanText.isEmpty()&&!has)throw new IllegalArgumentException("En az bir ID, yazı veya koordinat gir.");
        if(has&&(xPercent<0||xPercent>100||yPercent<0||yPercent>100))throw new IllegalArgumentException("Koordinatlar 0-100 arasında olmalı.");
        JSONArray a=new JSONArray();
        for(Rule r:all(c)){
            if(r.packageName.equals(pkg)&&r.id.equals(cleanId)&&r.text.equals(cleanText)&&r.hasCoordinate==has
                &&(!has||(Math.abs(r.x-xPercent/100f)<0.0001f&&Math.abs(r.y-yPercent/100f)<0.0001f)))continue;
            a.put(toJson(r));
        }
        a.put(toJson(new Rule(pkg,cleanId,cleanText,has?xPercent/100f:-1f,has?yPercent/100f:-1f,has)));
        prefs(c).edit().putString(KEY,a.toString()).apply();
    }
    static void remove(Context c,int index){
        List<Rule> rules=all(c);if(index<0||index>=rules.size())return;
        JSONArray a=new JSONArray();for(int i=0;i<rules.size();i++)if(i!=index)a.put(toJson(rules.get(i)));
        prefs(c).edit().putString(KEY,a.toString()).apply();
    }
    static String describeForPackage(Context c,String pkg){
        List<Rule> rules=forPackage(c,pkg);if(rules.isEmpty())return "Bu uygulama için özel kural yok.";
        StringBuilder b=new StringBuilder();for(int i=0;i<rules.size();i++)b.append(i+1).append(". ").append(rules.get(i).label()).append('\n');return b.toString();
    }
    private static JSONObject toJson(Rule r){
        JSONObject o=new JSONObject();try{o.put("package",r.packageName);o.put("id",r.id);o.put("text",r.text);if(r.hasCoordinate){o.put("x",r.x);o.put("y",r.y);}}catch(Exception ignored){}return o;
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("adai",0);}
}
