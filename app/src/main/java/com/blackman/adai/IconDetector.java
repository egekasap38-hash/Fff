package com.blackman.adai;

/**
 * Fast local icon recognizer.
 * Pass 1: coarse full-screen scan and a small top-candidate list.
 * Pass 2: full-resolution local refinement around those candidates.
 * All work is bounded; no per-pixel or per-candidate object allocations.
 */
final class IconDetector {
    static final class Hit {
        final int x,y; final float score;
        Hit(int x,int y,float score){this.x=x;this.y=y;this.score=score;}
    }
    private static final int MAX_CANDIDATES=40;
    private static final int[] REFINE_RADII={2,3,4,5,7,9,12};
    private IconDetector(){}

    /** Finds tiny X / × / ✕ close controls anywhere on the ad page, not only in corners. */
    static Hit findCloseX(int[] g,int w,int h){
        if(!valid(g,w,h))return null;
        int[] xs=new int[MAX_CANDIDATES],ys=new int[MAX_CANDIDATES];
        float[] quickScores=new float[MAX_CANDIDATES];
        int count=0;
        // Coarse scan: every second pixel. The 3px-radius probe is cheap and filters noise.
        for(int y=6;y<h-6;y+=2){
            for(int x=6;x<w-6;x+=2){
                float q=quickX(g,w,h,x,y);
                boolean edge=isEdge(x,y,w,h);
                if(q<(edge?7.0f:13.0f))continue;
                int near=-1;
                for(int k=0;k<count;k++){
                    if(Math.abs(xs[k]-x)<=6&&Math.abs(ys[k]-y)<=6){near=k;break;}
                }
                if(near>=0){
                    if(q>quickScores[near]){xs[near]=x;ys[near]=y;quickScores[near]=q;}
                    continue;
                }
                if(count==MAX_CANDIDATES&&q<=quickScores[count-1])continue;
                int at=Math.min(count,MAX_CANDIDATES-1);
                while(at>0&&quickScores[at-1]<q){
                    if(at<MAX_CANDIDATES){quickScores[at]=quickScores[at-1];xs[at]=xs[at-1];ys[at]=ys[at-1];}
                    at--;
                }
                quickScores[at]=q;xs[at]=x;ys[at]=y;
                if(count<MAX_CANDIDATES)count++;
            }
        }
        if(count==0)return null;

        float best=0f;int bx=-1,by=-1;
        // Refine only the strongest distinct candidates at full scan resolution.
        for(int k=0;k<count;k++){
            int baseX=xs[k],baseY=ys[k];
            for(int oy=-2;oy<=2;oy++)for(int ox=-2;ox<=2;ox++){
                int x=baseX+ox,y=baseY+oy;
                if(x<4||y<4||x>=w-4||y>=h-4)continue;
                for(int r:REFINE_RADII){
                    if(x<r+4||y<r+4||x>=w-r-4||y>=h-r-4)continue;
                    float score=scoreX(g,w,h,x,y,r);
                    if(score<=0)continue;
                    boolean edge=isEdge(x,y,w,h);
                    float threshold=edge?7.0f:13.0f;
                    if(score<threshold)continue;
                    score+=edge?2.0f:0f;
                    if(score>best){best=score;bx=x;by=y;}
                }
            }
        }
        return bx<0?null:new Hit(bx,by,best);
    }

    private static float quickX(int[] g,int w,int h,int x,int y){
        float a=arm(g,w,h,x,y,3,1,1);
        float b=arm(g,w,h,x,y,3,-1,-1);
        float c=arm(g,w,h,x,y,3,1,-1);
        float d=arm(g,w,h,x,y,3,-1,1);
        return aligned(a,b,c,d);
    }
    private static float scoreX(int[] g,int w,int h,int x,int y,int r){
        float a=arm(g,w,h,x,y,r,1,1);
        float b=arm(g,w,h,x,y,r,-1,-1);
        float c=arm(g,w,h,x,y,r,1,-1);
        float d=arm(g,w,h,x,y,r,-1,1);
        return aligned(a,b,c,d);
    }

    /** Detects the double-chevron Skip glyph in edge controls, including very small versions. */
    static Hit findSkipChevron(int[] g,int w,int h){
        if(!valid(g,w,h))return null;
        float best=0f;int bx=-1,by=-1;
        for(int r:new int[]{2,3,4,5,7}){
            for(int gap=Math.max(2,r-1);gap<=r+2;gap++){
                for(int y=r+4;y<h-r-4;y+=2)for(int x=2*r+gap+4;x<w-r-4;x+=2){
                    if(!skipZone(x,y,w,h))continue;
                    float a=chevronArm(g,w,h,x,y,r,true);
                    float b=chevronArm(g,w,h,x,y,r,false);
                    float c=chevronArm(g,w,h,x-gap,y,r,true);
                    float d=chevronArm(g,w,h,x-gap,y,r,false);
                    float score=aligned(a,b,c,d);
                    boolean edge=isEdge(x,y,w,h);
                    if(score<(edge?10f:18f))continue;
                    score+=edge?2f:0f;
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
            float side=sideBackground(g,w,h,px,py,nx,ny);
            if(side<0)return 0f;
            line+=g[py*w+px];background+=side;count++;
        }
        return count==0?0f:(line-background)/count;
    }
    private static float chevronArm(int[] g,int w,int h,int apexX,int apexY,int r,boolean upper){
        float line=0f,background=0f;int count=0;
        int dy=upper?1:-1,nx=-dy,ny=1;
        for(int t=2;t<=r;t++){
            int px=apexX-t,py=apexY+(upper?-t:t);
            if(!inside(px,py,w,h))return 0f;
            float side=sideBackground(g,w,h,px,py,nx,ny);
            if(side<0)return 0f;
            line+=g[py*w+px];background+=side;count++;
        }
        return count==0?0f:(line-background)/count;
    }

    // Allocation-free trimmed mean of six local samples. This is hot-path code.
    private static float sideBackground(int[] g,int w,int h,int x,int y,int nx,int ny){
        int aX=x+nx*2,aY=y+ny*2,bX=x-nx*2,bY=y-ny*2;
        int cX=x+nx*3,cY=y+ny*3,dX=x-nx*3,dY=y-ny*3;
        int eX=x+nx*4,eY=y+ny*4,fX=x-nx*4,fY=y-ny*4;
        if(!inside(aX,aY,w,h)||!inside(bX,bY,w,h)||!inside(cX,cY,w,h)
            ||!inside(dX,dY,w,h)||!inside(eX,eY,w,h)||!inside(fX,fY,w,h))return -1f;
        int a=g[aY*w+aX],b=g[bY*w+bX],c=g[cY*w+cX],d=g[dY*w+dX],e=g[eY*w+eX],f=g[fY*w+fX];
        int min=Math.min(Math.min(Math.min(a,b),Math.min(c,d)),Math.min(e,f));
        int max=Math.max(Math.max(Math.max(a,b),Math.max(c,d)),Math.max(e,f));
        return (a+b+c+d+e+f-min-max)*.25f;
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
    private static boolean isEdge(int x,int y,int w,int h){
        return x<w*.18f||x>w*.82f||y<h*.18f||y>h*.82f;
    }
    private static boolean skipZone(int x,int y,int w,int h){
        return (x<w*.28f||x>w*.72f)&&(y<h*.42f||y>h*.58f);
    }
    private static boolean valid(int[] g,int w,int h){return g!=null&&w>24&&h>24&&g.length>=w*h;}
    private static boolean inside(int x,int y,int w,int h){return x>=0&&y>=0&&x<w&&y<h;}
}
