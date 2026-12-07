package local.tv.hue;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

public final class ColorCalibrationActivity extends Activity {
 private final int[] colors={Color.WHITE,Color.RED,Color.GREEN,Color.BLUE,Color.YELLOW};
 private final String[] colorKeys={"white","red","green","blue","yellow","custom"};
 private final Map<Integer,Map<Integer,int[]>> draft=new LinkedHashMap<>();
 private final ArrayList<Integer> ids=new ArrayList<>();
 private final Map<Integer,String> lampNames=new LinkedHashMap<>();
 private final java.util.concurrent.ExecutorService namesWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
 private final String operation=Diagnostics.id();
 private RootSyncService.SessionInfo session;
 private final SeekBar[] bars=new SeekBar[3];
 private final TextView[] levels=new TextView[3];
 private final CalibrationColorColumn[] columns=new CalibrationColorColumn[3];
 private boolean[] selected;
 private LampCalibration calibration;
 private FrameLayout screen;
 private LinearLayout customControls;
 private Spinner pattern;
 private Button lights,savedShades,cancel;
 private final Map<Integer,Map<Integer,int[]>> savedProfiles=new LinkedHashMap<>();
 private TextView hex,scope;
 private int customColor=0xffc69c71;
 private int color=Color.WHITE;
 private int correction=ColorAdjustments.GENERAL;
 private boolean updating;
 private long lastSliderLog;
 private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
 private final Runnable check=new Runnable(){
  public void run(){
   RootSyncService.SessionInfo current=RootSyncService.calibrationSession();
   if(current==null||session==null||!current.id.equals(session.id)){
    Diagnostics.event(operation,"calibration.closed.session_changed","state="+RootSyncService.state());
    finish();
   }else handler.postDelayed(this,1000);
  }
 };

