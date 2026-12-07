package local.tv.hue;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** RGB calibration applied to each lamp after either direct colour source has been sampled. */
final class LampCalibration {
 private static volatile long revision;
 private static volatile CalibrationPreview preview;
 private static final java.util.concurrent.atomic.AtomicLong sequence=new java.util.concurrent.atomic.AtomicLong();
 private final String session;
 private long lastPreviewLog;
 private long lastMismatch;
 private final SharedPreferences prefs;
 private final String bridge;
 private final Map<Integer,Map<Integer,int[]>> gains=new HashMap<>();
 private long loaded=-1;

 LampCalibration(Context context,String bridge){this(context,bridge,"");}
 LampCalibration(Context context,String bridge,String session){
  prefs=context.getSharedPreferences("direct_tuning",0);
  this.bridge=DirectBridgeProfiles.mac(bridge);this.session=session;
 }

 private String key(int lamp,int channel){return "rgb_"+bridge+"_"+lamp+"_"+channel;}
 private String samplePrefix(){return "rgb_samples_"+bridge+"_";}
 private String sampleKey(int lamp){return samplePrefix()+lamp;}
 java.util.Set<String> selectedLights(){
  String saved=prefs.getString("calibration_lights_"+bridge,"");
  return new java.util.HashSet<>(java.util.Arrays.asList(saved.split(",")));
 }
 void rememberLights(List<Integer> ids,boolean[] selected){
  java.util.StringJoiner value=new java.util.StringJoiner(",");
  for(int i=0;i<ids.size();i++)if(selected[i])value.add(Integer.toString(ids.get(i)));
  prefs.edit().putString("calibration_lights_"+bridge,value.toString()).apply();
 }

 private String nameKey(int color){return "rgb_name_"+bridge+"_"+color;}
 String name(int color){return prefs.getString(nameKey(color),"");}

 boolean deleteShade(int color){
  SharedPreferences.Editor edit=prefs.edit().remove(nameKey(color));
  try{
   for(Map.Entry<String,?> entry:prefs.getAll().entrySet()){
    if(!entry.getKey().startsWith(samplePrefix())||!(entry.getValue() instanceof String))continue;
    JSONObject samples=new JSONObject((String)entry.getValue());
    if(samples.remove(Integer.toString(color))!=null)edit.putString(entry.getKey(),samples.toString());
   }
  }catch(org.json.JSONException error){
   Diagnostics.error("direct","calibration.delete_error",error);
   return false;
  }
  if(!edit.commit())return false;
  revision++;
  Diagnostics.event("calibration","calibration.settings.changed","bridge="+bridge+" revision="+revision);
  return true;
 }

 Map<Integer,int[]> read(int lamp){
  Map<Integer,int[]> profile=new HashMap<>();
  profile.put(ColorAdjustments.GENERAL,new int[]{readGain(lamp,0),readGain(lamp,1),readGain(lamp,2)});
  try{
   JSONObject samples=new JSONObject(prefs.getString(sampleKey(lamp),"{}"));
   for(java.util.Iterator<String> keys=samples.keys();keys.hasNext();){
    String key=keys.next();
    int color=Integer.parseInt(key);
    JSONArray sample=samples.optJSONArray(key);
    if(color<0||color>0xffffff||sample==null||sample.length()!=3)continue;
    profile.put(color,new int[]{clamp(sample.optInt(0,100)),clamp(sample.optInt(1,100)),clamp(sample.optInt(2,100))});
   }
  }catch(org.json.JSONException|NumberFormatException e){
   Diagnostics.error("direct","calibration.invalid_samples",e);
  }
  return profile;
 }

 private int readGain(int lamp,int channel){return clamp(prefs.getInt(key(lamp,channel),100));}
 private static int clamp(int value){return Math.max(50,Math.min(150,value));}

 boolean save(Map<Integer,Map<Integer,int[]>> values,int color,String name){
  SharedPreferences.Editor edit=prefs.edit();
  for(Map.Entry<Integer,Map<Integer,int[]>> entry:values.entrySet()){
   int lamp=entry.getKey();
   Map<Integer,int[]> profile=entry.getValue();
   int[] general=profile.get(ColorAdjustments.GENERAL);
   for(int c=0;c<3;c++)edit.putInt(key(lamp,c),general[c]);
   JSONObject samples=new JSONObject();
   for(Map.Entry<Integer,int[]> sample:profile.entrySet()){
    if(sample.getKey()==ColorAdjustments.GENERAL)continue;
    int[] rgb=sample.getValue();
    try{samples.put(Integer.toString(sample.getKey()),new JSONArray().put(rgb[0]).put(rgb[1]).put(rgb[2]));}
    catch(org.json.JSONException e){return false;}
   }
   edit.putString(sampleKey(lamp),samples.toString());
  }
  if(color!=ColorAdjustments.GENERAL)edit.putString(nameKey(color),name);
  if(!edit.commit())return false;
  revision++;
  Diagnostics.event("calibration","calibration.settings.changed","bridge="+bridge+" revision="+revision);
  return true;
 }

 void preview(Map<Integer,Map<Integer,int[]>> values,int color,int correction,java.util.Set<Integer> selected,
              String operation,String session){
  Map<Integer,int[]> adjustments=new java.util.LinkedHashMap<>();
  for(int light:selected){
   Map<Integer,int[]> profile=values.get(light);
   if(profile==null)throw new IllegalArgumentException("Calibration light is not in this session");
   adjustments.put(light,profile.getOrDefault(correction,profile.get(ColorAdjustments.GENERAL)));
  }
  CalibrationPreview requested=new CalibrationPreview(operation,session,bridge,sequence.incrementAndGet(),color,correction,adjustments);
  preview=requested;
  long now=android.os.SystemClock.elapsedRealtime();
  if(now-lastPreviewLog>=250){lastPreviewLog=now;Diagnostics.event(operation,"calibration.preview.requested",requested.detail());}
 }
 void clearPreview(String operation){
  CalibrationPreview value=preview;
  if(value!=null&&value.operation.equals(operation)){
   preview=null;Diagnostics.event(operation,"calibration.preview.cleared","preview_seq="+value.sequence);
  }
 }
 static void clearSession(String session){
  CalibrationPreview value=preview;
  if(value!=null&&value.session.equals(session))preview=null;
 }

 CalibrationPreview apply(List<RootSyncCore.Lamp> lamps,int[][] pixels){
  long current=revision;
  if(loaded!=current){
   gains.clear();
   for(RootSyncCore.Lamp lamp:lamps)gains.put(lamp.id,read(lamp.id));
   loaded=current;
  }
  CalibrationPreview requested=preview;
  CalibrationPreview active=requested!=null&&requested.matches(bridge,session)?requested:null;
  long now=android.os.SystemClock.elapsedRealtime();
  if(requested!=null&&active==null&&now-lastMismatch>=5000){
   lastMismatch=now;
   Diagnostics.event(requested.operation,"calibration.preview.session_mismatch",
       "engine_session="+session+" engine_bridge="+bridge+" "+requested.detail());
  }
  for(int i=0;i<lamps.size();i++){
   int id=lamps.get(i).id;
   if(active!=null)active.apply(id,pixels[i]);
   else ColorAdjustments.apply(pixels[i],gains.get(id));
  }
  return active;
 }
}
