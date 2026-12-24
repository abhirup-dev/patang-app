package demo.patangphone;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
public class Guide extends Service {
 MediaProjection mp;VirtualDisplay display;ImageReader reader;WindowManager wm;
 Kite kite;TextView badge;WindowManager.LayoutParams lp;
 int width,height,side,sw,sh,seq,sent,errors;
 boolean visible=true,granted;volatile boolean done;
 String id=java.util.UUID.randomUUID().toString(),reason="Stopped";
 Handler h=new Handler(Looper.getMainLooper());
 ExecutorService worker=Executors.newSingleThreadExecutor();
 AtomicBoolean busy=new AtomicBoolean();
 volatile Link link;
 long lastSent,deadline,lastImage;
 int[] previous,current;
 int goalX,goalY;
 android.animation.ValueAnimator flight;
 public IBinder onBind(Intent i){return null;}
 public int onStartCommand(Intent i,int flags,int request){
  if(i==null||"stop".equals(i.getAction())){end("Stopped");return START_NOT_STICKY;}
  if(mp!=null)return START_NOT_STICKY;
  try{begin(i);}catch(Exception e){end("Could not start: "+e.getClass().getSimpleName());}
  return START_NOT_STICKY;
 }
 void end(String why){done=true;reason=why;stopSelf();}
 void begin(Intent i){
  NotificationManager nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel("guide","Screen sharing",NotificationManager.IMPORTANCE_LOW));
  startForeground(1,new Notification.Builder(this,"guide").setSmallIcon(android.R.drawable.ic_menu_view)
    .setContentTitle("Sharing screen images with your Mac").setContentText("Tap to stop Patang Live").setOngoing(true)
    .setContentIntent(PendingIntent.getService(this,0,new Intent(this,Guide.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)).build());
  mp=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,i.getParcelableExtra("consent"));
  wm=getSystemService(WindowManager.class);Rect r=wm.getMaximumWindowMetrics().getBounds();sw=r.width();sh=r.height();
  width=Math.min(720,sw);height=width*sh/sw;side=Math.round(58*getResources().getDisplayMetrics().density);
  Main.active=true;Main.status="Connecting to Mac…";
  mp.registerCallback(new MediaProjection.Callback(){
   public void onStop(){if(!done)end("Android stopped sharing");}
   public void onCapturedContentVisibilityChanged(boolean v){visible=v;if(!v){previous=null;hide();if(badge!=null)badge.setVisibility(View.GONE);}else if(badge!=null)badge.setVisibility(View.VISIBLE);}
  },h);
  granted=Settings.canDrawOverlays(this);
  if(granted){
   badge=new TextView(this);badge.setText("  Connecting · Stop  ");badge.setTextColor(Color.WHITE);badge.setTextSize(14);badge.setBackgroundColor(0xff991534);badge.setPadding(6,16,6,16);
   badge.setOnClickListener(v->end("Stopped"));
   WindowManager.LayoutParams b=new WindowManager.LayoutParams(-2,-2,2038,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
   b.gravity=Gravity.BOTTOM|Gravity.START;b.y=side;
   try{wm.addView(badge,b);}catch(RuntimeException ex){badge=null;granted=false;}
  }
  reader=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,3);
  display=mp.createVirtualDisplay("Patang Live",width,height,getResources().getDisplayMetrics().densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,h);
  int minutes=i.getIntExtra("minutes",3)==20?20:3;
  deadline=SystemClock.elapsedRealtime()+minutes*60000L;
  h.postDelayed(this::tick,350);
  h.postDelayed(()->end("Session limit reached"),minutes*60000L);
 }
 void updateBadge(long remaining){
  if(badge==null||done)return;
  String state=errors>0?"Reconnecting":sent>0?"Live on Mac":"Connecting";
  badge.setText(String.format(java.util.Locale.ROOT,"  %s %d:%02d · Stop  ",state,remaining/60000,remaining/1000%60));
 }
 void tick(){
  if(done)return;
  long remaining=deadline-SystemClock.elapsedRealtime();
  if(remaining<=0){end("Session limit reached");return;}
  updateBadge(remaining);
  h.postDelayed(this::tick,500);
  try(Image img=reader.acquireLatestImage()){
   if(!visible||busy.get())return;
   if(img==null && SystemClock.elapsedRealtime()-lastSent<1400)return;
   Bitmap bitmap=null;
   int[] sample=null;
   if(img!=null){
    Image.Plane plane=img.getPlanes()[0];
    int stride=plane.getRowStride()/plane.getPixelStride();
    ByteBuffer buf=plane.getBuffer();
    sample=new int[Changes.W*Changes.H];
    for(int j=0;j<Changes.H;j++)for(int k=0;k<Changes.W;k++){
     int pos=(2*j+1)*height/(2*Changes.H)*plane.getRowStride()+(2*k+1)*width/(2*Changes.W)*plane.getPixelStride();
     sample[j*32+k]=Color.rgb(buf.get(pos)&255,buf.get(pos+1)&255,buf.get(pos+2)&255);
    }
    current=sample;
    if(kite!=null)colorKite();
    if(SystemClock.elapsedRealtime()-lastImage>=5000||Changes.changed(previous,sample)){
    Bitmap raw=Bitmap.createBitmap(stride,height,Bitmap.Config.ARGB_8888);
    raw.copyPixelsFromBuffer(plane.getBuffer());
    bitmap=Bitmap.createBitmap(raw,0,0,width,height);
    if(bitmap!=raw)raw.recycle();
    }else if(SystemClock.elapsedRealtime()-lastSent<950)return;
   }
   lastSent=SystemClock.elapsedRealtime();
   final Bitmap capture=bitmap;busy.set(true);int n=++seq;
   final int[] grid=sample;
   worker.execute(()->post(capture,n,grid));
  }catch(Exception e){end("Capture error: "+e.getClass().getSimpleName());}
 }
 void post(Bitmap b,int n,int[] grid){
  try{
   if(done)return;
   if(link==null)link=new Link();
   ByteArrayOutputStream out=new ByteArrayOutputStream();
   if(b!=null)b.compress(Bitmap.CompressFormat.JPEG,72,out);
   if(done)return;
   String reply=link.send(out.toByteArray(),id,n,granted);
   h.post(()->{
    if(done)return;
    errors=0;if(b!=null){sent++;previous=grid;lastImage=SystemClock.elapsedRealtime();}
    updateBadge(Math.max(0,deadline-SystemClock.elapsedRealtime()));
    Main.status="Mac received "+sent+" frames · No local recording";

    if(!visible||!granted||reply==null||!reply.matches("[0-9]{1,4} [0-9]{1,4}")){hide();return;}
    String[] parts=reply.split(" ");
    int x=Integer.parseInt(parts[0]),y=Integer.parseInt(parts[1]);
    if(x<=1000 && y<=1000)point(x*sw/1000,y*sh/1000);
   });
  }catch(Exception e){h.post(()->{
   if(done)return;hide();Main.status="Mac unavailable: "+e.getClass().getSimpleName();
   errors++;
   updateBadge(Math.max(0,deadline-SystemClock.elapsedRealtime()));
   if(errors>=3)end("Mac connection failed");
  });}finally{if(b!=null)b.recycle();busy.set(false);}
 }
 void hide(){
  if(flight!=null){flight.cancel();flight=null;}
  if(kite!=null){wm.removeView(kite);kite=null;}
 }
 void colorKite(){
  kite.contrast(current,(goalY+side/2)*64/sh*32+(goalX+side/2)*32/sw);
 }
 void point(int cx,int cy){
  if(!Settings.canDrawOverlays(this))return;
  int tx=Math.max(0,Math.min(sw-side,cx-side/2));
  int ty=Math.max(0,Math.min(sh-side,cy-side*11/10));
  if(kite!=null && tx==goalX && ty==goalY)return;
  goalX=tx;goalY=ty;
  if(kite==null){
   kite=new Kite(this);
   lp=new WindowManager.LayoutParams(side,side,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
   lp.gravity=Gravity.TOP|Gravity.LEFT;lp.x=tx;lp.y=ty;
   try{wm.addView(kite,lp);}catch(RuntimeException ex){kite=null;end("Overlay unavailable");return;}
  }else{
   if(flight!=null)flight.cancel();
   int sx=lp.x,sy=lp.y;
   float length=(float)Math.max(1,Math.hypot(tx-sx,ty-sy));
   flight=android.animation.ValueAnimator.ofFloat(0,1);
   flight.setDuration(450);
   flight.addUpdateListener(anim->{
    if(kite==null||done)return;
    float f=(float)anim.getAnimatedValue();
    float drift=(float)(Math.sin(2*Math.PI*f)*Math.sin(Math.PI*f)*Math.min(side*.6,length*.15));
    lp.x=Math.max(0,Math.min(sw-side,Math.round(sx+(tx-sx)*f-(ty-sy)/length*drift)));
    lp.y=Math.max(0,Math.min(sh-side,Math.round(sy+(ty-sy)*f+(tx-sx)/length*drift)));
    wm.updateViewLayout(kite,lp);
   });
   flight.start();
  }
  colorKite();
 }
 public void onDestroy(){
  done=true;h.removeCallbacksAndMessages(null);hide();
  if(badge!=null)wm.removeView(badge);
  if(display!=null)display.release();if(reader!=null)reader.close();if(mp!=null)mp.stop();
  worker.shutdownNow();
  Main.active=false;Main.status=reason+". Mac received "+sent+" frames. No video saved.";
  android.widget.Toast.makeText(this,Main.status,android.widget.Toast.LENGTH_LONG).show();
  super.onDestroy();
 }
}
