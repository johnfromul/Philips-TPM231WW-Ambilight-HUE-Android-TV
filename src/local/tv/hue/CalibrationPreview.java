package local.tv.hue;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Immutable RGB test frame. Only selected lights receive the test colour. */
final class CalibrationPreview {
 final String operation,session,bridge;
 final long sequence;
 final int color,correction;
 private final Map<Integer,int[]> selected;

 CalibrationPreview(String operation,String session,String bridge,long sequence,int color,int correction,
                    Map<Integer,int[]> gains){
  if(gains.isEmpty())throw new IllegalArgumentException("Select calibration lights");
  this.operation=operation;this.session=session;this.bridge=bridge;
  this.sequence=sequence;this.color=color;this.correction=correction;
  Map<Integer,int[]> copy=new LinkedHashMap<>();
  for(Map.Entry<Integer,int[]> entry:gains.entrySet()){
   int[] values=entry.getValue();
   if(entry.getKey()<=0||values==null||values.length!=3)throw new IllegalArgumentException("Invalid calibration light");
   for(int value:values)if(value<50||value>150)throw new IllegalArgumentException("Invalid RGB multiplier");
   copy.put(entry.getKey(),values.clone());
  }
  selected=Collections.unmodifiableMap(copy);
 }

 boolean matches(String bridge,String session){return this.bridge.equals(bridge)&&this.session.equals(session);}

 void apply(int light,int[] pixel){
  int[] gains=selected.get(light);
  if(gains==null){java.util.Arrays.fill(pixel,0);return;}
  pixel[0]=scale(((color>>16)&255)*257,gains[0]);
  pixel[1]=scale(((color>>8)&255)*257,gains[1]);
  pixel[2]=scale((color&255)*257,gains[2]);
 }
 private static int scale(int value,int gain){return Math.min(65535,value*gain/100);}

 String detail(){
  StringBuilder out=new StringBuilder("session=").append(session).append(" bridge=").append(bridge)
      .append(" preview_seq=").append(sequence).append(" color_rgb8=")
      .append((color>>16)&255).append(',').append((color>>8)&255).append(',').append(color&255)
      .append(" correction=").append(correction==ColorAdjustments.GENERAL?"general":Integer.toHexString(correction));
  for(Map.Entry<Integer,int[]> entry:selected.entrySet())
   out.append(" selected_light=").append(entry.getKey()).append(" gain_percent=").append(java.util.Arrays.toString(entry.getValue()));
  return out.toString();
 }
}
