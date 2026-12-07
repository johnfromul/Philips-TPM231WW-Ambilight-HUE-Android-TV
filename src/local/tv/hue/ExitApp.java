package local.tv.hue;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.SystemClock;
import android.widget.Toast;

final class ExitApp {
 private ExitApp(){}

 static void show(Activity activity){
  float density=activity.getResources().getDisplayMetrics().density;
  android.widget.LinearLayout content=new MenuLayout(activity);
  content.setOrientation(android.widget.LinearLayout.VERTICAL);
  int gap=Math.round(8*density);
  content.setPadding(gap*2,gap,gap*2,gap*2);
  android.widget.TextView progress=new android.widget.TextView(activity);
  progress.setText(DirectText.get(activity,"stopping"));
  progress.setTextColor(android.graphics.Color.WHITE);
  progress.setVisibility(android.view.View.GONE);content.addView(progress);
  android.widget.LinearLayout row=new MenuLayout(activity);
  row.setBaselineAligned(false);
  content.addView(row);
  android.widget.Button back=button(activity,row,Strings.get(activity,"back"),gap);
  android.widget.Button stop=button(activity,row,DirectText.get(activity,"exit_stop"),gap);
  android.widget.Button keep=button(activity,row,DirectText.get(activity,"exit_keep"),gap);
  AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(DirectText.get(activity,"exit_app"))
      .setView(content).create();
  back.setOnClickListener(v->dialog.dismiss());
  keep.setOnClickListener(v->{dialog.dismiss();activity.finishAffinity();});
  Runnable refresh=()->{
   boolean active=RootSyncService.sessionActive()||RootRecovery.pending(activity)||RootSessionGate.busy();
   stop.setEnabled(active);keep.setText(DirectText.get(activity,active?"exit_keep":"exit_only"));
   if(UiStatus.paired(activity))new Thread(()->{
    String power="unknown";
    try{TvApiClient api=new TvApiClient(activity);api.limitOperationTime(2000);power=api.getPower();}
    catch(Exception error){Diagnostics.event("exit","exit.native_state.unavailable",error.getClass().getSimpleName());}
    boolean nativeOff="Off".equals(power);
    activity.runOnUiThread(()->{
     if(!dialog.isShowing()||progress.getVisibility()==android.view.View.VISIBLE)return;
     boolean running=RootSyncService.sessionActive()||RootRecovery.pending(activity)||RootSessionGate.busy()||!nativeOff;
     stop.setEnabled(running);keep.setText(DirectText.get(activity,running?"exit_keep":"exit_only"));
    });
   },"exit-state").start();
  };
  dialog.setOnShowListener(d->{refresh.run();keep.requestFocus();});
  stop.setOnClickListener(v->{
    for(android.widget.Button button:new android.widget.Button[]{back,stop,keep})button.setEnabled(false);
    dialog.setCancelable(false);progress.setVisibility(android.view.View.VISIBLE);
    new Thread(()->{
     Exception failed=null;
     try{
      activity.startService(new Intent(activity,RootSyncService.class).setAction(RootSyncService.STOP));
      long deadline=SystemClock.elapsedRealtime()+30000;
      while(RootSyncService.sessionActive()||RootSessionGate.busy()){
       if(SystemClock.elapsedRealtime()>=deadline)throw new java.io.IOException("Synchronization stop timed out");
       Thread.sleep(100);
      }
      if(RootRecovery.pending(activity))throw new java.io.IOException("Light recovery is pending");
      activity.stopService(new Intent(activity,NativeBootService.class));
      if(UiStatus.paired(activity)){
       TvApiClient api=new TvApiClient(activity);
       if(JointSpace.privateOnly(activity)){
        if("On".equals(api.getPower()))api.setPower(false);
       }else api.setPower(false,()->NativeLink.notifyService(activity,false));
      }
     }catch(Exception error){
      failed=error;
      Diagnostics.error("exit","exit.stop.failed",error);
     }
     boolean success=failed==null;
     activity.runOnUiThread(()->{
      if(activity.isFinishing()||activity.isDestroyed())return;
      dialog.dismiss();
      if(success)activity.finishAffinity();
      else Toast.makeText(activity,DirectText.get(activity,"exit_failed"),Toast.LENGTH_LONG).show();
     });
    },"exit-stop").start();
  });
  dialog.show();
 }
 private static android.widget.Button button(Activity activity,android.widget.LinearLayout row,String text,int gap){
  android.widget.Button button=new android.widget.Button(activity);
  button.setText(text);button.setAllCaps(false);button.setFocusableInTouchMode(true);
  button.setMinHeight(Math.round(48*activity.getResources().getDisplayMetrics().density));
  button.setPadding(gap,gap,gap,gap);MenuStyle.apply(button);
  android.widget.LinearLayout.LayoutParams params=new android.widget.LinearLayout.LayoutParams(0,android.view.ViewGroup.LayoutParams.MATCH_PARENT,1);
  params.setMargins(gap,gap,gap,gap);row.addView(button,params);
  return button;
 }
}
