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
        for(int y=6;y<h-6;y++){
            for(int x=6;x<w-6;x++){
                if(!edgeZone(x,y,w,h))continue;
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
        // One short-radius probe catches 1px strokes without a multi-scale full-screen loop.
        float a=arm(g,w,h,x,y,2,1,1);
        float b=arm(g,w,h,x,y,2,-1,-1);
        float c=arm(g,w,h,x,y,2,1,-1);
        float d=arm(g,w,h,x,y,2,-1,1);
        return aligned(a,b,c,d);
    }
    private static float scoreX(int[] g,int w,int h,int x,int y,int r){
        float a=arm(g,w,h,x,y,r,1,1);
        float b=arm(g,w,h,x,y,r,-1,-1);
        float c=arm(g,w,h,x,y,r,1,-1);
        float d=arm(g,w,h,x,y,r,-1,1);
        return aligned(a,b,c,d);
    }

    /** Detects small single/double-chevron Skip icons using a coarse-to-fine edge scan. */
    static Hit findSkipChevron(int[] g,int w,int h){
        if(!valid(g,w,h))return null;
        final int limit=28;
        int[] xs=new int[limit],ys=new int[limit],gaps=new int[limit];
        float[] scores=new float[limit];int count=0;
        // Coarse pass: inspect only likely ad-control bands and every third pixel.
        for(int y=6;y<h-6;y+=3)for(int x=12;x<w-8;x+=3){
            if(!skipZone(x,y,w,h))continue;
            float q=0f;int chosenGap=0;
            for(int r=2;r<=4;r++){
                float single=singleChevronScore(g,w,h,x,y,r);
                if(single>q){q=single;chosenGap=0;}
                for(int gap=r;gap<=r+6;gap++){
                    float doubleScore=doubleChevronScore(g,w,h,x,y,r,gap);
                    if(doubleScore>q){q=doubleScore;chosenGap=gap;}
                }
            }
            if(q<(chosenGap==0?15f:9f))continue;
            int near=-1;
            for(int k=0;k<count;k++)if(Math.abs(xs[k]-x)<=8&&Math.abs(ys[k]-y)<=8){near=k;break;}
            if(near>=0){if(q>scores[near]){xs[near]=x;ys[near]=y;gaps[near]=chosenGap;scores[near]=q;}continue;}
            if(count==limit&&q<=scores[count-1])continue;
            int at=Math.min(count,limit-1);
            while(at>0&&scores[at-1]<q){
                scores[at]=scores[at-1];xs[at]=xs[at-1];ys[at]=ys[at-1];gaps[at]=gaps[at-1];at--;
            }
            scores[at]=q;xs[at]=x;ys[at]=y;gaps[at]=chosenGap;
            if(count<limit)count++;
        }
        if(count==0)return null;
        float best=0f;int bx=-1,by=-1;
        // Refine only a bounded number of candidate clusters.
        for(int k=0;k<count;k++){
            for(int oy=-2;oy<=2;oy++)for(int ox=-2;ox<=2;ox++){
                int x=xs[k]+ox,y=ys[k]+oy;
                if(x<8||y<8||x>=w-8||y>=h-8)continue;
                if(gaps[k]==0){
                    for(int r=2;r<=9;r++){
                        float score=singleChevronScore(g,w,h,x,y,r);
                        if(score>15f&&score>best){best=score;bx=x;by=y;}
                    }
                }else{
                    for(int r=2;r<=9;r++)for(int gap=Math.max(2,r-1);gap<=r+6;gap++){
                        float score=doubleChevronScore(g,w,h,x,y,r,gap);
                        if(score>9f&&score>best){best=score;bx=x-gap/2;by=y;}
                    }
                }
            }
        }
        return bx<0?null:new Hit(bx,by,best);
    }
    private static float singleChevronScore(int[] g,int w,int h,int x,int y,int r){
        float a=chevronArm(g,w,h,x,y,r,true),b=chevronArm(g,w,h,x,y,r,false);
        float aa=Math.abs(a),bb=Math.abs(b);
        if(a==0||b==0||(a>0)!=(b>0))return 0f;
        float min=Math.min(aa,bb),max=Math.max(aa,bb);
        return max>min*3.5f+18f?0f:min;
    }
    private static float doubleChevronScore(int[] g,int w,int h,int x,int y,int r,int gap){
        float a=chevronArm(g,w,h,x,y,r,true),b=chevronArm(g,w,h,x,y,r,false);
        float c=chevronArm(g,w,h,x-gap,y,r,true),d=chevronArm(g,w,h,x-gap,y,r,false);
        return aligned(a,b,c,d);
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

    // Allocation-free median of six local samples; rejects perpendicular plus-sign strokes.
    private static float sideBackground(int[] g,int w,int h,int x,int y,int nx,int ny){
        int ax=x+nx*2,ay=y+ny*2,bx=x-nx*2,by=y-ny*2;
        int cx=x+nx*3,cy=y+ny*3,dx=x-nx*3,dy=y-ny*3;
        int ex=x+nx*4,ey=y+ny*4,fx=x-nx*4,fy=y-ny*4;
        if(!inside(ax,ay,w,h)||!inside(bx,by,w,h)||!inside(cx,cy,w,h)
            ||!inside(dx,dy,w,h)||!inside(ex,ey,w,h)||!inside(fx,fy,w,h))return -1f;
        int a=g[ay*w+ax],b=g[by*w+bx],c=g[cy*w+cx],d=g[dy*w+dx],e=g[ey*w+ex],f=g[fy*w+fx],t;
        if(a>b){t=a;a=b;b=t;} if(a>c){t=a;a=c;c=t;} if(a>d){t=a;a=d;d=t;} if(a>e){t=a;a=e;e=t;} if(a>f){t=a;a=f;f=t;}
        if(b>c){t=b;b=c;c=t;} if(b>d){t=b;b=d;d=t;} if(b>e){t=b;b=e;e=t;} if(b>f){t=b;b=f;f=t;}
        if(c>d){t=c;c=d;d=t;} if(c>e){t=c;c=e;e=t;} if(c>f){t=c;c=f;f=t;}
        if(d>e){t=d;d=e;e=t;} if(d>f){t=d;d=f;f=t;} if(e>f){t=e;e=f;f=t;}
        return (c+d)*.5f;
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
    private static boolean edgeZone(int x,int y,int w,int h){
        boolean left=x<w*.14f,right=x>w*.86f;
        boolean upper=y<h*.32f,lower=y>h*.68f;
        return (upper||lower)&&(x<w*.32f||x>w*.68f)||left||right;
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
