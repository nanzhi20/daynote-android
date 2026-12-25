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
        store.replace(java.util.Collections.emptyList());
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
        Entry e=Store.decode(store.exportData()).get(0);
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
}
