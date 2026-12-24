package demo.patangphone;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.media.MediaRecorder;
import android.media.projection.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;

public class Record extends Service {
 private final Handler h=new Handler(Looper.getMainLooper());
 private MediaProjection projection;
 private VirtualDisplay display;
 private MediaRecorder video;
 private WindowManager wm;
 private TextView badge;
 private LinearLayout controls;
 private WindowManager overlayManager;
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private void showControls(){
  // The recorder already has an accessibility service. Its overlay does not
  // depend on a second user grant for drawing over other apps.
  overlayManager=Touches.instance.getSystemService(WindowManager.class);
  controls=new LinearLayout(this);
  controls.setGravity(Gravity.CENTER_VERTICAL);
  controls.setPadding(dp(10),dp(3),dp(3),dp(3));
  android.graphics.drawable.GradientDrawable panel=new android.graphics.drawable.GradientDrawable();
  panel.setColor(0xff191b27);panel.setCornerRadius(dp(14));panel.setStroke(dp(1),0xff828696);
  controls.setBackground(panel);
  badge=new TextView(this);badge.setTextColor(Color.WHITE);badge.setTextSize(13);
  badge.setMinWidth(dp(102));badge.setPadding(0,0,dp(8),0);controls.addView(badge);
  Button save=new Button(this);save.setAllCaps(false);save.setText("■  Stop & save");
  save.setTextSize(14);save.setTypeface(null,1);save.setTextColor(Color.WHITE);
  save.setMinHeight(dp(52));save.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xffc22140));
  save.setOnClickListener(v->{v.setEnabled(false);end("Stopped");});controls.addView(save);
  WindowManager.LayoutParams lp=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
   WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
  lp.gravity=Gravity.BOTTOM|Gravity.START;lp.x=dp(8);lp.y=dp(84);
  overlayManager.addView(controls,lp);
 }
 private File movie,log;
 private final StringBuilder rows=new StringBuilder("ms,x,y,request_lag_ms,screen_width,screen_height\n");
 private long start;
 private Rect screen;
 private boolean visible;
 private final StringBuilder ui=new StringBuilder("ms,event,dx,dy,fromIndex,toIndex\n");
 void uiEvent(android.view.accessibility.AccessibilityEvent e){
  if(done||!visible||e.getEventTime()<start)return;
  int type=e.getEventType();
  ui.append(e.getEventTime()-start).append(',').append(android.view.accessibility.AccessibilityEvent.eventTypeToString(type))
   .append(',').append(e.getScrollDeltaX()).append(',').append(e.getScrollDeltaY())
   .append(',').append(e.getFromIndex()).append(',').append(e.getToIndex()).append('\n');
 }
 private boolean started,done;
 private String reason="Stopped";
 boolean ready;
 String targetPackage, targetName;
 int delegations,count;
 public IBinder onBind(Intent i){return null;}
 public int onStartCommand(Intent i,int flags,int token){
  if(i==null||"stop".equals(i.getAction()))end("Stopped");
  else if(!started&&!done){
   try{begin(i);}catch(Exception ex){end("Start failed: "+ex.getClass().getSimpleName());}
  }
  return START_NOT_STICKY;
 }
 private void begin(Intent i)throws Exception{
  getSystemService(NotificationManager.class).createNotificationChannel(
   new NotificationChannel("record","Local recording",NotificationManager.IMPORTANCE_LOW));
  startForeground(2,new Notification.Builder(this,"record")
   .setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("Patang · Recording video and gestures")
   .setContentText("Tap to stop").setOngoing(true)
   .setContentIntent(PendingIntent.getService(this,2,new Intent(this,Record.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)).build());
  if(Main.active||Touches.instance==null){end("Recorder unavailable");return;}
  targetPackage=i.getStringExtra("target");
  targetName=i.getStringExtra("name");
  if(targetPackage==null||targetPackage.isEmpty()){end("Choose an app first");return;}
  Main.active=true;Main.recording=true;
  projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,i.getParcelableExtra("consent",Intent.class));
  projection.registerCallback(new MediaProjection.Callback(){
   public void onStop(){end("Sharing stopped");}
   public void onCapturedContentVisibilityChanged(boolean visible){Record.this.visible=visible;if(!visible&&ready)h.postDelayed(()->{if(!Record.this.visible)end("App hidden");},350);}
   public void onCapturedContentResize(int w,int h){if(w>h)end("Portrait only");}
  },h);
  wm=getSystemService(WindowManager.class);
  screen=wm.getMaximumWindowMetrics().getBounds();
  int width=720,height=16*Math.round(width*screen.height()/(16f*screen.width()));
  File dir=getExternalFilesDir(null);
  if(dir==null)throw new IOException();
  String name="guide-"+System.currentTimeMillis();
  movie=new File(dir,name+".mp4"); log=new File(dir,name+".csv");
  video=new MediaRecorder(this);
  video.setVideoSource(MediaRecorder.VideoSource.SURFACE);
  video.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
  video.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
  video.setVideoSize(width,height);
  video.setVideoFrameRate(15);
  video.setVideoEncodingBitRate(4500000);
  video.setOutputFile(movie);
  video.setOnErrorListener((r,w,x)->end("Encoder error"));
  video.prepare();
  display=projection.createVirtualDisplay("Patang guide",width,height,getResources().getDisplayMetrics().densityDpi,
   DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,video.getSurface(),null,h);
  if(display==null)throw new IOException();
  video.start();
  start=SystemClock.uptimeMillis();started=true;
  showControls();
  Touches.instance.attach(this);
  h.postDelayed(()->end("90 second limit"),90000);
  h.postDelayed(()->{if(!ready)end(targetName+" not detected");},15000);
  tick();
 }
 private void tick(){
  if(done)return;
  Main.status=(ready?"REC · "+count+" touches":"Waiting for "+targetName)+" · "+(90-(SystemClock.uptimeMillis()-start)/1000)+"s · Stop";
  int seconds=(int)Math.max(0,90-(SystemClock.uptimeMillis()-start)/1000);
  badge.setText(String.format(java.util.Locale.ROOT,"%s  %d:%02d\n%d touches",ready?"● REC":"Wait",seconds/60,seconds%60,count));
  h.postDelayed(this::tick,400);
 }
 void touch(long down,float x,float y,long dispatchLag){
  if(done||!ready||!visible||down<start)return;
  Rect bounds=new Rect();
  if(controls!=null&&controls.getGlobalVisibleRect(bounds)){
   int[] origin=new int[2];controls.getLocationOnScreen(origin);
   bounds.offsetTo(origin[0],origin[1]);
   if(bounds.contains((int)x,(int)y))return;
  }
  rows.append(down-start).append(',').append(Math.round(x)).append(',').append(Math.round(y))
   .append(',').append(dispatchLag).append(',').append(screen.width()).append(',').append(screen.height()).append('\n');count++;
 }
 void end(String why){
  if(done)return;
  done=true;reason=why;stopSelf();
 }
 public void onDestroy(){
  done=true;h.removeCallbacksAndMessages(null);
  if(controls!=null&&controls.isAttachedToWindow())overlayManager.removeViewImmediate(controls);
  if(Touches.instance!=null)Touches.instance.finish();
  boolean saved=false,logged=false;
  if(started){
   try{video.stop();saved=true;}catch(RuntimeException ex){reason="No usable video";}
   try(FileWriter out=new FileWriter(log);FileWriter events=new FileWriter(log.getAbsolutePath()+".ui")){
    out.write(rows.toString());events.write(ui.toString());logged=true;
   }
   catch(IOException ex){logged=false;reason="Gesture log failed";}
  }
  if(display!=null)display.release();
  if(video!=null)video.release();
  if(projection!=null)projection.stop();
  Main.recording=false;Main.active=false;
  Main.status=saved?(logged?"Saved on phone · "+count+" touches":"Video saved · Gesture log failed"):"Recording failed · "+reason;
  if(saved)getSharedPreferences("recorder",MODE_PRIVATE).edit().putString("last",
    "Last saved · "+movie.getName()+"\n"+count+" touches · "+delegations+" delegated · "+reason).apply();
  Toast.makeText(this,Main.status,Toast.LENGTH_LONG).show();
  super.onDestroy();
 }
}
