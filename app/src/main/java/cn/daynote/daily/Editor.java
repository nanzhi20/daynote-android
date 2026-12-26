package cn.daynote.daily;

import android.app.*;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;
import static cn.daynote.daily.Ui.*;
import static cn.daynote.daily.Entry.*;

/** The editor owns a draft. Dismissing it never changes the list or a scheduled alarm. */
final class Editor {
    private final MainActivity a;
    private final Entry draft;
    private final boolean task;
    private String amount;
    private TextView amountView, save, date, time, preview, reminder;
    private EditText title,note;
    private LinearLayout categories;
    private final TextView[] modes=new TextView[2];
    private final Panel panel;
    private Panel chooser;
    private boolean replaceAmount;
    private final boolean future, single;
    private TextView repeat, until, allDay;
    private LinearLayout endBox;
    private LocalTime timedClock;
    private int timedMask;
    private final Accounts accounts;
    private final String originalCategory;
    private final boolean originalIncome;
    private LocalDate initialDay,timedDay;
    private boolean datePicked;
    private static final String[] ALL_ALERTS={"不提醒","当天提醒","前一天提醒"};
    private static final DateTimeFormatter DAY=DateTimeFormatter.ofPattern("M月d日 EEE",Locale.CHINA);
    private static final DateTimeFormatter ALERT=DateTimeFormatter.ofPattern("M月d日 HH:mm",Locale.CHINA);

    Editor(MainActivity activity,Entry source,boolean future) {
        this.future=future;
        single=!source.series.isEmpty() && !future;
        a=activity;
        task=source.task();
        draft=source.id==0?source:Store.get(a).find(source.id);
        accounts=task?null:Store.get(a).accounts();
        originalCategory=source.id==0?null:source.group;
        originalIncome=source.cents>0;
        if(!task && source.id==0) draft.group=accounts.choices(originalIncome,null)[0];
        initialDay=source.requestedDay; timedDay=source.date;
        timedClock=draft.time; timedMask=draft.mask();
        if(single) Series.detach(draft);
        amount=task||source.id==0?"":money(Math.abs(source.cents));
        replaceAmount=!amount.isEmpty();
        panel=new Panel(task);
    }

