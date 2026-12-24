package demo.patangphone;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

final class Kite extends View {
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final Path body=new Path(),panel=new Path(),thread=new Path();
 private int primary=0xffff147a,secondary=0xffffbd00;
 private boolean cool;
 Kite(Context context){
  super(context);
  body.moveTo(50,95);body.lineTo(14,49);body.lineTo(50,20);body.lineTo(86,49);body.close();
  panel.moveTo(50,95);panel.lineTo(50,20);panel.lineTo(86,49);panel.close();
  paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);
 }
 void contrast(int[] grid,int index){
  if(grid==null)return;
  int r=0,g=0,b=0;
  int row=Math.max(1,Math.min(62,index/32)),col=Math.max(1,Math.min(30,index%32));
  for(int j=-1;j<2;j++)for(int i=-1;i<2;i++){
   int c=grid[(row+j)*32+col+i];r+=Color.red(c);g+=Color.green(c);b+=Color.blue(c);
  }
  // Hysteresis avoids rapid palette flips on animated backgrounds.
  if(r-Math.min(g,b)>360)cool=true;
  else if(r-Math.min(g,b)<135)cool=false;
  primary=cool?0xff00e7ff:0xffff147a;secondary=cool?0xff5654ff:0xffffbd00;
  invalidate();
 }
 private void stroke(Canvas c,Path path,int color,float w){
  paint.setStyle(Paint.Style.STROKE);paint.setColor(color);paint.setStrokeWidth(w);c.drawPath(path,paint);
 }
 protected void onDraw(Canvas c){
  boolean moving=ValueAnimator.areAnimatorsEnabled();
  float t=moving?SystemClock.uptimeMillis()/1000f:0;
  float wave=(float)Math.sin(t*4);
  int ink=0xff1b1235;
  c.scale(getWidth()/100f,getHeight()/100f);
  c.rotate(6*wave,50,91);
  thread.reset();thread.moveTo(50,23);thread.cubicTo(25+12*wave,17,52,4,24+wave*11,3);
  stroke(c,thread,Color.WHITE,6);stroke(c,thread,ink,3);
  stroke(c,body,Color.WHITE,9);
  paint.setStyle(Paint.Style.FILL);paint.setColor(primary);c.drawPath(body,paint);
  paint.setColor(secondary);c.drawPath(panel,paint);stroke(c,body,ink,3.5f);
  c.drawLine(14,49,86,49,paint);c.drawLine(50,20,50,95,paint);
  paint.setStyle(Paint.Style.FILL);
  for(int x:new int[]{36,64}){
   paint.setColor(Color.WHITE);c.drawCircle(x,43,6,paint);
   paint.setColor(ink);
   if(moving && t%3.2f<.16f)c.drawLine(x-3,44,x+3,44,paint);
   else c.drawCircle(x+1,45,3.6f,paint);
  }
  if(moving)postInvalidateDelayed(40);
 }
}
