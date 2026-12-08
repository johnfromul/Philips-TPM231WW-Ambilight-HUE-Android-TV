package local.tv.hue;

import java.io.IOException;

/** Only a missing or inconsistent brightness reading merits another snapshot. */
final class BrightnessCheck {
 private static final int[] DELAYS_MS={350,700,1200};
 static final class Mismatch extends IOException {
  Mismatch(){super("Inconsistent light brightness");}
 }
 interface Read {String capture(int attempt)throws Exception;}
 interface Pause {void sleep(int ms)throws InterruptedException;}
 static String retry(Read read,Pause pause)throws Exception{
  for(int i=0;;i++){
   try{return read.capture(i+1);}
   catch(Mismatch mismatch){
    if(i>=DELAYS_MS.length)throw mismatch;
    pause.sleep(DELAYS_MS[i]);
   }
  }
 }
 static void verify(int id,int attempt,int bri,double percent)throws Mismatch{
  boolean present=bri>=0&&bri<=254;
  double delta=Math.abs(bri*100.0/254.0-percent);
  boolean valid=present&&percent>=0&&percent<=100&&delta<=.8;
  Diagnostics.event("direct","direct.light.snapshot.brightness","light="+id+" attempt="+attempt
    +" v1_bri="+(present?String.valueOf(bri):"missing_or_invalid")+" v2_percent="+percent
    +" delta_pp="+(present?String.valueOf(delta):"unknown")+" consistent="+valid);
  if(!valid)throw new Mismatch();
 }
 private BrightnessCheck(){}
}
