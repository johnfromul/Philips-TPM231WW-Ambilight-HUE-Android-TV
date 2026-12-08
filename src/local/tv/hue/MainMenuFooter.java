package local.tv.hue;

import android.content.Context;
import android.graphics.Color;
import android.widget.LinearLayout;
import android.widget.TextView;

final class MainMenuFooter extends LinearLayout {
 private final TextView deviceDetails;
 private final String deviceFirmware,deviceModel,deviceUnavailable;

 MainMenuFooter(Context context){
  super(context);
  String lang=getResources().getConfiguration().locale.getLanguage();
  String version="";try{version=context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName;}catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
  TextView credits=new TextView(context);credits.setText("v"+version+"\norfin22 (fromul)\nToengel (https://toengel.net/philipsblog)");
  credits.setTextColor(Color.LTGRAY);credits.setTextSize(12);credits.setGravity(android.view.Gravity.START);credits.setPadding(24,4,24,12);
  setBaselineAligned(false);setOrientation(HORIZONTAL);setGravity(android.view.Gravity.BOTTOM);
  addView(credits,new LinearLayout.LayoutParams(0,-2,1));
  String firmware=Firmware.VALUE;
  String model=readProperty("persist.sys.set_type");if(model.isEmpty())model=android.os.Build.MODEL;
  String firmwareLabel="cs".equals(lang)?"Verze firmwaru":"de".equals(lang)?"Firmware-Version":"fr".equals(lang)?"Version du firmware":"es".equals(lang)?"Versión de firmware":"pl".equals(lang)?"Wersja oprogramowania":"Firmware version";
  String modelLabel="cs".equals(lang)?"Model zařízení":"de".equals(lang)?"Gerätemodell":"fr".equals(lang)?"Modèle":"es".equals(lang)?"Modelo":"pl".equals(lang)?"Model urządzenia":"Device model";
  String unavailable="cs".equals(lang)?"nedostupné":"de".equals(lang)?"nicht verfügbar":"fr".equals(lang)?"indisponible":"es".equals(lang)?"no disponible":"pl".equals(lang)?"niedostępne":"unavailable";
  deviceFirmware=firmwareLabel+": "+(firmware.isEmpty()?unavailable:firmware);
  deviceModel=modelLabel+": "+(model==null||model.isEmpty()?unavailable:model);
  deviceUnavailable=unavailable;
  TextView device=deviceDetails=new TextView(context);device.setTextColor(Color.LTGRAY);device.setTextSize(12);device.setGravity(android.view.Gravity.END);device.setPadding(24,4,24,12);
  refreshDeviceDetails();
  addView(device,new LinearLayout.LayoutParams(0,-2,1));
 }
 void refreshDeviceDetails(){
  if(deviceDetails==null)return;
  String ip=deviceUnavailable;
  try{
   android.net.ConnectivityManager connectivity=getContext().getSystemService(android.net.ConnectivityManager.class);
   android.net.LinkProperties links=connectivity.getLinkProperties(connectivity.getActiveNetwork());
   if(links!=null){
    for(android.net.LinkAddress link:links.getLinkAddresses()){
     if(link.getAddress() instanceof java.net.Inet4Address){ip=link.getAddress().getHostAddress();break;}
    }
   }
  }catch(RuntimeException ignored){}
  deviceDetails.setText(deviceFirmware+"\n"+deviceModel+"\nIP: "+ip);
 }
 private static final class Firmware {
  static final String VALUE=detect();
  static String detect(){
   String value=readProperty("ro.odm.tpvision.product.swver");
   return value.isEmpty()?readProperty("ro.tpvision.product.swversion"):value;
  }
 }
 static boolean qm161(){return Firmware.VALUE.matches("(?i)QM161E([._-].*)?");}
 private static String readProperty(String key){Process process=null;try{process=new ProcessBuilder("/system/bin/getprop",key).start();if(!process.waitFor(1,java.util.concurrent.TimeUnit.SECONDS))return "";byte[] b=new byte[256];int n=process.getInputStream().read(b);return n<0?"":new String(b,0,n,"UTF-8").trim();}catch(Exception e){return "";}finally{if(process!=null)process.destroy();}}
}