    private final class Panel {
        final Dialog dialog=new Dialog(a,R.style.DayTheme);
        final LinearLayout surface=a.box(false), body=a.box(false);
        final boolean full;
        Panel(boolean fullscreen) {
            full=fullscreen;
            FrameLayout outer=new FrameLayout(a);
            Window w=dialog.getWindow();
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.setDimAmount(full?0f:.32f);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            outer.setBackgroundColor(full?BG:Color.TRANSPARENT);
            a.inset(w,outer,true);
            if(!full) outer.setOnClickListener(v->dialog.cancel());
            surface.setClickable(true);
            outer.addView(surface,new FrameLayout.LayoutParams(F,full?F:W,Gravity.BOTTOM));
            GradientDrawable bg=a.round(full?BG:0xfff6f0ff,0);
            if(!full) {
                float r=a.dp(28);
                bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
            }
            surface.setBackground(bg);
            a.pad(surface,16,10);
            if(!full) {
                View grip=a.add(surface,new View(a),38,4,0);
                ((LinearLayout.LayoutParams)grip.getLayoutParams()).gravity=Gravity.CENTER_HORIZONTAL;
                grip.setBackground(a.round(0xffbcaecb,4)); a.gap(surface,6);
            }
            ScrollView list=a.add(surface,new ScrollView(a),F,0,1);
            list.setVerticalScrollBarEnabled(false); list.addView(body);
            dialog.setContentView(outer);
        }
        void show() {
            dialog.show();
            dialog.getWindow().setLayout(F,F);
            a.animateIn(surface);
        }
    }
    void open() {
        if(task) schedule(); else bill();
        panel.show();
    }
    private void close() {
        if(chooser!=null) chooser.dialog.dismiss();
        panel.dialog.dismiss();
    }
    private void delete() {
        a.confirm(future?"删除本次及以后？":"确认删除？",future?"本次及后续日程和提醒将一起删除。":task?"删除日程后，关联提醒也会取消。":"删除后将更新收支汇总。","删除",()->{
            close(); a.remove(draft,future);
        });
    }
    private EditText field(LinearLayout parent,String hint,String value,int length) {
        EditText v=a.add(parent,new EditText(a));
        v.setSingleLine(true); v.setImeOptions(EditorInfo.IME_ACTION_DONE);
        v.setBackground(a.round(WHITE,18)); v.setTextSize(16); v.setTextColor(INK);
        v.setHint(hint); v.setHintTextColor(SUB); a.pad(v,14,15);
        v.setFilters(new InputFilter[]{new InputFilter.LengthFilter(length)});
        v.setText(value); v.setSelection(v.length()); return v;
    }
    private void footer(String name) {
        a.gap(panel.surface,9);
        save=a.add(panel.surface,a.button(name,PRIMARY,WHITE,this::submit));
        save.setTextSize(17); save.setMinHeight(a.dp(51));
    }
    private void pickDate() {
        new DatePickerDialog(a,(v,y,m,d)->{
            datePicked=true;
            LocalDate selected=LocalDate.of(y,m+1,d);
            if(!selected.equals(draft.date)) {
                draft.anchor=0;
                if(draft.until!=null && draft.until.isBefore(selected)) draft.until=selected.plusMonths(3);
                draft.date=selected;
            }
            updateTime();
        },draft.date.getYear(),draft.date.getMonthValue()-1,draft.date.getDayOfMonth()).show();
    }
    private void pickTime() {
        new TimePickerDialog(a,(v,h,m)->{
            draft.time=LocalTime.of(h,m); updateTime();
        },draft.time.getHour(),draft.time.getMinute(),true).show();
    }
    private void updateTime() {
        LocalDate today=LocalDate.now();
        if(task) date.setText((draft.date.getYear()==today.getYear()?"":draft.date.getYear()+"年")+draft.date.format(DAY));
        else date.setText(draft.date.equals(today)?"今天":draft.date.format(DateTimeFormatter.ofPattern("M/d")));
        time.setText(draft.time.toString());
        if(!task) return;
        allDay.setText(draft.allDay?"开启":"关闭");
        allDay.setTextColor(draft.allDay?PRIMARY:SUB);
        ((View)time.getParent()).setVisibility(draft.allDay?View.GONE:View.VISIBLE);
        if(!single) {
            repeat.setText(Series.description(draft));
            endBox.setVisibility(draft.repeat==0?View.GONE:View.VISIBLE);
            if(draft.until!=null) until.setText(draft.until.toString());
        }
        reminder.setText(draft.alertLabel());
        preview.setVisibility(draft.lead<0?View.GONE:View.VISIBLE);
        if(draft.lead<0) return;
        long now=System.currentTimeMillis();
        List<String> lines=new ArrayList<>();
        boolean past=true;
        for(int i=LEADS.length-1;i>0;i--) if((draft.mask() & (1<<i))!=0) {
            boolean elapsed=draft.triggerAt(i)<=now;
            if(!elapsed) past=false;
            lines.add(draft.start().minusMinutes(LEADS[i]).format(ALERT)+(elapsed?"  ·  已过":" 提醒"));
        }
        String status=draft.done?"已完成，提醒已暂停":TextUtils.join("\n",lines);
        if(!draft.done&&!past) {
            if(!Reminder.enabled(a)) status+=" · 通知未开启";
            else if(!Reminder.exact(a)) status+=" · 可能延迟";
        }
        int tint=past&&!draft.done?WARM:PRIMARY;
        preview.setText(status); preview.setTextColor(tint);
        a.withIcon(preview,R.drawable.ic_clock,tint,19);
    }
    private void choose(String header,String[] options,int selected,Consumer<Integer> onPick) {
        Panel sheet=new Panel(false); chooser=sheet;
        LinearLayout box=sheet.body;
        a.pad(a.text(box,header,20,INK,true),5,12);
        int[] choice={selected};
        List<LinearLayout> rows=new ArrayList<>();
        for(int i=0;i<options.length;i++) {
            LinearLayout row=a.row(box); a.pad(row,14,12);
            row.setMinimumHeight(a.dp(50));
            a.left(row,options[i],16,INK,false);
            a.add(row,new View(a),20,20,0);
            rows.add(row);
        }
        Runnable refresh=()->{
            for(int i=0;i<rows.size();i++) {
                boolean active=i==choice[0]; LinearLayout row=rows.get(i);
                row.setSelected(active); row.setBackground(a.round(active?SOFT:Color.TRANSPARENT,16));
                ((TextView)row.getChildAt(0)).setTextColor(active?PRIMARY:INK);
                GradientDrawable ring=a.round(Color.TRANSPARENT,20);
                ring.setStroke(a.dp(2),active?PRIMARY:SUB);
                View radio=row.getChildAt(1);
                radio.setBackground(ring);
                radio.setForeground(active?new InsetDrawable(a.round(PRIMARY,20),a.dp(5)):null);
            }
        };
        for(int i=0;i<rows.size();i++) {
            final int index=i;
            a.tap(rows.get(i),()->{choice[0]=index;refresh.run();});
        }
        refresh.run();
        a.gap(sheet.surface,10);
        a.add(sheet.surface,a.button("确定",PRIMARY,WHITE,()->{
            if(choice[0]>=0) onPick.accept(choice[0]);
            sheet.dialog.dismiss();
        }));
        sheet.show();
    }

