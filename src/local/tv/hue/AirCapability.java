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

 private AirCapability(){}
}
