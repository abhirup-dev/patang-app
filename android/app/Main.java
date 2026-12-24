package demo.patangphone;
import android.app.*;
import android.content.*;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.view.*;
import android.widget.*;

public class Main extends Activity {
 static volatile String status="Ready";
 static volatile boolean active,recording;
 private CheckBox longer;
 private Button targets;
 private String targetPackage, targetName;
 private void chooseApp(){
  android.content.pm.PackageManager pm=getPackageManager();
  java.util.Map<String,String> apps=new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
  Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
  for(android.content.pm.ResolveInfo entry:pm.queryIntentActivities(launcher,0)){
   String pkg=entry.activityInfo.packageName;
   if(pkg.equals(getPackageName()))continue;
   String name=entry.loadLabel(pm).toString();
   if(apps.containsKey(name)&&!pkg.equals(apps.get(name)))name+=" ("+pkg+")";
   apps.put(name,pkg);
  }
  LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
  EditText filter=new EditText(this);filter.setHint("Search apps");filter.setSingleLine();box.addView(filter);
  ListView list=new ListView(this);box.addView(list,-1,dp(340));
  ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new java.util.ArrayList<>(apps.keySet()));
  list.setAdapter(adapter);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Choose an app").setView(box).setNegativeButton("Cancel",null).create();
  filter.addTextChangedListener(new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){adapter.getFilter().filter(s);}
   public void afterTextChanged(android.text.Editable s){}
  });
  list.setOnItemClickListener((parent,v,pos,id)->{
   targetName=adapter.getItem(pos);
   targetPackage=apps.get(targetName);
   getSharedPreferences("recorder",MODE_PRIVATE).edit().putString("target",targetPackage).putString("name",targetName).apply();
   targets.setText("App · "+targetName+"  ▾");
   dialog.dismiss();h.removeCallbacks(refresh);refresh.run();
  });
  dialog.show();
 }
 private TextView info,last;
 private Button go,stop,record,more;
 private boolean checking,resumed;
 private final Handler h=new Handler(Looper.getMainLooper());
 private final Runnable refresh=new Runnable(){public void run(){
  info.setText(status);
  String saved=getSharedPreferences("recorder",MODE_PRIVATE).getString("last","");
  last.setText(saved);last.setVisibility(active||saved.isEmpty()||!(status.startsWith("Saved on phone")||status.equals("Ready"))?View.GONE:View.VISIBLE);
  longer.setEnabled(!active&&!checking);go.setEnabled(!active&&!checking);more.setEnabled(!active&&!checking);
  if(record!=null){record.setEnabled(!checking);targets.setEnabled(!checking);}
  stop.setVisibility(active?View.VISIBLE:View.GONE);
  stop.setText(recording?"■  Stop & save":"Stop live sharing");
  if(record!=null){
   targets.setVisibility(active?View.GONE:View.VISIBLE);
   record.setVisibility(active?View.GONE:View.VISIBLE);
   record.setText(targetPackage.isEmpty()?"Choose app":Touches.instance==null?"Set up "+targetName+" recording":"Record "+targetName+" on phone");
  }
  h.postDelayed(this,400);
 }};
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private TextView add(LinearLayout l,String text,int size){
  TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(0xffe5e3ee);
  v.setPadding(0,dp(6),0,dp(10));l.addView(v);return v;
 }
 private Button button(LinearLayout l,String text,int color){
  Button v=new Button(this);v.setAllCaps(false);v.setText(text);v.setTextColor(-1);
  v.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));
  l.addView(v,-1,dp(58));return v;
 }
 private void checkMac(){
  if(checking||active)return;
  checking=true;status="Checking Mac connection…";
  new Thread(()->{
   boolean ok;
   try{new Link().checkReceiver();ok=true;}catch(Exception e){ok=false;}
   final boolean reachable=ok;
   h.post(()->{
    checking=false;
    if(isFinishing()||isDestroyed())return;
    if(!reachable){
     status="Mac offline · No sharing started. No video saved.";
     if(resumed)new AlertDialog.Builder(this).setTitle("Mac offline")
      .setMessage("Live sharing needs the Mac receiver. To save a guide on this phone, use Record on this phone.")
      .setPositiveButton("OK",null).show();
    }else if(resumed&&!active){
     status="Mac connected · Select one app to stream";capture(1);
    }else status="Sharing cancelled";
   });
  }).start();
 }
 private void capture(int request){
  if(!active)startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),request);
 }
 public void onCreate(Bundle b){
  super.onCreate(b);
  ScrollView sc=new ScrollView(this);sc.setBackgroundColor(0xff101017);
  LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(22),dp(54),dp(22),dp(50));sc.addView(l);
  add(l,"Patang Live",32).setTypeface(null,1);
  info=add(l,"",16);info.setTextColor(0xff86e4c8);
  stop=button(l,"■  Stop & save",0xffc32442);
  stop.setOnClickListener(v->stopService(new Intent(this,recording?Record.class:Guide.class)));
  if(Build.VERSION.SDK_INT>=34){
   add(l,"Record on this phone",22).setTypeface(null,1);
   SharedPreferences prefs=getSharedPreferences("recorder",MODE_PRIVATE);
   targetPackage=prefs.getString("target","");
   targetName=prefs.getString("name","Choose app");
   targets=button(l,"App · "+targetName+"  ▾",0xff303142);
   targets.setOnClickListener(v->chooseApp());
   add(l,"Enable Patang Live recorder in Accessibility, then return here and tap Record. Choose Share one app and select the app above. Avoid private screens.",15);
   record=button(l,"Record "+targetName,0xff6142bb);
   record.setOnClickListener(v->{
    if(targetPackage.isEmpty()){chooseApp();return;}
    if(Touches.instance==null)startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
    else capture(2);
   });
   add(l,"REC + touch count means silent video and touch positions are saved locally. Tap the red Stop & save button to finish. Leaving that app or reaching 90 seconds also ends the recording.",15);
  }
  last=add(l,"",14);last.setTextColor(0xffb0c7f3);
  more=button(l,"Stream to Mac · No recording  ▾",0xff303142);
  LinearLayout live=new LinearLayout(this);live.setOrientation(1);l.addView(live);
  live.setVisibility(Build.VERSION.SDK_INT>=34?View.GONE:View.VISIBLE);
  more.setOnClickListener(v->{
   boolean show=live.getVisibility()==View.GONE;
   live.setVisibility(show?View.VISIBLE:View.GONE);
   more.setText(show?"Hide live sharing  ▴":"Stream to Mac · No recording  ▾");
  });
  add(live,"Live sharing only · No video saved",18);
  add(live,"Send screen images to your Mac over Tailscale and TLS. The assistant can view them and point with a kite. Use a public page. Visible messages, passwords or photos could be captured. No audio. Images expire on the Mac after 30 minutes.",15);
  longer=new CheckBox(this);longer.setText("Share for 20 minutes instead of 3");live.addView(longer);
  go=button(live,"Share live for 3 minutes",0xff444961);
  longer.setOnCheckedChangeListener((v,on)->go.setText(on?"Share live for 20 minutes":"Share live for 3 minutes"));
  go.setOnClickListener(v->checkMac());
  add(live,"Receiver   "+Local.HOST+"  /  TLS 18765",13);setContentView(sc);
 }
 public void onResume(){super.onResume();resumed=true;refresh.run();}
 public void onPause(){resumed=false;h.removeCallbacks(refresh);super.onPause();}
 protected void onActivityResult(int req,int code,Intent data){
  super.onActivityResult(req,code,data);
  if(req==2){
   if(code==RESULT_OK&&data!=null&&Touches.instance!=null){
    status="Starting local recording…";
    startForegroundService(new Intent(this,Record.class).putExtra("consent",data).putExtra("target",targetPackage).putExtra("name",targetName));
   }else{
    status="Recording cancelled";
    if(Touches.instance!=null)Touches.instance.disableSelf();
   }
  }else if(req==1&&code==RESULT_OK&&data!=null){
   status="Starting live sharing…";startForegroundService(new Intent(this,Guide.class).putExtra("consent",data).putExtra("minutes",longer.isChecked()?20:3));
   longer.setChecked(false);
  }else status="Cancelled. No images sent.";
 }
}
