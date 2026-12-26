package cn.daynote.daily;

import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowToast;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=36, qualifiers="zh-rCN-w360dp-h760dp")
public class DaynoteTest {
    private ActivityController<MainActivity> controller;
    private MainActivity activity;
    private Store store;
    private View home;

    @Before public void open() {
        // Robolectric can reuse the process (and SQLiteOpenHelper) between tests.
        store=Store.get(org.robolectric.RuntimeEnvironment.getApplication());
        store.replace(new Store.Backup(java.util.Collections.emptyList(),Accounts.defaults()));
        controller=Robolectric.buildActivity(MainActivity.class).setup();
        activity=controller.get();
        home=activity.getWindow().getDecorView();
    }
    @After public void close() { controller.pause().stop().destroy(); }

    private static View find(View v,String text) {
        if(text.equals(v.getContentDescription())) return v;
        if(v instanceof TextView) {
            TextView t=(TextView)v;
            if(text.contentEquals(t.getText()) || (t.getHint()!=null && text.contentEquals(t.getHint()))) return v;
        }
        if(v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++) {
                View result=find(g.getChildAt(i),text);
                if(result!=null) return result;
            }
        }
        return null;
    }
    private static void tap(View root,String label) {
        View v=find(root,label);
        assertNotNull("Missing "+label,v);
        while(!v.isClickable() && v.getParent() instanceof View) v=(View)v.getParent();
        assertTrue("Unresponsive "+label,v.performClick());
    }
    private static View dialog() {
        Dialog d=ShadowDialog.getLatestDialog();
        assertTrue(d.isShowing());
        return d.getWindow().getDecorView();
    }
    @Test public void billSheetAndLedger() {
        tap(home,"记一笔");
        View sheet=dialog();
        tap(sheet,"交通"); tap(sheet,"2"); tap(sheet,"."); tap(sheet,"5");
        ((EditText)find(sheet,"备注")).setText("地铁");
        tap(sheet,"保存支出");
        List<Entry> rows=store.list(null);
        assertEquals(1,rows.size());
        assertEquals(-250,rows.get(0).cents);
        assertEquals("交通",rows.get(0).group);
        assertEquals(250,store.monthExpense(YearMonth.now()));
        tap(home,"地铁"); tap(dialog(),"收入"); tap(dialog(),"关闭");
        assertEquals(-250,store.find(rows.get(0).id).cents);
        tap(home,"地铁"); tap(dialog(),"8"); tap(dialog(),"保存修改");
        assertEquals(800,store.monthExpense(YearMonth.now()));
        tap(home,"导航到账本"); tap(home,"筛选收入"); assertNull(find(home,"地铁"));
        tap(home,"筛选全部"); assertNotNull(find(home,"地铁"));
    }
    @Test public void taskEditorAndTimeline() {
        tap(home,"添加日程");
        View edit=dialog();
        ((EditText)find(edit,"日程标题")).setText("实验室组会");
        tap(edit,"提醒"); tap(dialog(),"提前 5 分钟"); tap(dialog(),"确定");
        assertNotNull(find(edit,"提前 5 分钟"));
        tap(edit,"保存日程");
        Entry e=store.list(null).get(0);
        assertEquals(5,e.lead);
        assertTrue(e.pending());
        tap(home,"标为完成 实验室组会");
        assertFalse(store.find(e.id).pending());
        tap(home,"恢复日程 实验室组会");
        assertTrue(store.find(e.id).pending());
        tap(home,"日程");
        if(!e.date.equals(LocalDate.now()) && find(home,"实验室组会")==null) {
            if(!YearMonth.from(e.date).equals(YearMonth.now())) tap(home,"下个月");
            tap(home,e.date+" 有日程");
        }
        assertNotNull(find(home,"实验室组会"));
        tap(home,"设置"); assertNotNull(find(home,"精确提醒"));
    }
    @Test public void amountDraftSurvivesRecreation() {
        tap(home,"记一笔");
        View sheet=dialog();
        tap(sheet,"收入"); tap(sheet,"奖助学金"); tap(sheet,"5");
        controller.recreate();
        sheet=dialog();
        tap(sheet,"0"); tap(sheet,"保存收入");
        Entry e=store.list(null).get(0);
        assertEquals(5000,e.cents);
        assertEquals("奖助学金",e.group);
    }
    @Test public void validateZeroAndMoreCategories() {
        tap(home,"记一笔");
        View sheet=dialog();
        tap(sheet,"保存支出");
        assertEquals(0,store.list(null).size());
        tap(sheet,"更多"); tap(dialog(),"医疗"); tap(dialog(),"确定");
        tap(sheet,"1"); tap(sheet,"保存支出");
        assertEquals("医疗",store.list(null).get(0).group);
    }
    @Test public void existingBackupAndCalendar() throws Exception {
        String json="{\"format\":\"daynote-1\",\"entries\":[{\"date\":\"2026-12-25\",\"time\":\"19:30\","
            +"\"cents\":0,\"name\":\"课程报告\",\"group\":\"课程\",\"note\":\"\",\"lead\":15,\"done\":false,\"sent\":0}]}";
        store.replace(Store.decode(json));
        Entry e=Store.decode(store.exportData()).rows.get(0);
        assertEquals("课程报告",e.name);
        assertEquals(LocalTime.of(19,15),e.reminderTime().toLocalTime());
        assertEquals("课程报告",store.nextDayTask(LocalDate.of(2026,12,24)).name);
        assertNull(store.nextDayTask(LocalDate.of(2026,12,25)));
        tap(home,"日程"); tap(home,"下个月"); tap(home,"回到今天");
        tap(home,"设置"); assertNotNull(find(home,"导出备份"));
    }
    @Test public void reminderRescheduleCancelAndRestore() {
        org.robolectric.shadows.ShadowAlarmManager alarms=org.robolectric.Shadows.shadowOf(
            activity.getSystemService(android.app.AlarmManager.class));
        org.robolectric.shadows.ShadowNotificationManager notifications=org.robolectric.Shadows.shadowOf(
            activity.getSystemService(android.app.NotificationManager.class));
        notifications.setNotificationsEnabled(true);
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true);
        Entry e=new Entry(LocalDate.now().plusDays(2),true);
        e.name="报告"; e.time=LocalTime.of(0,5); e.lead=15;
        activity.save(e);
        assertEquals(e.trigger(),alarms.peekNextScheduledAlarm().getTriggerAtMs());
        assertTrue(alarms.peekNextScheduledAlarm().isAllowWhileIdle());
        e.time=LocalTime.of(13,15); activity.save(e);
        assertEquals(1,alarms.getScheduledAlarms().size());
        assertEquals(e.trigger(),alarms.peekNextScheduledAlarm().getTriggerAtMs());
        Reminder.cancel(activity,e);
        assertNull(alarms.peekNextScheduledAlarm());
        notifications.setNotificationsEnabled(false);
        Reminder.refresh(activity);
        assertNull(alarms.peekNextScheduledAlarm());
        notifications.setNotificationsEnabled(true);
        Reminder.refresh(activity);
        assertEquals(e.trigger(),alarms.peekNextScheduledAlarm().getTriggerAtMs());
        activity.remove(e);
        assertNull(alarms.peekNextScheduledAlarm());
        assertNull(store.find(e.id));
    }

    private void readOnly(String... labels) {
        int before=ShadowToast.shownToastCount();
        for(String label:labels) {
            View title=find(home,label);
            assertNotNull(label,title);
            ViewGroup column=(ViewGroup)title.getParent();
            assertFalse(label,column.isClickable());
            for(int i=0;i<5;i++) assertFalse(label,column.performClick());
            for(int i=0;i<column.getChildCount();i++) assertFalse(label,column.getChildAt(i).isClickable());
        }
        assertEquals(before,ShadowToast.shownToastCount());
    }
    @Test public void summariesStaySilent() {
        readOnly("今日支出","今日收入","本月支出");
        tap(home,"导航到账本"); readOnly("支出","收入","结余");
        tap(home,"筛选支出"); assertTrue(find(home,"筛选支出").isSelected());
    }

    private Entry addBill(LocalDate date,String group,String note,long cents) {
        Entry e=new Entry(date,false); e.cents=cents;e.group=group;e.note=note;store.save(e);return e;
    }
    @Test public void searchAcrossMonthsAndStats() {
        LocalDate now=LocalDate.now();
        addBill(now,"餐饮","午饭",-2510);
        addBill(now,"交通","地铁",-300);
        addBill(now,"工资","收入",100000);
        addBill(now.minusMonths(1),"餐饮","上月午饭",-1800);
        tap(home,"导航到账本");tap(home,"统计");
        assertNotNull(find(home,"28.10"));assertNotNull(find(home,"分类排行"));
        tap(home,"返回账本");tap(home,"搜索账单");
        ((EditText)find(dialog(),"备注关键词")).setText("午饭");
        ((EditText)find(dialog(),"最高金额")).setText("18.00");
        tap(dialog(),"查看结果");
        assertNotNull(find(home,"上月午饭"));assertNull(find(home,"午饭"));
        tap(home,"筛选收入");assertNotNull(find(home,"没有符合条件的账单"));
        tap(home,"返回账本");assertNotNull(find(home,"地铁"));
        BillQuery q=new BillQuery();q.category="餐饮";q.low=2510;q.start=q.end=now;
        assertEquals(1,q.results(store,0).size());
        q.keyword="%";assertTrue(q.results(store,0).isEmpty());
        YearMonth month=YearMonth.from(now);
        Insights data=new Insights(month,now,store.month(month,false),store.month(month.minusMonths(1),false));
        assertEquals(2810,data.total);assertEquals(1800,data.previous);assertEquals("餐饮",data.ranking.get(0));
    }
    @Test public void allDaySeriesAndAgenda() throws Exception {
        tap(home,"添加日程");
        ((EditText)find(dialog(),"日程标题")).setText("阅读");
        tap(dialog(),"全天"); tap(dialog(),"重复");
        tap(dialog(),"每周");tap(dialog(),"确定");
        controller.recreate();home=controller.get().getWindow().getDecorView();
        tap(dialog(),"保存日程");
        List<Entry> rows=store.list(null);
        assertTrue(rows.size()>=12);assertTrue(rows.get(0).allDay);
        assertEquals(LocalDate.now(),rows.get(0).date);
        assertEquals(LocalDate.now().plusWeeks(1),rows.get(1).date);
        tap(home,"导航到日程");tap(home,"列表");assertNotNull(find(home,"全天"));
        tap(home,"标为完成 阅读");assertTrue(store.find(rows.get(0).id).done);
        assertFalse(store.find(rows.get(1).id).done);
        Store.Backup backup=Store.decode(store.exportData());
        assertTrue(backup.rows.get(1).allDay);assertEquals(rows.get(1).series,backup.rows.get(1).series);
        store.replace(backup);assertEquals(rows.size(),store.list(null).size());
    }
    @Test public void repeatRulesAndSeriesEdits() {
        Entry e=new Entry(LocalDate.of(2028,1,31),true);e.name="月报";
        e.repeat=Series.MONTHLY; e.until=LocalDate.of(2028,4,30);
        assertEquals(java.util.Arrays.asList(e.date,LocalDate.of(2028,2,29),LocalDate.of(2028,3,31),e.until),Series.dates(e));
        activity.save(e);
        List<Entry> rows=store.list(null);
        Entry changed=rows.get(1);Series.detach(changed);changed.name="调整";
        activity.save(changed);
        Entry later=rows.get(2);later.name="新的月报";activity.save(later,true);
        rows=store.list(null);
        assertEquals(4,rows.size());assertEquals("月报",rows.get(0).name);
        assertEquals("调整",rows.get(1).name);assertEquals("新的月报",rows.get(3).name);
        activity.remove(rows.get(2),true);assertEquals(2,store.list(null).size());
        e.date=LocalDate.of(2028,1,1);e.until=e.date.plusDays(6);
        e.repeat=Series.WEEKDAYS;assertEquals(5,Series.dates(e).size());
        e.repeat=Series.CUSTOM;e.weekdays=5;assertEquals(2,Series.dates(e).size());
        e.repeat=Series.DAILY;e.until=e.date.plusDays(366);
        assertThrows(IllegalArgumentException.class,()->Series.dates(e));
    }
    @Test public void oneAlarmPerSeries() {
        org.robolectric.shadows.ShadowAlarmManager alarms=org.robolectric.Shadows.shadowOf(
            activity.getSystemService(android.app.AlarmManager.class));
        org.robolectric.Shadows.shadowOf(activity.getSystemService(android.app.NotificationManager.class))
            .setNotificationsEnabled(true);
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true);
        Entry e=new Entry(LocalDate.now().plusDays(1),true);e.name="练习";e.lead=0;
        e.repeat=Series.DAILY;e.until=e.date.plusDays(20);activity.save(e);
        Reminder.refresh(activity);
        List<Entry> rows=store.list(null);
        assertEquals(1,alarms.getScheduledAlarms().size());
        assertEquals(rows.get(0).trigger(),alarms.peekNextScheduledAlarm().getTriggerAtMs());
        activity.remove(rows.get(0));assertEquals(1,alarms.getScheduledAlarms().size());
        assertEquals(rows.get(1).trigger(),alarms.peekNextScheduledAlarm().getTriggerAtMs());
        activity.remove(rows.get(1),true);assertNull(alarms.peekNextScheduledAlarm());
    }
    @Test public void upgradePreservesOldRows() {
        try(android.database.sqlite.SQLiteDatabase db=android.database.sqlite.SQLiteDatabase.create(null)) {
            db.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY, day TEXT, clock TEXT, cents INTEGER, title TEXT, category TEXT, note TEXT, lead_min INTEGER, done INTEGER, sent INTEGER)");
            db.execSQL("INSERT INTO entries VALUES(25,'2026-12-25','13:00',-750,'','餐饮','早餐',-1,0,0)");
            db.execSQL("INSERT INTO entries VALUES(26,'2026-12-26','14:00',0,'组会','科研','',15,1,123)");
            store.onUpgrade(db,1,2);
            store.onUpgrade(db,2,3);
            assertEquals(9,Accounts.read(db).choices(false,null).length);
            try(android.database.Cursor alerts=db.rawQuery("SELECT extra_leads FROM entries WHERE id=26",null)) {
                assertTrue(alerts.moveToFirst());assertEquals(0,alerts.getInt(0));
            }
            try(android.database.Cursor c=db.rawQuery("SELECT id,cents,lead_min,done,sent,series,all_day FROM entries ORDER BY id",null)) {
                assertTrue(c.moveToFirst());assertEquals(25,c.getInt(0));assertEquals(-750,c.getInt(1));
                assertEquals("",c.getString(5));assertEquals(0,c.getInt(6));
                assertTrue(c.moveToNext());assertEquals(15,c.getInt(2));assertEquals(1,c.getInt(3));assertEquals(123,c.getLong(4));
            }
        }
    }

    @Test public void notificationRollsForwardOnce() {
        org.robolectric.shadows.ShadowAlarmManager alarms=org.robolectric.Shadows.shadowOf(
            activity.getSystemService(android.app.AlarmManager.class));
        org.robolectric.Shadows.shadowOf(activity.getSystemService(android.app.NotificationManager.class))
            .setNotificationsEnabled(true);
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true);
        Entry e=new Entry(LocalDate.now().minusDays(1),true);
        e.name="截止提醒"; e.allDay=true;e.time=LocalTime.of(9,30);e.lead=1440;
        e.repeat=Series.WEEKLY;e.until=e.date.plusWeeks(3);
        store.changeSeries(null,e);
        List<Entry> entries=store.list(null);
        android.content.Intent alarm=new android.content.Intent("cn.daynote.daily.FIRE").putExtra("id",e.id);
        Reminder receiver=new Reminder();
        receiver.onReceive(activity,alarm);
        assertTrue(store.find(e.id).sent>0);
        assertEquals(entries.get(1).trigger(),alarms.peekNextScheduledAlarm().getTriggerAtMs());
        receiver.onReceive(activity,alarm);
        assertEquals(1,alarms.getScheduledAlarms().size());
        assertEquals(entries.get(1).date.minusDays(1).atTime(9,30),entries.get(1).reminderTime());
    }
    @Test public void extendSeriesKeepsExceptions() {
        Entry e=new Entry(LocalDate.now().plusDays(1),true);
        e.name="复习";e.repeat=Series.DAILY;e.until=e.date.plusDays(3);activity.save(e);
        List<Entry> rows=store.list(null);
        activity.remove(rows.get(1));
        Entry special=rows.get(2); Series.detach(special);special.name="休息";activity.save(special);
        Entry first=store.find(e.id);first.until=first.until.plusDays(2);activity.save(first,true);
        rows=store.list(null);
        assertEquals(5,rows.size());assertEquals("休息",rows.get(1).name);
        assertEquals(first.until,rows.get(4).date);
    }

    @Test public void budgetOnlyCountsSelectedMonthExpenses() {
        LocalDate today=LocalDate.now();
        addBill(today,"餐饮","饭",-1250);
        addBill(today,"工资","工资",85000);
        addBill(today.minusMonths(1),"交通","地铁",-400);
        tap(home,"导航到账本");tap(home,"设置预算");
        ((EditText)find(dialog(),"支出预算（元）")).setText("100");
        tap(dialog(),"保存预算");
        assertNotNull(find(home,"预算剩余  ¥ 87.50"));
        tap(home,"筛选收入");assertNotNull(find(home,"预算剩余  ¥ 87.50"));
        tap(home,"上个月");assertNotNull(find(home,"设置预算"));
        tap(home,"下个月");tap(home,"调整");
        ((EditText)find(dialog(),"支出预算（元）")).setText("10.00");tap(dialog(),"保存预算");
        assertNotNull(find(home,"已超支  ¥ 2.50"));
        Accounts.setBudget(store,YearMonth.now(),0);
        assertTrue(store.accounts().budgets.isEmpty());
    }
    @Test public void customCategoryFlow() {
        tap(home,"导航到设置");tap(home,"收支分类");
        View settings=dialog();
        tap(settings,"＋ 新增分类");
        ((EditText)find(dialog(),"分类名称")).setText("饮品");
        tap(dialog(),"图标咖啡");tap(dialog(),"保存分类");
        assertNotNull(find(settings,"饮品"));
        tap(settings,"饮品");
        assertNotNull(find(dialog(),"编辑分类"));tap(dialog(),"停用");
        assertNotNull(find(settings,"已停用"));tap(settings,"饮品");tap(dialog(),"重新启用");
        assertNull(find(settings,"已停用"));
        tap(settings,"上移饮品");
        assertEquals("饮品",store.accounts().choices(false,null)[8]);
        tap(settings,"关闭");tap(home,"导航到今天");
        tap(home,"记一笔");View bill=dialog();tap(bill,"更多");
        tap(dialog(),"饮品");tap(dialog(),"确定");tap(bill,"8");tap(bill,"保存支出");
        assertEquals("饮品",store.list(null).get(0).group);
        assertEquals("咖啡",store.accounts().icon(false,"饮品"));
    }
    @Test public void categoryHistoryAndSafety() {
        Entry expense=addBill(LocalDate.now(),"其他","水",-100);
        Entry income=addBill(LocalDate.now(),"其他","零钱",100);
        Accounts book=store.accounts();
        Accounts.Category c=book.byType(false).get(8);
        assertThrows(IllegalArgumentException.class,()->book.change(store,c,new Accounts.Category(false,"餐饮","交通",true)));
        book.change(store,c,new Accounts.Category(false,"零食","餐饮",false));
        assertEquals("零食",store.find(expense.id).group);
        assertEquals("其他",store.find(income.id).group);
        assertFalse(java.util.Arrays.asList(store.accounts().choices(false,null)).contains("零食"));
        BillQuery q=new BillQuery();q.category="零食";assertEquals(1,q.results(store,1).size());
        for(Accounts.Category item:book.byType(true).subList(1,6))
            book.change(store,item,new Accounts.Category(true,item.name,item.icon,false));
        Accounts.Category last=book.byType(true).get(0);
        assertThrows(IllegalArgumentException.class,()->book.change(store,last,new Accounts.Category(true,last.name,last.icon,false)));
    }
    @Test public void multipleAlertsAndDraft() {
        tap(home,"添加日程");View edit=dialog();
        ((EditText)find(edit,"日程标题")).setText("通知测试");
        tap(edit,"提醒");View picker=dialog();
        tap(picker,"提前 1 小时");tap(picker,"提前 10 分钟");tap(picker,"准时提醒");tap(picker,"确定");
        assertNotNull(find(edit,"3 次提醒"));
        controller.recreate();tap(dialog(),"保存日程");
        Entry e=store.list(null).get(0);
        assertEquals(3,Integer.bitCount(e.mask()));
        assertEquals(e.triggerAt(3),e.nextAfter(System.currentTimeMillis()));
        assertEquals(e.triggerAt(1),e.nextAfter(e.triggerAt(3)));
        e.done=true;assertEquals(Long.MAX_VALUE,e.nextAfter(0));
    }
    @Test public void coincidentSeriesAlertsAndNextOccurrence() {
        org.robolectric.shadows.ShadowAlarmManager alarms=org.robolectric.Shadows.shadowOf(
            activity.getSystemService(android.app.AlarmManager.class));
        org.robolectric.Shadows.shadowOf(activity.getSystemService(android.app.NotificationManager.class))
            .setNotificationsEnabled(true);
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true);
        Entry model=new Entry(LocalDate.now().minusDays(1),true);
        model.name="交作业";model.time=LocalTime.of(23,59);model.allDay=true;model.select(Entry.ALL_DAY_MASK);
        model.repeat=Series.DAILY;model.until=model.date.plusDays(4);
        store.changeSeries(null,model);
        List<Entry> rows=store.list(null);
        long due=rows.get(0).triggerAt(1);
        assertEquals(due,rows.get(1).triggerAt(7));
        android.content.Intent intent=new android.content.Intent("cn.daynote.daily.FIRE").putExtra("id",model.id).putExtra("due",due);
        Reminder receiver=new Reminder();receiver.onReceive(activity,intent);
        long stamp=store.find(rows.get(0).id).sent;
        assertTrue(stamp>0);assertTrue(store.find(rows.get(1).id).sent>0);
        receiver.onReceive(activity,intent);
        assertEquals(stamp,store.find(rows.get(0).id).sent);
        assertEquals(1,alarms.getScheduledAlarms().size());
        long next=rows.get(1).triggerAt(1);
        if(next<=System.currentTimeMillis()) next=rows.get(2).triggerAt(1);
        assertEquals(next,alarms.peekNextScheduledAlarm().getTriggerAtMs());
    }
    @Test public void backupAndV2Compatibility() throws Exception {
        Accounts.setBudget(store,YearMonth.now(),85000);
        Accounts book=store.accounts();book.change(store,null,new Accounts.Category(false,"饮品","咖啡",true));
        Entry e=new Entry(LocalDate.now().plusDays(2),true);e.name="报告";e.select((1<<1)|(1<<5));store.save(e);
        String json=store.exportData();
        store.replace(Store.decode(json));
        assertEquals(85000L,store.accounts().budgets.get(YearMonth.now()).longValue());
        assertEquals("咖啡",store.accounts().icon(false,"饮品"));
        assertEquals(e.mask(),store.list(null).get(0).mask());
        org.json.JSONObject legacy=new org.json.JSONObject(json);
        legacy.put("format","daynote-2");legacy.remove("budgets");legacy.remove("categories");
        legacy.getJSONArray("entries").getJSONObject(0).remove("mask");
        store.replace(Store.decode(legacy.toString()));
        assertEquals(30,store.list(null).get(0).lead);
        assertEquals(0,store.list(null).get(0).extraLeads);
        assertTrue(store.accounts().budgets.isEmpty());
        org.json.JSONObject bad=new org.json.JSONObject(json);
        bad.getJSONArray("entries").getJSONObject(0).put("mask",-1);
        assertThrows(IllegalArgumentException.class,()->Store.decode(bad.toString()));
    }

    @Test public void firedAlertLeavesLaterTimeScheduled() {
        org.robolectric.shadows.ShadowAlarmManager alarms=org.robolectric.Shadows.shadowOf(
            activity.getSystemService(android.app.AlarmManager.class));
        org.robolectric.Shadows.shadowOf(activity.getSystemService(android.app.NotificationManager.class))
            .setNotificationsEnabled(true);
        Entry e=new Entry(LocalDate.now().plusDays(1),true);
        java.time.LocalDateTime future=java.time.LocalDateTime.now().plusMinutes(8);
        e.date=future.toLocalDate();e.time=future.toLocalTime().withNano(0).withSecond(0);
        e.name="答辩";e.select((1<<1)|(1<<4));store.save(e);
        android.content.Intent fire=new android.content.Intent("cn.daynote.daily.FIRE")
            .putExtra("id",e.id).putExtra("due",e.triggerAt(4));
        new Reminder().onReceive(activity,fire);
        assertTrue(store.find(e.id).pending());
        assertTrue(store.find(e.id).sent>0);
        assertEquals(e.triggerAt(1),alarms.peekNextScheduledAlarm().getTriggerAtMs());
        Reminder.refresh(activity);assertEquals(1,alarms.getScheduledAlarms().size());
        Entry updated=store.find(e.id);updated.done=true;activity.save(updated);
        assertNull(alarms.peekNextScheduledAlarm());
    }
}
