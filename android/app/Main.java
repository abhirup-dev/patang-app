package demo.patangphone;
import android.app.*;
import android.content.*;
import android.os.*;
import android.media.projection.*;
import android.widget.*;
import android.view.*;
public class Main extends Activity {
 static volatile String status="Not sharing";
 static volatile boolean active;
 CheckBox longer; TextView info;Button go,stop;
 Handler h=new Handler(Looper.getMainLooper());
 Runnable refresh=new Runnable(){public void run(){
  info.setText(status);longer.setEnabled(!active);go.setEnabled(!active);stop.setEnabled(active);h.postDelayed(this,400);
 }};
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 TextView add(LinearLayout l,String t,int size){
  TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(0xffe5e3ee);v.setPadding(0,dp(5),0,dp(10));l.addView(v);return v;
 }
 public void onCreate(Bundle b){
  super.onCreate(b);
  ScrollView sc=new ScrollView(this);sc.setBackgroundColor(0xff101017);
  LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(24),dp(60),dp(24),dp(55));sc.addView(l);
  add(l,"Patang Live",36).setTypeface(null,1);
  add(l,"Share one app",23).setTypeface(null,1);
  add(l,"Patang sends selected screen images to your Mac over Tailscale and TLS. The assistant can view them and point with a kite. Only you can tap.",17);
  add(l,"Use a public page. Every visible tab, message or password in the shared app could be captured. No sound. Images expire on the Mac after 30 minutes.",16);
  add(l,"Choose A single app, then the app to share. Stop from here or Android’s sharing controls.",16);
  longer=new CheckBox(this);longer.setText("Long session · 20 minutes instead of 3");longer.setTextSize(16);longer.setTextColor(0xffe5e3ee);l.addView(longer);
  longer.setOnCheckedChangeListener((b2,on)->go.setText(on?"Share for up to 20 minutes":"Share for up to 3 minutes"));
  go=new Button(this);go.setText("Share for up to 3 minutes");go.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff58389b));go.setTextColor(-1);
  go.setOnClickListener(v->{if(!active)startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),1);});l.addView(go);
  stop=new Button(this);stop.setText("Stop sharing");stop.setOnClickListener(v->stopService(new Intent(this,Guide.class)));l.addView(stop);
  info=add(l,"",16);info.setTextColor(0xff86e4c8);
  add(l,"Receiver   "+Local.HOST+"  /  TLS 18765",13);setContentView(sc);
 }
 public void onResume(){super.onResume();h.post(refresh);}
 public void onPause(){h.removeCallbacks(refresh);super.onPause();}
 protected void onActivityResult(int req,int code,Intent data){
  super.onActivityResult(req,code,data);
  if(code==RESULT_OK && data!=null){
   status="Starting…";startForegroundService(new Intent(this,Guide.class).putExtra("consent",data).putExtra("minutes",longer.isChecked()?20:3));
   longer.setChecked(false);
  } else status="Cancelled. No images sent.";
 }
}
