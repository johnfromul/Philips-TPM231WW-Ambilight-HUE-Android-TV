package local.tv.hue;

import java.util.Map;

/** Adjust colors near saved RGB samples, fading back to the lamp-wide gain. */
final class ColorAdjustments {
 static final int GENERAL=-1;
 private static final int RADIUS=64*257;
 private static final long RADIUS_SQUARED=(long)RADIUS*RADIUS;

 private ColorAdjustments(){}

 static void apply(int[] pixel,Map<Integer,int[]> gains){
  int[] general=gains.get(GENERAL);
  int red=pixel[0],green=pixel[1],blue=pixel[2];
  float redOffset=0,greenOffset=0,blueOffset=0,totalWeight=0;
  for(Map.Entry<Integer,int[]> entry:gains.entrySet()){
   int color=entry.getKey();
   if(color==GENERAL)continue;
   long dr=red-((color>>16)&255)*257,dg=green-((color>>8)&255)*257,db=blue-(color&255)*257;
   long distance=dr*dr+dg*dg+db*db;
   if(distance==0){
    int[] exact=entry.getValue();
    for(int c=0;c<3;c++)pixel[c]=scale(pixel[c],exact[c]);
    return;
   }
   if(distance>=RADIUS_SQUARED)continue;
   float weight=1f-(float)distance/RADIUS_SQUARED;
   weight*=weight;
   int[] sample=entry.getValue();
   redOffset+=(sample[0]-general[0])*weight;
   greenOffset+=(sample[1]-general[1])*weight;
   blueOffset+=(sample[2]-general[2])*weight;
   totalWeight+=weight;
  }
  float divisor=Math.max(1,totalWeight);
  pixel[0]=scale(red,general[0]+redOffset/divisor);
  pixel[1]=scale(green,general[1]+greenOffset/divisor);
  pixel[2]=scale(blue,general[2]+blueOffset/divisor);
 }

 private static int scale(int value,float gain){
  return Math.min(65535,(int)(value*gain/100));
 }
}
