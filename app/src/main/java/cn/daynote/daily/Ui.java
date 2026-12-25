package cn.daynote.daily;

import android.app.*;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import static android.view.ViewGroup.LayoutParams.*;

abstract class Ui extends Activity {
    static final int BG=0xfff4f6fb, INK=0xff172440, SUB=0xff64718a, BLUE=0xff3759c6,
        SOFT=0xffe9efff, WHITE=Color.WHITE, LINE=0xffedf0f5, GREEN=0xff0b806d,
        WARM=0xffb75c26, PEACH=0xffffefe3, RED=0xffbc404c;
    static final int F=MATCH_PARENT,W=WRAP_CONTENT;
    int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    int px(int v) { return v<0?v:dp(v); }
    void pad(View v,int x,int y) { v.setPadding(dp(x),dp(y),dp(x),dp(y)); }
    GradientDrawable round(int color,int radius) {
        GradientDrawable g=new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radius)); return g;
    }
    void tap(View v,Runnable r) {
        v.setOnClickListener(x->r.run());
        v.setFocusable(true);
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x223758c6),null,round(WHITE,14)));
    }
    <T extends View> T add(LinearLayout parent,T v,int width,int height,float weight) {
        parent.addView(v,new LinearLayout.LayoutParams(px(width),px(height),weight)); return v;
    }
    <T extends View> T add(LinearLayout p,T v) { return add(p,v,F,W,0); }
    LinearLayout box(boolean horizontal) {
        LinearLayout b=new LinearLayout(this);
        b.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(horizontal) b.setGravity(Gravity.CENTER_VERTICAL);
        return b;
    }
    LinearLayout row(LinearLayout p) { return add(p,box(true)); }
    LinearLayout card(LinearLayout p) {
        LinearLayout b=add(p,box(false)); b.setBackground(round(WHITE,20)); pad(b,15,8); return b;
    }
    void gap(LinearLayout p,int n) {
        boolean x=p.getOrientation()==LinearLayout.HORIZONTAL;
        add(p,new Space(this),x?n:1,x?1:n,0);
    }
    void line(LinearLayout p) { add(p,new View(this),F,1,0).setBackgroundColor(LINE); }
    TextView label(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL); t.setIncludeFontPadding(false);
        if(bold) t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL),Typeface.BOLD);
        return t;
    }
    TextView text(LinearLayout p,String s,int size,int color,boolean bold) {
        return add(p,label(s,size,color,bold));
    }
    TextView left(LinearLayout p,String s,int size,int color,boolean bold) {
        return add(p,label(s,size,color,bold),0,W,1);
    }
    TextView button(String name,int bg,int fg,Runnable action) {
        TextView t=label(name,15,fg,true); t.setGravity(Gravity.CENTER); t.setMinHeight(dp(46));
        pad(t,12,8); t.setBackground(round(bg,14)); tap(t,action); return t;
    }
    void title(LinearLayout p,String name,String link,Runnable action) {
        gap(p,13);
        LinearLayout bar=row(p); bar.setMinimumHeight(dp(46));
        left(bar,name,17,INK,true);
        if(action!=null) {
            TextView t=button(link,Color.TRANSPARENT,BLUE,action); t.setTextSize(13);
            pad(t,4,6); add(bar,t,W,W,0);
        }
    }
    void empty(LinearLayout p,String s,Runnable action) {
        TextView t=text(p,s,14,SUB,false);
        t.setGravity(Gravity.CENTER); pad(t,3,21); if(action!=null) tap(t,action);
    }
    void toast(String s) { Toast.makeText(this,s,Toast.LENGTH_SHORT).show(); }
    void confirm(String title,String body,String action,Runnable run) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(body).setNegativeButton("取消",null)
            .setPositiveButton(action,(d,i)->run.run()).show();
    }
    void fit(TextView t,int max) {
        t.setMaxLines(1);
        t.setAutoSizeTextTypeUniformWithConfiguration(11,max,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    }

    // Hand-drawn landscape on the summary card. All geometry scales with its bounds.
    static class Sky extends Drawable {
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        final float radius;
        Sky(float r) { radius=r; }
        public void draw(Canvas c) {
            RectF b=new RectF(getBounds()); float w=b.width(), h=b.height();
            Path mask=new Path(); mask.addRoundRect(b,radius,radius,Path.Direction.CW);
            int save=c.save(); c.clipPath(mask);
            pen.setShader(new LinearGradient(0,0,w,h,0xff2848ae,0xff5b82df,Shader.TileMode.CLAMP));
            c.drawRect(b,pen); pen.setShader(null);
            pen.setColor(0x22ffffff); c.drawCircle(w*.84f,h*.28f,h*.26f,pen);
            pen.setColor(0xffffda8d); c.drawCircle(w*.84f,h*.28f,h*.16f,pen);
            Path hill=new Path(); hill.moveTo(w*.40f,h*.57f); hill.quadTo(w*.59f,h*.26f,w*.78f,h*.41f);
            hill.quadTo(w*.9f,h*.49f,w,h*.26f); hill.lineTo(w,h*.65f); hill.close();
            pen.setColor(0xff8faaf2); c.drawPath(hill,pen);
            hill.reset(); hill.moveTo(w*.35f,h*.59f); hill.cubicTo(w*.65f,h*.69f,w*.78f,h*.25f,w,h*.39f);
            hill.lineTo(w,h*.73f); hill.close(); pen.setColor(0xff456cd2); c.drawPath(hill,pen);
            pen.setShader(new LinearGradient(w*.42f,0,w*.73f,0,0xff2e4fb6,0x002e4fb6,Shader.TileMode.CLAMP));
            c.drawRect(b,pen);
            pen.setShader(new LinearGradient(0,h*.44f,0,h*.69f,0x003353b6,0xff3455b8,Shader.TileMode.CLAMP));
            c.drawRect(b,pen); pen.setShader(null); c.restoreToCount(save);
        }
        public void setAlpha(int alpha) { pen.setAlpha(alpha); }
        public void setColorFilter(ColorFilter f) { pen.setColorFilter(f); }
        public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
    static class Symbol extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int kind;
        Symbol(Context c,int k,int color) {
            super(c); kind=k; p.setColor(color); p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.85f); p.setStrokeJoin(Paint.Join.ROUND); p.setStrokeCap(Paint.Cap.ROUND);
        }
        protected void onDraw(Canvas c) {
            c.scale(getWidth()/24f,getHeight()/24f);
            switch(kind) {
                case 0:
                    Path path=new Path(); path.moveTo(3,10); path.lineTo(12,3); path.lineTo(21,10);
                    path.lineTo(21,20); path.lineTo(3,20); path.close(); c.drawPath(path,p);
                    c.drawLine(10,16,14,16,p); break;
                case 1:
                    c.drawRoundRect(3,5,21,20,3,3,p); c.drawRoundRect(14,10,21,15,2,2,p);
                    c.drawLine(6,5,16,2,p); break;
                case 2:
                    c.drawRoundRect(3,5,21,21,3,3,p); c.drawLine(3,10,21,10,p);
                    c.drawLine(8,3,8,7,p); c.drawLine(16,3,16,7,p);
                    c.drawLine(8,15,10,15,p); break;
                default:
                    c.drawLine(3,7,7,7,p); c.drawCircle(10,7,3,p); c.drawLine(13,7,21,7,p);
                    c.drawLine(3,17,11,17,p); c.drawCircle(14,17,3,p); c.drawLine(17,17,21,17,p);
            }
        }
    }
}
