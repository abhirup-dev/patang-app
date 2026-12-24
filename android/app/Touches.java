package demo.patangphone;

import android.accessibilityservice.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;

// All callbacks and recorder lifecycle work run on the main thread.
public class Touches extends AccessibilityService implements TouchInteractionController.Callback {
 static Touches instance;
 private final Handler h=new Handler(Looper.getMainLooper());
 private TouchInteractionController controller;
 private Record session;
 private boolean armed;
 private String foreground="";

 public void onServiceConnected(){
  controller=getTouchInteractionController(Display.DEFAULT_DISPLAY);
  instance=this;
  h.postDelayed(()->{if(session==null)disableSelf();},180000);
 }
 public void onAccessibilityEvent(AccessibilityEvent e){
  if(e.getPackageName()==null)return;
  String pkg=e.getPackageName().toString();
  if(e.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)foreground=pkg;
  if(session!=null&&session.targetPackage.equals(pkg)){
   foreground=pkg;
   arm();
   session.uiEvent(e);
  }
 }
 void attach(Record r){
  session=r;
  if(r.targetPackage.equals(foreground))arm();
 }
 private void arm(){
  if(armed)return;
  try{
   controller.registerCallback(getMainExecutor(),this);
   armed=true;
   AccessibilityServiceInfo info=getServiceInfo();
   info.flags|=AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE;
   setServiceInfo(info);
   session.ready=true;
  }catch(RuntimeException ex){session.end("Touch setup failed");}
 }
 void finish(){
  session=null;
  h.removeCallbacksAndMessages(null);
  if(armed){
   armed=false;
   try{controller.unregisterCallback(this);}catch(RuntimeException ignored){}
  }
  disableSelf();
 }
 public void onInterrupt(){if(session!=null)session.end("Interrupted");}
 public void onDestroy(){
  if(instance==this)instance=null;
  h.removeCallbacksAndMessages(null);
  if(session!=null)session.end("Accessibility stopped");
  super.onDestroy();
 }
 public void onMotionEvent(MotionEvent e){
  if(!armed||session==null||e.getActionMasked()!=MotionEvent.ACTION_DOWN)return;
  // Waiting for MOVE or UP can swallow short taps. Delegate before any logging.
  long down=e.getEventTime();
  float x=e.getRawX(),y=e.getRawY();
  long dispatchLag=SystemClock.uptimeMillis()-down;
  try{controller.requestDelegating();}
  catch(RuntimeException ex){session.end("Delegation failed");return;}
  if(session.targetPackage.equals(foreground))session.touch(down,x,y,dispatchLag);
 }
 public void onStateChanged(int state){
  if(state==TouchInteractionController.STATE_DELEGATING&&session!=null)session.delegations++;
 }
}
