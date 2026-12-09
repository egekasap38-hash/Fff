package com.blackman.adai;

/** Small, deterministic icon recognizers. Input is a row-major 8-bit grayscale image. */
final class IconDetector {
    static final class Hit {
        final int x,y; final float score;
        Hit(int x,int y,float score){this.x=x;this.y=y;this.score=score;}
    }
    private static final int[] RADII={3,4,5,7,9,12};
    private IconDetector(){}

    static Hit findCloseX(int[] g,int w,int h){
        if(!valid(g,w,h))return null;
        float best=0f;int bx=-1,by=-1;
        for(int r:RADII){
            for(int y=r+3;y<h-r-3;y+=2)for(int x=r+3;x<w-r-3;x+=2){
                if(!edgeZone(x,y,w,h))continue;
                float a=arm(g,w,h,x,y,r,1,1);
                float b=arm(g,w,h,x,y,r,-1,-1);
                float c=arm(g,w,h,x,y,r,1,-1);
                float d=arm(g,w,h,x,y,r,-1,1);
                float score=aligned(a,b,c,d);
                if(score<11f)continue;
                score+=((x>w*.78f&&y<h*.28f)?2.5f:0f);
                if(score>best){best=score;bx=x;by=y;}
            }
        }
        return bx<0?null:new Hit(bx,by,best);
    }

    /** Detects the common double-chevron skip glyph (» / >>) near a screen edge. */
    static Hit findSkipChevron(int[] g,int w,int h){
        if(!valid(g,w,h))return null;
        float best=0f;int bx=-1,by=-1;
        for(int r:new int[]{3,4,5,7,9}){
            for(int gap=r;gap<=r+2;gap++){
                for(int y=r+3;y<h-r-3;y+=2)for(int x=2*r+gap+3;x<w-r-3;x+=2){
                    if(!skipZone(x,y,w,h))continue;
                    float a=chevronArm(g,w,h,x,y,r,true);
                    float b=chevronArm(g,w,h,x,y,r,false);
                    float c=chevronArm(g,w,h,x-gap,y,r,true);
                    float d=chevronArm(g,w,h,x-gap,y,r,false);
                    float score=aligned(a,b,c,d);
                    if(score<12f)continue;
                    score+=((x>w*.78f||y<h*.25f)?1.5f:0f);
                    if(score>best){best=score;bx=x-gap/2;by=y;}
                }
            }
        }
        return bx<0?null:new Hit(bx,by,best);
    }

    private static float arm(int[] g,int w,int h,int x,int y,int r,int dx,int dy){
        float line=0f,background=0f;int count=0;
        int nx=-dy,ny=dx;
        for(int t=2;t<=r;t++){
            int px=x+dx*t,py=y+dy*t;
            if(!inside(px,py,w,h))return 0f;
            line+=g[py*w+px];
            float side=sideBackground(g,w,h,px,py,nx,ny);
            if(side<0)return 0f;
            background+=side;
            count++;
        }
        return count==0?0f:(line-background)/count;
    }

    private static float chevronArm(int[] g,int w,int h,int apexX,int apexY,int r,boolean upper){
        float line=0f,background=0f;int count=0;
        int dx=1,dy=upper?1:-1,nx=-dy,ny=dx;
        for(int t=2;t<=r;t++){
            int px=apexX-t,py=apexY+(upper?-t:t);
            if(!inside(px,py,w,h))return 0f;
            line+=g[py*w+px];
            float side=sideBackground(g,w,h,px,py,nx,ny);
            if(side<0)return 0f;
            background+=side;
            count++;
        }
        return count==0?0f:(line-background)/count;
    }

    /** Trimmed local background estimate: avoids mistaking a plus sign for a diagonal X. */
    /** Median of nearby samples rejects crossing horizontal/vertical strokes (a plus sign). */
    private static float sideBackground(int[] g,int w,int h,int x,int y,int nx,int ny){
        int[] samples=new int[6];int index=0;
        for(int offset=2;offset<=4;offset++){
            int ax=x+nx*offset,ay=y+ny*offset,bx=x-nx*offset,by=y-ny*offset;
            if(!inside(ax,ay,w,h)||!inside(bx,by,w,h))return -1f;
            samples[index++]=g[ay*w+ax];samples[index++]=g[by*w+bx];
        }
        java.util.Arrays.sort(samples);
        return (samples[2]+samples[3])*.5f;
    }
    private static float aligned(float a,float b,float c,float d){
        float min=Math.min(Math.min(Math.abs(a),Math.abs(b)),Math.min(Math.abs(c),Math.abs(d)));
        boolean positive=a>0&&b>0&&c>0&&d>0;
        boolean negative=a<0&&b<0&&c<0&&d<0;
        if(!positive&&!negative)return 0f;
        float max=Math.max(Math.max(Math.abs(a),Math.abs(b)),Math.max(Math.abs(c),Math.abs(d)));
        if(max>min*3.5f+18f)return 0f;
        return min;
    }
    private static boolean skipZone(int x,int y,int w,int h){
        return (x<w*.22f||x>w*.72f)&&(y<h*.35f||y>h*.65f);
    }
    private static boolean edgeZone(int x,int y,int w,int h){
        boolean left=x<w*.14f,right=x>w*.86f;
        boolean upper=y<h*.32f,lower=y>h*.68f;
        return (upper||lower)&&(x<w*.32f||x>w*.68f)||left||right;
    }
    private static boolean valid(int[] g,int w,int h){return g!=null&&w>24&&h>24&&g.length>=w*h;}
    private static boolean inside(int x,int y,int w,int h){return x>=0&&y>=0&&x<w&&y<h;}
}
