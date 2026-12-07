package local.tv.hue;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
 private String initialLanguage;
 @Override protected void attachBaseContext(android.content.Context base){initialLanguage=base.getSharedPreferences("app_language",0).getString("language","");super.attachBaseContext(AppLanguage.wrap(base));}
 static final String OPEN_WIZARD="open_native_wizard";
 private TextView status;
 private MainMenuFooter footer;
 private TextView stateSummary;private Button onButton,offButton,setupButton;
 private TextView setupHint;private long statusGeneration;
 private boolean statusReading;
 private String previousSyncState="";
 private int focusedButton;
 private final android.os.Handler refreshHandler=new android.os.Handler(android.os.Looper.getMainLooper());
 private final Runnable refreshTick=new Runnable(){public void run(){refreshStatus();refreshHandler.postDelayed(this,5000);}};
 private boolean busy;
 private static final int WIZARD_REQUEST=104;
 private String wizardPriorPower="";
 private final java.util.ArrayList<Button> buttons=new java.util.ArrayList<>();
 private final java.util.concurrent.ExecutorService apiWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
 private final java.util.concurrent.ExecutorService statusWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
 @Override public void onCreate(Bundle state) {
  super.onCreate(state);
  focusedButton=state==null?0:state.getInt("focused_button",0);
  wizardPriorPower=state==null?"":state.getString("wizard_prior_power","");
  Diagnostics.init(this);
  String installedVersion="unknown";
  try{installedVersion=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
  catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
  Diagnostics.event("lifecycle","create","version="+installedVersion+" sdk="+android.os.Build.VERSION.SDK_INT);
  LinearLayout panel=new MenuLayout(this);
  panel.setOrientation(LinearLayout.VERTICAL);
  panel.setGravity(android.view.Gravity.CENTER);
  panel.setPadding(60,24,60,24);
  panel.setBackgroundColor(Color.rgb(25,38,65));
  TextView title=new TextView(this);
  String appTitle="Ambilight + Hue · "+DirectText.get(this,"native_mode");
  title.setText(appTitle);
  title.setTextSize(26);
  title.setTextColor(Color.WHITE);
  panel.addView(title);
  TextView intro=new TextView(this);
  intro.setTextColor(Color.WHITE);intro.setText(DirectText.get(this,"native_intro"));panel.addView(intro);
  stateSummary=new TextView(this);stateSummary.setTextColor(Color.WHITE);stateSummary.setTextSize(17);panel.addView(stateSummary);
  TextView description=new TextView(this);
  description.setText(Strings.get(this,"restore"));
  description.setTextColor(Color.LTGRAY); description.setTextSize(18);
  description.setPadding(0,12,0,24); panel.addView(description);
  LinearLayout grid=new MenuLayout(this);grid.setOrientation(LinearLayout.VERTICAL);panel.addView(grid,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout topRow=new MenuLayout(this);LinearLayout bottomRow=new MenuLayout(this);grid.addView(topRow);grid.addView(bottomRow);
  Button on=button(topRow,Strings.get(this,"on"));
  onButton=on;
  on.setOnClickListener(v -> sync(true));
  Button off=button(topRow,Strings.get(this,"off"));
  offButton=off;
  off.setOnClickListener(v -> sync(false));
  Button setup=setupButton=button(bottomRow,SetupStrings.get(this,"setup"));
  setup.setEnabled(!UiStatus.paired(this));
  setup.setOnClickListener(v -> {if(directBusy()){status.setText(DirectText.get(this,"busy"));return;}focusedButton=2;startActivity(new Intent(this,LightsActivity.class));});
  button(bottomRow,Strings.get(this,"back")).setOnClickListener(v->finish());
  setupHint=new TextView(this);
  setupHint.setText("ⓘ "+FeatureStrings.get(this,"native_setup_stop_first"));
  setupHint.setTextColor(Color.LTGRAY);
  setupHint.setVisibility(android.view.View.GONE);
  panel.addView(setupHint);
  status=new TextView(this); status.setTextColor(Color.WHITE); status.setTextSize(16);
  status.setPadding(0,20,0,0); panel.addView(status);
  android.widget.ScrollView scroll=new android.widget.ScrollView(this);
  scroll.setFillViewport(true); scroll.addView(panel);
  LinearLayout screen=new MenuLayout(this);screen.setOrientation(LinearLayout.VERTICAL);screen.setBackgroundColor(Color.rgb(25,38,65));
  screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  footer=new MainMenuFooter(this);screen.addView(footer,new LinearLayout.LayoutParams(-1,-2));
  setContentView(screen); restoreMenuFocus();
  if(getIntent().getBooleanExtra(OPEN_WIZARD,false)){
   if(state==null)openNativeWizard();
  }else command(getIntent());
 }
 private boolean directBusy(){return RootSyncService.sessionActive()||RootSessionGate.busy()||RootRecovery.pending(this);}
 private void openNativeWizard(){
  if(directBusy()){status.setText(DirectText.get(this,"busy"));return;}
  if(busy)return;busy=true;for(Button b:buttons)b.setEnabled(false);
  apiWorker.execute(()->{try{String power=new TvApiClient(this).getPower();if(!"On".equals(power)&&!"Off".equals(power))throw new java.io.IOException("Unknown synchronization state");runOnUiThread(()->{if(isFinishing()||isDestroyed())return;wizardPriorPower=power;busy=false;for(Button b:buttons)b.setEnabled(true);try{startActivityForResult(new Intent().setComponent(new ComponentName("org.droidtv.alhuewizard","org.droidtv.alhuewizard.ALHueWizardActivity")),WIZARD_REQUEST);}catch(RuntimeException e){wizardPriorPower="";status.setText(Strings.get(this,"wizard_missing"));}});}catch(Exception e){String id=Diagnostics.id();Diagnostics.error(id,"wizard.capture.error",e);runOnUiThread(()->{if(isDestroyed())return;busy=false;for(Button b:buttons)b.setEnabled(true);status.setText(Strings.get(this,"request_failed",e.getClass().getSimpleName(),id));});}});
 }
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=WIZARD_REQUEST||wizardPriorPower.isEmpty())return;String prior=wizardPriorPower;wizardPriorPower="";long token=generation.incrementAndGet();busy=true;for(Button b:buttons)b.setEnabled(false);apiWorker.execute(()->{try{restoreWizardPower(prior,token);for(int seconds:new int[]{3,7,12,20})observer.schedule(()->{if(generation.get()!=token)return;try{restoreWizardPower(prior,token);}catch(Exception e){Diagnostics.error("wizard","wizard.recheck.error",e);}},seconds,java.util.concurrent.TimeUnit.SECONDS);}catch(Exception e){String id=Diagnostics.id();Diagnostics.error(id,"wizard.restore.error",e);runOnUiThread(()->status.setText(Strings.get(this,"request_failed",e.getClass().getSimpleName(),id)));}finally{runOnUiThread(()->{if(isDestroyed())return;busy=false;for(Button b:buttons)b.setEnabled(true);refreshStatus();if(getIntent().getBooleanExtra(OPEN_WIZARD,false))finish();});}});}
 private void restoreWizardPower(String prior,long token)throws Exception{if(generation.get()!=token)return;TvApiClient api=new TvApiClient(this);String current=api.getPower();if(!prior.equals(current)&&generation.get()==token){String id=Diagnostics.id();Diagnostics.event(id,"wizard.restore.begin","desired="+prior+" observed="+current);api.setPower("On".equals(prior),()->notifyNative("On".equals(prior),id));Diagnostics.event(id,"wizard.restore.complete","desired="+prior);}}

 private String directSummary(){String s=RootSyncService.state();if("starting".equals(s))return "\n"+DirectText.get(this,"starting");if("waiting".equals(s))return "\n"+DirectText.get(this,"resume_waiting");if("running".equals(s))return "\n"+DirectText.get(this,"running");if("recovery".equals(s))return "\n"+DirectText.get(this,"recovery");return "";}
 private void refreshStatus(){if(busy||statusReading||isDestroyed())return;statusReading=true;long token=++statusGeneration;statusWorker.execute(()->{String power=FeatureStrings.get(this,"unknown");if(UiStatus.paired(this))try{power=new TvApiClient(this).getPower();}catch(Exception e){Diagnostics.error("status","power.read.failed",e);}String ambilight=FeatureStrings.get(this,"unknown"),ambilightObserved="unknown";if(UiStatus.paired(this))try{String al=new TvApiClient(this).getAmbilightPower();ambilightObserved=al;ambilight="On".equals(al)?"✓ "+FeatureStrings.get(this,"state_on"):"Off".equals(al)?"✕ "+FeatureStrings.get(this,"state_off"):ambilight;}catch(Exception e){Diagnostics.error("status","ambilight.read.failed",e);}String value=power;String nativeState=UiStatus.nativeActiveValue();String snapshot=value+"/"+nativeState+"/"+ambilightObserved;if(!snapshot.equals(previousSyncState)){previousSyncState=snapshot;Diagnostics.event("status","sync.state.changed","saved="+value+" native_active="+nativeState+" ambilight="+ambilightObserved);}String summary=DirectText.get(this,"native_bridge_configuration")+": "+UiStatus.configuredBridge(this)+"\n"+FeatureStrings.get(this,"tv_pairing")+": "+(UiStatus.paired(this)?"✓ "+FeatureStrings.get(this,"stored"):"✕ "+FeatureStrings.get(this,"not_ready"))+"\n"+FeatureStrings.get(this,"switch")+": "+("On".equals(value)?FeatureStrings.get(this,"state_on"):"Off".equals(value)?FeatureStrings.get(this,"state_off"):value)+"\n"+FeatureStrings.get(this,"ambilight")+": "+ambilight+"\n"+UiStatus.nativeActiveLabel(this,nativeState)+directSummary();runOnUiThread(()->{statusReading=false;if(isDestroyed()||busy||token!=statusGeneration)return;stateSummary.setText(UiColors.summary(this,summary));
 boolean recoveryPending=getSharedPreferences("native_setup_recovery",0).contains("snapshot");
 boolean setupAllowed=recoveryPending||((!UiStatus.paired(this)||"Off".equals(value))&&!"true".equals(nativeState));
 setupButton.setEnabled(setupAllowed);
 setupHint.setVisibility(!recoveryPending&&("On".equals(value)||"true".equals(nativeState))?android.view.View.VISIBLE:android.view.View.GONE);
 onButton.setText(UiColors.marks(("On".equals(value)?"✓ ":"")+Strings.get(this,"on")));offButton.setText(UiColors.marks(("Off".equals(value)?"✓ ":"")+Strings.get(this,"off")));onButton.setTextColor("On".equals(value)?UiColors.GREEN:Color.WHITE);offButton.setTextColor("Off".equals(value)?UiColors.RED:Color.WHITE);});});}
 @Override protected void onResume(){super.onResume();footer.refreshDeviceDetails();if(!initialLanguage.equals(getSharedPreferences("app_language",0).getString("language",""))){recreate();return;}if(RootRecovery.pending(this)&&!RootSessionGate.busy()){startActivity(new Intent(this,RootRecoveryActivity.class));return;}restoreMenuFocus();refreshStatus();refreshHandler.removeCallbacks(refreshTick);refreshHandler.postDelayed(refreshTick,5000);}
 @Override protected void onPause(){refreshHandler.removeCallbacks(refreshTick);super.onPause();}
 private void restoreMenuFocus(){final int target=focusedButton;getWindow().getDecorView().post(()->{if(!busy&&target>=0&&target<buttons.size()){buttons.get(target).requestFocus();}});}
 @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putInt("focused_button",focusedButton);state.putString("wizard_prior_power",wizardPriorPower);}
 private Button button(LinearLayout panel,String text) {
  Button b=new Button(this);b.setFocusableInTouchMode(true);b.setText(text);b.setAllCaps(false);
  b.setGravity(android.view.Gravity.CENTER);
  b.setPadding(24,0,24,0);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,110,1);lp.setMargins(8,8,8,8);
  final int index=buttons.size();
  MenuStyle.apply(b);b.setOnFocusChangeListener((v,hasFocus)->{if(hasFocus&&!busy)focusedButton=index;});
  panel.addView(b,lp);buttons.add(b);return b;
 }
 private static final java.util.concurrent.ScheduledExecutorService observer=java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
 private static final java.util.concurrent.atomic.AtomicLong generation=new java.util.concurrent.atomic.AtomicLong();
 private void observe(String id,boolean desired,long token) {
  final android.content.Context app=getApplicationContext();
  for(int seconds:new int[]{2,10,30,60})observer.schedule(() -> {
   if(generation.get()!=token){Diagnostics.event(id,"observation.skipped","newer_request=true");return;}
   Diagnostics.event(id,"observation.begin","after_seconds="+seconds);
   Diagnostics.network(app,id);
   try {String saved=new TvApiClient(app,id).getPower();Diagnostics.event(id,"observation.result","after_seconds="+seconds+" saved="+saved+" matches_request="+((desired?"On":"Off").equals(saved))+" native_active="+UiStatus.nativeActiveValue()+" ambilight="+new TvApiClient(app,id).getAmbilightPower());}
   catch(Exception e){Diagnostics.error(id,"observation.error",e);}
  },seconds,java.util.concurrent.TimeUnit.SECONDS);
 }
 private void sync(boolean on) {
  if(SettingsBackup.hasInterruptedRestore(this)){startActivity(new Intent(this,BackupActivity.class));return;}
  if(directBusy()){status.setText(DirectText.get(this,"busy"));return;}
  if(on&&getSharedPreferences("native_setup_recovery",0).contains("snapshot")){status.setText(SetupStrings.get(this,"recovery"));startActivity(new Intent(this,LightsActivity.class));return;}
  if(busy){Diagnostics.event("ui","request.ignored","busy=true");return;}
  final String id=Diagnostics.id();final long token=generation.incrementAndGet();
  final long began=android.os.SystemClock.elapsedRealtime();
  Diagnostics.event(id,"request.begin","desired="+(on?"On":"Off"));Diagnostics.network(this,id);
  busy=true;for(Button b:buttons)b.setEnabled(false);
  statusGeneration++;
  status.setText(Strings.get(this,on?"starting":"stopping"));
  apiWorker.execute(() -> {
   String message;
   try {
    new TvApiClient(this,id).setPower(on,() -> notifyNative(on,id));
    observe(id,on,token);
    message=Strings.get(this,on?"on_ok":"off_ok");
   } catch(Exception e) {Diagnostics.error(id,"request.error",e);message=Strings.get(this,"request_failed",e.getClass().getSimpleName(),id);observe(id,on,token);}
   Diagnostics.event(id,"request.end","duration_ms="+(android.os.SystemClock.elapsedRealtime()-began));
   final String result=message;
   runOnUiThread(() -> {if(!isFinishing()&&!isDestroyed()){status.setText(result);for(Button b:buttons)b.setEnabled(b!=setupButton);busy=false;restoreMenuFocus();refreshStatus();}});
  });
 }
 private void notifyNative(boolean on,String id){
  Diagnostics.event(id,"native_service.notify.begin","desired="+(on?"On":"Off"));
  Intent service=new Intent().setComponent(new ComponentName("org.droidtv.alhuewizard","org.droidtv.ambihue.HueService"));
  service.setAction("org.droidtv.ambihue.HueService."+(on?"ALHUEON":"ALHUEOFF"));
  ComponentName component=android.os.Build.VERSION.SDK_INT>=26?startForegroundService(service):startService(service);
  if(component==null)throw new IllegalStateException("Native Hue service unavailable");
  Diagnostics.event(id,"native_service.notify.accepted","actual_light_sync=unverified");
 }
 private void command(Intent i) {
  String value=i.getStringExtra("sync");
  if("on".equals(value)) sync(true);
  if("off".equals(value)) sync(false);
 }
 @Override protected void onNewIntent(Intent i) {super.onNewIntent(i);setIntent(i);command(i);}
 @Override protected void onStart(){super.onStart();Diagnostics.event("lifecycle","start","");}
 @Override protected void onStop(){Diagnostics.event("lifecycle","stop","");super.onStop();}
 @Override protected void onDestroy(){Diagnostics.event("lifecycle","destroy","");refreshHandler.removeCallbacks(refreshTick);statusWorker.shutdown();apiWorker.shutdown();super.onDestroy();}
}
