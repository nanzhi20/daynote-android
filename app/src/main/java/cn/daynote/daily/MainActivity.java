package cn.daynote.daily;

import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.provider.Settings;
import android.graphics.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static cn.daynote.daily.Entry.*;

public final class MainActivity extends Ui {
    private static final String[] TABS={"今天","账本","日程","设置"};
    private static final DateTimeFormatter DAY=DateTimeFormatter.ofPattern("M月d日  EEEE",Locale.CHINA);
    private static final DateTimeFormatter MONTH=DateTimeFormatter.ofPattern("yyyy年 M月",Locale.CHINA);
    private int tab,filter;
    private LocalDate day=LocalDate.now();
    private YearMonth month=YearMonth.now();
    private LinearLayout page,nav;
    private ScrollView scroll;
    private Store store;
    private final Handler clock=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable() {
        public void run() {
            render(true);
            clock.postDelayed(this,60000-System.currentTimeMillis()%60000+500);
        }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store=Store.get(this);
        LinearLayout root=box(false);
        root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{
            if(Build.VERSION.SDK_INT>=30) {
                Insets a=i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(a.left,a.top,a.right,a.bottom);
            }
            return i;
        });
        if(Build.VERSION.SDK_INT>=30) getWindow().setDecorFitsSystemWindows(false);
        scroll=add(root,new ScrollView(this),F,0,1);
        scroll.setVerticalScrollBarEnabled(false);
        page=box(false); pad(page,18,18); scroll.addView(page);
        nav=row(root); nav.setBackgroundColor(WHITE); pad(nav,6,4);
        setContentView(root);
        if(state!=null) {
            tab=state.getInt("tab"); day=LocalDate.parse(state.getString("day"));
            month=YearMonth.parse(state.getString("month")); filter=state.getInt("filter");
        } else openTarget(getIntent());
    }
    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b); b.putInt("tab",tab); b.putString("day",day.toString());
        b.putString("month",month.toString()); b.putInt("filter",filter);
    }
    private void openTarget(Intent i) {
        Entry e=store.find(i.getLongExtra("id",-1));
        if(e!=null && e.task()) { tab=2; day=e.date; }
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); openTarget(i); render(false); }
    @Override protected void onResume() {
        super.onResume(); Reminder.refresh(this);
        clock.removeCallbacks(tick); tick.run();
    }
    @Override protected void onPause() { clock.removeCallbacks(tick); super.onPause(); }
    private void go(int index) {
        tab=index; render(false);
    }
    private void render(boolean preserve) {
        int y=preserve?scroll.getScrollY():0;
        page.removeAllViews(); nav.removeAllViews();
        LocalDate today=LocalDate.now();
        LinearLayout top=row(page);
        left(top,TABS[tab],27,INK,true);
        if(tab==0) {
            add(top,label(today.format(DAY),14,SUB,false),W,W,0);
        } else if(tab==1||tab==2) {
            boolean task=tab==2;
            add(top,button(task?"＋ 添加日程":"＋ 记一笔",BLUE,WHITE,()->create(task)),W,W,0);
        }
        gap(page,16);
        switch(tab) {
            case 0: home(today); break;
            case 1: ledger(); break;
            case 2: schedule(today); break;
            default: settings();
        }
        gap(page,20);
        for(int i=0;i<TABS.length;i++) {
            final int index=i;
            int color=i==tab?BLUE:SUB;
            LinearLayout item=add(nav,box(false),0,62,1);
            item.setGravity(Gravity.CENTER); tap(item,()->go(index));
            LinearLayout marker=add(item,box(true),56,31,0); marker.setGravity(Gravity.CENTER);
            if(i==tab) marker.setBackground(round(SOFT,18));
            add(marker,new Symbol(this,i,color),23,23,0); gap(item,3);
            text(item,TABS[i],12,color,i==tab).setGravity(Gravity.CENTER);
            item.setSelected(tab==i);
        }
        scroll.post(()->scroll.scrollTo(0,y));
    }
    private void create(boolean task) {
        LocalDate d=LocalDate.now();
        if(task && tab==2) d=day;
        if(!task && tab==1 && !month.equals(YearMonth.now())) d=month.atDay(1);
        edit(new Entry(d,task));
    }
    private void home(LocalDate today) {
        List<Entry> todayBills=store.list("day=? AND cents<>0",today.toString());
        List<Entry> tasks=store.list("day=? AND cents=0",today.toString());
        summary(todayBills,true);
        gap(page,12);
        LinearLayout shortcuts=row(page);
        add(shortcuts,button("＋  记一笔",BLUE,WHITE,()->create(false)),0,50,1);
        gap(shortcuts,12);
        add(shortcuts,button("＋  添加日程",SOFT,BLUE,()->create(true)),0,50,1);
        title(page,"今日日程","查看日历  ›",()->{day=today;go(2);});
        taskRows(tasks,true);
        title(page,"今日收支","全部账单  ›",()->{month=YearMonth.now();filter=0;go(1);});
        Collections.reverse(todayBills);
        billRows(todayBills);
    }
    private void summary(List<Entry> data,boolean home) {
        long in=sum(data,true),out=sum(data,false);
        LinearLayout hero=add(page,box(false)); hero.setBackground(new Sky(dp(22))); pad(hero,20,18);
        text(hero,home?"今日支出  ·  元":"本月支出  ·  元",14,0xffe4ebff,false);
        gap(hero,4);
        TextView total=add(hero,label("¥ "+display(out),32,WHITE,true),F,46,0); fit(total,33);
        gap(hero,13);
        add(hero,new View(this),F,1,0).setBackgroundColor(0x33ffffff);
        gap(hero,12);
        LinearLayout bottom=row(hero);
        long other=in-out;
        if(home) {
            other=sum(store.month(YearMonth.now(),false),false);
        }
        stat(bottom,home?"今日收入":"本月收入",in);
        stat(bottom,home?"本月支出":"本月结余",other);
    }
    private void stat(LinearLayout p,String s,long value) {
        LinearLayout part=add(p,box(false),0,W,1);
        text(part,s,12,0xffdbe5ff,false); gap(part,3);
        fit(add(part,label("¥ "+display(value),17,WHITE,true),F,24,0),18);
    }
    private void switchMonth(boolean calendar,YearMonth m) {
        LinearLayout bar=row(page);
        for(int step=-1;step<=1;step++) {
            final int n=step;
            String t=n==0?m.format(MONTH):n<0?"‹":"›";
            TextView b=button(t,WHITE,INK,()->{
                if(calendar) day=n==0?LocalDate.now():day.plusMonths(n);
                else month=n==0?YearMonth.now():month.plusMonths(n);
                render(false);
            });
            if(n!=0) { b.setTextSize(22); b.setContentDescription(n<0?"上个月":"下个月"); }
            add(bar,b,n==0?0:46,46,n==0?1:0);
            if(n!=1) gap(bar,8);
        }
        gap(page,12);
    }
    private void ledger() {
        switchMonth(false,month);
        List<Entry> bills=store.month(month,false);
        Collections.reverse(bills);
        summary(bills,false);
        gap(page,15);
        LinearLayout filters=row(page);
        String[] choices={"全部","支出","收入"};
        for(int i=0;i<3;i++) {
            final int idx=i;
            if(i>0) gap(filters,8);
            add(filters,button(choices[i],filter==i?SOFT:WHITE,filter==i?BLUE:SUB,()->{
                filter=idx;render(false);
            }),0,44,1);
        }
        if(filter!=0) bills.removeIf(e->filter==1?e.cents>0:e.cents<0);
        if(bills.isEmpty()) { gap(page,12); billRows(bills); return; }
        int i=0;
        while(i<bills.size()) {
            LocalDate date=bills.get(i).date;
            int j=i+1;
            while(j<bills.size() && bills.get(j).date.equals(date)) j++;
            title(page,date.format(DAY),null,null);
            billRows(bills.subList(i,j)); i=j;
        }
    }
    private void billRows(List<Entry> entries) {
        LinearLayout c=card(page);
        if(entries.isEmpty()) empty(c,"还没有记录，点这里记一笔",()->create(false));
        for(Entry e:entries) {
            if(c.getChildCount()>0) line(c);
            LinearLayout r=row(c); pad(r,0,13);
            boolean in=e.cents>0;
            TextView badge=add(r,label(in?"↙":"↗",21,in?GREEN:BLUE,true),39,39,0);
            badge.setBackground(round(in?0xffe1f7ef:SOFT,14)); badge.setGravity(Gravity.CENTER);
            gap(r,11);
            LinearLayout col=add(r,box(false),0,W,1);
            text(col,e.group,16,INK,true); gap(col,5);
            TextView note=text(col,e.time+(e.note.isEmpty()?"":"  ·  "+e.note),12,SUB,false);
            note.setMaxLines(1); note.setEllipsize(TextUtils.TruncateAt.END);
            gap(r,6);
            TextView value=add(r,label((in?"+":"−")+display(Math.abs(e.cents)),16,in?GREEN:INK,true),W,W,0);
            value.setMaxWidth(dp(160)); if(Math.abs(e.cents)>99999999) value.setTextSize(13);
            tap(r,()->edit(e));
        }
    }
    private void schedule(LocalDate today) {
        YearMonth m=YearMonth.from(day);
        switchMonth(true,m);
        List<Entry> tasks=store.month(m,true);
        Set<Integer> marked=new HashSet<>();
        for(Entry e:tasks) marked.add(e.date.getDayOfMonth());
        LinearLayout cal=card(page); pad(cal,6,10);
        LinearLayout weeks=row(cal);
        for(String weekday:new String[]{"一","二","三","四","五","六","日"})
            add(weeks,label(weekday,12,SUB,false),0,30,1).setGravity(Gravity.CENTER);
        int offset=m.atDay(1).getDayOfWeek().getValue()-1;
        for(int start=1-offset;start<=m.lengthOfMonth();start+=7) {
            LinearLayout r=row(cal);
            for(int k=start;k<start+7;k++) {
                LinearLayout cell=add(r,box(false),0,43,1); cell.setGravity(Gravity.CENTER);
                if(k<1||k>m.lengthOfMonth()) continue;
                LocalDate date=m.atDay(k);
                boolean sel=date.equals(day), now=date.equals(today);
                if(sel||now) cell.setBackground(round(sel?BLUE:SOFT,14));
                gap(cell,5);
                text(cell,""+k,15,sel?WHITE:now?BLUE:INK,sel||now).setGravity(Gravity.CENTER);
                gap(cell,3);
                View dot=add(cell,new View(this),4,4,0);
                if(marked.contains(k)) dot.setBackground(round(sel?WHITE:BLUE,4));
                cell.setContentDescription(date.toString()+(marked.contains(k)?" 有日程":""));
                tap(cell,()->{day=date;render(true);});
            }
        }
        title(page,day.format(DAY),"回到今天",()->{day=LocalDate.now();render(false);});
        tasks.removeIf(e->!day.equals(e.date));
        taskRows(tasks,false);
    }
    private void taskRows(List<Entry> entries,boolean home) {
        LinearLayout c=card(page);
        if(entries.isEmpty()) {
            List<Entry> next=home?store.list("cents=0 AND done=0 AND day>?",LocalDate.now().toString()):Collections.emptyList();
            if(next.isEmpty()) empty(c,"这天还没有安排，点这里添加",()->create(true));
            else {
                Entry e=next.get(0);
                gap(c,10); text(c,"今天暂无安排  ·  下一项",12,SUB,false); gap(c,8);
                TextView t=text(c,e.date.format(DAY)+"  "+e.time+"  "+e.name,15,BLUE,true); pad(t,0,8);
                tap(t,()->{day=e.date;go(2);});
            }
        }
        for(Entry e:entries) {
            if(c.getChildCount()>0) line(c);
            LinearLayout r=row(c); pad(r,0,10);
            TextView check=add(r,label(e.done?"✓":"",17,WHITE,true),28,28,0);
            check.setGravity(Gravity.CENTER);
            android.graphics.drawable.GradientDrawable circle=round(e.done?BLUE:WHITE,14);
            circle.setStroke(dp(2),e.done?BLUE:0xffbdc9df); check.setBackground(circle);
            check.setContentDescription(e.done?"恢复日程":"标为完成");
            tap(check,()->{
                e.done=!e.done; store.save(e); Reminder.cancel(this,e); Reminder.plan(this,e); render(true);
            });
            gap(r,12);
            LinearLayout col=add(r,box(false),0,W,1); pad(col,0,5);
            TextView name=text(col,e.name,16,e.done?SUB:INK,true);
            if(e.done) name.setPaintFlags(name.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);
            gap(col,6);
            boolean muted=e.pending()&&!Reminder.enabled(this);
            String status=e.done?"已完成":e.sent>0?"已通知":muted?"通知未开启":e.lead<0?"":e.trigger()<=System.currentTimeMillis()?"提醒时间已过":ALERTS[e.alertIndex()]+(Reminder.exact(this)?"":" · 可能延迟");
            text(col,e.time+"  ·  "+e.group+(status.isEmpty()?"":"  ·  "+status),13,muted?WARM:SUB,false);
            add(r,label("›",20,SUB,false),W,W,0);
            tap(r,()->edit(e));
        }
    }
    private void field(LinearLayout parent,String title) {
        gap(parent,15); text(parent,title,13,SUB,true); gap(parent,6);
    }
    private EditText input(LinearLayout parent,String hint,String value,int length) {
        EditText t=add(parent,new EditText(this));
        t.setBackground(round(BG,13)); t.setSingleLine(true); t.setTextSize(16);
        t.setHint(hint); t.setHintTextColor(SUB); t.setTextColor(INK);
        pad(t,13,14); t.setFilters(new InputFilter[]{new InputFilter.LengthFilter(length)});
        t.setText(value); t.setSelection(value.length()); return t;
    }
    private void choose(TextView button,String heading,String[] values) {
        new AlertDialog.Builder(this).setTitle(heading)
            .setSingleChoiceItems(values,Arrays.asList(values).indexOf(button.getText().toString()),(d,i)->{
                button.setText(values[i]); d.dismiss();
            }).setNegativeButton("取消",null).show();
    }
    private void edit(Entry e) {
        boolean task=e.task(), fresh=e.id==0;
        String caption=task?(fresh?"添加日程":"编辑日程"):(fresh?"记一笔":"编辑账单");
        ScrollView scroll=new ScrollView(this);
        LinearLayout form=box(false); pad(form,22,10); scroll.addView(form);
        LinearLayout flow=row(form); gap(form,6);
        final boolean[] income={e.cents>0};
        TextView category=button(e.group,BG,INK,()->{});
        if(!task) {
            TextView[] modes=new TextView[2];
            for(int i=0;i<2;i++) {
                final boolean positive=i==1;
                boolean active=income[0]==positive;
                if(i==1) gap(flow,8);
                modes[i]=add(flow,button(positive?"收入":"支出",active?BLUE:BG,active?WHITE:SUB,()->{
                    if(income[0]!=positive) {
                        income[0]=positive;
                        category.setText(positive?IN[0]:OUT[0]);
                        for(int k=0;k<2;k++) {
                            boolean selected=positive==(k==1);
                            modes[k].setBackground(round(selected?BLUE:BG,14));
                            modes[k].setTextColor(selected?WHITE:SUB);
                        }
                    }
                }),0,46,1);
            }
        }
        field(form,task?"日程标题":"金额（元）");
        EditText primary=input(form,task?"例如，实验室组会":"0.00",task?e.name:(fresh?"":money(Math.abs(e.cents))),task?80:12);
        if(!task) {
            primary.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
            primary.setTextSize(25);
        }
        field(form,"分类");
        tap(category,()->choose(category,"选择分类",task?TYPES:income[0]?IN:OUT));
        add(form,category);
        field(form,"日期与时间");
        LinearLayout when=row(form);
        LocalDate[] date={e.date}; LocalTime[] time={e.time};
        TextView dateBtn=add(when,button(date[0].toString(),BG,INK,()->{}),0,W,1.55f);
        gap(when,8);
        TextView timeBtn=add(when,button(time[0].toString(),BG,INK,()->{}),0,W,1);
        tap(dateBtn,()->new DatePickerDialog(this,(v,y,m,d)->{
            date[0]=LocalDate.of(y,m+1,d); dateBtn.setText(date[0].toString());
        },date[0].getYear(),date[0].getMonthValue()-1,date[0].getDayOfMonth()).show());
        tap(timeBtn,()->new TimePickerDialog(this,(v,h,m)->{
            time[0]=LocalTime.of(h,m); timeBtn.setText(time[0].toString());
        },time[0].getHour(),time[0].getMinute(),true).show());
        TextView alert=button(ALERTS[e.alertIndex()],SOFT,BLUE,()->{});
        if(task) {
            field(form,"提醒");
            add(form,alert);
            tap(alert,()->choose(alert,"提醒时间",ALERTS));
            if(e.done) { gap(form,6); text(form,"已完成的日程不会再提醒",12,SUB,false); }
        }
        field(form,"备注");
        EditText note=input(form,"选填",e.note,200);
        gap(form,6);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(caption).setView(scroll)
            .setPositiveButton("保存",null).setNegativeButton("取消",null);
        if(!fresh) builder.setNeutralButton("删除",null);
        AlertDialog dialog=builder.create();
        dialog.show();
        if(!fresh) {
            dialog.getButton(-3).setTextColor(RED);
            dialog.getButton(-3).setOnClickListener(v->confirm("确认删除？",task?"删除日程后，关联提醒也会取消。":"删除后将更新收支汇总。","删除",()->{
                store.delete(e); if(task) Reminder.cancel(this,e); dialog.dismiss(); render(true);
            }));
        }
        dialog.getButton(-1).setOnClickListener(v->{
            String value=primary.getText().toString().trim();
            Entry result=new Entry(date[0],false);
            result.id=e.id; result.time=time[0]; result.note=note.getText().toString().trim();
            result.group=category.getText().toString();
            if(task) {
                if(value.isEmpty()) { primary.setError("请填写日程标题"); primary.requestFocus(); return; }
                result.cents=0; result.name=value; result.done=e.done;
                result.lead=LEADS[Arrays.asList(ALERTS).indexOf(alert.getText().toString())];
                boolean changed=fresh||result.lead!=e.lead||!result.start().equals(e.start());
                Entry latest=fresh?null:store.find(e.id);
                if(!changed && latest!=null) result.sent=latest.sent;
                if(changed && result.pending() && result.trigger()<=System.currentTimeMillis()) {
                    toast("提醒时间已过，请调整时间或选择不提醒"); return;
                }
            } else {
                try { result.cents=Entry.parse(value,income[0]); }
                catch(IllegalArgumentException ex) {
                    primary.setError("金额须大于 0，最多 9 位整数、2 位小数"); primary.requestFocus(); return;
                }
            }
            store.save(result);
            if(task) {
                if(!fresh) Reminder.cancel(this,e);
                Reminder.plan(this,result); day=result.date;
                if(tab==0 && !day.equals(LocalDate.now())) tab=2;
            } else {
                month=YearMonth.from(result.date); filter=0;
                if(tab==0 && !result.date.equals(LocalDate.now())) tab=1;
            }
            dialog.dismiss(); render(false);
            if(result.pending() && result.trigger()>System.currentTimeMillis()) requestReminder();
            else toast("已保存");
        });
    }

    private void requestReminder() {
        if(!Reminder.enabled(this)) {
            confirm("日程已保存，通知未开启","允许通知后才能收到日程提醒。","去开启",this::notificationPermission);
        } else if(!Reminder.exact(this)) {
            confirm("已设置普通提醒","普通提醒可能延迟。开启「闹钟和提醒」后，应用会重新安排未来的提醒。","去开启",this::exactPermission);
        } else toast("已保存提醒");
    }
    private Uri packageUri() { return Uri.parse("package:"+getPackageName()); }
    private void systemPage(Intent intent) {
        try { startActivity(intent); }
        catch(ActivityNotFoundException | SecurityException ex) {
            toast("请在系统设置中打开日序的应用权限");
        }
    }
    private void notificationPermission() {
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED
            && !getPreferences(0).getBoolean("asked",false)) {
            getPreferences(0).edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},10);
        } else {
            systemPage(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
        }
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results) {
        super.onRequestPermissionsResult(code,names,results);
        Reminder.refresh(this); render(true);
        if(code==10 && Reminder.enabled(this) && !Reminder.exact(this)) requestReminder();
    }
    private void exactPermission() {
        if(Build.VERSION.SDK_INT>=31) systemPage(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,packageUri()));
        else toast("当前系统支持精确提醒");
    }
    private void option(LinearLayout parent,String name,String detail,boolean enabled,Runnable action) {
        if(parent.getChildCount()>0) line(parent);
        LinearLayout r=row(parent); pad(r,1,17);
        left(r,name,15,INK,true);
        add(r,label(detail+"  ›",14,enabled?BLUE:WARM,false),W,W,0); tap(r,action);
    }
    private void settings() {
        text(page,"日程提醒",15,INK,true); gap(page,10);
        LinearLayout a=card(page);
        boolean enabled=Reminder.enabled(this), precise=Reminder.exact(this);
        option(a,"系统通知",enabled?"已开启":"去开启",enabled,this::notificationPermission);
        option(a,"精确提醒",precise?"已开启":"可能延迟",precise,this::exactPermission);
        gap(page,10);
        text(page,"声音和振动跟随系统通知设置。手机重启并解锁后会重新安排未来的提醒。",13,SUB,false);
        title(page,"本地数据",null,null);
        LinearLayout b=card(page);
        option(b,"导出备份","JSON",true,()->selectFile(true));
        option(b,"恢复备份","选择文件",true,()->selectFile(false));
        gap(page,10);
        text(page,"数据保存在本机。卸载前请先导出，备份文件包含明文账单和日程，请妥善保管。",13,SUB,false);
        gap(page,32);
        ImageView logo=add(page,new ImageView(this),F,46,0); logo.setImageResource(R.drawable.logo);
        gap(page,10);
        text(page,"日序   0.1.0",14,SUB,true).setGravity(Gravity.CENTER);
    }
    private void selectFile(boolean export) {
        Intent i=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(export?"application/json":"*/*");
        if(export) i.putExtra(Intent.EXTRA_TITLE,"Daynote-"+LocalDate.now()+".json");
        try { startActivityForResult(i,export?20:21); }
        catch(ActivityNotFoundException ex) { toast("找不到系统文件选择器"); }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK || data==null || data.getData()==null || (request!=20&&request!=21)) return;
        Uri file=data.getData();
        if(!"content".equals(file.getScheme())) { toast("请选择本地文件"); return; }
        new Thread(()->{
            try {
                if(request==20) {
                    byte[] json=store.exportData().getBytes(StandardCharsets.UTF_8);
                    try(OutputStream out=getContentResolver().openOutputStream(file,"wt")) {
                        out.write(json);
                    }
                    runOnUiThread(()->toast("备份已保存"));
                } else {
                    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                    try(InputStream in=getContentResolver().openInputStream(file)) {
                        byte[] buf=new byte[8192]; int n;
                        while((n=in.read(buf))!=-1) {
                            bytes.write(buf,0,n);
                            if(bytes.size()>16*1024*1024) throw new IOException("file too large");
                        }
                    }
                    List<Entry> rows=Store.decode(bytes.toString("UTF-8"));
                    runOnUiThread(()->{
                        if(isFinishing()||isDestroyed()) return;
                        confirm("替换本机数据？","备份中共有 "+rows.size()+" 条记录。恢复将覆盖当前账单和日程，建议先导出当前数据。","确认恢复",()->{
                            List<Entry> old=store.list("cents=0 AND lead_min>=0");
                            try { store.replace(rows); }
                            catch(RuntimeException ex) { toast("恢复失败，原数据已保留"); return; }
                            for(Entry e:old) Reminder.cancel(this,e);
                            Reminder.refresh(this); render(false); toast("已恢复 "+rows.size()+" 条记录");
                        });
                    });
                }
            } catch(Exception ex) { runOnUiThread(()->toast(request==20?"导出失败，请更换位置重试":"无法读取备份，请检查文件格式和大小")); }
        }).start();
    }
}