    private void bill() {
        LinearLayout body=panel.body, top=a.row(body);
        if(draft.id!=0) a.tool(top,R.drawable.ic_trash,"删除账单",RED,this::delete);
        else a.gap(top,46);
        LinearLayout tabs=a.add(top,a.box(true),0,W,1);
        tabs.setBackground(a.round(0xffeae1f7,26)); a.pad(tabs,3,3);
        modes[0]=a.add(tabs,a.button("支出",SOFT,INK,()->changeMode(false)),0,37,1);
        modes[1]=a.add(tabs,a.button("收入",SOFT,INK,()->changeMode(true)),0,37,1);
        a.tool(top,R.drawable.ic_close,"关闭",INK,this::close);
        amountView=a.add(body,a.label("",34,INK,true),F,66,0);
        a.fit(amountView,35); amountView.setContentDescription("金额（元）");
        amountView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        amountView.setOnLongClickListener(v->{amount=""; replaceAmount=false; showAmount(); return true;});
        showAmount();
        categories=a.add(body,a.box(false));
        a.gap(body,8);
        LinearLayout meta=a.row(body);
        meta.setBackground(a.round(WHITE,16)); a.pad(meta,4,0);
        date=a.add(meta,a.button("",0,INK,this::pickDate),W,W,0);
        a.pad(date,6,8); date.setTextSize(14); a.withIcon(date,R.drawable.ic_calendar,SUB,17);
        time=a.add(meta,a.button("",0,INK,this::pickTime),W,W,0);
        a.pad(time,5,8); time.setTextSize(14);
        a.gap(meta,4); a.add(meta,new View(a),1,21,0).setBackgroundColor(0xffd1c3e1);
        LinearLayout noteBox=a.add(meta,a.box(false),0,W,1);
        note=field(noteBox,"备注",draft.note,200);
        a.pad(note,9,13); note.setTextSize(15); a.withIcon(note,R.drawable.ic_pencil,SUB,17);
        note.setOnEditorActionListener((v,action,event)->{note.clearFocus();return false;});
        updateTime();
        boolean compact=a.getResources().getConfiguration().screenHeightDp<730;
        for(String[] keys:new String[][]{{"1","2","3"},{"4","5","6"},{"7","8","9"},{".","0","delete"}}) {
            a.gap(body,compact?5:8);
            LinearLayout line=a.row(body);
            for(String key:keys) {
                if(line.getChildCount()>0) a.gap(line,8);
                if(key.equals("delete")) {
                    ImageView back=a.add(line,new ImageView(a),0,compact?44:51,1);
                    back.setScaleType(ImageView.ScaleType.CENTER);
                    back.setImageResource(R.drawable.ic_backspace); back.setContentDescription("退格");
                    back.setBackground(a.round(WHITE,14)); a.tap(back,()->type(key));
                    back.setOnLongClickListener(v->{amount="";replaceAmount=false;showAmount();return true;});
                } else {
                    TextView number=a.add(line,a.button(key,WHITE,INK,()->type(key)),0,compact?44:51,1);
                    number.setTextSize(21); a.pad(number,0,4); number.setBackground(a.round(WHITE,14));
                }
            }
        }
        footer(""); updateCategories();
    }
    private void changeMode(boolean income) {
        if(income==(draft.cents>0)) return;
        draft.cents=income?1:-1; draft.group=accounts.choices(income,null)[0];
        updateCategories();
    }
    private void showAmount() {
        amountView.setText(amount.isEmpty()?"¥ 0.00":"¥ "+amount);
        amountView.setTextColor(amount.isEmpty()?SUB:INK);
    }
    private void type(String key) {
        if(replaceAmount&&!key.equals("delete")) amount="";
        replaceAmount=false;
        String updated=Entry.key(amount,key);
        if(updated.equals(amount) && !key.equals("delete") && !key.equals(".") && !amount.equals("0"))
            a.toast(amount.contains(".")?"金额最多保留两位小数":"金额最多输入九位整数");
        amount=updated; showAmount();
    }
    private void updateCategories() {
        boolean income=draft.cents>0;
        save.setText(draft.id>0?"保存修改":income?"保存收入":"保存支出");
        for(int i=0;i<2;i++) {
            boolean selected=(i==1)==income;
            modes[i].setSelected(selected);
            modes[i].setBackground(a.round(selected?0xffd8bfff:Color.TRANSPARENT,22));
            a.pad(modes[i],2,4);
        }
        categories.removeAllViews();
        String[] options=accounts.choices(income,originalIncome==income?originalCategory:null);
        int current=Arrays.asList(options).indexOf(draft.group);
        LinearLayout row=null;
        for(int i=0;i<8;i++) {
            if(i%4==0) row=a.row(categories);
            LinearLayout cell=a.add(row,a.box(false),0,W,1); cell.setGravity(Gravity.CENTER); a.pad(cell,0,4);
            boolean more=i==7 && options.length>8;
            if(!more && i>=options.length) continue;
            String label=more?(current>=7?draft.group:"更多"):options[i];
            boolean active=label.equals(draft.group);
            String icon=accounts.icon(income,label);
            ImageView badge=a.badge(cell,categoryIcon(icon),active?SOFT:categoryColor(icon),42);
            if(active) {
                GradientDrawable ring=a.round(SOFT,24); ring.setStroke(a.dp(2),PRIMARY);
                badge.setBackground(ring); badge.setColorFilter(PRIMARY);
            }
            a.gap(cell,3);
            TextView caption=a.text(cell,label,13,active?PRIMARY:INK,active);
            caption.setMaxLines(1);caption.setEllipsize(TextUtils.TruncateAt.END);
            caption.setGravity(Gravity.CENTER);
            cell.setSelected(active);
            a.tap(cell,()->{
                if(more) choose(income?"收入分类":"支出分类",options,current,i2->{draft.group=options[i2];updateCategories();});
                else {draft.group=label;updateCategories();}
            });
        }
    }

