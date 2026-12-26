package cn.daynote.daily;

import android.app.*;
import android.os.Build;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import static android.view.ViewGroup.LayoutParams.*;

abstract class Ui extends Activity {
    static final int BG=0xfff2ecff, INK=0xff28123f, SUB=0xff705f82, PRIMARY=0xff692bc3,
        SOFT=0xffe5d5ff, WHITE=0xfffffbff, NAV=0xffece2fe, LINE=0xffeae2f3,
        GREEN=0xff097449, MINT=0xff9ae8c5, WARM=0xff9e4a1c, RED=0xffb52d48;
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
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x22692bc3),null,round(WHITE,14)));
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
        LinearLayout b=add(p,box(false)); b.setBackground(round(WHITE,20)); pad(b,14,7); return b;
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
        pad(t,12,8); t.setBackground(round(bg,32)); tap(t,action); return t;
    }
    void title(LinearLayout p,String name,String link,Runnable action) {
        gap(p,10);
        LinearLayout bar=row(p); bar.setMinimumHeight(dp(46));
        left(bar,name,18,INK,true);
        if(action!=null) {
            TextView t=button(link,Color.TRANSPARENT,PRIMARY,action); t.setTextSize(13);
            pad(t,4,6); add(bar,t,W,W,0);
        }
    }
    void empty(LinearLayout p,String s,Runnable action) {
        TextView t=text(p,s,14,SUB,false);
        t.setGravity(Gravity.CENTER); pad(t,3,21); if(action!=null) tap(t,action);
    }
    private Toast currentToast;
    void toast(String s) {
        if(currentToast!=null) currentToast.cancel();
        currentToast=Toast.makeText(this,s,Toast.LENGTH_SHORT);
        currentToast.show();
    }
    void confirm(String title,String body,String action,Runnable run) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(body).setNegativeButton("取消",null)
            .setPositiveButton(action,(d,i)->run.run()).show();
    }
    void fit(TextView t,int max) {
        t.setMaxLines(1);
        t.setAutoSizeTextTypeUniformWithConfiguration(11,max,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    }

    void inset(Window window, View content, boolean keyboard) {
        if(Build.VERSION.SDK_INT<30) return;
        window.setDecorFitsSystemWindows(false);
        content.setOnApplyWindowInsetsListener((v,i)->{
            int types=WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout();
            if (keyboard) types|=WindowInsets.Type.ime();
            Insets a=i.getInsets(types);
            v.setPadding(a.left,a.top,a.right,a.bottom);
            return i;
        });
    }

    Drawable glyph(int res,int color,int size) {
        Drawable icon=getDrawable(res).mutate();
        icon.setTint(color); icon.setBounds(0,0,dp(size),dp(size)); return icon;
    }
    void withIcon(TextView text,int id,int color,int size) {
        text.setCompoundDrawablesRelative(glyph(id,color,size),null,null,null);
        text.setCompoundDrawablePadding(dp(7));
    }
    ImageView icon(LinearLayout p,int id,int color,int size,int inset) {
        ImageView v=add(p,new ImageView(this),size,size,0);
        v.setImageResource(id); v.setColorFilter(color); pad(v,inset,inset); return v;
    }
    ImageView badge(LinearLayout p,int id,int color,int size) {
        ImageView v=icon(p,id,0xff4e346c,size,size/4);
        v.setBackground(round(color,size)); return v;
    }
    ImageView tool(LinearLayout p,int id,String description,int color,Runnable action) {
        ImageView v=icon(p,id,color,46,12);
        v.setContentDescription(description); tap(v,action); return v;
    }
    TextView action(LinearLayout parent,String name,int res,boolean primary,Runnable click) {
        int color=primary?WHITE:INK;
        TextView t=add(parent,button(name,primary?PRIMARY:SOFT,color,click),0,W,1);
        t.setMinHeight(dp(50));
        withIcon(t,res,color,21);
        // Center the icon and label together, including on narrow screens.
        t.addOnLayoutChangeListener((v,l,top,r,b,oldL,oldT,oldR,oldB)->{
            int space=(int)((r-l-t.getPaint().measureText(name)-dp(28))/2);
            int padding=Math.max(dp(4),space);
            if(v.getPaddingLeft()!=padding) v.setPadding(padding,dp(10),padding,dp(10));
        });
        return t;
    }
    void animateIn(View v) {
        v.setAlpha(.4f); v.setTranslationY(dp(9));
        v.animate().alpha(1).translationY(0).setDuration(170).start();
    }

    static int categoryIcon(String group) {
        switch(group) {
            case "餐饮": return R.drawable.ic_meal;
            case "咖啡": return R.drawable.ic_coffee;
            case "交通": return R.drawable.ic_train;
            case "购物": return R.drawable.ic_bag;
            case "日用": return R.drawable.ic_cube;
            case "学习": return R.drawable.ic_book;
            case "娱乐": return R.drawable.ic_game;
            case "住房": return R.drawable.ic_home;
            case "医疗": return R.drawable.ic_health;
            case "奖助学金": return R.drawable.ic_cap;
            case "更多": case "其他": return R.drawable.ic_more;
            default: return R.drawable.ic_wallet;
        }
    }
    static int categoryColor(String group) {
        switch(group) {
            case "咖啡": return 0xffd9e8ff;
            case "餐饮": return 0xffffe6d6;
            case "交通": case "住房": case "奖助学金": return 0xffd8e9ff;
            case "购物": case "娱乐": return 0xffffdfef;
            case "日用": case "医疗": case "工资": return 0xffd0f3e7;
            default: return 0xffecdefd;
        }
    }
    static class Petals extends Drawable {
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        final float radius;
        Petals(float radius) { this.radius=radius; }
        public void draw(Canvas c) {
            RectF box=new RectF(getBounds());
            float x=box.right,y=box.top,h=box.height();
            Path clip=new Path(); clip.addRoundRect(box,radius,radius,Path.Direction.CW);
            int save=c.save(); c.clipPath(clip);
            pen.setShader(new LinearGradient(0,0,x,h,0xffdce4ff,0xffc6ceff,Shader.TileMode.CLAMP));
            c.drawRect(box,pen); pen.setShader(null);
            pen.setColor(0x63a379fa); c.drawCircle(x-h*.29f,y-h*.29f,h*.57f,pen);
            pen.setColor(0x69c782f8); c.drawCircle(x+h*.22f,y+h*.16f,h*.51f,pen);
            pen.setColor(0x50f0ddff); c.drawCircle(x-h*.24f,y+h*.1f,h*.24f,pen);
            c.restoreToCount(save);
        }
        public void setAlpha(int a) { pen.setAlpha(a); }
        public void setColorFilter(ColorFilter f) { pen.setColorFilter(f); }
        public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
