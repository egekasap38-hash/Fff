package com.blackman.adai;

import android.accessibilityservice.*;
import android.content.*;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.os.*;
import android.view.Display;
import android.view.accessibility.*;
import java.util.concurrent.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

public class AdService extends AccessibilityService {
    private final Handler h=new Handler(Looper.getMainLooper());
    private final ExecutorService visionWorker=Executors.newSingleThreadExecutor();
    private String session="",lastCandidate="",redirectPackage="",visualTarget="",trackedTarget="",homePackage="";
    private long began,lastAd,lastAction,redirectAt,backAt,targetEnteredAt,lastWindowChangeAt,lastEventScanAt;
    private int stable,attempts,redirectTries;
    private boolean backTried,pending,closedCandidate,nodeGestureTried;
    private volatile boolean visionBusy,stopped;
    private TextRecognizer recognizer;
    private YoloSkipDetector yolo;
    private long lastShot,visualSeen,visualClick,visionErrorAt,lastCountdownAt;
    private int vx=-1,vy=-1,visualMatches,visualAttempts,lastCountdown=-1;
    private boolean countdownConfirmed;
    private long lastDiagnostic, lastAdFrame, rewardWaitUntil, actionGeneration;
    private int noEvidenceFrames;
    private void diagnostic(String msg){long now=SystemClock.elapsedRealtime();if(now-lastDiagnostic>2500){lastDiagnostic=now;Store.log(this,msg);}}

