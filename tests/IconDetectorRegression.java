package com.blackman.adai;
public final class IconDetectorRegression {
 public static void main(String[] args){
  testX(245,35,210,24,7,"bright corner X");
  testX(230,30,35,350,4,"small edge X");
  testPlus();
  testChevron();
  System.out.println("Icon detector regressions passed");
 }
 static void testX(int bg,int ink,int cx,int cy,int r,String name){
  int w=240,h=400;int[] g=new int[w*h];java.util.Arrays.fill(g,bg);
  for(int t=-r;t<=r;t++){set(g,w,h,cx+t,cy+t,ink);set(g,w,h,cx+t,cy-t,ink);}
  IconDetector.Hit hit=IconDetector.findCloseX(g,w,h);
  check(hit!=null&&Math.abs(hit.x-cx)<=3&&Math.abs(hit.y-cy)<=3,name+" not found");
 }
 static void testPlus(){
  int w=240,h=400,cx=120,cy=200,r=7;int[] g=new int[w*h];java.util.Arrays.fill(g,35);
  for(int t=-r;t<=r;t++){set(g,w,h,cx+t,cy,240);set(g,w,h,cx,cy+t,240);}
  check(IconDetector.findCloseX(g,w,h)==null,"plus sign mistaken for X");
 }
 static void testChevron(){
  int w=240,h=400,y=24,r=7,gap=9;int[] g=new int[w*h];java.util.Arrays.fill(g,30);
  for(int t=0;t<=r;t++){
   set(g,w,h,214-t,y-t,235);set(g,w,h,214-t,y+t,235);
   set(g,w,h,214-gap-t,y-t,235);set(g,w,h,214-gap-t,y+t,235);
  }
  System.out.println("debug skip score="+IconDetector.debugSkipScore(g,w,h,214,y,r,gap));
  IconDetector.Hit hit=IconDetector.findSkipChevron(g,w,h);
  System.out.println("debug skip hit="+(hit==null?"null":hit.x+","+hit.y+" score="+hit.score));
  check(hit!=null&&Math.abs(hit.y-y)<=3,"double-chevron skip glyph not found");
 }
 static void testSingleChevron(){
  int w=240,h=400,y=24,r=5,apex=214;int[] g=new int[w*h];java.util.Arrays.fill(g,30);
  for(int t=0;t<=r;t++){
   set(g,w,h,apex-t,y-t,235);set(g,w,h,apex-t,y+t,235);
  }
  IconDetector.Hit hit=IconDetector.findSkipChevron(g,w,h);
  check(hit!=null&&Math.abs(hit.y-y)<=3,"single tiny skip chevron not found");
 }
 static void set(int[] g,int w,int h,int x,int y,int v){if(x>=0&&y>=0&&x<w&&y<h)g[y*w+x]=v;}
 static void check(boolean v,String msg){if(!v)throw new AssertionError(msg);}
}
