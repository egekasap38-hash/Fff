package com.blackman.adai;
import android.accessibilityservice.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.accessibility.*;
public class AdService extends AccessibilityService {
 private final Handler h=new Handler(Looper.getMainLooper());
 private String session="",lastCandidate="",redirectPackage="";
 private long began,lastAd,lastAction,redirectAt;
 private int stable,attempts,redirectTries;
 private boolean backTried,pending,closedCandidate;
 private final Runnable tick=new Runnable(){public void run(){try{scan();}catch(RuntimeException e){Store.log(AdService.this,"scan error: "+e.getClass().getSimpleName());}h.postDelayed(this,450);}};
 @Override protected void onServiceConnected(){Store.prefs(this).edit().putBoolean("connected",true).apply();Store.log(this,"Service connected");h.removeCallbacks(tick);h.post(tick);}
 @Override public void onAccessibilityEvent(AccessibilityEvent e){}
 @Override public void onInterrupt(){reset();}
 @Override public boolean onUnbind(Intent i){stop();return super.onUnbind(i);}
 @Override public void onDestroy(){stop();super.onDestroy();}
 private void stop(){h.removeCallbacks(tick);Store.prefs(this).edit().putBoolean("connected",false).apply();reset();}
 private void reset(){session=lastCandidate=redirectPackage="";began=lastAd=lastAction=redirectAt=0;stable=attempts=redirectTries=0;backTried=pending=closedCandidate=false;}
 private static final class Scan{boolean marker,countdown,password;AccessibilityNodeInfo close;int score,visited;String key="";}
 private void inspect(AccessibilityNodeInfo n,Scan s,int depth){if(n==null||depth>35||s.visited++>1600)return;
 if(n.isPassword()){s.password=true;return;}
 if(n.isVisibleToUser()){
 String t=Rules.norm(n.getText()),d=Rules.norm(n.getContentDescription()),id=Rules.norm(n.getViewIdResourceName());
 s.marker|=Rules.adMarker(t)||Rules.adMarker(d)||Rules.adId(id)||Rules.closeId(id);
 s.countdown|=Rules.countdown(t)||Rules.countdown(d);
 if(n.isEnabled()&&(Rules.closeLabel(t)||Rules.closeLabel(d)||Rules.closeId(id))){
 Rect b=new Rect();n.getBoundsInScreen(b);int w=getResources().getDisplayMetrics().widthPixels,hh=getResources().getDisplayMetrics().heightPixels;
 boolean edge=b.centerY()<hh*.26||b.centerY()>hh*.74;
 int score=Rules.closeId(id)?100:((t.contains("ad")||t.contains("reklam")||d.contains("ad")||d.contains("reklam"))?85:(edge?50:0));
 if(score>s.score&&b.width()>0&&b.height()>0&&b.centerX()>=0&&b.centerX()<w&&b.centerY()>=0&&b.centerY()<hh){if(s.close!=null)s.close.recycle();s.close=AccessibilityNodeInfo.obtain(n);s.score=score;s.key=id+":"+t+":"+d+":"+b.flattenToString();}
 }}
 for(int i=0;i<n.getChildCount()&&s.visited<1600;i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null){try{inspect(c,s,depth+1);}finally{c.recycle();}}}
 }
 private void scan(){SharedPreferences p=Store.prefs(this);if(!p.getBoolean("enabled",false)){reset();return;}
 AccessibilityNodeInfo root=getRootInActiveWindow();if(root==null)return;Scan s=new Scan();
 try{long now=SystemClock.elapsedRealtime();String pkg=String.valueOf(root.getPackageName()),target=p.getString("target","");
 if(target.isEmpty()){reset();return;}if(!session.isEmpty()&&!session.equals(target))reset();
 if(!pkg.equals(target)){
 if(p.getBoolean("redirect",true)&&!session.isEmpty()&&Rules.redirect(pkg)&&now-lastAd<7000){
 if(!pkg.equals(redirectPackage)){redirectPackage=pkg;redirectAt=now;redirectTries=0;Store.increment(this,"redirects");Store.log(this,"Redirect detected: "+pkg);}
 if(now-redirectAt>500&&redirectTries<2&&now-lastAction>1200){redirectTries++;lastAction=now;performGlobalAction(GLOBAL_ACTION_BACK);Store.log(this,"Redirect BACK "+redirectTries);}
 }else reset();return;}
 if(!redirectPackage.isEmpty()){Store.log(this,"Returned to selected application");redirectPackage="";}
 inspect(root,s,0);if(s.password){reset();return;}
 if(!s.marker){if(!session.isEmpty()&&now-lastAd>1800){if(pending){Store.increment(this,"closed");Store.log(this,"Ad marker disappeared (estimated success)");}reset();}return;}
 if(session.isEmpty()){session=pkg;began=now;Store.increment(this,"seen");Store.log(this,"Ad marker found: "+pkg);}lastAd=now;
 if(s.countdown||s.close==null){stable=0;lastCandidate="";return;}
 if(s.key.equals(lastCandidate))stable++;else{lastCandidate=s.key;stable=1;closedCandidate=false;}
 if(!Rules.eligible(s.marker,s.countdown,true,stable,now-began)||now-lastAction<1800||attempts>=5)return;
 if(p.getBoolean("backFirst",true)&&!backTried){backTried=true;attempts++;lastAction=now;pending=true;performGlobalAction(GLOBAL_ACTION_BACK);Store.log(this,"BACK: explicit close control visible");return;}
 if(closedCandidate)return;closedCandidate=true;attempts++;lastAction=now;pending=true;
 AccessibilityNodeInfo click=AccessibilityNodeInfo.obtain(s.close);boolean ok=false;
 try{for(int i=0;i<3&&click!=null;i++){if(click.isClickable()&&click.isEnabled()&&click.performAction(AccessibilityNodeInfo.ACTION_CLICK)){ok=true;break;}AccessibilityNodeInfo parent=click.getParent();click.recycle();click=parent;}}finally{if(click!=null)click.recycle();}
 if(ok){Store.log(this,"Accessible close click accepted");return;}
 Rect b=new Rect();s.close.getBoundsInScreen(b);Path path=new Path();path.moveTo(b.exactCenterX(),b.exactCenterY());
 boolean accepted=dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,60)).build(),null,null);
 Store.log(this,"Close gesture accepted="+accepted);
 }finally{if(s.close!=null)s.close.recycle();root.recycle();}
 }
}
