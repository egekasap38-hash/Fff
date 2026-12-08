package com.blackman.adai;
import android.graphics.Bitmap;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;
final class Vision {
 static final class Hit {final int x,y; final float score; Hit(int x,int y,float score){this.x=x;this.y=y;this.score=score;}}
 static Hit find(Bitmap original){
  int ow=original.getWidth(),oh=original.getHeight();float scale=Math.min(800f/Math.min(ow,oh),1.5f);
  int w=Math.round(ow*scale),h=Math.round(oh*scale);Bitmap b=Bitmap.createScaledBitmap(original,w,h,true);
  int[] g=new int[w*h];b.getPixels(g,0,w,0,0,w,h);if(b!=original)b.recycle();
  for(int i=0;i<g.length;i++){int c=g[i];g[i]=((c>>16&255)*77+(c>>8&255)*150+(c&255)*29)>>8;}
  Hit hit=findGray(g,w,h);return hit==null?null:new Hit(Math.round(hit.x/scale),Math.round(hit.y/scale),hit.score);
 }
 static Hit findGray(int[] g,int w,int h){
  float best=100;int bx=0,by=0;int edge=(int)(w*.19),top=(int)(h*.16);
  for(int r:new int[]{4,5,6,7,8,10,12}){
   int[] pos=new int[(2*r+1)*(2*r+1)],neg=new int[pos.length];int np=0,nn=0;
   for(int dy=-r;dy<=r;dy++)for(int dx=-r;dx<=r;dx++){int d=Math.min(Math.abs(dx-dy),Math.abs(dx+dy));if(d<=1)pos[np++]=dy*w+dx;else if(d>=3)neg[nn++]=dy*w+dx;}
   for(int side=0;side<2;side++){int x0=side==0?r+2:Math.max(r+2,w-edge),x1=side==0?edge: w-r-2;
    for(int y=r+2;y<top;y+=2)for(int x=x0;x<x1;x+=2){int i=y*w+x,c=g[i];
     int ax=(g[i-r*w]+g[i+r*w]+g[i-r]+g[i+r])/4;
     if(Math.abs(c-ax)<34)continue;
     int a=0,z=0;for(int p=0;p<np;p++)a+=g[i+pos[p]];for(int p=0;p<nn;p++)z+=g[i+neg[p]];
     float v=(float)a/np-(float)z/nn,score=Math.abs(v);
     if(score<=best)continue;
     int polarity=v>0?1:-1;float bg=(float)z/nn;int good=0;
     for(int sy:new int[]{-1,1})for(int sx:new int[]{-1,1}){int q=r-1;int arm=g[i+sy*q*w+sx*q];if(polarity*(arm-bg)>22)good++;}
     if(good<3)continue;best=score;bx=x;by=y;
    }
   }
  }
  return best<=100?null:new Hit(bx,by,best);
 }
 static String plain(String s){return Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace('ı','i'),Normalizer.Form.NFD).replaceAll("\\p{M}+","");}
 static boolean adContext(String raw){String s=plain(raw).replaceAll("\\s+"," ");
  boolean install=Pattern.compile("\\b(yukle(?:yin)?|install|download|indir(?:in)?|get app|get it on)\\b").matcher(s).find();
  boolean store=s.contains("google play")||s.contains("app store")||s.contains("android apk");
  boolean product=Pattern.compile("\\b(fiyat|price|ratings?|downloads?|ucretsiz|free)\\b").matcher(s).find()||Pattern.compile("\\b[1-5][.,][0-9]\\b").matcher(s).find()||s.contains("ucretsi z");
  return install&&(store||product);
 }
 static boolean timer(String raw){String s=plain(raw);
  for(String line:s.split("\\n")){String l=line.trim();if(l.matches(".*\\b[1-9][0-9]?\\s*(?:seconds?|secs?|saniye|sn)\\b.*")||l.matches(".*\\b(?:skip|close|kapat|gec|remaining|kalan)\\b.{0,18}\\b[1-9][0-9]?\\s*s?\\s*$")||l.matches("0[0-9]:[0-5][0-9]")&&!l.equals("00:00"))return true;}return false;
 }
}
