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
    private static final DateTimeFormatter DAY=DateTimeFormatter.ofPattern("M月d日  EEE",Locale.CHINA);
    private static final DateTimeFormatter MONTH=DateTimeFormatter.ofPattern("yyyy年M月",Locale.CHINA);
    private int tab,filter,queryFilter;
    private Runnable removeBackHandler;
    private boolean agenda,stats;
    private BillQuery query;
    private int billLimit=60, agendaDays=30;
    private LocalDate day=LocalDate.now();
    private YearMonth month=YearMonth.now();
    private LinearLayout page,nav,quick;
    private ScrollView scroll;
    private Store store;
    private Accounts accounts;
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
        inset(getWindow(),root,false);
        scroll=add(root,new ScrollView(this),F,0,1);
        scroll.setVerticalScrollBarEnabled(false);
        page=box(false); pad(page,15,14); scroll.addView(page);
        quick=row(root); pad(quick,15,10);
        action(quick,"记一笔",R.drawable.ic_pencil,true,()->create(false));
        gap(quick,10);
        action(quick,"添加日程",R.drawable.ic_add_event,false,()->create(true));
        nav=row(root); nav.setBackgroundColor(NAV); pad(nav,6,5);
        int[] icons={R.drawable.ic_home,R.drawable.ic_book,R.drawable.ic_calendar,R.drawable.ic_settings};
        for(int i=0;i<TABS.length;i++) {
            final int index=i;
            LinearLayout item=add(nav,box(false),0,58,1);
            item.setContentDescription("导航到"+TABS[i]);
            item.setGravity(Gravity.CENTER); tap(item,()->go(index));
            LinearLayout marker=add(item,box(true),58,30,0); marker.setGravity(Gravity.CENTER);
            icon(marker,icons[i],INK,23,0); gap(item,3);
            text(item,TABS[i],12,INK,true).setGravity(Gravity.CENTER);
        }
        setContentView(root);
        if(state!=null) {
            tab=state.getInt("tab"); day=LocalDate.parse(state.getString("day"));
            month=YearMonth.parse(state.getString("month")); filter=state.getInt("filter");
            queryFilter=state.getInt("queryFilter");
            agenda=state.getBoolean("agenda"); stats=state.getBoolean("stats");
            agendaDays=state.getInt("days",30); billLimit=state.getInt("limit",60);
            if(state.containsKey("query")) query=new BillQuery(state.getBundle("query"));
            Bundle draft=state.getBundle("draft");
            if(draft!=null) {
                editor=Editor.restore(this,draft);
                if(editor!=null) editor.open();
            }
        } else openTarget(getIntent());
    }
    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b); b.putInt("tab",tab); b.putString("day",day.toString());
        b.putString("month",month.toString()); b.putInt("filter",filter);
        b.putInt("queryFilter",queryFilter);
        b.putBoolean("agenda",agenda); b.putBoolean("stats",stats);
        b.putInt("days",agendaDays); b.putInt("limit",billLimit);
        if(query!=null) b.putBundle("query",query.state());
        if(editor!=null) b.putBundle("draft",editor.state());
    }
    @Override protected void onDestroy() {
        if(removeBackHandler!=null) removeBackHandler.run();
        if(editor!=null) editor.release();
        super.onDestroy();
    }
    private void openTarget(Intent i) {
        Entry e=store.find(i.getLongExtra("id",-1));
        if(e!=null && e.task()) { tab=2; day=e.date; agenda=false; }
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); openTarget(i); render(false); }
    @Override protected void onResume() {
        super.onResume(); Reminder.refresh(this);
        clock.removeCallbacks(tick); tick.run();
    }
    @Override protected void onPause() { clock.removeCallbacks(tick); super.onPause(); }
    private void go(int index) {
        boolean changed=tab!=index;
        if(index==1 && !changed) { stats=false; query=null; }
        tab=index; render(false);
        if(changed) animateIn(page);
    }
    private void returnToLedger() {
        stats=false;query=null;render(false);
    }
    @Override public void onBackPressed() {
        if(tab==1 && (stats || query!=null)) returnToLedger();
        else super.onBackPressed();
    }
    @android.annotation.TargetApi(33)
    private Runnable registerBack() {
        android.window.OnBackInvokedCallback callback=this::returnToLedger;
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback);
        return ()->getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(callback);
    }
    private void render(boolean preserve) {
        int y=preserve?scroll.getScrollY():0;
        if(tab!=2) accounts=store.accounts();
        page.removeAllViews();
        quick.setVisibility(tab==0?View.VISIBLE:View.GONE);
        for(int i=0;i<nav.getChildCount();i++) {
            LinearLayout item=(LinearLayout)nav.getChildAt(i);
            item.setSelected(i==tab);
            item.getChildAt(0).setBackground(i==tab?round(0xffdcc5ff,20):null);
            ((TextView)item.getChildAt(2)).setTextColor(i==tab?INK:SUB);
        }
        LocalDate today=LocalDate.now();
        LinearLayout top=row(page);
        boolean details=tab==1 && (stats || query!=null);
        if(Build.VERSION.SDK_INT>=33) {
            if(details && removeBackHandler==null) removeBackHandler=registerBack();
            if(!details && removeBackHandler!=null) { removeBackHandler.run(); removeBackHandler=null; }
        }
        left(top,details?(stats?"消费统计":"搜索结果"):TABS[tab],details?23:27,INK,true);
        if(tab==0) {
            ImageView bell=tool(top,R.drawable.ic_alert,"提醒设置",INK,()->go(3));
            bell.setBackground(round(0xffebe0ff,25));
            text(page,today.format(DAY),14,SUB,false);
        } else if(tab==1||tab==2) {
            boolean task=tab==2;
            if(task) {
                TextView mode=add(top,button(agenda?"月历":"列表",SOFT,INK,()->{
                    agenda=!agenda; agendaDays=30;render(false);
                }),W,W,0);
                pad(mode,12,7);gap(top,7);
            } else if(details) {
                if(!stats) {
                    add(top,button("筛选",SOFT,INK,this::search),W,W,0);gap(top,7);
                }
                add(top,button("返回账本",PRIMARY,WHITE,this::returnToLedger),W,W,0);
            } else {
                add(top,button("统计",SOFT,INK,()->{stats=true;render(false);}),W,W,0);
                gap(top,6);
            }
            if(!details) add(top,button(task?"＋ 添加日程":"＋ 记一笔",task?PRIMARY:SOFT,task?WHITE:INK,()->create(task)),W,W,0);
        }
        gap(page,15);
        switch(tab) {
            case 0: home(today); break;
            case 1: ledger(); break;
            case 2: schedule(today); break;
            default: settings();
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
        gap(page,14);
        LinearLayout events=card(page);
        section(events,"今日日程","日历",()->{day=today;agenda=false;go(2);});
        taskRows(events,tasks,true);
        gap(page,14);
        LinearLayout ledger=card(page);
        section(ledger,"今日收支","全部",()->{month=YearMonth.now();filter=0;stats=false;query=null;go(1);});
        Collections.reverse(todayBills);
        billRows(ledger,todayBills);
    }
    private void section(LinearLayout parent,String name,String link,Runnable action) {
        LinearLayout bar=row(parent);
        left(bar,name,19,INK,true);
        TextView t=button(link+"  ›",Color.TRANSPARENT,PRIMARY,action);
        t.setTextSize(14); pad(t,4,6); add(bar,t,W,W,0);
    }
    private void summary(List<Entry> data,boolean home) {
        long in=sum(data,true),out=sum(data,false);
        long other=home?store.monthExpense(YearMonth.now()):in-out;
        LinearLayout hero=row(page); hero.setBackground(new Petals(dp(20))); pad(hero,6,18);
        String prefix=home?"¥ ":"";
        stat(hero,home?"今日支出":"支出",prefix+display(out));
        stat(hero,home?"今日收入":"收入",prefix+display(in));
        stat(hero,home?"本月支出":"结余",prefix+display(other));
    }
    private void stat(LinearLayout p,String name,String amount) {
        if(p.getChildCount()>0) add(p,new View(this),1,37,0).setBackgroundColor(0x308263bf);
        LinearLayout part=add(p,box(false),0,W,1); pad(part,3,1);
        TextView t=text(part,name,14,INK,false); t.setGravity(Gravity.CENTER);
        gap(part,6);
        TextView v=add(part,label(amount,18,INK,true),F,26,0);
        v.setGravity(Gravity.CENTER); fit(v,18); v.setEllipsize(TextUtils.TruncateAt.END);
    }
    private void switchMonth(LinearLayout parent,boolean calendar,YearMonth m) {
        LinearLayout bar=row(parent); bar.setBackground(round(WHITE,28));
        tool(bar,R.drawable.ic_prev,"上个月",INK,()->{
            if(calendar) day=day.minusMonths(1); else month=month.minusMonths(1);
            render(false);
        });
        TextView t=left(bar,m.format(MONTH),18,INK,true);
        t.setGravity(Gravity.CENTER); t.setMinHeight(dp(46));
        tap(t,()->{if(calendar) day=LocalDate.now(); else month=YearMonth.now(); render(false);});
        tool(bar,R.drawable.ic_next,"下个月",INK,()->{
            if(calendar) day=day.plusMonths(1); else month=month.plusMonths(1);
            render(false);
        });
    }
    private void ledger() {
        List<Entry> bills;
        if(query==null) {
            switchMonth(page,false,month);
            gap(page,12);
            bills=store.month(month,false);
            if(stats) {
                new Insights(month,LocalDate.now(),bills,store.month(month.minusMonths(1),false)).show(this,page);
                return;
            }
            summary(bills,false);
            gap(page,10);
            new BookSettings(this,accounts,()->render(true)).budget(page,month,sum(bills,false));
            gap(page,10);
            TextView search=add(page,button("搜索备注  ·  分类  ·  日期  ·  金额",WHITE,SUB,this::search),F,44,0);
            search.setGravity(Gravity.CENTER_VERTICAL);search.setTextSize(14);
            withIcon(search,R.drawable.ic_search,SUB,20);
            search.setContentDescription("搜索账单");
            if(filter!=0) bills.removeIf(e->filter==1?e.cents>0:e.cents<0);
        } else {
            bills=query.results(store,queryFilter);
            TextView criteria=text(page,query.summary()+"  ·  "+bills.size()+" 笔",14,SUB,false);
            criteria.setMaxLines(3);criteria.setEllipsize(TextUtils.TruncateAt.END);
            gap(page,10);summary(bills,false);
        }
        Collections.reverse(bills);
        gap(page,12);
        int active=query==null?filter:queryFilter;
        LinearLayout filters=row(page);
        String[] choices={"全部","支出","收入"};
        for(int i=0;i<3;i++) {
            final int idx=i;
            if(i>0) gap(filters,8);
            TextView chip=add(filters,button(choices[i],active==i?PRIMARY:SOFT,active==i?WHITE:INK,()->{
                if(query==null) filter=idx; else queryFilter=idx;
                billLimit=60;render(false);
            }),0,42,1);
            chip.setSelected(i==active);
            chip.setContentDescription("筛选"+choices[i]);
        }
        if(bills.isEmpty()) {
            gap(page,12);
            if(query==null && filter==0) billRows(card(page),bills);
            else empty(card(page),"没有符合条件的账单",null);
            return;
        }
        int count=bills.size();
        if(count>billLimit) bills=bills.subList(0,billLimit);
        int i=0;
        while(i<bills.size()) {
            LocalDate date=bills.get(i).date;
            int j=i+1;
            while(j<bills.size() && bills.get(j).date.equals(date)) j++;
            gap(page,13);
            LinearLayout group=card(page);
            TextView heading=text(group,query!=null?date.toString():date.equals(LocalDate.now())?date.format(DateTimeFormatter.ofPattern("M月d日"))+"  今天":date.format(DAY),16,INK,true);
            pad(heading,0,6);
            billRows(group,bills.subList(i,j)); i=j;
        }
        if(count>billLimit) {
            gap(page,12);
            add(page,button("加载更多  ·  剩余 "+(count-billLimit)+" 笔",SOFT,INK,()->{billLimit+=60;render(true);}));
        }
    }
    private void search() {
        BillQuery.open(this,query,q->{query=q;queryFilter=0;billLimit=60;render(false);});
    }
    private void billRows(LinearLayout c,List<Entry> entries) {
        if(entries.isEmpty()) empty(c,"还没有记录，点这里记一笔",()->create(false));
        int count=0;
        for(Entry e:entries) {
            if(count++>0) line(c);
            LinearLayout r=row(c); pad(r,0,11);
            String icon=accounts.icon(e.cents>0,e.group);
            if(icon.equals("餐饮") && e.note.contains("咖啡")) icon="咖啡";
            badge(r,categoryIcon(icon),categoryColor(icon),41);
            gap(r,11);
            LinearLayout col=add(r,box(false),0,W,1);
            TextView name=text(col,e.note.isEmpty()?e.group:e.note,16,INK,true);
            name.setMaxLines(1); name.setEllipsize(TextUtils.TruncateAt.END);
            gap(col,4);
            text(col,e.time+(e.note.isEmpty()?"":"  ·  "+e.group),12,SUB,false);
            gap(r,5);
            boolean in=e.cents>0;
            add(r,label((in?"+":"−")+display(Math.abs(e.cents)),Math.abs(e.cents)>99999999?13:16,in?GREEN:INK,true),W,W,0);
            tap(r,()->edit(e));
        }
    }
    private void agenda(LocalDate today) {
        LocalDate end=day.plusDays(agendaDays-1);
        title(page,day+" 起","回到今天",()->{day=LocalDate.now();agendaDays=30;render(false);});
        List<Entry> rows=store.list("cents=0 AND day BETWEEN ? AND ?",day.toString(),end.toString());
        if(rows.isEmpty()) empty(card(page),"到 "+end+" 暂无日程",null);
        for(int i=0;i<rows.size();) {
            LocalDate d=rows.get(i).date;
            int j=i+1;
            while(j<rows.size() && rows.get(j).date.equals(d)) j++;
            LinearLayout group=card(page);
            String prefix=d.equals(today)?"今天  ":d.equals(today.plusDays(1))?"明天  ":"";
            TextView date=text(group,prefix+d.format(DAY),15,PRIMARY,true);pad(date,0,7);
            tap(date,()->{day=d;agenda=false;render(false);});
            taskRows(group,rows.subList(i,j),false);gap(page,12);
            i=j;
        }
        gap(page,8);
        add(page,button("再看 30 天",SOFT,INK,()->{agendaDays+=30;render(true);}));
    }
    private void schedule(LocalDate today) {
        if(agenda) {agenda(today);return;}
        YearMonth m=YearMonth.from(day);
        List<Entry> tasks=store.month(m,true);
        Set<LocalDate> marked=new HashSet<>();
        for(Entry e:tasks) marked.add(e.date);
        LinearLayout cal=card(page); pad(cal,6,10);
        switchMonth(cal,true,m);
        LinearLayout weeks=row(cal);
        for(String weekday:new String[]{"一","二","三","四","五","六","日"})
            add(weeks,label(weekday,13,SUB,true),0,32,1).setGravity(Gravity.CENTER);
        int offset=m.atDay(1).getDayOfWeek().getValue()-1;
        for(int start=1-offset;start<=m.lengthOfMonth();start+=7) {
            LinearLayout r=row(cal);
            for(int k=start;k<start+7;k++) {
                LinearLayout cell=add(r,box(false),0,43,1); cell.setGravity(Gravity.CENTER);
                LocalDate date=m.atDay(1).plusDays(k-1);
                boolean sel=date.equals(day), now=date.equals(today), same=m.equals(YearMonth.from(date));
                int color=sel?WHITE:now?PRIMARY:same?INK:0xffa39aad;
                TextView number=add(cell,label(""+date.getDayOfMonth(),15,color,sel||now),34,34,0);
                number.setGravity(Gravity.CENTER);
                if(sel||now) number.setBackground(round(sel?PRIMARY:SOFT,17));
                gap(cell,2);
                View dot=add(cell,new View(this),4,4,0);
                if(marked.contains(date)) dot.setBackground(round(PRIMARY,4));
                cell.setContentDescription(date.toString()+(marked.contains(date)?" 有日程":""));
                cell.setSelected(sel); tap(cell,()->{day=date;render(true);});
            }
        }
        title(page,day.format(DAY),"回到今天",()->{day=LocalDate.now();render(false);});
        tasks.removeIf(e->!day.equals(e.date));
        taskRows(card(page),tasks,false);
    }
    private void taskRows(LinearLayout c,List<Entry> entries,boolean home) {
        if(entries.isEmpty()) {
            Entry next=home?store.nextDayTask(LocalDate.now()):null;
            if(next==null) empty(c,"这天还没有安排，点这里添加",()->create(true));
            else {
                text(c,"今天暂无安排  ·  下一项",13,SUB,false);
                TextView t=text(c,next.date.format(DAY)+"  "+next.clockLabel()+"  "+next.name,15,PRIMARY,true);
                pad(t,0,14); tap(t,()->{day=next.date;go(2);});
            }
        }
        boolean enabled=Reminder.enabled(this), exact=Reminder.exact(this);
        for(int index=0;index<entries.size();index++) {
            Entry e=entries.get(index);
            LinearLayout r=row(c);
            View mark=add(r,new TimelineMark(this,index>0,index<entries.size()-1,e.done),41,F,0);
            mark.setContentDescription((e.done?"恢复日程 ":"标为完成 ")+e.name);
            tap(mark,()->{
                Entry current=store.find(e.id);
                if(current==null) return;
                current.done=!current.done;
                store.save(current); Reminder.cancel(this,current); Reminder.plan(this,current); render(true);
            });
            LinearLayout col=add(r,box(false),0,W,1); pad(col,0,14);
            LinearLayout info=row(col); int color=e.done?SUB:INK;
            add(info,label(e.clockLabel(),16,color,true),W,W,0); gap(info,15);
            TextView title=left(info,e.name,16,color,true);
            title.setMaxLines(2); title.setEllipsize(TextUtils.TruncateAt.END);
            if(e.done) title.setPaintFlags(title.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);
            if(e.repeat!=0) {
                gap(col,4); text(col,Series.description(e)+"重复",12,SUB,false);
            }
            if(!e.done && e.lead>=0) {
                long next=e.nextAfter(System.currentTimeMillis());
                boolean expired=next==Long.MAX_VALUE;
                String upcoming=e.alertLabel();
                if(!expired && e.extraLeads!=0) upcoming+=" · 下次 "+Instant.ofEpochMilli(next)
                    .atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("M/d HH:mm"));
                String status=expired && e.sent>0?"已通知":!enabled?"通知未开启":expired?"提醒时间已过":upcoming+(exact?"":" · 可能延迟");
                int tint=expired && e.sent>0?SUB:(!enabled||!exact||expired)?WARM:SUB;
                gap(col,6); withIcon(text(col,status,13,tint,false),R.drawable.ic_alert,tint,16);
            }
            tap(r,()->edit(e));
        }
    }
    private static class TimelineMark extends View {
        final boolean before,after,done;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        TimelineMark(Context c,boolean before,boolean after,boolean done) {
            super(c); this.before=before; this.after=after; this.done=done;
        }
        @Override protected void onDraw(Canvas canvas) {
            float unit=getResources().getDisplayMetrics().density;
            canvas.scale(unit,unit);
            float h=getHeight()/unit,y=Math.min(24,h/2);
            paint.setColor(0xffd7c6ec); paint.setStrokeWidth(1.5f);
            if(before) canvas.drawLine(16,0,16,y-11,paint);
            if(after) canvas.drawLine(16,y+11,16,h,paint);
            paint.setColor(done?MINT:0xff85699a);
            paint.setStyle(done?Paint.Style.FILL:Paint.Style.STROKE);
            paint.setStrokeWidth(2); canvas.drawCircle(16,y,11,paint);
            if(done) {
                paint.setColor(INK); paint.setStrokeCap(Paint.Cap.ROUND);
                canvas.drawLine(11,y,15,y+4,paint); canvas.drawLine(15,y+4,21,y-4,paint);
            }
        }
    }

    private Editor editor;
    private void edit(Entry entry) {
        if(entry.series.isEmpty()) edit(entry,false);
        else new android.app.AlertDialog.Builder(this).setTitle("编辑重复日程")
            .setItems(new String[]{"仅本次","本次及以后"},(d,i)->edit(entry,i==1))
            .setNegativeButton("取消",null).show();
    }
    private void edit(Entry entry,boolean future) {
        editor=new Editor(this,entry,future);
        editor.open();
    }
    private void clearOld(List<Entry> rows) {
        for(Entry row:rows) if(row.sent>0)
            getSystemService(android.app.NotificationManager.class).cancel("event"+row.id,1);
    }
    void remove(Entry entry) { remove(entry,false); }
    void remove(Entry entry,boolean future) {
        Entry old=store.find(entry.id);
        if(old==null) return;
        if(future) clearOld(store.changeSeries(old,null));
        else store.delete(old);
        if(old.task()) {
            Reminder.cancel(this,old);
            Reminder.next(this,old.series);
        }
        render(true);
    }
    void save(Entry entry) { save(entry,false); }
    void save(Entry entry,boolean future) {
        Entry old=entry.id==0?null:store.find(entry.id);
        if(future || entry.repeat!=0) clearOld(store.changeSeries(old,entry));
        else store.save(entry);
        if(entry.task()) {
            if(old!=null) {
                Reminder.cancel(this,old);
                if(!old.series.equals(entry.series)) Reminder.next(this,old.series);
            }
            Reminder.plan(this,entry); day=entry.date;
            if(tab==0 && !day.equals(LocalDate.now())) tab=2;
        } else {
            if(query==null || tab!=1) {
                month=YearMonth.from(entry.date); filter=0;
                if(tab==0 && !entry.date.equals(LocalDate.now())) { tab=1;query=null;stats=false; }
            }
        }
        render(false);
        if(entry.lead>=0 && (entry.repeat!=0 || entry.nextAfter(System.currentTimeMillis())!=Long.MAX_VALUE)) requestReminder();
        else toast("已保存");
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
    private void option(LinearLayout parent,int icon,String name,String detail,boolean enabled,Runnable action) {
        if(parent.getChildCount()>0) line(parent);
        LinearLayout r=row(parent); pad(r,0,12);
        badge(r,icon,0xffefe4ff,38); gap(r,10);
        left(r,name,15,INK,true);
        add(r,label(detail,14,enabled?GREEN:SUB,false),W,W,0);
        icon(r,R.drawable.ic_next,SUB,20,1); tap(r,action);
    }
    private void settings() {
        text(page,"日程提醒",17,INK,true); gap(page,10);
        LinearLayout a=card(page);
        boolean enabled=Reminder.enabled(this), precise=Reminder.exact(this);
        option(a,R.drawable.ic_alert,"系统通知",enabled?"已开启":"去开启",enabled,this::notificationPermission);
        option(a,R.drawable.ic_clock,"精确提醒",precise?"已开启":"可能延迟",precise,this::exactPermission);
        gap(page,10);
        text(page,"声音和振动跟随系统通知设置。",13,SUB,false);
        title(page,"账本",null,null);
        option(card(page),R.drawable.ic_tag,"收支分类","管理",false,()->new BookSettings(this,accounts,()->{
            query=null;render(true);
        }).categories());
        title(page,"本地数据",null,null);
        LinearLayout b=card(page);
        option(b,R.drawable.ic_upload,"导出备份","JSON",false,()->selectFile(true));
        option(b,R.drawable.ic_download,"恢复备份","选择文件",false,()->selectFile(false));
        gap(page,10);
        text(page,"恢复会覆盖账单、日程、分类与预算。备份为明文文件，请妥善保管。",13,SUB,false);
        gap(page,12);
        LinearLayout about=row(page);about.setGravity(Gravity.CENTER);
        ImageView logo=add(about,new ImageView(this),32,32,0); logo.setImageResource(R.drawable.logo);
        gap(about,9);
        String version="";
        try { version=getPackageManager().getPackageInfo(getPackageName(),0).versionName; }
        catch(android.content.pm.PackageManager.NameNotFoundException ignored) { }
        add(about,label("日序   "+version,14,SUB,true),W,W,0);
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
                    Store.Backup backup=Store.decode(bytes.toString("UTF-8"));
                    runOnUiThread(()->{
                        if(isFinishing()||isDestroyed()) return;
                        confirm("替换本机数据？","备份中共有 "+backup.rows.size()+" 条记录。恢复将覆盖当前账单、日程、分类和预算，建议先导出当前数据。","确认恢复",()->{
                            List<Entry> old=store.list("cents=0 AND lead_min>=0");
                            try { store.replace(backup); }
                            catch(RuntimeException ex) { toast("恢复失败，原数据已保留"); return; }
                            Set<String> canceled=new HashSet<>();
                            for(Entry e:old) {
                                if(e.series.isEmpty() || canceled.add(e.series)) Reminder.cancel(this,e);
                                else if(e.sent>0) getSystemService(android.app.NotificationManager.class).cancel("event"+e.id,1);
                            }
                            query=null;filter=0;
                            Reminder.refresh(this); render(false); toast("已恢复 "+backup.rows.size()+" 条记录");
                        });
                    });
                }
            } catch(Exception ex) { runOnUiThread(()->toast(request==20?"导出失败，请更换位置重试":"无法读取备份，请检查文件格式和大小")); }
        }).start();
    }
}
