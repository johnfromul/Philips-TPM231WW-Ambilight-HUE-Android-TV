package local.tv.hue;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.view.accessibility.AccessibilityEvent;

/** Optional remote-control assistance for the Philips Ambilight Air setup wizard. */
public final class PairingAccessibility extends AccessibilityService {
 private static PairingAccessibility instance;
 private AirWizardRemote airRemote;
 private static Runnable readinessListener;

 static boolean ready(){return instance!=null;}

 static void setReadinessListener(Runnable listener){readinessListener=listener;}
 private static void reportReadiness(){if(readinessListener!=null)readinessListener.run();}

 static void disableAfterPairing(){
  PairingAccessibility service=instance;
  if(service==null)return;
  try{service.disableSelf();}
  catch(RuntimeException error){Diagnostics.error("pairing","accessibility.disable.failed",error);}
 }

 @Override protected void onServiceConnected(){
  instance=this;
  configureWindowAccess(false);
  reportReadiness();
 }

 private void configureWindowAccess(boolean active){
  AccessibilityServiceInfo info=getServiceInfo();
  if(info==null)return;
  info.eventTypes=active?AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED|AccessibilityEvent.TYPE_WINDOWS_CHANGED:0;
  info.flags=active?AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS|AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS:0;
  info.packageNames=null;
  setServiceInfo(info);
 }

 static void setAirRemote(boolean active){
  PairingAccessibility service=instance;
  if(service==null)return;
  if(!active){service.closeAirRemote();return;}
  if(service.airRemote!=null&&service.airRemote.isClosed())service.closeAirRemote();
  if(service.airRemote==null){
   service.configureWindowAccess(true);
   service.airRemote=new AirWizardRemote(service,service::configureIdle);
   service.airRemote.start();
  }
 }

 private void configureIdle(){configureWindowAccess(false);}

 private void closeAirRemote(){
  if(airRemote!=null){airRemote.close();airRemote=null;}
 }

 @Override public void onAccessibilityEvent(AccessibilityEvent event){if(airRemote!=null)airRemote.windowChanged();}
 @Override public void onInterrupt(){closeAirRemote();}

 @Override public void onDestroy(){
  closeAirRemote();
  if(instance==this){instance=null;reportReadiness();}
  super.onDestroy();
 }
}
