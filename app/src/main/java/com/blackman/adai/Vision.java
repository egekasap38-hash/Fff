package com.blackman.adai;
import android.graphics.Bitmap;
import android.graphics.Rect;
import com.google.mlkit.vision.text.Text;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Vision {
    static final class Hit {
        final int x,y; final float score;
        Hit(int x,int y,float score){this.x=x;this.y=y;this.score=score;}
    }
    private Vision(){}
    static Hit find(Bitmap original){
        int ow=original.getWidth(),oh=original.getHeight();
        // Keep enough detail for tiny icons while bounding pixel work on large tablets.
        float scale=Math.min(1280f/Math.max(ow,oh),1f);
        int w=Math.max(1,Math.round(ow*scale)),h=Math.max(1,Math.round(oh*scale));
        Bitmap b=Bitmap.createScaledBitmap(original,w,h,true);
        int[] g=new int[w*h];b.getPixels(g,0,w,0,0,w,h);if(b!=original)b.recycle();
        for(int i=0;i<g.length;i++){int c=g[i];g[i]=((c>>16&255)*77+(c>>8&255)*150+(c&255)*29)>>8;}
        Hit hit=findGray(g,w,h);
        if(hit==null)hit=findFaintTopRight(g,w,h);
        return hit==null?null:new Hit(Math.round(hit.x/scale),Math.round(hit.y/scale),hit.score);
    }
    /**
     * Detects the very small, low-contrast close X used by some full-screen
     * playable/app-install ads. It is constrained to the top-right corner;
     * OCR/ad-context gating and two-frame stability are enforced by AdService.
     */
    private static float armSignal(int[] g,int w,int x,int y,int r,int dx,int dy){
        float sum=0f;int count=0;
        for(int t=2;t<=r;t++){
            int px=x+dx*t,py=y+dy*t;
            int center=g[py*w+px];
            int n1=g[(py+dy)*w+(px-dx)];
            int n2=g[(py-dy)*w+(px+dx)];
            sum+=center-(n1+n2)*.5f;count++;
        }
        return count==0?0f:sum/count;
    }
    /**
     * Detects the very small, low-contrast close X used by some full-screen
     * playable/app-install ads. It is constrained to the top-right corner;
     * OCR/ad-context gating and two-frame stability are enforced by AdService.
     */
    private static Hit findFaintTopRight(int[] g,int w,int h){
        int x0=Math.max(4,(int)(w*.88f)),x1=w-4;
        int y0=4,y1=Math.min(h-4,Math.max(12,(int)(h*.10f)));
        float best=0f;int bx=-1,by=-1;
        for(int r=3;r<=6;r++){
            int sy=Math.max(y0,r+1),ey=Math.min(y1,h-r-2);
            for(int y=sy;y<ey;y++){
                for(int x=Math.max(x0,r+1);x<x1-r;x++){
                    float a0=armSignal(g,w,x,y,r,1,1);
                    float a1=armSignal(g,w,x,y,r,-1,1);
                    float a2=armSignal(g,w,x,y,r,1,-1);
                    float a3=armSignal(g,w,x,y,r,-1,-1);
                    int positive=0,negative=0;float pos=0f,neg=0f;
                    if(a0>=4f){positive++;pos+=a0;}else if(a0<=-4f){negative++;neg-=a0;}
                    if(a1>=4f){positive++;pos+=a1;}else if(a1<=-4f){negative++;neg-=a1;}
                    if(a2>=4f){positive++;pos+=a2;}else if(a2<=-4f){negative++;neg-=a2;}
                    if(a3>=4f){positive++;pos+=a3;}else if(a3<=-4f){negative++;neg-=a3;}
                    int aligned=Math.max(positive,negative);
                    if(aligned<4)continue;
                    float score=(positive>=negative?pos:neg)/4f;
                    if(score>best){best=score;bx=x;by=y;}
                }
            }
        }
        return bx<0||best<4.5f?null:new Hit(bx,by,best*10f);
    }
    private static Hit findGray(int[] g,int w,int h){
        float best=100;int bx=0,by=0;int edge=(int)(w*.19),top=(int)(h*.18);
        for(int r:new int[]{4,5,6,7,8,10,12}){
            int[] pos=new int[(2*r+1)*(2*r+1)],neg=new int[pos.length];int np=0,nn=0;
            for(int dy=-r;dy<=r;dy++)for(int dx=-r;dx<=r;dx++){
                int d=Math.min(Math.abs(dx-dy),Math.abs(dx+dy));
                if(d<=1)pos[np++]=dy*w+dx;else if(d>=3)neg[nn++]=dy*w+dx;
            }
            for(int side=0;side<2;side++){
                int x0=side==0?r+2:Math.max(r+2,w-edge),x1=side==0?edge:w-r-2;
                for(int y=r+2;y<top;y+=2)for(int x=x0;x<x1;x+=2){
                    int i=y*w+x,c=g[i];int ax=(g[i-r*w]+g[i+r*w]+g[i-r]+g[i+r])/4;
                    if(Math.abs(c-ax)<34)continue;
                    int a=0,z=0;for(int p=0;p<np;p++)a+=g[i+pos[p]];for(int p=0;p<nn;p++)z+=g[i+neg[p]];
                    float v=(float)a/np-(float)z/nn,score=Math.abs(v);if(score<=best)continue;
                    int polarity=v>0?1:-1;float bg=(float)z/nn;int good=0;
                    for(int sy:new int[]{-1,1})for(int sx:new int[]{-1,1}){
                        int q=r-1,arm=g[i+sy*q*w+sx*q];if(polarity*(arm-bg)>22)good++;
                    }
                    if(good<3)continue;best=score;bx=x;by=y;
                }
            }
        }
        return best<=100?null:new Hit(bx,by,best);
    }
    static String plain(String s){
        return Normalizer.normalize((s==null?"":s).toLowerCase(Locale.ROOT).replace('ı','i'),Normalizer.Form.NFD)
            .replaceAll("\\p{M}+","");
    }
    static boolean adBadge(String raw){
        for(String line:(raw==null?"":raw).split("\\n")){
            String s=plain(line).replaceAll("[^a-z0-9\\u4e00-\\u9fff]","");
            if(s.equals("ad")||s.equals("advertisement")||s.equals("reklam")||s.equals("sponsored")
                ||s.equals("sponsorlu")||s.equals("rewardedad")||s.equals("videoad")||s.equals("testad")
                ||s.equals("reklamli")||s.equals("advertising")||s.equals("广告"))return true;
        }
        return false;
    }
    static int countdownValue(String raw){return Rules.countdownSeconds(raw);}
    // OCR bounds are in original screenshot coordinates. Never infer a tap from the full paragraph.
    static Hit textAction(Text text,int w,int h,boolean skipOnly,boolean confirm,boolean keepReward){
        if(text==null)return null;
        Hit best=null;
        for(Text.TextBlock block:text.getTextBlocks())for(Text.Line line:block.getLines()){
            java.util.List<Text.Element> words=line.getElements();
            for(int i=0;i<words.size();i++){
                String value="";Rect bounds=null;
                for(int n=i;n<Math.min(words.size(),i+4);n++){
                    Text.Element e=words.get(n);Rect b=e.getBoundingBox();if(b==null)break;
                    if(bounds!=null&&b.left-bounds.right>Math.max(12,b.height()*1.5f))break;
                    value+=(n==i?"":" ")+e.getText();
                    if(bounds==null)bounds=new Rect(b);else bounds.union(b);
                    if(bounds.width()>w*.50f||bounds.height()>h*.15f)break;
                    String normalized=Rules.norm(value);
                    boolean match=confirm?(keepReward?Rules.stayLabel(value):Rules.closeConfirmationButton(value))
                        :(skipOnly?(Rules.skipLabel(value)||Rules.skipIconLabel(value))
                            :(Rules.closeLabel(value)&&!Rules.skipLabel(value)&&!Rules.skipIconLabel(value)));
                    if(!match||(!keepReward&&Rules.dangerousLabel(value)))continue;
                    int x=bounds.centerX(),y=bounds.centerY();
                    boolean edge=y<h*.27f||y>h*.70f||x<w*.16f||x>w*.84f;
                    if(confirm){if(x<w*.18f||x>w*.82f||y<h*.25f||y>h*.80f)continue;}
                    else if(!edge&&!Rules.explicitAdAction(value))continue;
                    float score=1000+(n-i)*30+(Rules.explicitAdAction(value)?100:0);
                    if(best==null||score>best.score)best=new Hit(x,y,score);
                }
            }
        }
        return best;
    }
    static boolean touchesCTA(Text text,Hit hit){
        if(text==null||hit==null)return false;
        for(Text.TextBlock block:text.getTextBlocks())for(Text.Line line:block.getLines()){
            if(!Rules.dangerousLabel(line.getText()))continue;
            Rect b=line.getBoundingBox();if(b==null)continue;
            Rect expanded=new Rect(b);expanded.inset(-Math.max(10,b.height()/2),-Math.max(6,b.height()/3));
            if(expanded.contains(hit.x,hit.y))return true;
        }
        return false;
    }
    static Hit findCloseIcon(Bitmap original){return findIcon(original,false);}
    static Hit findSkipIcon(Bitmap original){return findIcon(original,true);}
    private static Hit findIcon(Bitmap original,boolean skip){
        int ow=original.getWidth(),oh=original.getHeight();
        float scale=Math.min(1280f/Math.max(ow,oh),1f);
        int w=Math.max(1,Math.round(ow*scale)),h=Math.max(1,Math.round(oh*scale));
        Bitmap b=Bitmap.createScaledBitmap(original,w,h,true);
        try{
            int[] pixels=new int[w*h];b.getPixels(pixels,0,w,0,0,w,h);
            for(int i=0;i<pixels.length;i++){
                int c=pixels[i];pixels[i]=((c>>16&255)*77+(c>>8&255)*150+(c&255)*29)>>8;
            }
            IconDetector.Hit hit=skip?IconDetector.findSkipChevron(pixels,w,h):IconDetector.findCloseX(pixels,w,h);
            return hit==null?null:new Hit(Math.round(hit.x/scale),Math.round(hit.y/scale),hit.score);
        }finally{if(b!=original)b.recycle();}
    }
    static boolean closeConfirmation(String raw){
        return Rules.closeConfirmationPrompt(raw);
    }
    static Hit closeConfirmationButton(Text text){
        if(text==null)return null;
        for(Text.TextBlock block:text.getTextBlocks()){
            for(Text.Line line:block.getLines()){
                if(Rules.stayLabel(line.getText()))continue;
                if(Rules.closeConfirmationButton(line.getText())){
                    Rect b=line.getBoundingBox();
                    if(b!=null&&b.width()>0&&b.height()>0)return new Hit(b.centerX(),b.centerY(),1000f);
                }
                for(Text.Element element:line.getElements()){
                    if(Rules.stayLabel(element.getText()))continue;
                    if(Rules.closeConfirmationButton(element.getText())){
                        Rect b=element.getBoundingBox();
                        if(b!=null&&b.width()>0&&b.height()>0)return new Hit(b.centerX(),b.centerY(),1000f);
                    }
                }
            }
        }
        return null;
    }
    static boolean adContext(String raw,Bitmap image){
        return adContext(raw)||(hasInstallText(raw)&&installLandingLayout(image));
    }
    /**
     * Fallback for ad landing screens whose accessibility tree and OCR are
     * incomplete: a bright information panel, a saturated install CTA, and
     * a colorful app/recommendation strip along the bottom.
     */
    static boolean installLandingLayout(Bitmap image){
        if(image==null)return false;
        int w=image.getWidth(),h=image.getHeight();
        if(w<240||h<360)return false;
        int[] pixels=new int[w*h];image.getPixels(pixels,0,w,0,0,w,h);
        long ctaSat=0,ctaTotal=0,stripSat=0,stripTotal=0,white=0,whiteTotal=0,upperSat=0,upperTotal=0;
        for(int y=0;y<h;y+=3){
            for(int x=0;x<w;x+=3){
                int c=pixels[y*w+x],r=(c>>16)&255,g=(c>>8)&255,b=c&255;
                int hi=Math.max(r,Math.max(g,b)),lo=Math.min(r,Math.min(g,b));
                boolean saturated=hi-lo>55&&hi>115;
                if(y>=h*.74f&&y<h*.93f&&x>=w*.18f&&x<=w*.82f){
                    ctaTotal++;if(saturated)ctaSat++;
                }
                if(y>=h*.92f&&x>=w*.02f&&x<=w*.98f){
                    stripTotal++;if(saturated)stripSat++;
                }
                if(y>=h*.42f&&y<h*.90f&&x>=w*.05f&&x<=w*.95f){
                    whiteTotal++;if(hi>205&&hi-lo<48)white++;
                }
                if(y<h*.48f){
                    upperTotal++;if(saturated)upperSat++;
                }
            }
        }
        if(ctaTotal==0||stripTotal==0||whiteTotal==0||upperTotal==0)return false;
        double cta=(double)ctaSat/ctaTotal,strip=(double)stripSat/stripTotal;
        double panel=(double)white/whiteTotal,creative=(double)upperSat/upperTotal;
        return cta>.065&&strip>.14&&panel>.55&&creative>.055;
    }
    static boolean adContext(String raw){
        if(adBadge(raw))return true;
        String normalized=plain(raw);
        String s=normalized.replaceAll("\\s+"," ");
        boolean install=Pattern.compile("\\b(yukle(?:yin)?|install|download|indir(?:in)?|get app|get it on)\\b").matcher(s).find();
        boolean store=s.contains("google play")||s.contains("app store")||s.contains("android apk");
        boolean product=Pattern.compile("\\b(fiyat|price|ratings?|downloads?|ucretsiz|free)\\b").matcher(s).find()
            ||Pattern.compile("\\b[1-5][.,][0-9]\\b").matcher(s).find();
        boolean appTitle=false;
        for(String line:normalized.split("\\n")){
            String title=line.replaceAll("[^a-z0-9\\u4e00-\\u9fff]"," ").trim();
            if(title.length()>=4&&!Pattern.compile("\\b(yukle|yukleyin|install|download|indir|indirin|free|ucretsiz|price|fiyat|rating|ratings|google play|app store)\\b").matcher(title).find()){
                appTitle=true;break;
            }
        }
        return install&&(store||product);
    }
    static boolean hasInstallText(String raw){
        return Pattern.compile("\\b(yukle(?:yin)?|install|download|indir(?:in)?|get app|get it on)\\b").matcher(plain(raw)).find();
    }
    static boolean timer(String raw){return countdownValue(raw)>0;}
}
