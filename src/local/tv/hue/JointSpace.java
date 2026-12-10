package local.tv.hue;

import android.content.Context;
import java.io.IOException;
import java.util.Arrays;
import org.json.JSONObject;

/** A missing Air wizard is not evidence that the TV provides usable RGB frames. */
final class JointSpace {
 private JointSpace(){}
 static boolean useAir(Context c){
  return AirCapability.available(c)&&c.getSharedPreferences("direct_tuning",0).getBoolean("use_air",true);
 }
 static boolean privateOnly(Context c){
  // Older Philips LinkService shares the descriptor but assigns different operations
  // to the same Binder numbers. Never write the newer schema on these TVs.
  return android.os.Build.VERSION.SDK_INT<29||(!QrPairingActivity.hasQr(c)&&!AirCapability.available(c));
 }
 static String selected(Context c){
  return c.getSharedPreferences("direct_tuning",0).getString("pixels","auto");
 }
 static String resolved(Context c){
  String choice=selected(c);
  return "auto".equals(choice)?c.getSharedPreferences("zone_probe",0).getString("source","measured"):choice;
 }
 static void rememberSides(Context c,int[] sizes){
  int mask=0;
  for(int i=0;i<10;i++)if(sizes[i<4?0:i==4?1:i<9?2:3]>0)mask|=1<<i;
  c.getSharedPreferences("zone_probe",0).edit().putString("side_mask",Integer.toString(mask)).apply();
 }
 static int positions(Context c){
  if(useAir(c))return 1023;
  int mask=Integer.parseInt(c.getSharedPreferences("zone_probe",0).getString("side_mask","1023"));
  return mask==0?1023:mask;
 }
 static int[] topology(JSONObject topology)throws Exception{
  int[] sizes=new int[4];int total=0;
  for(int i=0;i<4;i++){
   String side=new String[]{"left","top","right","bottom"}[i];
   int n=i==3&&!topology.has(side)?0:topology.getInt(side);
   if(n<0||n>128)throw new IOException("Invalid Ambilight topology");
   sizes[i]=n;total+=n;
  }
  if(total==0)throw new IOException("No Ambilight zones");
  return sizes;
 }
 static final class Sample {
  int frames,changes,lit;
  boolean usable(){return frames>=2;}
  public String toString(){return "frames="+frames+" changes="+changes+" nonblack="+lit;}
 }
 static Sample sample(Context c,int[] sizes,boolean processed){
  Sample result=new Sample();
  String name=processed?"processed":"measured";
  TvApiClient api=null;
  try{
   api=new TvApiClient(c);api.limitOperationTime(6500);api.openMeasuredStream();
   int[][][] previous=null;
   for(int i=0;i<4;i++){
    JSONObject frame=api.readFrame(processed).getJSONObject("layer1");
    int[][][] rgb=DirectTvApiSource.zones(frame,sizes);
    boolean lit=false;
    for(int[][] side:rgb)for(int[] pixel:side)for(int channel:pixel)lit|=channel!=0;
    if(lit)result.lit++;
    if(previous!=null&&!Arrays.deepEquals(previous,rgb))result.changes++;
    previous=rgb;result.frames++;
    if(i<3)Thread.sleep(180);
   }
  }catch(Exception e){Diagnostics.error("zones","probe."+name+".error",e);}
  finally{if(api!=null)api.closeMeasuredStream();}
  Diagnostics.event("zones","probe."+name,result.toString());
  return result;
 }
 static String choose(String mode,Sample measured,Sample processed){
  return choose(mode,measured,processed,false);
 }
 static String choose(String mode,Sample measured,Sample processed,boolean preferProcessed){
  if("processed".equals(mode))return processed.usable()?"processed":null;
  if("measured".equals(mode))return measured.usable()?"measured":null;
  // A static image or a black scene is valid. Prefer changing samples when available.
  if(processed.usable()&&(!measured.usable()||measured.changes==0&&processed.changes>0
      ||measured.lit==0&&processed.lit>0))return "processed";
  if(preferProcessed&&processed.usable()&&!(processed.changes==0&&measured.changes>0)
      &&!(processed.lit==0&&measured.lit>0))return "processed";
  return measured.usable()?"measured":null;
 }
 static String probe(Context c)throws Exception{
  TvApiClient api=new TvApiClient(c);
  api.limitOperationTime(8000);
  try{Diagnostics.event("zones","probe.native_power","power="+api.getPower());}
  catch(Exception e){Diagnostics.error("zones","probe.native_power.failed",e);}
  api.limitOperationTime(8000);
  try{Diagnostics.event("zones","probe.ambilight_power","power="+api.getAmbilightPower());}
  catch(Exception e){Diagnostics.error("zones","probe.ambilight_power.failed",e);}
  api.limitOperationTime(8000);
  int[] sizes=topology(api.getAmbilightTopology());
  rememberSides(c,sizes);
  Diagnostics.event("zones","probe.topology","left,top,right,bottom="+Arrays.toString(sizes));
  Sample measured=sample(c,sizes,false),processed=sample(c,sizes,true);
  String source=choose(selected(c),measured,processed,MainMenuFooter.qm161());
  if(source==null)throw new IOException("No readable colour source");
  c.getSharedPreferences("zone_probe",0).edit().putString("source",source).apply();
  Diagnostics.event("zones","probe.selected","mode="+selected(c)+" source="+source);
  return source;
 }
}
