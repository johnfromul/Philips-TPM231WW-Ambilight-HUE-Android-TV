package local.tv.hue;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.ResultReceiver;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.CheckBox;
import android.widget.SeekBar;
import android.view.Gravity;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/** Experimental ROOT setup and bounded session control. */
public final class RootAreasActivity extends Activity {
 @Override protected void attachBaseContext(android.content.Context base){initialLanguage=base.getSharedPreferences("app_language",0).getString("language","");super.attachBaseContext(AppLanguage.wrap(base));}
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final ExecutorService nativeStatusWorker=Executors.newSingleThreadExecutor();
 private final List<String> areaIds=new ArrayList<>();
 private Spinner areas;
 private int lightRequest;
 private String loadedLightArea="";
 private Spinner bridgePicker;
 private final List<DirectBridgeProfiles.Profile> bridgeProfiles=new ArrayList<>();
 private boolean switchingBridge;
 private TextView status;
 private MainMenuFooter footer;
 private String initialLanguage;
 private boolean showingRecovery;
 private String lastSyncState="off";
 private static final int PAIR_TV=410;
 private Button load,start,stop,airSettings,openLights,pairTv,bridgeSetup;
 private TextView setupStatus,mainHelp;
 private boolean nativeSyncOn,nativeStatusReading;
 private boolean airAvailable,probing;
 private String zoneState="zones_pending";
 private ArrayAdapter<String> advancedOptions;
 private boolean nativeOptionBlocked;
 private LinearLayout lightRows;
 private LinearLayout mainPanel,lightsPanel;
 private int mainStatusIndex;
 private ScrollView screen;
 private Button lightsEntry;
 private int focusedAction=2;
 private Button[] actions;
 private AirWizardActivation airActivation;
 private boolean acceptAirActivation;
 private final List<CheckBox> lightChoices=new ArrayList<>();
 private final List<Integer> positions=new ArrayList<>();
 private final List<Spinner> brightness=new ArrayList<>();
 private final List<Integer> lightIds=new ArrayList<>();
 private SeekBar smoothing,gain;
 private TextView smoothingNotice;
 private String initialLights="",initialArea="";
 private final List<Button> positionButtons=new ArrayList<>();
 private final android.os.Handler stateHandler=new android.os.Handler(android.os.Looper.getMainLooper());
 private final Runnable nativeStatusRefresh=new Runnable(){
  @Override public void run(){
   refreshNativeStatus();
   stateHandler.postDelayed(this,5000);
  }
 };
 private final Runnable stateRefresh=new Runnable(){public void run(){String s=RootSyncService.state();boolean session=RootSyncService.sessionActive();updateDirectStart();updateAdvancedOptions();stop.setEnabled(session);refreshBridgePicker();refreshIndicators(s);if("starting".equals(s))status.setText(DirectText.get(RootAreasActivity.this,"starting"));else if("running".equals(s)&&!"running".equals(lastSyncState))status.setText("");else if("waiting".equals(s))status.setText(DirectText.get(RootAreasActivity.this,"resume_waiting"));else if("recovery".equals(s))status.setText(DirectText.get(RootAreasActivity.this,"recovery"));else if("error".equals(s))status.setText(DirectText.get(RootAreasActivity.this,RootSyncService.failureKey()));else if("off".equals(s)&&!"off".equals(lastSyncState))status.setText("");syncFocus();lastSyncState=s;stateHandler.postDelayed(this,1000);}};

 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  Diagnostics.init(this);
  try{
   android.content.pm.PackageInfo app=getPackageManager().getPackageInfo(getPackageName(),0);
   Diagnostics.event("app","app.open","version="+app.versionName+" api="+android.os.Build.VERSION.SDK_INT);
  }catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
  AirCapability.updateHelper(this);
  airAvailable=AirCapability.available(this);

