package local.tv.hue;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

final class CalibrationColorColumn extends View {
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final int channel,max;
 private final String label;
 private final Runnable changed;
 private int value;
 private Shader gradient;
 private int[] stops;

 CalibrationColorColumn(Context context,int channel,int max,int initial,String label,Runnable changed){
  super(context);
  this.channel=channel;
  this.max=max;
  this.value=initial;
  this.label=label;
  this.changed=changed;
  setId(View.generateViewId());
  setFocusable(true);
  setClickable(true);
  updateDescription();
 }

 int value(){return value;}
 void setValue(int value){this.value=value;updateDescription();invalidate();}
 void setGradient(float[] hsv){
  int samples=channel==0?7:2;
  int[] colors=new int[samples];
  float[] endpoint=hsv.clone();
  if(channel==0){endpoint[1]=1;endpoint[2]=1;}
  if(channel==1)endpoint[2]=1;
  for(int i=0;i<samples;i++){
   endpoint[channel]=i*(channel==0?60f:1f);
   colors[i]=Color.HSVToColor(endpoint);
  }
  stops=colors;
  updateShader();
 }

 @Override protected void onSizeChanged(int width,int height,int previousWidth,int previousHeight){
  super.onSizeChanged(width,height,previousWidth,previousHeight);
  updateShader();
 }
 private void updateShader(){
  if(stops!=null)gradient=new LinearGradient(0,margin(),0,Math.max(margin()+1,getHeight()-margin()),stops,null,Shader.TileMode.CLAMP);
  invalidate();
 }

 private float margin(){return 8*getResources().getDisplayMetrics().density;}
 @Override protected void onDraw(Canvas canvas){
  float inset=margin(),top=inset,bottom=getHeight()-inset,right=getWidth()-inset;
  paint.setColor(isFocused()?0xffffdf62:0xff8293ae);
  canvas.drawRect(inset-2,top-2,right+2,bottom+2,paint);
  paint.setShader(gradient);
  canvas.drawRect(inset,top,right,bottom,paint);
  paint.setShader(null);
  float y=top+(bottom-top)*value/max;
  paint.setColor(Color.BLACK);
  canvas.drawRect(inset-3,y-4,right+3,y+4,paint);
  paint.setColor(Color.WHITE);
  canvas.drawRect(inset-4,y-2,right+4,y+2,paint);
 }

 @Override protected void onFocusChanged(boolean focused,int direction,android.graphics.Rect prior){
  super.onFocusChanged(focused,direction,prior);
  invalidate();
 }
 @Override public boolean onKeyDown(int key,KeyEvent event){
  if(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){
   int step=channel==0?(event.getRepeatCount()>4?6:1):(event.getRepeatCount()>4?4:1);
   change(value+(key==KeyEvent.KEYCODE_DPAD_UP?-step:step));
   return true;
  }
  return super.onKeyDown(key,event);
 }
 @Override public boolean onTouchEvent(MotionEvent event){
  switch(event.getActionMasked()){
   case MotionEvent.ACTION_DOWN:requestFocus();break;
   case MotionEvent.ACTION_MOVE:break;
   case MotionEvent.ACTION_UP:performClick();break;
   default:return super.onTouchEvent(event);
  }
  change(Math.round(max*(event.getY()-margin())/Math.max(1,getHeight()-2*margin())));
  return true;
 }
 @Override public boolean performClick(){super.performClick();return true;}
 @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
  super.onInitializeAccessibilityNodeInfo(info);
  info.setClassName("android.widget.SeekBar");
  info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,0,max,value));
  info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
 }
 @Override public boolean performAccessibilityAction(int action,android.os.Bundle args){
  if(args!=null&&action==AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId()){
   change(Math.round(args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)));return true;
  }
  return super.performAccessibilityAction(action,args);
 }
 private void change(int value){
  value=Math.max(0,Math.min(max,value));
  if(value==this.value)return;
  setValue(value);
  changed.run();
 }
 private void updateDescription(){setContentDescription(label+" "+value+(channel==0?"°":"%"));}
}