    private TextView setting(LinearLayout box,int icon,String label,Runnable action) {
        if(box.getChildCount()>0) a.line(box);
        LinearLayout r=a.row(box); a.pad(r,0,11);
        a.badge(r,icon,0xffeee3ff,37); a.gap(r,9);
        a.add(r,a.label(label,15,INK,true),W,W,0); a.gap(r,6);
        TextView value=a.left(r,"",15,SUB,true); value.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        a.icon(r,R.drawable.ic_next,SUB,20,1);
        if(action!=null) a.tap(r,action);
        return value;
    }
    private void toggleAllDay() {
        draft.allDay=!draft.allDay;
        if(draft.allDay) {
            timedClock=draft.time; timedMask=draft.mask();
            draft.time=LocalTime.of(9,0); draft.select(timedMask==0?0:1<<1);
            if(draft.id==0 && !datePicked) draft.date=initialDay;
        } else {
            draft.time=timedClock; draft.select(timedMask);
            if(draft.id==0 && !datePicked) draft.date=timedDay;
        }
        updateTime();
    }
    private void chooseReminder() {
        Panel sheet=new Panel(false); chooser=sheet;
        LinearLayout box=sheet.body;
        a.pad(a.text(box,draft.allDay?"全天提醒":"提醒时间",20,INK,true),6,9);
        a.pad(a.text(box,draft.allDay?"可多选，前一天和当天使用同一时刻":"可多选，已过的时间会自动跳过",13,SUB,false),6,6);
        int[] mask={draft.mask()};
        int[] ids=draft.allDay?new int[]{0,1,7}:new int[]{0,1,2,3,4,5,6,7};
        List<TextView> rows=new ArrayList<>();
        for(int n=0;n<ids.length;n++) {
            TextView row=a.text(box,draft.allDay?ALL_ALERTS[n]:ALERTS[ids[n]],16,INK,false);
            row.setMinimumHeight(a.dp(49));a.pad(row,14,9);
            rows.add(row);
        }
        Runnable show=()->{
            for(int n=0;n<ids.length;n++) {
                boolean on=n==0?mask[0]==0:(mask[0]&(1<<ids[n]))!=0;
                TextView row=rows.get(n);
                row.setSelected(on);row.setTextColor(on?PRIMARY:INK);
                row.setBackground(a.round(on?SOFT:Color.TRANSPARENT,15));
                row.setCompoundDrawablesRelative(null,null,a.glyph(on?R.drawable.ic_checked:R.drawable.ic_empty,on?PRIMARY:SUB,22),null);
            }
        };
        for(int n=0;n<ids.length;n++) {
            int id=ids[n];
            a.tap(rows.get(n),()->{mask[0]=id==0?0:mask[0]^(1<<id);show.run();});
        }
        show.run();
        a.gap(sheet.surface,9);
        a.add(sheet.surface,a.button("确定",PRIMARY,WHITE,()->{
            sheet.dialog.dismiss();
            if(!draft.allDay || mask[0]==0) {draft.select(mask[0]);updateTime();return;}
            new TimePickerDialog(a,(v,h,m)->{
                draft.select(mask[0]);draft.time=LocalTime.of(h,m);updateTime();
            },draft.time.getHour(),draft.time.getMinute(),true).show();
        }));
        sheet.show();
    }
    private void chooseRepeat() {
        choose("重复规则",Series.LABELS,draft.repeat,i->{
            if(i!=Series.CUSTOM) { setRepeat(i,0);return; }
            boolean[] selected=new boolean[7];
            int mask=draft.weekdays==0?Series.bit(draft.date):draft.weekdays;
            String[] items=new String[7];
            for(int n=0;n<7;n++) { items[n]="星期"+Series.DAYS[n]; selected[n]=(mask&(1<<n))!=0; }
            new AlertDialog.Builder(a).setTitle("每周重复").setMultiChoiceItems(items,selected,
                (d,which,on)->selected[which]=on).setNegativeButton("取消",null).setPositiveButton("确定",(d,which)->{
                    int days=0;
                    for(int n=0;n<7;n++) if(selected[n]) days|=1<<n;
                    if(days==0) { a.toast("请至少选择一个星期");return; }
                    setRepeat(i,days);
                }).show();
        });
    }
    private void setRepeat(int rule,int weekdays) {
        if(rule!=draft.repeat) draft.anchor=0;
        draft.repeat=rule; draft.weekdays=weekdays;
        if(rule==0) Series.detach(draft);
        else if(draft.until==null) draft.until=draft.date.plusMonths(3);
        updateTime();
    }
    private void pickEnd() {
        LocalDate d=draft.until;
        DatePickerDialog picker=new DatePickerDialog(a,(v,y,m,day)->{
            draft.until=LocalDate.of(y,m+1,day); updateTime();
        },d.getYear(),d.getMonthValue()-1,d.getDayOfMonth());
        picker.getDatePicker().setMinDate(draft.date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
        picker.show();
    }
    private void schedule() {
        LinearLayout body=panel.body, top=a.row(body);
        a.tool(top,R.drawable.ic_close,"关闭",INK,this::close);
        a.left(top,draft.id==0?"添加日程":"编辑日程",21,INK,true);
        if(draft.id!=0) a.tool(top,R.drawable.ic_trash,"删除日程",RED,this::delete);
        a.gap(body,14);
        title=field(body,"日程标题",draft.name,80); title.setTextSize(22);
        a.gap(body,14);
        LinearLayout fields=a.card(body);
        TextView category=setting(fields,R.drawable.ic_tag,"分类",null);
        category.setText(draft.group);
        a.tap((View)category.getParent(),()->choose("日程分类",TYPES,Arrays.asList(TYPES).indexOf(draft.group),
            i->{draft.group=TYPES[i];category.setText(draft.group);}));
        date=setting(fields,R.drawable.ic_calendar,"日期",this::pickDate);
        allDay=setting(fields,R.drawable.ic_sun,"全天",this::toggleAllDay);
        time=setting(fields,R.drawable.ic_clock,"时间",this::pickTime);
        if(!single) {
            repeat=setting(fields,R.drawable.ic_repeat,"重复",this::chooseRepeat);
            endBox=a.add(fields,a.box(false));
            until=setting(endBox,R.drawable.ic_calendar,"截止日期",this::pickEnd);
        }
        if(single || future) {
            TextView scope=a.text(body,single?"仅修改本次，其他日期不受影响":"修改本次及以后，之前的记录不变",13,SUB,false);
            a.pad(scope,9,7);
        }
        a.gap(body,14);
        LinearLayout alarm=a.card(body);
        reminder=setting(alarm,R.drawable.ic_alert,"提醒",this::chooseReminder);
        reminder.setTextColor(PRIMARY);
        preview=a.text(alarm,"",14,PRIMARY,true); a.pad(preview,12,12);
        preview.setBackground(a.round(0xffefe5ff,14));
        a.gap(body,14); note=field(body,"备注（选填）",draft.note,200);
        note.setSingleLine(false); note.setMinLines(2); note.setMaxLines(4);
        note.setGravity(Gravity.TOP); a.withIcon(note,R.drawable.ic_pencil,SUB,18);
        updateTime();
        footer(draft.id==0?"保存日程":"保存修改");
    }
    private void submit() {
        draft.note=note.getText().toString().trim();
        if(task) {
            draft.name=title.getText().toString().trim();
            if(draft.name.isEmpty()) {title.setError("请填写日程标题");title.requestFocus();return;}
            Entry previous=draft.id==0?null:Store.get(a).find(draft.id);
            try {
                LocalDate first=Series.dates(draft).get(0);
                if(!first.equals(draft.date)) {
                    draft.date=first; updateTime();
                    a.toast("已对齐到第一个符合规则的日期，请确认后再次保存"); return;
                }
            } catch(IllegalArgumentException ex) { a.toast(ex.getMessage());return; }
            boolean changed=previous==null || previous.mask()!=draft.mask() || !previous.start().equals(draft.start());
            draft.sent=changed?0:previous.sent;
            if(changed && draft.pending() && draft.nextAfter(System.currentTimeMillis())==Long.MAX_VALUE && draft.repeat==0) {
                updateTime(); a.toast("提醒时间已过，请调整时间或选择不提醒"); return;
            }
        } else {
            try {
                String value=amount.endsWith(".")?amount+"0":amount;
                draft.cents=Entry.parse(value,draft.cents>0);
            } catch(IllegalArgumentException invalid) { a.toast("请输入大于 0 的金额");return; }
        }
        if(future) {
            a.confirm("更新本次及以后？",draft.repeat==0?"将只保留本次，移除之后的重复日程。":"按照当前设置更新本次及后续日程。调整重复规则或日期会重新生成后续安排。","确认更新",this::commit);
        } else commit();
    }
    private void commit() {
        close(); a.save(draft,future);
    }
    Bundle state() {
        if(!panel.dialog.isShowing()) return null;
        Bundle b=new Bundle();
        b.putBoolean("task",task); b.putLong("id",draft.id);
        b.putString("date",draft.date.toString()); b.putString("time",draft.time.toString());
        b.putString("group",draft.group); b.putInt("mask",draft.mask());
        b.putString("note",note.getText().toString()); b.putLong("cents",draft.cents);
        b.putString("name",task?title.getText().toString():""); b.putString("amount",amount);
        b.putBoolean("replace",replaceAmount);
        b.putString("timedDay",timedDay.toString());
        b.putString("initialDay",initialDay.toString()); b.putBoolean("datePicked",datePicked);
        b.putBoolean("future",future); b.putBoolean("allDay",draft.allDay);
        b.putInt("repeat",draft.repeat); b.putInt("weekdays",draft.weekdays); b.putInt("anchor",draft.anchor);
        b.putString("until",draft.until==null?null:draft.until.toString());
        b.putString("timedClock",timedClock.toString()); b.putInt("timedMask",timedMask);
        return b;
    }
    static Editor restore(MainActivity a,Bundle b) {
        long id=b.getLong("id");
        LocalDate day=LocalDate.parse(b.getString("date"));
        Entry e=id==0?new Entry(day,b.getBoolean("task")):Store.get(a).find(id);
        if(e==null) return null;
        Editor editor=new Editor(a,e,b.getBoolean("future"));
        Entry d=editor.draft;
        d.date=day; d.time=LocalTime.parse(b.getString("time")); d.group=b.getString("group");
        d.note=b.getString("note"); d.cents=b.getLong("cents");
        d.name=b.getString("name"); editor.amount=b.getString("amount");
        editor.replaceAmount=b.getBoolean("replace");
        editor.timedDay=LocalDate.parse(b.getString("timedDay"));
        editor.initialDay=LocalDate.parse(b.getString("initialDay")); editor.datePicked=b.getBoolean("datePicked");
        d.allDay=b.getBoolean("allDay"); d.select(b.getInt("mask")); d.repeat=b.getInt("repeat"); d.weekdays=b.getInt("weekdays");
        d.anchor=b.getInt("anchor"); d.until=b.getString("until")==null?null:LocalDate.parse(b.getString("until"));
        editor.timedClock=LocalTime.parse(b.getString("timedClock")); editor.timedMask=b.getInt("timedMask");
        return editor;
    }
    void release() { close(); }
}
