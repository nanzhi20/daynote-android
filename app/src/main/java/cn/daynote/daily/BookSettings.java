package cn.daynote.daily;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import static cn.daynote.daily.Ui.*;
import static cn.daynote.daily.Entry.display;
import static cn.daynote.daily.Accounts.Category;

/** Book preferences share the same visual language as the bill editor. */
final class BookSettings {
    private final MainActivity a;
    private final Store store;
    private final Runnable changed;
    private final Accounts book;
    private boolean income;
    private LinearLayout list;
    private TextView expenses,incomes;

    BookSettings(MainActivity activity,Accounts data,Runnable refresh) {
        a=activity;store=Store.get(a);book=data;changed=refresh;
    }
    private final class Sheet {
        final Dialog dialog=new Dialog(a,R.style.DayTheme);
        final LinearLayout body=a.box(false);
        Sheet(String title,boolean full) {
            Window w=dialog.getWindow();
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.setDimAmount(.3f);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            FrameLayout outer=new FrameLayout(a);
            a.inset(w,outer,true);
            if(!full) outer.setOnClickListener(v->dialog.cancel());
            LinearLayout frame=a.box(false);frame.setClickable(true);
            outer.addView(frame,new FrameLayout.LayoutParams(F,full?F:W,Gravity.BOTTOM));
            frame.setBackground(a.round(BG,full?0:24));a.pad(frame,16,12);
            LinearLayout head=a.row(frame);
            a.left(head,title,full?23:20,INK,true);
            a.tool(head,R.drawable.ic_close,"关闭",INK,dialog::dismiss);
            ScrollView scroll=a.add(frame,new ScrollView(a),F,0,1);
            scroll.setVerticalScrollBarEnabled(false);scroll.addView(body);
            dialog.setContentView(outer);
        }
        void show() { dialog.show();dialog.getWindow().setLayout(F,F); }
    }
    private EditText field(LinearLayout box,String hint,String value,boolean numeric) {
        EditText t=a.add(box,new EditText(a));
        t.setSingleLine();t.setHint(hint);t.setHintTextColor(SUB);
        if(numeric) t.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        else t.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        t.setText(value);t.setSelection(t.length());t.setTextSize(numeric?24:18);
        t.setBackground(a.round(WHITE,16));a.pad(t,15,14);t.setTextColor(INK);return t;
    }
    void categories() {
        Sheet sheet=new Sheet("收支分类",true);
        LinearLayout body=sheet.body;
        a.gap(body,10);
        LinearLayout tabs=a.row(body);
        expenses=a.add(tabs,a.button("支出",SOFT,INK,()->{income=false;render();}),0,43,1);
        a.gap(tabs,8);
        incomes=a.add(tabs,a.button("收入",SOFT,INK,()->{income=true;render();}),0,43,1);
        a.gap(body,16);
        a.add(body,a.button("＋ 新增分类",WHITE,PRIMARY,()->edit(null)));
        a.gap(body,10);
        a.text(body,"点击分类可修改或停用，箭头调整记账顺序。",13,SUB,false);
        a.gap(body,10);
        list=a.card(body);a.pad(list,12,3);
        render();sheet.show();
    }
    private void render() {
        for(TextView t:new TextView[]{expenses,incomes}) {
            boolean active=income==(t==incomes);
            t.setSelected(active);t.setBackground(a.round(active?PRIMARY:SOFT,22));
            t.setTextColor(active?WHITE:INK);
        }
        list.removeAllViews();
        List<Category> rows=book.byType(income);
        for(int i=0;i<rows.size();i++) {
            Category c=rows.get(i);
            if(i>0) a.line(list);
            LinearLayout line=a.row(list);
            LinearLayout name=a.add(line,a.box(true),0,W,1);a.pad(name,0,9);
            a.badge(name,categoryIcon(c.icon),categoryColor(c.icon),39);a.gap(name,10);
            LinearLayout labels=a.add(name,a.box(false),0,W,1);
            a.text(labels,c.name,16,c.active?INK:SUB,true);
            if(!c.active) a.text(labels,"已停用",12,SUB,false);
            a.tap(name,()->edit(c));
            for(int step:new int[]{-1,1}) {
                ImageView arrow=a.tool(line,R.drawable.ic_next,(step<0?"上移":"下移")+c.name,SUB,()->{
                    book.move(store,c,step);render();changed.run();
                });
                arrow.setRotation(step*90);
                if(i+step<0 || i+step>=rows.size()) arrow.setVisibility(View.INVISIBLE);
            }
        }
    }
    private void edit(Category old) {
        Sheet sheet=new Sheet(old==null?"新增分类":"编辑分类",false);
        LinearLayout box=sheet.body;
        a.gap(box,8);
        EditText name=field(box,"分类名称",old==null?"":old.name,false);
        a.title(box,"分类图标",null,null);
        String[] chosen={old==null?(income?"工资":"购物"):old.icon};
        Map<String,ImageView> icons=new LinkedHashMap<>();
        Runnable mark=()->icons.forEach((key,img)->{
            boolean selected=key.equals(chosen[0]);img.setSelected(selected);
            img.setBackground(a.round(selected?PRIMARY:WHITE,22));img.setColorFilter(selected?WHITE:INK);
        });
        LinearLayout row=null;
        for(int i=0;i<Accounts.ICONS.length;i++) {
            if(i%6==0) {row=a.row(box);a.gap(box,8);}
            String key=Accounts.ICONS[i];
            LinearLayout cell=a.add(row,a.box(false),0,W,1);cell.setGravity(Gravity.CENTER);
            ImageView img=a.icon(cell,categoryIcon(key),INK,40,9);img.setContentDescription("图标"+key);
            icons.put(key,img);a.tap(img,()->{chosen[0]=key;mark.run();});
        }
        mark.run();
        if(old!=null) {
            a.gap(box,4);a.text(box,"改名会同步更新同类历史账单。停用后仍可查找历史记录。",13,SUB,false);
        }
        a.gap(box,16);
        LinearLayout actions=a.row(box);
        if(old!=null) {
            a.add(actions,a.button(old.active?"停用":"重新启用",SOFT,INK,()->{
                change(sheet,old,new Category(income,old.name,old.icon,!old.active),name);
            }),0,W,1);a.gap(actions,9);
        }
        a.add(actions,a.button("保存分类",PRIMARY,WHITE,()->{
            Category c=new Category(income,name.getText().toString().trim(),chosen[0],old==null||old.active);
            change(sheet,old,c,name);
        }),0,W,2);
        sheet.show();
    }
    private void change(Sheet sheet,Category old,Category next,EditText field) {
        try {
            book.change(store,old,next);sheet.dialog.dismiss();render();changed.run();
        } catch(IllegalArgumentException bad) {field.setError(bad.getMessage());field.requestFocus();}
    }
    void budget(LinearLayout parent,YearMonth month,long spent) {
        long limit=book.budgets.getOrDefault(month,0L);
        LinearLayout card=a.card(parent);a.pad(card,13,limit==0?0:6);
        LinearLayout top=a.row(card);
        long remaining=limit-spent;
        a.left(top,limit==0?"月度预算":(remaining<0?"已超支  ¥ ":"预算剩余  ¥ ")+display(Math.abs(remaining)),
            15,remaining<0?RED:INK,true);
        TextView set=a.button(limit==0?"设置预算":"调整",Color.TRANSPARENT,PRIMARY,()->editBudget(month,limit));
        a.add(top,set,W,43,0);set.setTextSize(14);a.pad(set,6,4);
        if(limit==0) return;
        LinearLayout bar=a.row(card);bar.setBackground(a.round(0xffede6f9,5));
        float ratio=(float)Math.min(1d,(double)spent/limit);
        int color=remaining<0?RED:ratio>=.9f?WARM:PRIMARY;
        a.add(bar,new View(a),0,7,ratio).setBackground(a.round(color,5));
        a.add(bar,new View(a),0,7,1f-ratio);
        a.gap(card,8);
        String detail=String.format(Locale.CHINA,"已用 %.1f%%  ·  预算 %s 元",100.0*spent/limit,display(limit));
        a.text(card,detail,13,SUB,false);
        LocalDate today=LocalDate.now();
        if(month.equals(YearMonth.from(today)) && remaining>0) {
            long avg=remaining/(month.lengthOfMonth()-today.getDayOfMonth()+1);
            a.gap(card,4);a.text(card,"含今天，日均可用 "+display(avg)+" 元",13,SUB,false);
        }
        a.gap(card,5);
    }
    private void editBudget(YearMonth month,long limit) {
        Sheet sheet=new Sheet(month.getYear()+" 年 "+month.getMonthValue()+" 月预算",false);
        LinearLayout body=sheet.body;
        a.gap(body,8);
        EditText amount=field(body,"支出预算（元）",limit==0?"":Entry.money(limit),true);
        a.gap(body,11);a.text(body,"仅对所选月份生效，按全部支出计算。",13,SUB,false);
        a.gap(body,18);
        LinearLayout actions=a.row(body);
        if(limit>0) {
            a.add(actions,a.button("取消预算",SOFT,INK,()->{
                a.confirm("取消本月预算？","已记录的收支将保留。","确认取消",()->{
                    Accounts.setBudget(store,month,0);sheet.dialog.dismiss();changed.run();
                });
            }),0,W,1);a.gap(actions,8);
        }
        a.add(actions,a.button("保存预算",PRIMARY,WHITE,()->{
            try {
                Accounts.setBudget(store,month,Entry.parse(amount.getText().toString(),true));
                sheet.dialog.dismiss();changed.run();
            } catch(IllegalArgumentException bad) {amount.setError("请输入大于 0 的金额，最多两位小数");}
        }),0,W,2);
        sheet.show();
    }
}