  if(state!=null)focusedAction=state.getInt("focused_action",2);
  getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_FULLSCREEN|android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
  LinearLayout layout=new MenuLayout(this);
  layout.setOrientation(LinearLayout.VERTICAL);
  layout.setPadding(48,22,48,8);
  layout.setBackgroundColor(Color.rgb(25,38,65));
  TextView heading=new TextView(this);
  heading.setText("Ambilight + Hue · "+DirectText.get(this,"title"));
  heading.setTextColor(Color.WHITE);heading.setTextSize(26);layout.addView(heading);
  TextView help=mainHelp=new TextView(this);
  help.setText(DirectText.get(this,"area_help"));
  help.setTextColor(Color.WHITE);layout.addView(help);
  airSettings=new Button(this);
  airSettings.setText(DirectText.get(this,"air_setup"));
  MenuStyle.apply(airSettings);
  airSettings.setOnClickListener(v->{
   if(!airAvailable){probeZones();return;}
   if(directBusy()){status.setText(DirectText.get(this,"busy"));return;}
   startActivity(new android.content.Intent(this,AirSetupActivity.class));
  });
  bridgePicker=new Spinner(this);MenuStyle.apply(bridgePicker);layout.addView(bridgePicker);
  bridgeSetup=new Button(this);bridgeSetup.setText(DirectText.get(this,"bridge_manage"));
  bridgeSetup.setOnClickListener(v->{if(!directBusy())startActivity(new android.content.Intent(this,LightsActivity.class).putExtra("direct_bridge_setup",true));});
  setupStatus=new TextView(this);setupStatus.setTextColor(Color.WHITE);setupStatus.setGravity(Gravity.CENTER_HORIZONTAL);layout.addView(setupStatus);
  mainPanel=layout;
  lightsPanel=new MenuLayout(this);lightsPanel.setOrientation(LinearLayout.VERTICAL);lightsPanel.setPadding(48,32,48,32);lightsPanel.setBackgroundColor(Color.rgb(25,38,65));
  TextView lightsHeading=new TextView(this);
  lightsHeading.setText(DirectText.get(this,"lights_settings"));
  lightsHeading.setTextColor(Color.WHITE);
  lightsHeading.setTextSize(26);
  lightsPanel.addView(lightsHeading);
  smoothingNotice=new TextView(this);
  smoothingNotice.setText(DirectText.get(this,"smoothing_restart"));
  smoothingNotice.setTextColor(UiColors.YELLOW);
  smoothingNotice.setTextSize(12);
  smoothingNotice.setGravity(Gravity.CENTER);
  smoothingNotice.setVisibility(android.view.View.INVISIBLE);
  load=new Button(this);load.setText(DirectText.get(this,"load_areas"));lightsPanel.addView(load);
  areas=new Spinner(this);lightsPanel.addView(areas,new LinearLayout.LayoutParams(standardWidth(),(int)(52*getResources().getDisplayMetrics().density)));
  TextView areaHint=new TextView(this);areaHint.setGravity(Gravity.CENTER);areaHint.setTextColor(Color.LTGRAY);areaHint.setTextSize(14);
  areaHint.setText("ⓘ  "+DirectText.get(this,"calibration_help_hint"));lightsPanel.addView(areaHint,2);
  areas.setDropDownWidth(standardWidth());
  ((LinearLayout.LayoutParams)areas.getLayoutParams()).gravity=Gravity.CENTER_HORIZONTAL;
  areas.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
   public void onNothingSelected(android.widget.AdapterView<?> parent){clearLights();}
   public void onItemSelected(android.widget.AdapterView<?> parent,android.view.View view,int position,long id){loadLights();}
  });
  lightRows=new MenuLayout(this);lightRows.setOrientation(LinearLayout.VERTICAL);lightsPanel.addView(lightRows);
  TextView gainLabel=new TextView(this);gainLabel.setTextColor(Color.WHITE);gainLabel.setTextSize(17);gainLabel.setGravity(Gravity.CENTER);lightsPanel.addView(gainLabel);
  gain=new SeekBar(this);gain.setMax(150);gain.setKeyProgressIncrement(1);
  gain.setContentDescription(SetupStrings.get(this,"gain"));
  LinearLayout.LayoutParams gainParams=new LinearLayout.LayoutParams(standardWidth(),-2);gainParams.gravity=Gravity.CENTER_HORIZONTAL;
  lightsPanel.addView(gain,gainParams);
  gain.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar bar,int value,boolean user){
    gainLabel.setText(SetupStrings.get(RootAreasActivity.this,"gain")+" · "+(50+value)+" %");
    if(user)smoothingNotice.setVisibility(android.view.View.VISIBLE);
   }
   public void onStartTrackingTouch(SeekBar bar){}public void onStopTrackingTouch(SeekBar bar){}
  });
  gain.setProgress(DirectSmoothing.gain(this)-50);
  gainLabel.setText(SetupStrings.get(this,"gain")+" · "+DirectSmoothing.gain(this)+" %");
  TextView smoothingTitle=new TextView(this);smoothingTitle.setText(DirectText.get(this,"smoothing"));smoothingTitle.setTextColor(Color.WHITE);smoothingTitle.setGravity(Gravity.CENTER);smoothingTitle.setTextSize(17);lightsPanel.addView(smoothingTitle);
  TextView smoothingValue=new TextView(this);smoothingValue.setTextColor(Color.WHITE);smoothingValue.setTextSize(17);smoothingValue.setGravity(Gravity.CENTER);lightsPanel.addView(smoothingValue);
  smoothing=new SeekBar(this);smoothing.setMax(DirectSmoothing.MAX-DirectSmoothing.MIN);smoothing.setKeyProgressIncrement(1);smoothing.setProgress(DirectSmoothing.load(this)-DirectSmoothing.MIN);
  LinearLayout.LayoutParams smoothingParams=new LinearLayout.LayoutParams(standardWidth(),(int)(44*getResources().getDisplayMetrics().density));smoothingParams.gravity=Gravity.CENTER_HORIZONTAL;lightsPanel.addView(smoothing,smoothingParams);
  smoothing.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar bar,int value,boolean user){smoothingValue.setText(String.format(getResources().getConfiguration().locale,"%.2f s",(value+DirectSmoothing.MIN)/100.0));
    smoothingNotice.setVisibility(value+DirectSmoothing.MIN!=DirectSmoothing.load(RootAreasActivity.this)||gain.getProgress()+50!=DirectSmoothing.gain(RootAreasActivity.this)
      ?android.view.View.VISIBLE:android.view.View.INVISIBLE);
   }public void onStartTrackingTouch(SeekBar bar){}public void onStopTrackingTouch(SeekBar bar){}});
  smoothingValue.setText(String.format(getResources().getConfiguration().locale,"%.2f s",DirectSmoothing.load(this)/100.0));
  android.view.View smoothingScale=new android.view.View(this){
   final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
   @Override protected void onDraw(android.graphics.Canvas canvas){super.onDraw(canvas);float density=getResources().getDisplayMetrics().density;float inset=smoothing.getPaddingLeft()+smoothing.getThumbOffset();float left=inset,right=getWidth()-smoothing.getPaddingRight()-smoothing.getThumbOffset();float x=left+(right-left)*(DirectSmoothing.DEFAULT-DirectSmoothing.MIN)/(float)(DirectSmoothing.MAX-DirectSmoothing.MIN);paint.setColor(Color.LTGRAY);paint.setStrokeWidth(2*density);canvas.drawLine(x,0,x,11*density,paint);paint.setTextSize(13*density);paint.setTextAlign(android.graphics.Paint.Align.LEFT);canvas.drawText(DirectText.get(RootAreasActivity.this,"smoothing_fast"),0,30*density,paint);paint.setTextAlign(android.graphics.Paint.Align.CENTER);canvas.drawText(DirectText.get(RootAreasActivity.this,"smoothing_default"),x,30*density,paint);paint.setTextAlign(android.graphics.Paint.Align.RIGHT);canvas.drawText(DirectText.get(RootAreasActivity.this,"smoothing_smooth"),getWidth(),30*density,paint);}
  };
  float density=getResources().getDisplayMetrics().density;
  android.widget.FrameLayout scaleRow=new android.widget.FrameLayout(this);
  LinearLayout.LayoutParams scaleParams=new LinearLayout.LayoutParams(standardWidth(),Math.round(56*density));
  scaleParams.gravity=Gravity.CENTER_HORIZONTAL;
  lightsPanel.addView(scaleRow,scaleParams);
  scaleRow.addView(smoothingScale,new android.widget.FrameLayout.LayoutParams(-1,-1));
  scaleRow.addView(smoothingNotice,new android.widget.FrameLayout.LayoutParams(0,-2));
  scaleRow.addOnLayoutChangeListener((v,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom)->{
   int width=right-left;
   if(width==oldRight-oldLeft)return;
   float startInset=smoothing.getPaddingLeft()+smoothing.getThumbOffset();
   float endInset=smoothing.getPaddingRight()+smoothing.getThumbOffset();
   float fraction=(DirectSmoothing.DEFAULT-DirectSmoothing.MIN)/(float)(DirectSmoothing.MAX-DirectSmoothing.MIN);
   float marker=startInset+(width-startInset-endInset)*fraction;
   android.graphics.Paint labelPaint=new android.graphics.Paint();
   labelPaint.setTextSize(13*density);
   int noticeLeft=(int)Math.ceil(marker+labelPaint.measureText(DirectText.get(this,"smoothing_default"))/2+12*density);
   int noticeRight=(int)Math.floor(width-labelPaint.measureText(DirectText.get(this,"smoothing_smooth"))-12*density);
   android.widget.FrameLayout.LayoutParams noticeParams=new android.widget.FrameLayout.LayoutParams(
     Math.max(0,noticeRight-noticeLeft),Math.round(38*density));
   noticeParams.leftMargin=noticeLeft;
   noticeParams.topMargin=Math.round(7*density);
   smoothingNotice.setLayoutParams(noticeParams);
  });
  pairTv=new Button(this);pairTv.setOnClickListener(v->pairTv());
  openLights=new Button(this);openLights.setText(DirectText.get(this,"lights_settings"));
  openLights.setOnClickListener(v->{if(switchingBridge||directBusy()){status.setText(DirectText.get(this,"busy"));return;}lightsEntry=openLights;showLights(true);});
  start=new Button(this);start.setText(DirectText.get(this,"start"));
  Button save=new Button(this);save.setText(DirectText.get(this,"save"));lightsPanel.addView(save);
  Button lightsBack=new Button(this);lightsBack.setText(Strings.get(this,"back"));lightsPanel.addView(lightsBack);lightsBack.setOnClickListener(v->leaveLights());
  stop=new Button(this);stop.setText(DirectText.get(this,"stop"));
  status=new TextView(this);status.setTextColor(Color.WHITE);mainStatusIndex=layout.getChildCount();layout.addView(status,new LinearLayout.LayoutParams(-1,-2));
  Button language=new Button(this);
  String[] languages=languageLabels();
  language.setText(DirectText.get(this,"language")+": "+languages[Math.max(0,languageIndex())]+"  ▾");
  language.setOnClickListener(v->showLanguages());
  Button advanced=new Button(this);advanced.setText(DirectText.get(this,"advanced_settings"));
  advanced.setOnClickListener(v->showAdvanced());
  for(Button button:new Button[]{load,pairTv,openLights,start,save,stop,language,lightsBack,bridgeSetup,advanced}){button.setAllCaps(false);button.setFocusableInTouchMode(true);MenuStyle.apply(button);}
  airSettings.setAllCaps(false);airSettings.setFocusableInTouchMode(true);
  addActionRow(layout,bridgeSetup,pairTv,airSettings);
  addActionRow(layout,start,stop,openLights);
  Button exit=new Button(this);exit.setText(DirectText.get(this,"exit_app"));exit.setAllCaps(false);
  MenuStyle.apply(exit);exit.setOnClickListener(v->ExitApp.show(this));
  LinearLayout navigation=new MenuLayout(this);
  LinearLayout.LayoutParams navigationSize=new LinearLayout.LayoutParams(standardWidth(),-2);
  navigationSize.gravity=Gravity.CENTER_HORIZONTAL;layout.addView(navigation,navigationSize);
  int navGap=Math.round(4*getResources().getDisplayMetrics().density);
  for(Button button:new Button[]{language,advanced}){
   LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,Math.round(52*getResources().getDisplayMetrics().density),1);
   params.setMargins(navGap,navGap,navGap,navGap);navigation.addView(button,params);
  }
  layout.addView(exit);styleActionButtons(layout,exit);

  actions=new Button[]{airSettings,openLights,start,stop,language,pairTv,bridgeSetup,advanced,exit};
  for(int i=0;i<actions.length;i++){final int index=i;actions[i].setOnFocusChangeListener((view,focused)->{if(focused)focusedAction=index;});}
  styleActionButtons(lightsPanel,load,save,lightsBack);
  lightsPanel.removeView(load);lightsPanel.removeView(areas);
  LinearLayout areaRow=new MenuLayout(this);
  LinearLayout.LayoutParams areaLayout=new LinearLayout.LayoutParams(standardWidth(),-2);areaLayout.gravity=Gravity.CENTER_HORIZONTAL;
  lightsPanel.addView(areaRow,1,areaLayout);
  int gap=Math.round(4*getResources().getDisplayMetrics().density);
  for(android.view.View control:new android.view.View[]{load,areas}){
   LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,Math.round(52*getResources().getDisplayMetrics().density),1);
   params.setMargins(gap,gap,gap,gap);areaRow.addView(control,params);
  }
  areas.setDropDownWidth(standardWidth()/2);
  lightsPanel.removeView(save);lightsPanel.removeView(lightsBack);
  LinearLayout saveRow=new MenuLayout(this);lightsPanel.addView(saveRow, new LinearLayout.LayoutParams(standardWidth(),-2));
  ((LinearLayout.LayoutParams)saveRow.getLayoutParams()).gravity=Gravity.CENTER_HORIZONTAL;
  for(Button button:new Button[]{save,lightsBack}){
   LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,Math.round(52*getResources().getDisplayMetrics().density),1);
   params.setMargins(gap,gap,gap,gap);saveRow.addView(button,params);
  }
  MenuStyle.apply(areas);
  screen=new ScrollView(this);screen.setFillViewport(true);screen.setBackgroundColor(Color.rgb(25,38,65));screen.addView(layout);
  LinearLayout page=new MenuLayout(this);
  page.setOrientation(LinearLayout.VERTICAL);page.setBackgroundColor(Color.rgb(25,38,65));
  page.addView(screen,new LinearLayout.LayoutParams(-1,0,1));
  footer=new MainMenuFooter(this);page.addView(footer,new LinearLayout.LayoutParams(-1,-2));
  setContentView(page);
  InfoBadge.attach(load,14);
  load.setOnLongClickListener(v->{
   new android.app.AlertDialog.Builder(this).setTitle(load.getText())
     .setMessage(SetupStrings.get(this,"area_help"))
     .setPositiveButton(Strings.get(this,"back"),null)
     .setOnDismissListener(dialog->load.requestFocus()).show();
   return true;
  });
  load.setOnClickListener(v->loadAreas());
  start.setOnClickListener(v->startSession());
  save.setOnClickListener(v->{if(saveSelection()){smoothingNotice.setVisibility(android.view.View.INVISIBLE);showLights(false);status.setText(DirectText.get(this,"saved"));}});
  stop.setOnClickListener(v->{if(!RootSyncService.sessionActive()){status.setText(DirectText.get(this,"direct_stopped"));return;}acceptAirActivation=false;startService(new android.content.Intent(this,RootSyncService.class).setAction(RootSyncService.STOP));status.setText(DirectText.get(this,"stopping"));});
  bridgePicker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
   public void onNothingSelected(android.widget.AdapterView<?> p){}
   public void onItemSelected(android.widget.AdapterView<?> p,android.view.View view,int position,long id){
    if(position>=0&&position<bridgeProfiles.size())selectBridge(bridgeProfiles.get(position));
   }
  });
  refreshProfiles();refreshBridgePicker();loadAreas();restoreMainFocus();
  if(android.os.Build.VERSION.SDK_INT<29&&state==null&&
      checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)!=android.content.pm.PackageManager.PERMISSION_GRANTED&&
      !getSharedPreferences("diagnostics_downloads",0).getBoolean("asked",false)){
   getSharedPreferences("diagnostics_downloads",0).edit().putBoolean("asked",true).apply();
   new android.app.AlertDialog.Builder(this).setMessage(SetupStrings.get(this,"diag_permission"))
       .setNegativeButton(Strings.get(this,"cancel"),null)
       .setPositiveButton(android.R.string.ok,(d,w)->requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},730)).show();
  }

 }
 @Override public void onRequestPermissionsResult(int code,String[] names,int[] results){
  super.onRequestPermissionsResult(code,names,results);
  if(code==730)Diagnostics.event("storage","diagnostics.permission","granted="+(results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED));
 }
 private void showAdvanced(){
  String[] labels={DirectText.get(this,"native_mode"),SetupStrings.get(this,"native_wizard"),
      AppUpdates.label(this,"check"),SetupStrings.get(this,"backup_menu"),FeatureStrings.get(this,"identity_title"),
      DirectText.get(this,"source_options"),DirectText.get(this,"calibration_direct_menu")};
  boolean legacy=JointSpace.privateOnly(this);
  if(legacy)labels=new String[]{SetupStrings.get(this,"legacy_native"),labels[2],labels[3],labels[4],labels[5],labels[6]};
  final int count=labels.length;
  nativeOptionBlocked=directBusy();
  advancedOptions=new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,labels){
   @Override public boolean areAllItemsEnabled(){return false;}
   @Override public boolean isEnabled(int position){int item=legacy&&position>0?position+1:position;return ((item>1&&item!=3&&item!=5)||!nativeOptionBlocked)&&!(item==5&&probing);}
   @Override public android.view.View getView(int position,android.view.View item,android.view.ViewGroup parent){
    android.view.View row=super.getView(position,item,parent);
    row.setEnabled(isEnabled(position));
    row.setAlpha(isEnabled(position)?1f:.45f);
    return row;
   }
  };
  android.app.AlertDialog menu=new android.app.AlertDialog.Builder(this).setTitle(DirectText.get(this,"advanced_settings")).setAdapter(advancedOptions,(dialog,item)->{
   if(legacy&&item>0)item++;
   if(item<=1&&directBusy()){
    status.setText(DirectText.get(this,"native_mode_stop_direct"));
    return;
   }
   switch(item){
    case 0:openNative(false);break;
    case 1:openNative(true);break;
    case 2:AppUpdates.check(this);break;
    case 3:if(!directBusy())startActivityForResult(new Intent(this,BackupActivity.class),411);break;
    case 4:new android.app.AlertDialog.Builder(this).setMessage(FeatureStrings.get(this,"identity")).setPositiveButton(android.R.string.ok,null).show();break;
    case 5:showSourceOptions();break;
    case 6:
     RootSyncService.SessionInfo session=RootSyncService.calibrationSession();
     Diagnostics.event("calibration","calibration.menu.requested","state="+RootSyncService.state()+" has_session="+(session!=null));
     if(session!=null)startActivity(new Intent(this,ColorCalibrationActivity.class));
     else{
      status.setText("");
      new android.app.AlertDialog.Builder(this).setMessage(DirectText.get(this,"calibration_start"))
          .setPositiveButton(android.R.string.ok,(d,w)->{if(lightsPanel.getParent()==screen)showLights(false);restoreMainFocus();}).show();
     }
     break;
   }
  }).setNegativeButton(Strings.get(this,"back"),null).create();
  android.widget.ListView options=menu.getListView();
  options.setOnKeyListener((view,key,event)->{
   if(key!=android.view.KeyEvent.KEYCODE_DPAD_UP||event.getAction()!=android.view.KeyEvent.ACTION_DOWN
       ||event.getRepeatCount()!=0||options.getSelectedItemPosition()!=0)return false;
   options.setSelection(count-1);
   return true;
  });
  menu.setOnShowListener(dialog->{options.requestFocus();options.setSelection(nativeOptionBlocked?(legacy?1:2):0);});
  menu.setOnDismissListener(dialog->advancedOptions=null);
  if(nativeOptionBlocked)status.setText(DirectText.get(this,"native_mode_stop_direct"));
  menu.show();
 }
 private static final String[] LANGUAGE_CODES={"","cs","en","de","fr","es","pl"};
 private int languageIndex(){return java.util.Arrays.asList(LANGUAGE_CODES).indexOf(initialLanguage);}
 private String[] languageLabels(){return new String[]{DirectText.get(this,"system_language"),"Čeština","English","Deutsch","Français","Español","Polski"};}
 private void showLanguages(){
  new android.app.AlertDialog.Builder(this).setTitle(DirectText.get(this,"language")).setSingleChoiceItems(languageLabels(),languageIndex(),(dialog,index)->{
   dialog.dismiss();
   if(!LANGUAGE_CODES[index].equals(initialLanguage)){
    getSharedPreferences("app_language",0).edit().putString("language",LANGUAGE_CODES[index]).apply();
    recreate();
   }
  }).setNegativeButton(Strings.get(this,"back"),null).show();
 }
 private void updateAdvancedOptions(){
  if(advancedOptions==null)return;
  boolean blocked=directBusy();
  if(blocked==nativeOptionBlocked)return;
  nativeOptionBlocked=blocked;
  advancedOptions.notifyDataSetChanged();
 }

 private void openNative(boolean wizard){
  if(directBusy())return;
  if(!JointSpace.privateOnly(this)){
   startActivity(new Intent(this,MainActivity.class).putExtra(MainActivity.OPEN_WIZARD,wizard));return;
  }
  try{startActivity(new Intent().setClassName("org.droidtv.alhuewizard","org.droidtv.alhuewizard.ALHueWizardActivity"));}
  catch(RuntimeException e){status.setText(Strings.get(this,"wizard_missing"));}
 }
 private void probeZones(){
  if(probing||directBusy())return;
  if(!UiStatus.paired(this)){openPairing();return;}
  probing=true;zoneState="zones_wait";updateDirectStart();refreshIndicators(RootSyncService.state());
  worker.execute(()->{
   boolean success=false;
   try{JointSpace.probe(this);success=true;}
   catch(Exception e){Diagnostics.error("zones","probe.failed",e);}
   boolean ok=success;
   runOnUiThread(()->{
    if(isDestroyed()||isFinishing())return;
    probing=false;refreshPositions();zoneState=ok?"zones_ready":"zones_failed";
    updateDirectStart();refreshIndicators(RootSyncService.state());
    if(!ok&&hasWindowFocus())new android.app.AlertDialog.Builder(this)
        .setMessage(SetupStrings.get(this,"zones_failed"))
        .setNegativeButton(Strings.get(this,"back"),null)
        .setPositiveButton(DirectText.get(this,"native_mode"),(d,w)->openNative(false)).show();
   });
  });
 }

 private void updateDirectStart(){
  start.setEnabled((airAvailable||"zones_ready".equals(zoneState))&&!probing&&!switchingBridge&&!directBusy()&&!nativeSyncOn);
 }

 private void refreshNativeStatus(){
  if(nativeStatusReading||isDestroyed())return;
  nativeStatusReading=true;
  nativeStatusWorker.execute(()->{
   String power="unknown";
   if(UiStatus.paired(this))try{
    TvApiClient api=new TvApiClient(this);
    api.limitOperationTime(2000);
    power=api.getPower();
   }catch(Exception error){
    Diagnostics.event("direct","direct.help.native_state_unavailable",error.getClass().getSimpleName());
   }
   boolean serviceActive="true".equals(UiStatus.nativeActiveValue());
   String observedPower=power;
   runOnUiThread(()->{
    nativeStatusReading=false;
    if(isDestroyed())return;
    // Keep a previously observed On state through a transient TV API failure.
    boolean previous=nativeSyncOn;
    if(serviceActive||"On".equals(observedPower))nativeSyncOn=true;
    else if("Off".equals(observedPower))nativeSyncOn=false;
    if(previous!=nativeSyncOn)mainHelp.setText(DirectText.get(this,nativeSyncOn?"help":"area_help"));
    updateDirectStart();
   });
  });
 }

 private void refreshProfiles(){
  bridgeProfiles.clear();
  try{bridgeProfiles.addAll(DirectBridgeProfiles.all(this));}catch(Exception error){Diagnostics.error("direct","direct.profile.load_error",error);}
  ArrayList<String> names=new ArrayList<>();
  for(DirectBridgeProfiles.Profile profile:bridgeProfiles)names.add(profile.label(this));
  bridgePicker.setAdapter(UiColors.bridgePicker(this,names));
  restoreBridgeSelection();
 }
 private void addActionRow(LinearLayout parent,Button... buttons){
  LinearLayout row=new MenuLayout(this);parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
  int gap=Math.round(4*getResources().getDisplayMetrics().density);
  for(Button button:buttons){
   LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);params.setMargins(gap,gap,gap,gap);row.addView(button,params);
  }
 }
 private void showSourceOptions(){
  if(directBusy()){status.setText(DirectText.get(this,"busy"));return;}
  SharedPreferences tuning=getSharedPreferences("direct_tuning",0);
  LinearLayout layout=new MenuLayout(this);layout.setOrientation(LinearLayout.VERTICAL);
  CheckBox airSource=new CheckBox(this);
  airSource.setText(DirectText.get(this,"air_source"));
  airSource.setTextColor(Color.WHITE);
  airSource.setChecked(JointSpace.useAir(this));
  airSource.setVisibility(airAvailable?android.view.View.VISIBLE:android.view.View.GONE);
  MenuStyle.apply(airSource);
  layout.addView(airSource);
  CheckBox blendZones=new CheckBox(this);blendZones.setText(DirectText.get(this,"blend_zones"));blendZones.setTextColor(Color.WHITE);blendZones.setChecked(tuning.getBoolean("blend_zones",true));MenuStyle.apply(blendZones);layout.addView(blendZones);
  CheckBox compensateBorders=new CheckBox(this);compensateBorders.setText(DirectText.get(this,"compensate_borders"));compensateBorders.setTextColor(Color.WHITE);compensateBorders.setChecked(tuning.getBoolean("compensate_borders",true));MenuStyle.apply(compensateBorders);layout.addView(compensateBorders);
  TextView borderHint=new TextView(this);borderHint.setText(DirectText.get(this,"border_hint"));borderHint.setTextColor(Color.LTGRAY);layout.addView(borderHint);
  TextView colorLabel=new TextView(this);colorLabel.setText(DirectText.get(this,"color_correction"));colorLabel.setTextColor(Color.WHITE);layout.addView(colorLabel);
  Spinner colorMode=new Spinner(this);MenuStyle.apply(colorMode);colorMode.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{DirectText.get(this,"color_off"),DirectText.get(this,"color_normal"),DirectText.get(this,"color_strong")}));int initialColorMode=tuning.getInt("color_mode",tuning.getBoolean("color_correction",true)?1:0);colorMode.setSelection(initialColorMode>=0&&initialColorMode<=2?initialColorMode:1);layout.addView(colorMode);
  TextView tuningHint=new TextView(this);tuningHint.setText(DirectText.get(this,"tuning_hint"));tuningHint.setTextColor(Color.LTGRAY);layout.addView(tuningHint);
  Spinner pixels=new Spinner(this);
  MenuStyle.apply(pixels);
  String[] modes={"auto","measured","processed"};
  pixels.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,
      new String[]{SetupStrings.get(this,"pixels_auto"),"JointSpace / measured","JointSpace / processed"}));
  pixels.setSelection(Math.max(0,java.util.Arrays.asList(modes).indexOf(JointSpace.selected(this))));
  pixels.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
   public void onNothingSelected(android.widget.AdapterView<?> parent){}
   public void onItemSelected(android.widget.AdapterView<?> parent,android.view.View v,int index,long id){
    if(!modes[index].equals(JointSpace.selected(RootAreasActivity.this))){
     tuning.edit().putString("pixels",modes[index]).apply();
     zoneState="zones_pending";updateDirectStart();
    }
   }
  });
  layout.addView(pixels,0);
  Runnable showSourceOptions=()->{
   int measuredVisibility=airSource.isChecked()?android.view.View.GONE:android.view.View.VISIBLE;
   for(android.view.View view:new android.view.View[]{pixels,blendZones,compensateBorders,borderHint,colorLabel,colorMode,tuningHint})
    view.setVisibility(measuredVisibility);

  };
  showSourceOptions.run();
  airSource.setOnCheckedChangeListener((button,checked)->{
   tuning.edit().putBoolean("use_air",checked).apply();
   showSourceOptions.run();
  });
  blendZones.setOnCheckedChangeListener((button,checked)->tuning.edit().putBoolean("blend_zones",checked).apply());
  compensateBorders.setOnCheckedChangeListener((button,checked)->tuning.edit().putBoolean("compensate_borders",checked).apply());
  colorMode.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> p){}public void onItemSelected(android.widget.AdapterView<?> p,android.view.View v,int position,long id){tuning.edit().putInt("color_mode",position).apply();}});

  ScrollView scroll=new ScrollView(this);scroll.addView(layout);
  new android.app.AlertDialog.Builder(this).setTitle(DirectText.get(this,"source_options")).setView(scroll)
      .setPositiveButton(android.R.string.ok,null)
      .setOnDismissListener(d->{if(!airAvailable&&UiStatus.paired(this)&&!isFinishing()&&!isDestroyed())probeZones();}).show();
 }
 private void styleActionButtons(LinearLayout parent,Button... buttons){
  int width=standardWidth();
  int height=(int)(52*getResources().getDisplayMetrics().density);
  int gap=(int)(5*getResources().getDisplayMetrics().density);
  for(Button button:buttons){LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(width,height);params.gravity=android.view.Gravity.CENTER_HORIZONTAL;params.setMargins(0,gap,0,gap);button.setLayoutParams(params);}
 }
 private int standardWidth(){return (int)(getResources().getDisplayMetrics().widthPixels*.65f);}
 private void syncFocus(){
  if(actions==null)return;
  boolean lost=false;
  for(Button b:actions){
   if(b.hasFocus()&&!b.isEnabled())lost=true;
   if(b.isFocusable()!=b.isEnabled()){b.setFocusable(b.isEnabled());b.setFocusableInTouchMode(b.isEnabled());}
  }
  if(bridgePicker!=null&&bridgePicker.isFocusable()!=bridgePicker.isEnabled())bridgePicker.setFocusable(bridgePicker.isEnabled());
  if(mainPanel.getParent()==screen&&hasWindowFocus()&&(lost||getCurrentFocus()==null||!getCurrentFocus().isEnabled()))restoreMainFocus();
 }
 private void restoreMainFocus(){
  if(mainPanel.getParent()!=screen||actions==null)return;
  mainPanel.post(()->{
   if(mainPanel.getParent()!=screen||isDestroyed())return;
   if(focusedAction>=0&&focusedAction<actions.length&&actions[focusedAction].isEnabled()&&actions[focusedAction].requestFocus())return;
   if(stop.isEnabled()&&stop.requestFocus())return;
   if(start.isEnabled()&&start.requestFocus())return;
   for(Button b:actions)if(b.isEnabled()&&b.requestFocus())break;
  });
 }
 private void refreshIndicators(String state){
  String mac=DirectBridgeProfiles.current(this).getString("mac","");
  boolean configured=getSharedPreferences("air_setup_state",0).getBoolean("configured",false);
  boolean lights=false;
  try{lights=!mac.isEmpty()&&!new RootSyncPreferences(this,mac).loadConfiguration().isEmpty();}catch(Exception ignored){}
  boolean running="running".equals(state);
  pairTv.setText(UiColors.marks((UiStatus.paired(this)?"✓ ":"✕ ")+SetupStrings.get(this,"tv_qr_pair")));
  pairTv.setEnabled(!RootSyncService.sessionActive());
  airSettings.setText(UiColors.marks((configured?"✓ ":"")+DirectText.get(this,"air_setup")));
  openLights.setEnabled(!switchingBridge&&!directBusy());
  openLights.setText(UiColors.marks((lights?"✓ ":"")+DirectText.get(this,"lights_settings")));
  start.setText(UiColors.marks((running?"✓ ":"")+DirectText.get(this,"start")));
  airSettings.setEnabled(airAvailable&&!directBusy()&&getSharedPreferences("direct_tuning",0).getBoolean("use_air",true));
  bridgeSetup.setEnabled(!directBusy());
  bridgeSetup.setText(UiColors.marks((bridgeProfiles.isEmpty()?"":"✓ ")+DirectText.get(this,"bridge_manage")));
  boolean useAir=JointSpace.useAir(this);
  if(!airAvailable){
   airSettings.setText(UiColors.marks(("zones_ready".equals(zoneState)?"✓ ":"")+SetupStrings.get(this,"zones_test")));
   airSettings.setEnabled(!probing&&!directBusy());
   pairTv.setEnabled(!probing&&!directBusy());
  }
  String airState=!airAvailable?DirectText.get(this,"air_not_supported_short"):RootSyncService.airEnabledInferred()?"✓ "+DirectText.get(this,"air_inferred_enabled")
      :DirectText.get(this,"air_switch_unknown");
  String zoneLabel=airAvailable||"zones_ready".equals(zoneState)?"JointSpace / "+JointSpace.resolved(this):"JointSpace";
  setupStatus.setText(UiColors.marks((useAir?DirectText.get(this,"air_status")+": "+airState:zoneLabel+(airAvailable?"":" · "+SetupStrings.get(this,zoneState)))+"\n"+DirectText.get(this,"direct_status")+": "+(running?"✓ "+DirectText.get(this,"direct_running"):"✕ "+DirectText.get(this,"direct_stopped"))));
 }
 private void showLights(boolean show){
  footer.setVisibility(show?android.view.View.GONE:android.view.View.VISIBLE);
  if(show){
   gain.setProgress(DirectSmoothing.gain(this)-50);
   smoothing.setProgress(DirectSmoothing.load(this)-DirectSmoothing.MIN);
   initialArea=loadedLightArea;
   initialLights=lightState();
   mainPanel.removeView(status);lightsPanel.addView(status);screen.removeView(mainPanel);screen.addView(lightsPanel);lightsPanel.post(()->{if(load!=null)load.requestFocus();});}
  else {smoothingNotice.setVisibility(android.view.View.INVISIBLE);lightsPanel.removeView(status);mainPanel.addView(status,mainStatusIndex);screen.removeView(lightsPanel);screen.addView(mainPanel);Button target=lightsEntry;mainPanel.post(()->{if(target!=null)target.requestFocus();else restoreMainFocus();});}
 }
 private String lightState(){
  StringBuilder b=new StringBuilder();
  for(int i=0;i<lightIds.size();i++)b.append(lightIds.get(i)).append('/').append(lightChoices.get(i).isChecked()).append('/').append(positions.get(i)).append('/').append(brightness.get(i).getSelectedItemPosition()).append(';');
  return b.toString();
 }
 private void discardLights(){
  gain.setProgress(DirectSmoothing.gain(this)-50);
  smoothing.setProgress(DirectSmoothing.load(this)-DirectSmoothing.MIN);
  showLights(false);loadAreas();
 }
 private void leaveLights(){
  if(initialLights.equals(lightState())&&initialArea.equals(loadedLightArea)&&gain.getProgress()+50==DirectSmoothing.gain(this)
      &&smoothing.getProgress()+DirectSmoothing.MIN==DirectSmoothing.load(this)){showLights(false);return;}
  new android.app.AlertDialog.Builder(this).setMessage(SetupStrings.get(this,"dirty"))
   .setPositiveButton(DirectText.get(this,"save"),(d,w)->{if(saveSelection())showLights(false);})
   .setNegativeButton(SetupStrings.get(this,"discard"),(d,w)->discardLights())
   .setNeutralButton(Strings.get(this,"back"),null).show();
 }
 @Override public void onBackPressed(){acceptAirActivation=false;if(lightsPanel.getParent()==screen)leaveLights();else ExitApp.show(this);}
 private boolean directBusy(){return RootSyncService.sessionActive()||RootSessionGate.busy()||RootRecovery.pending(this);}
 private void refreshBridgePicker(){bridgePicker.setEnabled(!switchingBridge&&!directBusy());}
 private void restoreBridgeSelection(){
  String mac=DirectBridgeProfiles.current(this).getString("mac","");
  for(int i=0;i<bridgeProfiles.size();i++)if(bridgeProfiles.get(i).mac.equals(mac)){bridgePicker.setSelection(i);return;}
 }
 private void selectBridge(DirectBridgeProfiles.Profile target){
  if(target.mac.equals(DirectBridgeProfiles.current(this).getString("mac","")))return;
  if(switchingBridge||directBusy()){restoreBridgeSelection();status.setText(DirectText.get(this,"busy"));return;}
  switchingBridge=true;bridgePicker.setEnabled(false);start.setEnabled(false);load.setEnabled(false);
  status.setText(DirectText.get(this,"bridge_checking"));
  worker.execute(()->{
   Exception problem=null;
   try{
    DirectProfileGuard.select(this::directBusy,()->{
     HueEntertainmentApi api=new HueEntertainmentApi(this,target.host,target.token);
     api.verifyBridge(target.mac);api.legacyLights();api.areas();
    },()->DirectBridgeProfiles.save(this,target));
   }catch(Exception e){problem=e;Diagnostics.error("direct_profile","direct_profile.select.failed",e);}
   final Exception result=problem;
   runOnUiThread(()->{
    if(isDestroyed())return;switchingBridge=false;refreshBridgePicker();load.setEnabled(true);
    if(result!=null){restoreBridgeSelection();status.setText(DirectText.get(this,"bridge_failed"));return;}
    areaIds.clear();areas.setAdapter(null);clearLights();
    status.setText(DirectText.get(this,"bridge_selected"));loadAreas();
   });
  });
 }
 @Override protected void onResume(){super.onResume();
  if(!initialLanguage.equals(getSharedPreferences("app_language",0).getString("language",""))){recreate();return;}
  footer.refreshDeviceDetails();
  airAvailable=AirCapability.available(this);
  Diagnostics.event("air","air.capability","available="+airAvailable);
  if(!airAvailable){
   if(!UiStatus.paired(this))zoneState="zones_pending";
   else if(!directBusy()&&!"zones_ready".equals(zoneState))probeZones();
   else if(RootSyncService.sessionActive())zoneState="zones_ready";
  }
  if(RootRecovery.pending(this)&&!RootSessionGate.busy()&&!showingRecovery){
   showingRecovery=true;startActivity(new Intent(this,RootRecoveryActivity.class));return;
  }
  showingRecovery=false;
  if(!directBusy()&&bridgePicker!=null){String mac=DirectBridgeProfiles.current(this).getString("mac","");boolean changed=bridgeProfiles.isEmpty()||!bridgeProfiles.get(0).mac.equals(mac);refreshProfiles();if(changed)loadAreas();}stateHandler.removeCallbacks(stateRefresh);stateHandler.post(stateRefresh);stateHandler.removeCallbacks(nativeStatusRefresh);stateHandler.post(nativeStatusRefresh);restoreMainFocus();}
 @Override public void onWindowFocusChanged(boolean focused){
  super.onWindowFocusChanged(focused);
  if(focused&&airActivation!=null)airActivation.onWindowFocus();
 }
 @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putInt("focused_action",focusedAction);}
 @Override protected void onPause(){
  if(airActivation!=null)airActivation.onPause();
  else acceptAirActivation=false;
  stateHandler.removeCallbacks(stateRefresh);
  stateHandler.removeCallbacks(nativeStatusRefresh);
  super.onPause();
 }
 private void clearLights(){
  lightRequest++;loadedLightArea="";
  lightRows.removeAllViews();positionButtons.clear();lightChoices.clear();positions.clear();brightness.clear();lightIds.clear();
 }
 private String[] brightnessLabels(){String l=getResources().getConfiguration().locale.getLanguage();String dark="cs".equals(l)?"tmavé":"de".equals(l)?"dunkel":"fr".equals(l)?"sombre":"es".equals(l)?"oscuro":"pl".equals(l)?"ciemno":"dark";String bright="cs".equals(l)?"jasné":"de".equals(l)?"hell":"fr".equals(l)?"lumineux":"es".equals(l)?"brillante":"pl".equals(l)?"jasno":"bright";return new String[]{"1 – "+dark,"2","3","4","5","6","7","8","9","10 – "+bright};}
 private void loadLights(){
  if(switchingBridge)return;
  clearLights();
  int index=areas.getSelectedItemPosition();
  if(index<0||index>=areaIds.size())return;
  String area=areaIds.get(index);
  int request=lightRequest;
  SharedPreferences prefs=DirectBridgeProfiles.current(this);
  String host=prefs.getString("host",""),key=prefs.getString("token","");
  worker.execute(()->{
   try{
    HueEntertainmentApi api=new HueEntertainmentApi(this,host,key);
    java.util.Set<Integer> members=api.areaLightIds(area);
    JSONObject lamps=api.legacyLights();
    for(int id:members)if(lamps.optJSONObject(Integer.toString(id))==null)
     throw new java.io.IOException("Entertainment light details unavailable");
    List<RootSyncCore.Lamp> saved=new RootSyncPreferences(this,prefs.getString("mac","")).loadConfiguration(area);
    boolean hasSaved=!saved.isEmpty();
    if(saved.isEmpty()&&!JointSpace.privateOnly(this)&&nativeBridgeMatches(prefs.getString("mac",""))){
     try(android.database.Cursor cursor=getContentResolver().query(android.net.Uri.parse("content://org.droidtv.ambihue.provider/HueLampsInfo"),null,null,null,null)){
      if(cursor!=null)while(cursor.moveToNext()){
       int selected=cursor.getInt(cursor.getColumnIndexOrThrow("ConfigureStatus"));
       int id=cursor.getInt(cursor.getColumnIndexOrThrow("LampID"));
       int angle=cursor.getInt(cursor.getColumnIndexOrThrow("Angle"));
       int level=cursor.getInt(cursor.getColumnIndexOrThrow("Brightness"));
       if(selected==1&&angle>=1&&angle<=10&&level>=1&&level<=10)saved.add(new RootSyncCore.Lamp(id,angle-1,1,level));
      }
     }
    }
    ArrayList<Integer> ids=new ArrayList<>(members);
    java.util.Collections.sort(ids);
    runOnUiThread(()->{
     if(isDestroyed()||request!=lightRequest||switchingBridge)return;
     loadedLightArea=area;
     android.content.SharedPreferences.Editor nameCache=getSharedPreferences("direct_tuning",0).edit();
     for(int id:ids){
      JSONObject light=lamps.optJSONObject(Integer.toString(id));
      if(light!=null)nameCache.putString("lamp_name_"+prefs.getString("mac","")+"_"+id,light.optString("name",Strings.get(this,"light",id)));
     }
     nameCache.apply();
     for(int id:ids){
      JSONObject lamp=lamps.optJSONObject(Integer.toString(id));if(lamp==null)continue;
      LinearLayout row=new MenuLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(android.view.Gravity.CENTER_VERTICAL);lightRows.addView(row,new LinearLayout.LayoutParams(-1,128));
      String name=lamp.optString("name",Strings.get(this,"light",id));
      CheckBox choice=new CheckBox(this);choice.setText(name+"  (ID "+id+")");choice.setTextColor(Color.WHITE);choice.setTextSize(21);choice.setPadding(20,8,20,8);choice.setMinHeight(128);choice.setButtonTintList(android.content.res.ColorStateList.valueOf(Color.rgb(90,220,240)));
      boolean checked=!hasSaved;for(RootSyncCore.Lamp previous:saved)if(previous.id==id)checked=true;choice.setChecked(checked);row.addView(choice,new LinearLayout.LayoutParams(0,128,4));
      int angle=5,levelValue=6;
      for(RootSyncCore.Lamp previous:saved)if(previous.id==id){angle=previous.angle+1;levelValue=previous.brightness;break;}
      final int positionIndex=positions.size();positions.add(angle);
      Button position=new Button(this);position.setAllCaps(false);position.setText(SetupStrings.get(this,"position")+": "+SetupStrings.positions(this)[angle-1]);MenuStyle.apply(position);
      positionButtons.add(position);
      position.setOnClickListener(v->PositionPicker.show(this,name,positions.get(positionIndex),JointSpace.positions(this),value->{positions.set(positionIndex,value);refreshPositions();}));
      choice.setOnCheckedChangeListener((v,selected)->refreshPositions());
      LinearLayout.LayoutParams positionParams=new LinearLayout.LayoutParams(0,110,4);positionParams.setMargins(0,0,(int)(5*getResources().getDisplayMetrics().density),0);row.addView(position,positionParams);
      Spinner level=new Spinner(this);MenuStyle.apply(level);level.setContentDescription(SetupStrings.get(this,"brightness"));level.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,brightnessLabels()));level.setSelection(Math.max(0,Math.min(9,levelValue-1)));row.addView(level,new LinearLayout.LayoutParams(0,100,2));
      lightIds.add(id);lightChoices.add(choice);brightness.add(level);
     }
     refreshPositions();
     if(initialArea.isEmpty())initialArea=area;
     initialLights=lightState();
     Diagnostics.event("direct","direct.lights.loaded","members="+ids.size()+" saved="+(hasSaved?saved.size():0));
    });
   }catch(Exception e){runOnUiThread(()->{
    if(!isDestroyed()&&request==lightRequest&&!switchingBridge)
     status.setText(DirectText.get(this,"lights"));
   });}
  });
 }
 private boolean nativeBridgeMatches(String mac){
  try(android.database.Cursor cursor=getContentResolver().query(android.net.Uri.parse("content://org.droidtv.ambihue.provider/HueBridgeInfo"),new String[]{"MacAddr"},null,null,null)){
   return cursor!=null&&cursor.moveToFirst()&&DirectBridgeProfiles.mac(mac).equals(DirectBridgeProfiles.mac(cursor.getString(0)));
  }catch(Exception e){return false;}
 }
 private void show(String text){runOnUiThread(()->{if(!isDestroyed())status.setText(text);});}
 private void loadAreas(){
  if(switchingBridge)return;
  load.setEnabled(false);
  clearLights();areaIds.clear();areas.setAdapter(null);
  SharedPreferences prefs=DirectBridgeProfiles.current(this);
  String host=prefs.getString("host",""),key=prefs.getString("token",""),mac=prefs.getString("mac","");
  if(host.isEmpty()||key.isEmpty()||mac.isEmpty()){
   load.setEnabled(true);
   if(status.getText().length()==0)status.setText(DirectText.get(this,"bridge_manage"));
   return;
  }
  worker.execute(()->{
   String stage="bridge_check_failed";
   try{
    HueEntertainmentApi api=new HueEntertainmentApi(this,host,key);
    boolean labelChanged=DirectBridgeProfiles.cacheIdentity(this,mac,api.verifyBridge(mac));
    stage="area_read_failed";
    JSONArray data=api.areas();
    ArrayList<String> ids=new ArrayList<>(),names=new ArrayList<>();
    for(int i=0;i<data.length();i++){
     JSONObject area=data.getJSONObject(i);
     ids.add(area.getString("id"));
     JSONObject metadata=area.optJSONObject("metadata");
     String rawStatus=area.optString("status");
     String areaStatus="active".equals(rawStatus)?DirectText.get(this,"area_active"):
         "inactive".equals(rawStatus)?DirectText.get(this,"area_inactive"):FeatureStrings.get(this,"unknown");
     names.add((metadata==null?"?":metadata.optString("name","?"))+" ("+areaStatus+")");
    }
    runOnUiThread(()->{
     if(isDestroyed())return;
     if(!mac.equals(DirectBridgeProfiles.current(this).getString("mac","")))return;
     if(labelChanged&&!directBusy())refreshProfiles();
     areaIds.clear();areaIds.addAll(ids);
     areas.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names));
     try{String saved=new RootSyncPreferences(this,prefs.getString("mac","")).loadArea();int index=ids.indexOf(saved);if(index>=0)areas.setSelection(index);}catch(Exception ignored){}
     load.setEnabled(true);
     status.setText(names.isEmpty()?DirectText.get(this,"no_areas"):"");
    });
   }catch(Exception e){
    String failure=stage;
    Diagnostics.error("direct","direct.areas.load."+failure,e);
    runOnUiThread(()->{
     if(isDestroyed()||!mac.equals(DirectBridgeProfiles.current(this).getString("mac","")))return;
     status.setText(SetupStrings.get(this,failure));
     load.setEnabled(true);
    });
   }
  });
 }
 private boolean refreshPositions(){
  int mask=JointSpace.positions(this);boolean valid=true;
  for(int i=0;i<positionButtons.size();i++){
   int pos=positions.get(i)-1;boolean bad=lightChoices.get(i).isChecked()&&(mask&(1<<pos))==0;
   positionButtons.get(i).setText((bad?"⚠ ":"")+SetupStrings.get(this,"position")+": "+SetupStrings.positions(this)[pos]);
   if(bad)valid=false;
  }
  String warning=SetupStrings.get(this,"no_side");
  if(!valid)status.setText(warning);else if(warning.contentEquals(status.getText()))status.setText("");
  return valid;
 }
 private boolean saveSelection(){
  if(!refreshPositions())return false;
  if(switchingBridge||RootSyncService.sessionActive()||"recovery".equals(RootSyncService.state())){status.setText(DirectText.get(this,"busy"));return false;}
  if(areas.getSelectedItemPosition()<0||areas.getSelectedItemPosition()>=areaIds.size()){status.setText(DirectText.get(this,"area"));return false;}
  final String area=areaIds.get(areas.getSelectedItemPosition());
  if(!area.equals(loadedLightArea)){status.setText(DirectText.get(this,"lights"));return false;}
  final List<RootSyncCore.Lamp> lamps=new ArrayList<>();
  for(int i=0;i<lightChoices.size();i++)if(lightChoices.get(i).isChecked())
   lamps.add(new RootSyncCore.Lamp(lightIds.get(i),positions.get(i)-1,1,brightness.get(i).getSelectedItemPosition()+1));
  if(lamps.isEmpty()||lamps.size()>10){status.setText(DirectText.get(this,"lights"));return false;}
  SharedPreferences prefs=DirectBridgeProfiles.current(this);
  final String host=prefs.getString("host",""),key=prefs.getString("token",""),client=prefs.getString("clientkey",""),bridge=prefs.getString("mac","");
  if(RootRecovery.pending(this)){startActivity(new android.content.Intent(this,RootRecoveryActivity.class));return false;}
  try{new RootSyncPreferences(this,bridge).saveConfiguration(lamps,area);if(!getSharedPreferences("direct_tuning",0).edit().putInt("source_gain",gain.getProgress()+50).putInt("smoothing_centiseconds",smoothing.getProgress()+DirectSmoothing.MIN).commit())throw new java.io.IOException("Smoothing setting was not saved");}catch(Exception e){Diagnostics.error("direct","direct.configuration.save.error",e);status.setText(DirectText.get(this,"save_failed"));return false;}
  return true;
 }
 private void showMissingDirectConfiguration(){
  new android.app.AlertDialog.Builder(this)
      .setMessage(DirectText.get(this,"direct_config_required"))
      .setNegativeButton(Strings.get(this,"back"),null)
      .setPositiveButton(DirectText.get(this,"lights_settings"),(dialog,which)->{
       lightsEntry=start;
       showLights(true);
      }).show();
 }
 private void pairTv(){
  if(RootSyncService.sessionActive())return;
  if(UiStatus.paired(this)){
   new android.app.AlertDialog.Builder(this).setMessage(SetupStrings.get(this,"tv_qr_again"))
       .setNegativeButton(Strings.get(this,"cancel"),null)
       .setPositiveButton(android.R.string.ok,(d,w)->openPairing()).show();
  }else openPairing();
 }
 private void openPairing(){
  startActivityForResult(new android.content.Intent(this,QrPairingActivity.class),PAIR_TV);
 }
 @Override protected void onActivityResult(int request,int result,android.content.Intent data){
  super.onActivityResult(request,result,data);
  if(request==411&&result==RESULT_OK){
   getSharedPreferences("zone_probe",0).edit().clear().apply();
   Diagnostics.event("backup","backup.ui.reload","refresh=true");
   recreate();return;
  }
  if(request!=PAIR_TV)return;
  if(result==RESULT_OK){zoneState="zones_pending";getSharedPreferences("zone_probe",0).edit().clear().apply();}
  String message=data==null?null:data.getStringExtra("message");
  status.setText(SetupStrings.get(this,message==null?"tv_qr_cancelled":message));
  refreshIndicators(RootSyncService.state());
 }
 private void startSession(){
  if(!airAvailable&&!"zones_ready".equals(zoneState)){probeZones();return;}
  if(nativeSyncOn){status.setText(DirectText.get(this,"native_off"));return;}
  if(RootSyncService.sessionActive()){status.setText(DirectText.get(this,"busy"));return;}
  if(!UiStatus.paired(this)){
   new android.app.AlertDialog.Builder(this).setMessage(DirectText.get(this,"tv_pair_required"))
       .setNegativeButton(Strings.get(this,"cancel"),null)
       .setPositiveButton(SetupStrings.get(this,"tv_qr_pair"),(d,w)->openPairing()).show();
   return;
  }
  if(RootRecovery.pending(this)){startActivity(new android.content.Intent(this,RootRecoveryActivity.class));return;}
  if(directBusy()){status.setText(DirectText.get(this,"busy"));return;}
  SharedPreferences selected=DirectBridgeProfiles.current(this);
  String bridge=selected.getString("mac","");
  if(DirectBridgeProfiles.currentProfile(this)==null){status.setText(DirectText.get(this,"bridge_failed"));return;}
  try{
   RootSyncPreferences saved=new RootSyncPreferences(this,bridge);
   String area=saved.loadArea();
   List<RootSyncCore.Lamp> lamps=saved.loadConfiguration(area);
   if(lamps.isEmpty()){showMissingDirectConfiguration();return;}
   int mask=JointSpace.positions(this);
   for(RootSyncCore.Lamp lamp:lamps)if((mask&(1<<lamp.angle))==0){
    status.setText(SetupStrings.get(this,"no_side"));lightsEntry=start;showLights(true);refreshPositions();return;
   }
   Diagnostics.event("direct","direct.start.saved_configuration","bridge="+bridge+" area="+area);
  }catch(Exception e){Diagnostics.error("direct","direct.start.configuration.error",e);showMissingDirectConfiguration();return;}
  android.content.Intent startRequest=new android.content.Intent(this,RootSyncService.class).setAction(RootSyncService.START);
  acceptAirActivation=JointSpace.useAir(this)
      &&getSharedPreferences("air_setup_state",0).getBoolean("configured",false);
  if(acceptAirActivation)startRequest.putExtra(RootSyncService.AIR_ACTIVATION,new ResultReceiver(stateHandler){
   @Override protected void onReceiveResult(int code,Bundle data){
    ResultReceiver reply=data.getParcelable(AirWizardActivation.REPLY);
    if(acceptAirActivation&&airActivation==null&&"starting".equals(RootSyncService.state())){
     airActivation=AirWizardActivation.start(RootAreasActivity.this,()->airActivation=null);
    }
    acceptAirActivation=false;
    if(reply!=null)reply.send(airActivation!=null?1:0,null);
   }
  });
  startForegroundService(startRequest);
  start.setEnabled(false);airSettings.setEnabled(false);stop.setEnabled(true);stop.requestFocus();
  openLights.setEnabled(false);
  bridgePicker.setEnabled(false);
  status.setText(DirectText.get(this,"starting"));
 }
 @Override protected void onDestroy(){acceptAirActivation=false;if(airActivation!=null)airActivation.close();stateHandler.removeCallbacks(stateRefresh);stateHandler.removeCallbacks(nativeStatusRefresh);nativeStatusWorker.shutdown();worker.shutdown();super.onDestroy();}
}
