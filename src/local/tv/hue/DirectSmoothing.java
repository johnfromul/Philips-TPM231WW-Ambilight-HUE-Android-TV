package local.tv.hue;

import android.content.Context;

/** User-selected direct colour response, stored in hundredths of a second. */
final class DirectSmoothing {
 static final int MIN=0, MAX=200, DEFAULT=70;
 private DirectSmoothing(){}
 static int gain(Context c){return Math.max(50,Math.min(200,c.getSharedPreferences("direct_tuning",0).getInt("source_gain",100)));}
 static DirectColorSmoother create(Context c){
  double seconds=seconds(c);int gain=gain(c);
  Diagnostics.event("direct","direct.response","smoothing_s="+seconds+" gain_percent="+gain);
  return new DirectColorSmoother(seconds,gain);
 }
 static int clamp(int value){return Math.max(MIN,Math.min(MAX,value));}
 static int load(Context context){return clamp(context.getSharedPreferences("direct_tuning",0).getInt("smoothing_centiseconds",DEFAULT));}
 static double seconds(Context context){return load(context)/100.0;}
}
