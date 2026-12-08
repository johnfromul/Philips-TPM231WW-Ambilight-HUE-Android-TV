package local.tv.hue;

import android.graphics.Color;
import android.widget.Button;

final class InfoBadge {
 static void attach(Button button,int inset){
  final float density=button.getResources().getDisplayMetrics().density;
  // Foreground drawing adds no padding or layout space: row geometry stays unchanged.
  button.setForeground(new android.graphics.drawable.Drawable(){
   private int dp(int n){return Math.round(n*density);}
   private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
   @Override public void draw(android.graphics.Canvas canvas){
    float radius=dp(6),x=getBounds().right-dp(inset),y=getBounds().top+dp(inset);
    paint.setColor(Color.WHITE);paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(1));
    canvas.drawCircle(x,y,radius,paint);
    paint.setStyle(android.graphics.Paint.Style.FILL);paint.setTextSize(dp(10));paint.setTextAlign(android.graphics.Paint.Align.CENTER);
    canvas.drawText("i",x,y-(paint.ascent()+paint.descent())/2,paint);
   }
   @Override public void setAlpha(int alpha){paint.setAlpha(alpha);}
   @Override public void setColorFilter(android.graphics.ColorFilter filter){paint.setColorFilter(filter);}
   @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
  });
 }
 private InfoBadge(){}
}
