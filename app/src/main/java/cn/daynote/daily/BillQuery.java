package cn.daynote.daily;

import android.app.*;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.function.Consumer;
import static cn.daynote.daily.Ui.*;

/** Explicit search spans months. Empty bounds mean no limit. */
final class BillQuery {
    String keyword="", category="";
    LocalDate start, end;
    long low=0, high=Long.MAX_VALUE;

    BillQuery() {}
    BillQuery(Bundle b) {
        keyword=b.getString("keyword"); category=b.getString("category");
        if(b.containsKey("start")) start=LocalDate.parse(b.getString("start"));
        if(b.containsKey("end")) end=LocalDate.parse(b.getString("end"));
        low=b.getLong("low"); high=b.getLong("high");
    }
    Bundle state() {
        Bundle b=new Bundle();
        b.putString("keyword",keyword); b.putString("category",category);
        if(start!=null) b.putString("start",start.toString());
        if(end!=null) b.putString("end",end.toString());
        b.putLong("low",low); b.putLong("high",high); return b;
    }
    List<Entry> results(Store store,int filter) {
        String where=filter==1?"cents<0":filter==2?"cents>0":"cents<>0";
        List<String> args=new ArrayList<>();
        if(!keyword.isEmpty()) { where+=" AND instr(lower(note),lower(?))>0"; args.add(keyword); }
        if(!category.isEmpty()) { where+=" AND category=?"; args.add(category); }
        if(start!=null) { where+=" AND day>=?"; args.add(start.toString()); }
        if(end!=null) { where+=" AND day<=?"; args.add(end.toString()); }
        where+=" AND abs(cents) BETWEEN CAST(? AS INTEGER) AND CAST(? AS INTEGER)";
        args.add(Long.toString(low)); args.add(Long.toString(high));
        return store.list(where,args.toArray(new String[0]));
    }
    String summary() {
        List<String> parts=new ArrayList<>();
        if(!keyword.isEmpty()) parts.add("“"+keyword+"”");
        if(!category.isEmpty()) parts.add(category);
        if(start!=null || end!=null) parts.add((start==null?"不限":start)+" 至 "+(end==null?"不限":end));
        if(low!=0 || high!=Long.MAX_VALUE) parts.add("¥ "+Entry.money(low)+" 至 "+(high==Long.MAX_VALUE?"不限":Entry.money(high)));
        return parts.isEmpty()?"所有日期":TextUtils.join("  ·  ",parts);
    }
    static long bound(String value,long fallback) {
        String s=value.trim();
        if(s.isEmpty()) return fallback;
        if(!s.matches("[0-9]{1,9}(?:[.][0-9]{1,2})?")) throw new IllegalArgumentException();
        return new BigDecimal(s).movePointRight(2).longValueExact();
    }
    private static EditText input(Ui a,LinearLayout parent,String hint,String value,boolean money) {
        EditText t=new EditText(a);
        if(money) {
            a.add(parent,t,0,W,1);
            t.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        } else a.add(parent,t);
        t.setHint(hint); t.setSingleLine(true); t.setTextColor(INK); t.setHintTextColor(SUB);
        t.setTextSize(15); t.setBackground(a.round(WHITE,15)); a.pad(t,12,14);
        t.setFilters(new InputFilter[]{new InputFilter.LengthFilter(money?12:200)});
        t.setText(value); return t;
    }
    private static TextView chip(Ui a,LinearLayout p,String s) {
        TextView t=a.add(p,a.label(s,14,INK,true),0,46,1);
        t.setGravity(Gravity.CENTER); t.setBackground(a.round(WHITE,15)); return t;
    }
    private static void pick(Ui a,LocalDate d,Consumer<LocalDate> onPick) {
        LocalDate base=d==null?LocalDate.now():d;
        new DatePickerDialog(a,(v,y,m,day)->onPick.accept(LocalDate.of(y,m+1,day)),
            base.getYear(),base.getMonthValue()-1,base.getDayOfMonth()).show();
    }
    static void open(Ui a,BillQuery previous,Consumer<BillQuery> apply) {
        BillQuery q=previous==null?new BillQuery():new BillQuery(previous.state());
        Dialog dialog=new Dialog(a,R.style.DayTheme);
        Window w=dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(BG));
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout outer=a.box(false); a.inset(w,outer,true);
        ScrollView scroll=a.add(outer,new ScrollView(a),F,0,1);
        LinearLayout body=a.box(false); a.pad(body,18,14); scroll.addView(body);
        LinearLayout head=a.row(body);
        a.tool(head,R.drawable.ic_close,"关闭搜索",INK,dialog::dismiss);
        a.left(head,"搜索账单",22,INK,true);
        a.gap(body,14);
        EditText term=input(a,body,"备注关键词",q.keyword,false);
        a.title(body,"分类",null,null);
        TextView cat=chip(a,a.row(body),q.category.isEmpty()?"全部分类":q.category);
        a.tap(cat,()->{
            Set<String> categories=new LinkedHashSet<>();
            categories.add("全部分类");
            Store store=Store.get(a);
            for(Accounts.Category c:store.accounts().categories) categories.add(c.name);
            try(android.database.Cursor c=store.getReadableDatabase().rawQuery(
                "SELECT DISTINCT category FROM entries WHERE cents<>0",null)) {
                while(c.moveToNext()) categories.add(c.getString(0));
            }
            String[] labels=categories.toArray(new String[0]);
            new AlertDialog.Builder(a).setTitle("账单分类").setItems(labels,(d,i)->{
                q.category=i==0?"":labels[i];cat.setText(labels[i]);
            }).show();
        });
        a.title(body,"日期范围",null,null);
        LinearLayout dates=a.row(body);
        TextView from=chip(a,dates,q.start==null?"开始日期":q.start.toString());
        a.gap(dates,8); TextView to=chip(a,dates,q.end==null?"结束日期":q.end.toString());
        a.tap(from,()->pick(a,q.start,d->{q.start=d; from.setText(d.toString());}));
        a.tap(to,()->pick(a,q.end,d->{q.end=d; to.setText(d.toString());}));
        a.title(body,"金额范围（元）",null,null);
        LinearLayout amounts=a.row(body);
        EditText min=input(a,amounts,"最低金额",q.low==0?"":Entry.money(q.low),true);
        a.gap(amounts,8);
        EditText max=input(a,amounts,"最高金额",q.high==Long.MAX_VALUE?"":Entry.money(q.high),true);
        a.gap(body,12); a.text(body,"留空表示不限，可跨月查找。",13,SUB,false);
        LinearLayout actions=a.row(outer); a.pad(actions,16,12);
        a.add(actions,a.button("重置",SOFT,INK,()->{
            q.start=q.end=null; q.category="";cat.setText("全部分类");from.setText("开始日期");to.setText("结束日期");
            term.setText(""); min.setText(""); max.setText("");
        }),0,W,1);
        a.gap(actions,10);
        a.add(actions,a.button("查看结果",PRIMARY,WHITE,()->{
            q.keyword=term.getText().toString().trim();
            try { q.low=bound(min.getText().toString(),0); q.high=bound(max.getText().toString(),Long.MAX_VALUE); }
            catch(IllegalArgumentException invalid) { a.toast("请输入有效金额，最多两位小数"); return; }
            if(q.low>q.high) { a.toast("最低金额不能大于最高金额");return; }
            if(q.start!=null && q.end!=null && q.start.isAfter(q.end)) {a.toast("开始日期不能晚于结束日期");return;}
            dialog.dismiss();apply.accept(q);
        }),0,W,2);
        dialog.setContentView(outer);dialog.show();w.setLayout(F,F);
    }
}