    private void clearVision(){
        vx=vy=-1;visualMatches=visualAttempts=0;visualSeen=visualClick=0;
        lastCountdown=-1;lastCountdownAt=0;countdownConfirmed=false;visualTarget="";
    }
    private void visualError(String msg){
        long now=SystemClock.elapsedRealtime();
        if(now-visionErrorAt>10000){visionErrorAt=now;Store.log(this,msg);}
    }
    private boolean observeCountdown(String raw){
        int value=Vision.countdownValue(raw);long now=SystemClock.elapsedRealtime();
        if(value>=0){
            if(lastCountdown>=0&&value<lastCountdown&&lastCountdown-value<=3&&now-lastCountdownAt<=4000)
                countdownConfirmed=true;
            lastCountdown=value;lastCountdownAt=now;
        }
        return countdownConfirmed;
    }
    private boolean isSupportedForeground(String pkg){
        if(pkg==null||pkg.isEmpty())return false;
        if(pkg.equals(getPackageName()))return Store.prefs(this).getBoolean("demoMode",false);
        if(pkg.equals(homePackage)||pkg.equals("com.android.systemui")||pkg.equals("com.android.settings")
            ||pkg.equals("com.android.permissioncontroller")||pkg.equals("com.google.android.permissioncontroller")
            ||pkg.equals("com.android.packageinstaller")||pkg.equals("com.google.android.packageinstaller"))return false;
        String lower=pkg.toLowerCase(java.util.Locale.ROOT);
        return !lower.contains("inputmethod")&&!lower.contains("keyboard");
    }
    private void resolveHomePackage(){
        try{
            Intent home=new Intent(Intent.ACTION_MAIN);home.addCategory(Intent.CATEGORY_HOME);
            android.content.pm.ResolveInfo info=getPackageManager().resolveActivity(home,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            homePackage=info==null||info.activityInfo==null?"":info.activityInfo.packageName;
        }catch(Throwable ignored){homePackage="";}
    }
    private int currentAdState(String pkg,int window){
        SharedPreferences p=Store.prefs(this);
        if(stopped||!p.getBoolean("enabled",false)||!p.getBoolean("vision",true)||!isSupportedForeground(pkg))return -1;
        AccessibilityNodeInfo root=getRootInActiveWindow();if(root==null)return -1;
        Scan q=new Scan();q.rules=RuleStore.forPackage(this,pkg);
        try{
            if(root.getWindowId()!=window||!pkg.equals(String.valueOf(root.getPackageName())))return -1;
            inspect(root,q,0,pkg);
            finishScan(q);
            if(q.password)return -1;
            return (q.marker?1:0)|(q.countdown?2:0)|(q.closeConfirmation?4:0)|(q.rewardWarning?8:0);
        }finally{
            if(q.close!=null)q.close.recycle();
            if(q.confirmClose!=null)q.confirmClose.recycle();
            if(q.stay!=null)q.stay.recycle();
            root.recycle();
        }
    }
    private boolean currentSafe(String pkg,int window){return currentAdState(pkg,window)>=0;}
    private void requestVision(String pkg,int window){
        long now=SystemClock.elapsedRealtime();
        long scanGap=session.isEmpty()?1800L:900L;
        if(stopped||visionBusy||now-lastShot<scanGap||!Store.prefs(this).getBoolean("vision",true))return;
        if(!pkg.equals(visualTarget)){clearVision();visualTarget=pkg;}
        final long generation=actionGeneration;
        visionBusy=true;lastShot=now;
        try{
            takeScreenshot(Display.DEFAULT_DISPLAY,visionWorker,new TakeScreenshotCallback(){
                @Override public void onFailure(int code){
                    h.post(()->{visionBusy=false;visualError("Screenshot failed: "+code);});
                }
                @Override public void onSuccess(ScreenshotResult result){
                    Bitmap copy=null;
                    try(HardwareBuffer buffer=result.getHardwareBuffer()){
                        Bitmap hardware=Bitmap.wrapHardwareBuffer(buffer,result.getColorSpace());
                        if(hardware!=null){try{copy=hardware.copy(Bitmap.Config.ARGB_8888,false);}finally{hardware.recycle();}}
                    }catch(RuntimeException ex){
                        if(copy!=null)copy.recycle();
                        h.post(()->{visionBusy=false;visualError("Screenshot image error: "+ex.getClass().getSimpleName());});
                        return;
                    }
                    final Bitmap image=copy;
                    h.post(()->processScreenshot(pkg,window,now,generation,image));
                }
            });
        }catch(RuntimeException e){visionBusy=false;visualError("Screenshot unavailable: "+e.getClass().getSimpleName());}
    }
    private void processScreenshot(String pkg,int window,long capturedAt,long generation,Bitmap image){
        if(image==null){visionBusy=false;return;}
        if(generation!=actionGeneration||!currentSafe(pkg,window)){image.recycle();visionBusy=false;return;}
        try{
            if(recognizer==null)recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            recognizer.process(InputImage.fromBitmap(image,0)).addOnCompleteListener(task->{
                try{
                    Text recognized=task.isSuccessful()?task.getResult():null;
                    String raw=recognized==null?"":recognized.getText();
                    int timer=Vision.countdownValue(raw);
                    int liveState=currentAdState(pkg,window);
                    if(liveState<0||SystemClock.elapsedRealtime()-capturedAt>5000){
                        image.recycle();visionBusy=false;clearVision();return;
                    }
                    if(generation!=actionGeneration){image.recycle();visionBusy=false;return;}
                    final boolean closeDialog=Vision.closeConfirmation(raw)||((liveState&4)!=0);
                    final boolean keepReward=closeDialog&&(Rules.rewardWarning(raw)||((liveState&8)!=0));
                    final boolean observed=observeCountdown(raw);
                    boolean evidence=((liveState&1)!=0)||Vision.adContext(raw,image);
                    final Vision.Hit textSkip=Vision.textAction(recognized,image.getWidth(),image.getHeight(),true,false,false);
                    final Vision.Hit textClose=Vision.textAction(recognized,image.getWidth(),image.getHeight(),false,false,false);
                    boolean explicit=false;
                    if(recognized!=null)for(Text.TextBlock block:recognized.getTextBlocks())for(Text.Line line:block.getLines())
                        explicit|=Rules.explicitAdAction(line.getText());
                    final boolean active=closeDialog||evidence||explicit||(observed&&SystemClock.elapsedRealtime()-lastCountdownAt<5000&&!session.isEmpty());
                    if(active){lastAdFrame=SystemClock.elapsedRealtime();noEvidenceFrames=0;}
                    else noEvidenceFrames++;
                    if(!closeDialog&&(timer>0||(liveState&2)!=0)){
                        diagnostic("WAIT_TIMER: seconds="+timer+" node="+((liveState&2)!=0));
                        image.recycle();visionBusy=false;return;
                    }
                    if(!active){
                        diagnostic("NO_AD_EVIDENCE: OCR="+(recognized!=null)+" lines="+(recognized==null?0:recognized.getTextBlocks().size()));
                        image.recycle();visionBusy=false;return;
                    }
                    if(!closeDialog&&SystemClock.elapsedRealtime()<rewardWaitUntil){
                        image.recycle();visionBusy=false;return;
                    }
                    final Text ocrResult=recognized;
                    visionWorker.execute(()->{
                        Vision.Hit hit=null;boolean skipCandidate=false;String hitSource="";
                        try{
                            if(closeDialog){
                                hit=Vision.textAction(ocrResult,image.getWidth(),image.getHeight(),false,true,keepReward);
                                hitSource=keepReward?"OCR_REWARD_CONTINUE":"OCR_CONFIRM_CLOSE";
                            }else{
                                hit=textSkip;skipCandidate=hit!=null;if(hit!=null)hitSource="OCR_SKIP_TEXT";
                                if(hit==null){hit=textClose;if(hit!=null)hitSource="OCR_CLOSE_TEXT";}
                                boolean installLanding=Vision.installLandingLayout(image);
                                if(hit==null&&!installLanding&&Store.prefs(this).getBoolean("yolo",true)&&yolo!=null){
                                    hit=yolo.findSkipButton(image);skipCandidate=hit!=null;if(hit!=null)hitSource="YOLO_SKIP";
                                }
                                if(hit==null){hit=Vision.findSkipIcon(image);skipCandidate=hit!=null;if(hit!=null)hitSource="DOUBLE_CHEVRON_SKIP";}
                                if(hit==null){hit=Vision.findCloseIcon(image);if(hit!=null)hitSource="X_ICON";}
                                if(hit==null){hit=Vision.find(image);if(hit!=null)hitSource="LEGACY_X_TEMPLATE";}
                                if(Vision.touchesCTA(ocrResult,hit)){hit=null;hitSource="";}
                            }
                        }catch(Throwable t){visualError("Vision detector error: "+t.getClass().getSimpleName());}
                        final Vision.Hit found=hit;final boolean foundSkip=skipCandidate;final String foundSource=hitSource;
                        h.post(()->{
                            try{
                                int current=currentAdState(pkg,window);
                                if(generation!=actionGeneration||current<0||SystemClock.elapsedRealtime()-capturedAt>5000)return;
                                if(!closeDialog&&((current&2)!=0||(current&4)!=0))return;
                                if(found!=null)handleVision(pkg,found,closeDialog,foundSkip,keepReward,foundSource);
                                else diagnostic(closeDialog?"DIALOG_NO_ACTION":"AD_NO_SAFE_BUTTON");
                            }finally{image.recycle();visionBusy=false;}
                        });
                    });
                }catch(Throwable t){
                    image.recycle();visionBusy=false;visualError("OCR pipeline error: "+t.getClass().getSimpleName());
                }
            });
        }catch(RuntimeException e){
            image.recycle();visionBusy=false;visualError("OCR unavailable: "+e.getClass().getSimpleName());
        }
    }
    private void handleVision(String pkg,Vision.Hit hit,boolean closeConfirmation,boolean skipCandidate,boolean keepReward,String hitSource){
        long now=SystemClock.elapsedRealtime();
        if(!pkg.equals(visualTarget)){clearVision();visualTarget=pkg;}
        if(Math.abs(hit.x-vx)<=16&&Math.abs(hit.y-vy)<=16&&now-visualSeen<5500)visualMatches++;
        else{visualMatches=1;visualAttempts=0;visualClick=0;closedCandidate=false;}
        vx=hit.x;vy=hit.y;visualSeen=now;
        if(session.isEmpty()){
            session=pkg;began=now;Store.increment(this,"seen");Store.log(this,"Visual ad evidence confirmed: "+pkg);
        }
        lastAd=now;
        if(visualMatches<2||now-lastAction<1600||visualAttempts>=2||(visualClick>0&&now-visualClick<5000))return;
        SharedPreferences prefs=Store.prefs(this);
        if(!closeConfirmation&&!skipCandidate&&hit.score<1000&&visualAttempts>0&&prefs.getBoolean("backFirst",true)&&!backTried){
            backTried=true;backAt=now;attempts++;lastAction=now;pending=true;
            sendBack();
            Store.log(this,"BACK first: visual ad evidence confirmed; waiting before X fallback");
            return;
        }
        if(!closeConfirmation&&!skipCandidate&&backTried&&now-backAt<900)return;
        visualAttempts++;attempts++;visualClick=lastAction=now;pending=true;closedCandidate=true;nodeGestureTried=true;actionGeneration++;noEvidenceFrames=0;
        if(keepReward){rewardWaitUntil=now+8000;pending=false;Store.log(this,"REWARD_WARNING: continuing until ad is ready");}
        Path path=new Path();path.moveTo(hit.x,hit.y);
        boolean accepted=dispatchGesture(new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path,0,65)).build(),null,null);
        Store.log(this,"Tap source="+hitSource+" type="+(keepReward?"REWARD_CONTINUE":skipCandidate?"SKIP":"CLOSE")+" at="+hit.x+","+hit.y+" score="+Math.round(hit.score)+" accepted="+accepted);
    }

    private final Runnable tick=new Runnable(){
        public void run(){
            try{scan();}catch(RuntimeException e){Store.log(AdService.this,"scan error: "+e.getClass().getSimpleName());}
            h.postDelayed(this,session.isEmpty()?1000:350);
        }
    };
    @Override protected void onServiceConnected(){
        stopped=false;Store.prefs(this).edit().putBoolean("connected",true).apply();
        Store.log(this,"Service connected");\n        AdbController.getInstance(this).startDiscovery(null);
        resolveHomePackage();
        try{yolo=new YoloSkipDetector(this);if(yolo.isReady()&&Store.prefs(this).getBoolean("vision",true)&&Store.prefs(this).getBoolean("yolo",true))yolo.warmUp();else Store.log(this,"YOLO unavailable or disabled; OCR/template fallback active");}
        catch(Throwable t){Store.log(this,"YOLO init unavailable: "+t.getClass().getSimpleName());}
        h.removeCallbacks(tick);h.post(tick);
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        if(e==null)return;
        int type=e.getEventType();
        long now=SystemClock.elapsedRealtime();
        boolean windowEvent=type==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED||type==AccessibilityEvent.TYPE_WINDOWS_CHANGED;
        if(windowEvent||(type==AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED&&now-lastWindowChangeAt>800))
            lastWindowChangeAt=now;
        boolean relevant=windowEvent||type==AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            ||(!session.isEmpty()&&(type==AccessibilityEvent.TYPE_VIEW_SCROLLED||type==AccessibilityEvent.TYPE_VIEW_CLICKED));
        if(relevant&&now-lastEventScanAt>=350){
            lastEventScanAt=now;h.removeCallbacks(tick);h.post(tick);
        }
    }
    @Override public void onInterrupt(){reset();}
    @Override public boolean onUnbind(Intent i){stop();return super.onUnbind(i);}
    @Override public void onDestroy(){
        stop();visionWorker.shutdownNow();
        if(recognizer!=null)try{recognizer.close();}catch(Throwable ignored){}
        if(yolo!=null)yolo.close();
        super.onDestroy();
    }
    private void stop(){
        stopped=true;h.removeCallbacks(tick);
        Store.prefs(this).edit().putBoolean("connected",false).putString("foreground","").apply();reset();targetEnteredAt=0;
    }
    private void reset(){
        session=lastCandidate=redirectPackage="";
        began=lastAd=lastAction=redirectAt=backAt=lastWindowChangeAt=0;
        stable=attempts=redirectTries=0;backTried=pending=closedCandidate=nodeGestureTried=false;
        clearVision();actionGeneration++;noEvidenceFrames=0;lastAdFrame=0;rewardWaitUntil=0;
    }

    private static final class Scan {
        boolean marker,countdown,password,customCoordinate,closeConfirmation,skipCandidate,rewardWarning;
        AccessibilityNodeInfo close,confirmClose,stay;
        int score,confirmScore,visited,customX=-1,customY=-1;
        String key="";
        java.util.List<RuleStore.Rule> rules=java.util.Collections.emptyList();
    }
    private void finishScan(Scan s){
        if(!s.closeConfirmation)return;
        s.marker=true;s.skipCandidate=false;
        AccessibilityNodeInfo choice=s.rewardWarning?s.stay:s.confirmClose;
        if(choice!=null){
            if(s.close!=null)s.close.recycle();
            s.close=AccessibilityNodeInfo.obtain(choice);
            Rect b=new Rect();choice.getBoundsInScreen(b);
            s.key=(s.rewardWarning?"reward-continue:":"close-confirmation:")+b.flattenToString();
            s.score=1200;
        }else{
            if(s.close!=null)s.close.recycle();
            s.close=null;s.key="";s.score=0;
        }
    }
    private void inspect(AccessibilityNodeInfo n,Scan s,int depth,String pkg){
        if(n==null||depth>35||s.visited++>1600)return;
        if(n.isPassword()){s.password=true;return;}
        if(n.isVisibleToUser()){
            String t=Rules.norm(n.getText()),d=Rules.norm(n.getContentDescription());
            String id=Rules.norm(n.getViewIdResourceName()),cls=Rules.norm(n.getClassName());
            boolean sdk=Rules.sdkMarker(id,cls);
            boolean custom=RuleStore.matches(s.rules,id,t,d);
            boolean closePrompt=Rules.closeConfirmationPrompt(t)||Rules.closeConfirmationPrompt(d);
            if(closePrompt){s.closeConfirmation=true;s.marker=true;}
            if(Rules.rewardWarning(t)||Rules.rewardWarning(d)){s.rewardWarning=true;s.closeConfirmation=true;}
            if(n.isEnabled()&&(Rules.stayLabel(t)||Rules.stayLabel(d))){
                Rect sb=new Rect();n.getBoundsInScreen(sb);
                int w=getResources().getDisplayMetrics().widthPixels, hh=getResources().getDisplayMetrics().heightPixels;
                if(sb.width()>0&&sb.height()>0&&sb.width()<w*.50f&&sb.height()<hh*.18f&&sb.centerY()>hh*.25f&&sb.centerY()<hh*.80f){
                    if(s.stay==null||n.isClickable()){if(s.stay!=null)s.stay.recycle();s.stay=AccessibilityNodeInfo.obtain(n);}
                }
            }
            s.marker|=Rules.adMarker(t)||Rules.adMarker(d)||Rules.adId(id)||sdk||custom||Rules.explicitAdAction(t)||Rules.explicitAdAction(d);
            s.countdown|=Rules.countdown(t)||Rules.countdown(d);
            boolean confirmChoice=Rules.closeConfirmationButton(t)||Rules.closeConfirmationButton(d);
            if(n.isEnabled()&&confirmChoice&&!Rules.stayLabel(t)&&!Rules.stayLabel(d)){
                Rect cb=new Rect();n.getBoundsInScreen(cb);
                int sw=getResources().getDisplayMetrics().widthPixels,sh=getResources().getDisplayMetrics().heightPixels;
                long ca=(long)Math.max(0,cb.width())*Math.max(0,cb.height()),sa=(long)sw*sh;
                boolean valid=ca>0&&ca<sa/3&&cb.width()<sw*.75f&&cb.height()<sh*.30f
                    &&cb.left>=0&&cb.top>=0&&cb.right<=sw&&cb.bottom<=sh;
                int cs=n.isClickable()?1210:1200;
                if(valid&&cs>s.confirmScore){
                    if(s.confirmClose!=null)s.confirmClose.recycle();
                    s.confirmClose=AccessibilityNodeInfo.obtain(n);s.confirmScore=cs;
                }
            }
            boolean skip=Rules.skipLabel(t)||Rules.skipLabel(d);
            boolean label=skip||Rules.closeLabel(t)||Rules.closeLabel(d)||Rules.closeId(id);
            if(n.isEnabled()&&(label||custom)&&!Rules.dangerousLabel(t)&&!Rules.dangerousLabel(d)){
                Rect b=new Rect();n.getBoundsInScreen(b);
                int w=getResources().getDisplayMetrics().widthPixels,hh=getResources().getDisplayMetrics().heightPixels;
                long area=(long)Math.max(0,b.width())*Math.max(0,b.height()),screen=(long)w*hh;
                boolean small=area>0&&area<screen/3&&b.width()<w*.55f&&b.height()<hh*.30f;
                boolean edge=b.centerY()<hh*.30f||b.centerY()>hh*.72f||b.centerX()>w*.78f||b.centerX()<w*.12f;
                boolean explicitId=Rules.closeId(id);
                boolean adText=t.contains("ad")||t.contains("reklam")||d.contains("ad")||d.contains("reklam");
                int score=skip?160:(explicitId?130:(custom?120:(adText?105:(edge?85:0))));
                if(n.isClickable())score+=10;
                if(small&&(explicitId||custom||adText||edge)&&score>s.score
                    &&b.centerX()>=0&&b.centerX()<w&&b.centerY()>=0&&b.centerY()<hh){
                    if(s.close!=null)s.close.recycle();
                    s.close=AccessibilityNodeInfo.obtain(n);s.score=score;s.skipCandidate=skip;
                    s.key=id+":"+t+":"+d+":"+b.flattenToString();
                }
            }
        }
        for(int i=0;i<n.getChildCount()&&s.visited<1600;i++){
            AccessibilityNodeInfo c=n.getChild(i);
            if(c!=null){try{inspect(c,s,depth+1,pkg);}finally{c.recycle();}}
        }
    }
    private void sendBack(){\n        AdbController.getInstance(this).sendBack(() -> performGlobalAction(GLOBAL_ACTION_BACK));\n    }\n\n    private void scan(){
        SharedPreferences p=Store.prefs(this);
        if(!p.getBoolean("enabled",false)){
            reset();targetEnteredAt=0;trackedTarget="";
            p.edit().putString("foreground","").apply();return;
        }
        AccessibilityNodeInfo root=getRootInActiveWindow();if(root==null)return;
        Scan s=new Scan();
        try{
            long now=SystemClock.elapsedRealtime();
            String pkg=String.valueOf(root.getPackageName());
            if(!isSupportedForeground(pkg)){
                if(!pkg.equals(trackedTarget)){reset();trackedTarget=pkg;targetEnteredAt=0;}
                p.edit().putString("foreground","").apply();return;
            }
            if(!pkg.equals(trackedTarget)){
                if(p.getBoolean("redirect",true)&&!session.isEmpty()&&pending&&Rules.redirect(pkg)&&now-lastAd<10000){
                    if(!pkg.equals(redirectPackage)){
                        redirectPackage=pkg;redirectAt=now;redirectTries=0;
                        Store.increment(this,"redirects");Store.log(this,"Ad redirect detected: "+pkg);
                    }
                    if(now-redirectAt>500&&redirectTries<2&&now-lastAction>1100){
                        redirectTries++;lastAction=now;sendBack();
                        Store.log(this,"Redirect BACK "+redirectTries);
                    }
                    return;
                }
                if(!session.isEmpty()&&pending&&now-lastAction>1000){
                    if(backTried){Store.increment(this,"closed");Store.log(this,"BACK dismissed the ad and left its overlay");}
                    else Store.log(this,"Ad flow left foreground app after close action");
                }
                reset();trackedTarget=pkg;targetEnteredAt=0;lastWindowChangeAt=now;
                p.edit().putString("foreground",pkg).apply();
                Store.log(this,"Foreground app detected: "+pkg);
            }
            if(targetEnteredAt==0){targetEnteredAt=now;lastWindowChangeAt=now;}
            if(!redirectPackage.isEmpty()){Store.log(this,"Returned to foreground application");redirectPackage="";}
            s.rules=RuleStore.forPackage(this,pkg);
            inspect(root,s,0,pkg);
            finishScan(s);
            if(s.password){reset();return;}
            if(!s.closeConfirmation&&now<rewardWaitUntil)return;
            if(s.countdown&&!s.closeConfirmation){
                if(s.marker){lastAd=now;lastAdFrame=now;noEvidenceFrames=0;}
                stable=0;lastCandidate="";
                diagnostic("WAIT_NODE_COUNTDOWN");requestVision(pkg,root.getWindowId());return;
            }
            if(s.marker){
                if(session.isEmpty()){
                    session=pkg;began=now;Store.increment(this,"seen");Store.log(this,"Ad marker / app-specific rule found: "+pkg);
                }
                lastAd=now;lastAdFrame=now;noEvidenceFrames=0;
                if(s.close==null&&!s.closeConfirmation){
                    float[] coord=RuleStore.coordinate(s.rules);
                    if(coord!=null){
                        int w=getResources().getDisplayMetrics().widthPixels,hh=getResources().getDisplayMetrics().heightPixels;
                        s.customCoordinate=true;s.customX=Math.round(coord[0]*w);s.customY=Math.round(coord[1]*hh);
                        s.key="custom-coordinate:"+s.customX+":"+s.customY;
                    }
                }
                if(s.close==null&&!s.customCoordinate){
                    stable=0;lastCandidate="";requestVision(pkg,root.getWindowId());return;
                }
                if(s.key.equals(lastCandidate))stable++;else{lastCandidate=s.key;stable=1;closedCandidate=false;nodeGestureTried=false;attempts=0;backTried=false;}
                if(attempts>=5){requestVision(pkg,root.getWindowId());return;}
                if(closedCandidate){
                    if(!nodeGestureTried&&!s.customCoordinate&&s.close!=null&&now-lastAction>=1600){
                        Rect retryBounds=new Rect();s.close.getBoundsInScreen(retryBounds);
                        Path retryPath=new Path();retryPath.moveTo(retryBounds.exactCenterX(),retryBounds.exactCenterY());
                        boolean retryAccepted=dispatchGesture(new GestureDescription.Builder()
                            .addStroke(new GestureDescription.StrokeDescription(retryPath,0,65)).build(),null,null);
                        nodeGestureTried=true;attempts++;lastAction=now;pending=true;actionGeneration++;noEvidenceFrames=0;
                        Store.log(this,"Node click had no verified effect; gesture retry accepted="+retryAccepted);
                    }
                    requestVision(pkg,root.getWindowId());return;
                }
                if(!Rules.eligible(true,false,true,stable,now-began)||now-lastAction<1600)return;
                if(!s.closeConfirmation&&!s.skipCandidate&&s.customCoordinate&&p.getBoolean("backFirst",true)&&!backTried){
                    backTried=true;backAt=now;attempts++;lastAction=now;pending=true;
                    sendBack();Store.log(this,"BACK first: ad evidence confirmed; waiting before close-button fallback");
                    return;
                }
                if(!s.closeConfirmation&&!s.skipCandidate&&backTried&&now-backAt<900)return;
                if(closedCandidate)return;
                closedCandidate=true;attempts++;lastAction=now;pending=true;actionGeneration++;noEvidenceFrames=0;
                if(s.rewardWarning){rewardWaitUntil=now+8000;pending=false;}
                if(s.customCoordinate){
                    Path path=new Path();path.moveTo(s.customX,s.customY);
                    boolean accepted=dispatchGesture(new GestureDescription.Builder()
                        .addStroke(new GestureDescription.StrokeDescription(path,0,65)).build(),null,null);
                    nodeGestureTried=true;
                    Store.log(this,"Custom coordinate tap "+s.customX+","+s.customY+" accepted="+accepted);
                    return;
                }
                if(s.closeConfirmation)Store.log(this,s.rewardWarning?"REWARD_WARNING: continue viewing":"Close-confirmation: explicit close");
                AccessibilityNodeInfo click=AccessibilityNodeInfo.obtain(s.close);boolean ok=false;
                try{
                    for(int i=0;i<3&&click!=null;i++){
                        if(click.isClickable()&&click.isEnabled()&&click.performAction(AccessibilityNodeInfo.ACTION_CLICK)){ok=true;break;}
                        AccessibilityNodeInfo parent=click.getParent();click.recycle();click=parent;
                    }
                }finally{if(click!=null)click.recycle();}
                if(ok){nodeGestureTried=false;Store.log(this,"Accessible close click accepted; verifying next frames");return;}
                Rect b=new Rect();s.close.getBoundsInScreen(b);Path path=new Path();path.moveTo(b.exactCenterX(),b.exactCenterY());
                boolean accepted=dispatchGesture(new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(path,0,65)).build(),null,null);
                nodeGestureTried=true;
                Store.log(this,"Close gesture accepted="+accepted);
            }else{
                if(!session.isEmpty()&&pending&&now-lastAction>5500&&now-lastAdFrame>5000&&noEvidenceFrames>=2&&!visionBusy){
                    Store.increment(this,"closed");Store.log(this,"Estimated close: two non-ad OCR frames after action");reset();return;
                }
                boolean splashWindow=now-targetEnteredAt<5500;
                boolean recentWindow=now-lastWindowChangeAt<2500;
                boolean smallTree=s.visited<90&&now-lastShot>3500;
                boolean unknownScreenProbe=now-lastShot>(session.isEmpty()?5000:900);
                if(splashWindow||recentWindow||smallTree||unknownScreenProbe)requestVision(pkg,root.getWindowId());
                if(!session.isEmpty()&&now-lastAd>18000&&!visionBusy&&noEvidenceFrames>=2)reset();
            }
        }finally{
            if(s.close!=null)s.close.recycle();
            if(s.confirmClose!=null)s.confirmClose.recycle();
            if(s.stay!=null)s.stay.recycle();
            root.recycle();
        }
    }
}
