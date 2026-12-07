package local.tv.hue;

import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

/** Align controls by their boxes, independently of translated text baselines. */
final class MenuLayout extends LinearLayout {
 MenuLayout(Context context){
  super(context);
  setBaselineAligned(false);
 }

 @Override protected void onMeasure(int widthSpec,int heightSpec){
  super.onMeasure(widthSpec,heightSpec);
  if(getOrientation()!=HORIZONTAL)return;
  boolean hasButton=false;
  for(int i=0;i<getChildCount();i++){
   View child=getChildAt(i);
   if(child.getVisibility()==GONE)continue;
   if(child instanceof Button)hasButton=true;
   // Mixed rows (labels, sliders, lamp position/brightness) retain their own sizing.
   else if(child.getClass()!=View.class)return;
  }
  if(!hasButton)return;
  int height=0;
  for(int i=0;i<getChildCount();i++){
   View child=getChildAt(i);
   if(!(child instanceof Button)||child.getVisibility()==GONE)continue;
   int allocatedHeight=child.getMeasuredHeight();
   child.measure(MeasureSpec.makeMeasureSpec(child.getMeasuredWidth(),MeasureSpec.EXACTLY),
       MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
   height=Math.max(height,Math.max(allocatedHeight,child.getMeasuredHeight()));
  }
  for(int i=0;i<getChildCount();i++){
   View child=getChildAt(i);
   if(child instanceof Button&&child.getVisibility()!=GONE)
    child.getLayoutParams().height=height;
  }
  super.onMeasure(widthSpec,heightSpec);
 }
}
