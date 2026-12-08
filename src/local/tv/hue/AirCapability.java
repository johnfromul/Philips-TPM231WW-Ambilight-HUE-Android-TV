package local.tv.hue;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;

/** Detects the Philips Air wizard without opening it or changing Air settings. */
final class AirCapability {
 private static final ComponentName WIZARD=new ComponentName(
     "org.droidtv.ambiair","org.droidtv.ambiair.ambiairwizard.AmbiAirWizardActivity");

 static boolean available(Context context){
  try{
   ActivityInfo activity=context.getPackageManager().getActivityInfo(WIZARD,0);
   return activity.enabled&&activity.applicationInfo.enabled&&activity.exported
       &&(activity.permission==null||context.checkSelfPermission(activity.permission)==PackageManager.PERMISSION_GRANTED);
  }catch(PackageManager.NameNotFoundException|SecurityException error){
   return false;
  }
 }

 // Hide the Air-only service only on confirmed legacy firmware without the Air package.
 // Package upgrades can add Air. Restore only a component disabled by this code.
 static void updateHelper(Context c){
  PackageManager pm=c.getPackageManager();
  ComponentName helper=new ComponentName(c,PairingAccessibility.class);
  android.content.SharedPreferences flags=c.getSharedPreferences("air_component",0);
  try{
   boolean missing=false;
   try{pm.getApplicationInfo(WIZARD.getPackageName(),PackageManager.MATCH_DISABLED_COMPONENTS);}
   catch(PackageManager.NameNotFoundException absent){missing=true;}
   int state=pm.getComponentEnabledSetting(helper);
   if(missing&&MainMenuFooter.qm161()&&state==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT){
    flags.edit().putBoolean("hidden",true).apply();
    pm.setComponentEnabledSetting(helper,PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP);
   }else if(!missing&&flags.getBoolean("hidden",false)){
    if(state==PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
     pm.setComponentEnabledSetting(helper,PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,PackageManager.DONT_KILL_APP);
    flags.edit().remove("hidden").apply();
   }
  }catch(RuntimeException e){Diagnostics.error("air","helper.visibility.error",e);}
 }
 private AirCapability(){}
}