 @Override protected void attachBaseContext(Context base){super.attachBaseContext(AppLanguage.wrap(base));}
 @Override protected void onCreate(Bundle state){
  super.onCreate(state);
  Diagnostics.init(this);
  session=RootSyncService.calibrationSession();
  if(session==null){finish();return;}
  calibration=new LampCalibration(this,session.bridge);
  for(RootSyncCore.Lamp lamp:session.lamps){
   ids.add(lamp.id);
   draft.put(lamp.id,calibration.read(lamp.id));
   savedProfiles.put(lamp.id,calibration.read(lamp.id));
   String fallback=t("calibration_lamp")+" "+lamp.id;
   lampNames.put(lamp.id,getSharedPreferences("direct_tuning",0).getString("lamp_name_"+session.bridge+"_"+lamp.id,fallback));
  }
  Diagnostics.event(operation,"calibration.opened","session="+session.id+" bridge="+session.bridge+" area="+session.area+" lights="+ids);
  if(ids.isEmpty()){finish();return;}
  selected=new boolean[ids.size()];
  java.util.Set<String> remembered=calibration.selectedLights();
  boolean hasSelection=false;
  for(int i=0;i<ids.size();i++){
   selected[i]=remembered.contains(Integer.toString(ids.get(i)));
   hasSelection|=selected[i];
  }
  if(!hasSelection)selected[0]=true;
  getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
      |View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
  screen=new FrameLayout(this);
  LinearLayout panel=new MenuLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setBackgroundColor(Color.rgb(25,38,65));
  panel.setPadding(dp(14),dp(10),dp(14),dp(10));
  FrameLayout.LayoutParams position=new FrameLayout.LayoutParams(
      (int)(getResources().getDisplayMetrics().widthPixels*.62f),-2,Gravity.CENTER);
  screen.addView(panel,position);
  TextView title=label(panel,t("calibration"));title.setTextSize(18);
  LinearLayout body=new MenuLayout(this);panel.addView(body);
  LinearLayout palette=new MenuLayout(this);palette.setOrientation(LinearLayout.VERTICAL);
  body.addView(palette,new LinearLayout.LayoutParams(0,-2,1));
  LinearLayout adjustment=new MenuLayout(this);adjustment.setOrientation(LinearLayout.VERTICAL);
  adjustment.setPadding(dp(12),0,0,0);
  body.addView(adjustment,new LinearLayout.LayoutParams(0,-2,1.25f));
  String[] names=new String[colorKeys.length];
  for(int i=0;i<names.length;i++)names[i]=t("calibration_"+colorKeys[i]);
  pattern=new Spinner(this);pattern.setId(View.generateViewId());MenuStyle.apply(pattern);
  pattern.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names));
  palette.addView(pattern,new LinearLayout.LayoutParams(-1,-2));
  pattern.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
   public void onNothingSelected(AdapterView<?> parent){}
   public void onItemSelected(AdapterView<?> parent,View view,int i,long item){showPattern(i);}
  });
  makeCustomControls(palette);
  lights=button(adjustment,"",this::chooseLights,new LinearLayout.LayoutParams(-1,-2));
  explain(lights,"calibration_help_lights");
  scope=label(adjustment,"");
  scope.setTextSize(12);
  TextView selectionHint=label(adjustment,t("calibration_selection_hint"));selectionHint.setTextSize(12);
  for(int c=0;c<3;c++){
   final int channel=c;
   LinearLayout row=new MenuLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);adjustment.addView(row);
   levels[c]=label(row,"");levels[c].setMinWidth(dp(68));
   SeekBar slider=new SeekBar(this);slider.setMax(100);slider.setKeyProgressIncrement(1);bars[c]=slider;
   row.addView(slider,new LinearLayout.LayoutParams(0,dp(36),1));
   slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    public void onProgressChanged(SeekBar bar,int value,boolean user){
     if(!user||updating)return;
     long now=android.os.SystemClock.elapsedRealtime();
     if(now-lastSliderLog>=250){
      lastSliderLog=now;
      Diagnostics.event(operation,"calibration.slider.changed","channel="+channel+" gain_percent="+(50+value)+" selected="+selectedIds());
     }
     for(int i=0;i<ids.size();i++)if(selected[i]){
      Map<Integer,int[]> profile=draft.get(ids.get(i));
      int[] gains=gains(profile).clone();
      gains[channel]=50+value;
      profile.put(correction,gains);
     }
     showGains();preview();
    }
    public void onStartTrackingTouch(SeekBar bar){}
    public void onStopTrackingTouch(SeekBar bar){Diagnostics.event(operation,"calibration.slider.released","channel="+channel+" gain_percent="+(50+bar.getProgress())+" selected="+selectedIds());}
   });
  }
  LinearLayout storage=new MenuLayout(this);panel.addView(storage);
  savedShades=action(storage,t("calibration_saved"),this::chooseSaved);
  explain(savedShades,"calibration_help_saved");
  savedShades.setTextSize(12);
  savedShades.setId(View.generateViewId());
  columns[2].setNextFocusRightId(savedShades.getId());
  savedShades.setNextFocusLeftId(columns[2].getId());
  helpAction(storage,t("save"),"calibration_help_save",this::requestSave);
  LinearLayout actions=new MenuLayout(this);panel.addView(actions);
  helpAction(actions,t("calibration_defaults"),"calibration_help_defaults",()->{
   for(int i=0;i<ids.size();i++)if(selected[i]){
    Map<Integer,int[]> profile=draft.get(ids.get(i));
    if(correction==ColorAdjustments.GENERAL)profile.put(correction,new int[]{100,100,100});
    else profile.remove(correction);
   }
   Diagnostics.event(operation,"calibration.defaults","correction="+correction+" selected="+selectedIds());
   showGains();preview();
  });
  cancel=helpAction(actions,Strings.get(this,"cancel"),"calibration_help_cancel",()->{
   Diagnostics.event(operation,"calibration.unsaved.discarded","session="+session.id);
   for(int id:ids)draft.put(id,calibration.read(id));
   showGains();preview();
  });
  helpAction(actions,Strings.get(this,"back"),"calibration_help_back",this::finish);
  TextView hint=label(panel,"ⓘ  "+t("calibration_help_hint"));
  hint.setGravity(Gravity.CENTER);hint.setTextSize(12);hint.setPadding(0,dp(5),0,dp(2));
  TextView rgbHint=label(panel,t("calibration_rgb_hint"));rgbHint.setTextSize(12);rgbHint.setGravity(Gravity.CENTER);
  setContentView(screen);updateLights();showPattern(0);pattern.requestFocus();loadNames();
 }

 private void makeCustomControls(LinearLayout palette){
  customControls=new MenuLayout(this);customControls.setOrientation(LinearLayout.VERTICAL);palette.addView(customControls);
  LinearLayout sliders=new MenuLayout(this);customControls.addView(sliders);
  String[] names={"hue","saturation","value"};
  for(int c=0;c<3;c++){
   String name=t("calibration_"+names[c]);
   LinearLayout group=new MenuLayout(this);group.setOrientation(LinearLayout.VERTICAL);
   sliders.addView(group,new LinearLayout.LayoutParams(0,-2,1));
   TextView caption=label(group,name);caption.setGravity(Gravity.CENTER);caption.setTextSize(12);
   columns[c]=new CalibrationColorColumn(this,c,c==0?359:100,0,name,this::customChanged);
   group.addView(columns[c],new LinearLayout.LayoutParams(-1,dp(100)));
   if(c>0){
    columns[c-1].setNextFocusRightId(columns[c].getId());
    columns[c].setNextFocusLeftId(columns[c-1].getId());
   }
  }
  columns[0].setNextFocusLeftId(pattern.getId());
  hex=label(customControls,"");hex.setGravity(Gravity.CENTER);
  hex.setTextSize(12);
  loadCustomColor(customColor);
 }

 private void requestSave(){
  if(correction==ColorAdjustments.GENERAL){saveSettings("");return;}
  EditText name=new EditText(this);
  name.setSingleLine(true);
  name.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
  name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
  name.setText(shadeName(correction));
  name.setSelectAllOnFocus(true);
  LinearLayout content=new MenuLayout(this);content.setPadding(dp(24),0,dp(24),0);
  content.addView(name,new LinearLayout.LayoutParams(-1,-2));
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(t("calibration_name")).setView(content)
      .setNegativeButton(android.R.string.cancel,null)
      .setPositiveButton(t("save"),(d,w)->saveSettings(name.getText().toString().trim())).create();
  name.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
  name.setOnEditorActionListener((v,action,event)->{
   if(action!=android.view.inputmethod.EditorInfo.IME_ACTION_DONE)return false;
   dialog.getButton(AlertDialog.BUTTON_POSITIVE).requestFocus();
   return false;
  });
  dialog.setOnShowListener(d->name.requestFocus());
  dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
  dialog.show();
 }

 private void saveSettings(String name){
  Map<Integer,Map<Integer,int[]>> values=new LinkedHashMap<>();
  for(int i=0;i<ids.size();i++){
   int id=ids.get(i);
   Map<Integer,int[]> profile=new LinkedHashMap<>(draft.get(id));
   if(selected[i]&&correction!=ColorAdjustments.GENERAL)
    profile.putIfAbsent(correction,gains(profile).clone());
   values.put(id,profile);
  }
  if(calibration.save(values,correction,name.isEmpty()&&correction!=ColorAdjustments.GENERAL?hex(correction):name)){
   Diagnostics.event(operation,"calibration.saved","session="+session.id+" correction="+correction+" selected="+selectedIds());
   draft.putAll(values);
   reloadSavedProfiles();updateCancel();preview();
   Toast.makeText(this,t("saved"),Toast.LENGTH_SHORT).show();
  }else Toast.makeText(this,t("save_failed"),Toast.LENGTH_SHORT).show();
 }

 private TreeSet<Integer> savedColors(){
  TreeSet<Integer> saved=new TreeSet<>();
  for(Map<Integer,int[]> profile:savedProfiles.values())saved.addAll(profile.keySet());
  saved.remove(ColorAdjustments.GENERAL);
  return saved;
 }

 private void chooseSaved(){
  TreeSet<Integer> saved=savedColors();
  if(saved.isEmpty()){
   Toast.makeText(this,t("calibration_no_saved"),Toast.LENGTH_SHORT).show();
   return;
  }
  ScrollView scroll=new ScrollView(this){
   @Override protected void onMeasure(int width,int height){
    int limit=(int)(getResources().getDisplayMetrics().heightPixels*.48f);
    if(MeasureSpec.getMode(height)!=MeasureSpec.UNSPECIFIED)limit=Math.min(limit,MeasureSpec.getSize(height));
    super.onMeasure(width,MeasureSpec.makeMeasureSpec(limit,MeasureSpec.AT_MOST));
   }
  };
  LinearLayout rows=new MenuLayout(this);rows.setOrientation(LinearLayout.VERTICAL);
  rows.setPadding(dp(16),0,dp(16),0);scroll.addView(rows);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(t("calibration_saved")).setView(scroll)
      .setNegativeButton(Strings.get(this,"back"),null).create();
  Button first=null;
  for(int color:saved){
   LinearLayout row=new MenuLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);rows.addView(row);
   TextView label=new TextView(this);label.setText(shadeName(color));label.setTextColor(Color.WHITE);
   label.setMaxLines(2);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
   row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
   Button open=shadeAction(row,t("calibration_open"),color,()->{
    dialog.dismiss();loadCustomColor(color);showPattern(colors.length);
   });
   shadeAction(row,t("calibration_delete"),color,()->{dialog.dismiss();confirmDelete(color);});
   if(first==null)first=open;
  }
  Button initial=first;
  dialog.setOnShowListener(d->initial.requestFocus());
  dialog.show();
 }

 private Button shadeAction(LinearLayout row,String text,int color,Runnable action){
  LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-2,-2);
  params.setMarginStart(dp(6));
  Button button=button(row,text,action,params);
  button.setContentDescription(text+" · "+shadeName(color));
  return button;
 }

 private String shadeName(int color){
  String name=calibration.name(color);
  return name.isEmpty()?hex(color):name;
 }

 private void confirmDelete(int color){
  new AlertDialog.Builder(this).setTitle(shadeName(color)).setMessage(t("calibration_delete_confirm"))
      .setNegativeButton(android.R.string.cancel,(dialog,which)->chooseSaved())
      .setPositiveButton(t("calibration_delete"),(dialog,which)->{
       if(calibration.deleteShade(color)){
        for(Map<Integer,int[]> profile:draft.values())profile.remove(color);
        reloadSavedProfiles();
        showGains();preview();
        if(!savedColors().isEmpty())chooseSaved();else savedShades.requestFocus();
       }else Toast.makeText(this,t("save_failed"),Toast.LENGTH_SHORT).show();
      }).show();
 }

 private void chooseLights(){
  boolean[] checked=new boolean[ids.size()+1];
  String[] labels=new String[checked.length];
  labels[0]=t("calibration_all");
  checked[0]=true;
  for(int i=0;i<ids.size();i++){
   labels[i+1]=lampNames.get(ids.get(i))+" (ID "+ids.get(i)+")";
   checked[i+1]=selected[i];
   checked[0]&=selected[i];
  }
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(t("calibration_select"))
   .setMultiChoiceItems(labels,checked,(d,index,on)->{
    ListView list=((AlertDialog)d).getListView();
    checked[index]=on;
    if(index==0)for(int i=1;i<checked.length;i++){checked[i]=on;list.setItemChecked(i,on);}
    else{
     checked[0]=true;
     for(int i=1;i<checked.length;i++)checked[0]&=checked[i];
     list.setItemChecked(0,checked[0]);
    }
    ((AlertDialog)d).getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(anyLight(checked));
   }).setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,(d,w)->{
    System.arraycopy(checked,1,selected,0,selected.length);
    calibration.rememberLights(ids,selected);
    Diagnostics.event(operation,"calibration.selection.changed","selected="+selectedIds());
    updateLights();showGains();preview();
   }).create();
  dialog.show();
 }

 private static boolean anyLight(boolean[] checked){
  for(int i=1;i<checked.length;i++)if(checked[i])return true;
  return false;
 }
 private void updateLights(){
  int count=0;
  for(boolean checked:selected)if(checked)count++;
  lights.setText(t("calibration_select")+" ("+count+"/"+selected.length+")");
 }
 private void loadCustomColor(int rgb){
  customColor=rgb|0xff000000;
  float[] hsv=new float[3];Color.colorToHSV(customColor,hsv);
  columns[0].setValue(Math.min(359,Math.round(hsv[0])));
  columns[1].setValue(Math.round(hsv[1]*100));
  columns[2].setValue(Math.round(hsv[2]*100));
  updateGradients(hsv);
 }
 private void customChanged(){
  float[] hsv={columns[0].value(),columns[1].value()/100f,columns[2].value()/100f};
  customColor=Color.HSVToColor(hsv);
  updateGradients(hsv);
  showPattern(colors.length);
 }
 private void updateGradients(float[] hsv){
  for(CalibrationColorColumn column:columns)column.setGradient(hsv);
  hex.setText(hex(customColor));
 }
 private void showPattern(int index){
  boolean custom=index==colors.length;
  if(pattern.getSelectedItemPosition()!=index)pattern.setSelection(index);
  color=custom?customColor:colors[index];
  correction=custom?color&0xffffff:ColorAdjustments.GENERAL;
  customControls.setVisibility(custom?View.VISIBLE:View.GONE);
  savedShades.setVisibility(custom?View.VISIBLE:View.GONE);
  pattern.setNextFocusDownId(custom?columns[0].getId():View.NO_ID);
  scope.setText(t(custom?"calibration_scope_shade":"calibration_scope_general"));
  screen.setBackgroundColor(color);
  showGains();preview();
 }
 private static String hex(int rgb){return String.format(Locale.ROOT,"#%06X",rgb&0xffffff);}
 private int[] gains(Map<Integer,int[]> profile){return profile.getOrDefault(correction,profile.get(ColorAdjustments.GENERAL));}
 private void showGains(){
  updating=true;
  for(int c=0;c<3;c++){
   int value=-1;boolean mixed=false;
   for(int i=0;i<ids.size();i++)if(selected[i]){
    int next=gains(draft.get(ids.get(i)))[c];
    if(value==-1)value=next;else if(value!=next)mixed=true;
   }
   bars[c].setProgress(mixed?50:value-50);
   levels[c].setText("RGB".charAt(c)+"  "+(mixed?"—":value+"%"));
  }
  updating=false;
  updateCancel();
 }
 private TextView label(LinearLayout parent,String text){
  TextView label=new TextView(this);label.setTextColor(Color.WHITE);label.setText(text);parent.addView(label);return label;
 }
 private Button button(LinearLayout parent,String text,Runnable action,LinearLayout.LayoutParams params){
  Button button=new Button(this);button.setText(text);button.setAllCaps(false);MenuStyle.apply(button);
  parent.addView(button,params);button.setOnClickListener(v->action.run());return button;
 }
 private LinearLayout.LayoutParams actionLayout(){
  LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
  params.setMargins(dp(4),dp(3),dp(4),dp(3));
  return params;
 }
 private Button action(LinearLayout parent,String text,Runnable action){
  return compact(button(parent,text,action,actionLayout()));
 }
 private Button helpAction(LinearLayout parent,String text,String helpKey,Runnable action){
  Button button=action(parent,text,action);
  explain(button,helpKey);
  return button;
 }
 private void reloadSavedProfiles(){
  for(int id:ids)savedProfiles.put(id,calibration.read(id));
 }
 private void updateCancel(){
  if(cancel==null)return;
  boolean dirty=false;
  for(int id:ids){
   Map<Integer,int[]> edits=draft.get(id),saved=savedProfiles.get(id);
   if(!edits.keySet().equals(saved.keySet())){dirty=true;break;}
   for(int key:edits.keySet()){
    if(!java.util.Arrays.equals(edits.get(key),saved.get(key))){dirty=true;break;}
   }
   if(dirty)break;
  }
  boolean moveFocus=!dirty&&cancel.hasFocus();
  cancel.setEnabled(dirty);
  if(moveFocus)pattern.requestFocus();
 }
 private void explain(Button button,String helpKey){
  // Foreground drawing adds no padding or layout space: row geometry stays unchanged.
  button.setForeground(new android.graphics.drawable.Drawable(){
   private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
   @Override public void draw(android.graphics.Canvas canvas){
    float radius=dp(6),x=getBounds().right-dp(9),y=getBounds().top+dp(9);
    paint.setColor(Color.WHITE);paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(1));
    canvas.drawCircle(x,y,radius,paint);
    paint.setStyle(android.graphics.Paint.Style.FILL);paint.setTextSize(dp(10));paint.setTextAlign(android.graphics.Paint.Align.CENTER);
    canvas.drawText("i",x,y-(paint.ascent()+paint.descent())/2,paint);
   }
   @Override public void setAlpha(int alpha){paint.setAlpha(alpha);}
   @Override public void setColorFilter(android.graphics.ColorFilter filter){paint.setColorFilter(filter);}
   @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
  });
  button.setOnLongClickListener(v->{
   Diagnostics.event(operation,"calibration.help","key="+helpKey);
   new AlertDialog.Builder(this).setTitle(button.getText()).setMessage(t(helpKey))
       .setPositiveButton(Strings.get(this,"back"),(dialog,which)->button.requestFocus()).show();
   return true;
  });
 }
 private Button compact(Button button){
  button.setMinHeight(dp(40));
  button.setMinimumHeight(dp(40));
  button.setPadding(dp(8),dp(4),dp(8),dp(4));
  return button;
 }
 private String t(String key){return DirectText.get(this,key);}
 private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
 private java.util.Set<Integer> selectedIds(){
  java.util.Set<Integer> chosen=new java.util.LinkedHashSet<>();
  for(int i=0;i<ids.size();i++)if(selected[i])chosen.add(ids.get(i));
  return chosen;
 }
 private void preview(){
  if(session!=null&&selected!=null)
   calibration.preview(draft,color,correction,selectedIds(),operation,session.id);
 }
 private void loadNames(){
  DirectBridgeProfiles.Profile bridge=DirectBridgeProfiles.currentProfile(this);
  if(bridge==null||!bridge.mac.equals(session.bridge))return;
  namesWorker.execute(()->{
   try{
    org.json.JSONObject lamps=new HueEntertainmentApi(getApplicationContext(),bridge.host,bridge.token).legacyLights();
    Map<Integer,String> names=new LinkedHashMap<>();
    for(int id:ids){
     org.json.JSONObject light=lamps.optJSONObject(Integer.toString(id));
     if(light!=null&&!light.optString("name").trim().isEmpty())names.put(id,light.optString("name"));
    }
    runOnUiThread(()->{
     if(isFinishing()||isDestroyed())return;
     lampNames.putAll(names);
     android.content.SharedPreferences.Editor cache=getSharedPreferences("direct_tuning",0).edit();
     for(Map.Entry<Integer,String> name:names.entrySet())cache.putString("lamp_name_"+session.bridge+"_"+name.getKey(),name.getValue());
     cache.apply();
     Diagnostics.event(operation,"calibration.light_names.loaded","count="+names.size());
    });
   }catch(Exception error){Diagnostics.error(operation,"calibration.light_names.failed",error);}
  });
 }
 @Override protected void onResume(){super.onResume();Diagnostics.event(operation,"calibration.resumed","state="+RootSyncService.state());if(calibration!=null){preview();handler.post(check);}}
 @Override protected void onPause(){Diagnostics.event(operation,"calibration.paused","finishing="+isFinishing());handler.removeCallbacks(check);if(calibration!=null)calibration.clearPreview(operation);super.onPause();}
 @Override protected void onDestroy(){namesWorker.shutdownNow();if(calibration!=null)calibration.clearPreview(operation);super.onDestroy();}
}
