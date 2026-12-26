package cn.daynote.daily;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import java.time.format.DateTimeFormatter;
import java.time.LocalDate;
import java.util.*;

public final class Reminder extends BroadcastReceiver {
    static final String CHANNEL="schedule";
    private static final String FIRE="cn.daynote.daily.FIRE";
    private static final int FLAGS=PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;

    static void channel(Context c) {
        NotificationChannel ch=new NotificationChannel(CHANNEL,"日程提醒",NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("按日程设置的时间发送通知");
        ch.enableVibration(true);
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }
    static boolean enabled(Context c) {
        NotificationManager n=c.getSystemService(NotificationManager.class);
        NotificationChannel ch=n.getNotificationChannel(CHANNEL);
        return n.areNotificationsEnabled() && ch!=null && ch.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static boolean exact(Context c) {
        return Build.VERSION.SDK_INT<31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }
    static Uri key(Entry e) { return Uri.parse("daynote://schedule/"+e.id); }
    private static PendingIntent alarm(Context c,Entry e,long due) {
        Intent intent=new Intent(c,Reminder.class).setAction(FIRE).setData(
            e.series.isEmpty()?key(e):Uri.parse("daynote://series/"+e.series)).putExtra("id",e.id).putExtra("due",due);
        return PendingIntent.getBroadcast(c,0,intent,FLAGS);
    }
    static void cancel(Context c, Entry e) {
        c.getSystemService(AlarmManager.class).cancel(alarm(c,e,0));
        c.getSystemService(NotificationManager.class).cancel("event"+e.id,1);
    }
    static void plan(Context c,Entry e) {
        if(e.series.isEmpty()) schedule(c,e,e.nextAfter(System.currentTimeMillis()));
        else next(c,e.series);
    }
    static void next(Context c,String series) {
        if(series.isEmpty()) return;
        scheduleNext(c,Store.get(c).list("series=? AND day>=? AND done=0 AND lead_min>=0",
            series,LocalDate.now().toString()));
    }
    // A later occurrence's day-before notification may fall before today's final alert.
    private static void scheduleNext(Context c,List<Entry> entries) {
        long now=System.currentTimeMillis(), first=Long.MAX_VALUE;
        Entry selected=null;
        for(Entry e:entries) {
            long at=e.nextAfter(now);
            if(at<first) { first=at;selected=e; }
        }
        if(selected!=null) schedule(c,selected,first);
    }
    private static void schedule(Context c,Entry e,long at) {
        if(at==Long.MAX_VALUE || !enabled(c)) return;
        AlarmManager a=c.getSystemService(AlarmManager.class);
        PendingIntent p=alarm(c,e,at);
        if(exact(c)) {
            try {
                a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,p);
                return;
            } catch (SecurityException revoked) { Log.w(CHANNEL,"Exact alarm unavailable"); }
        }
        a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,p);
    }
    static void refresh(Context c) {
        channel(c);
        if(!enabled(c)) return;
        Map<String,List<Entry>> groups=new HashMap<>();
        for(Entry e:Store.get(c).list("cents=0 AND day>=? AND done=0 AND lead_min>=0",LocalDate.now().toString())) {
            if(e.series.isEmpty()) plan(c,e);
            else groups.computeIfAbsent(e.series,k->new ArrayList<>()).add(e);
        }
        for(List<Entry> rows:groups.values()) scheduleNext(c,rows);
    }
    @Override public void onReceive(Context c,Intent i) {
        if(!FIRE.equals(i.getAction())) { refresh(c);return; }
        Store store=Store.get(c);
        Entry e=store.find(i.getLongExtra("id",-1));
        if(e==null || !enabled(c)) return;
        long due=i.getLongExtra("due",e.trigger());
        if(due<=System.currentTimeMillis()) {
            // A daily task can have today's on-time and tomorrow's advance alert at the same instant.
            List<Entry> targets=e.series.isEmpty()?Collections.singletonList(e):
                store.list("series=? AND day BETWEEN ? AND ?",e.series,e.date.minusDays(1).toString(),e.date.plusDays(1).toString());
            for(Entry row:targets)
                if(row.nextAfter(due-1)==due) notifyOnce(c,store,row);
        }
        plan(c,e);
    }
    private static void notifyOnce(Context c,Store store,Entry e) {
        Intent open=new Intent(c,MainActivity.class).setData(key(e)).putExtra("id",e.id)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        String detail=e.date.format(DateTimeFormatter.ofPattern("M月d日"))+" "+e.clockLabel()+"  ·  "+e.group;
        if(e.extraLeads!=0) {
            int selected=e.mask();
            long now=System.currentTimeMillis();
            for(int i=1;i<Entry.LEADS.length;i++) if((selected&(1<<i))!=0 && e.triggerAt(i)<=now) {
                detail+="  ·  "+(e.allDay?(i==1?"当天提醒":"前一天提醒"):Entry.ALERTS[i]);break;
            }
        }
        Notification n=new Notification.Builder(c,CHANNEL)
            .setSmallIcon(R.drawable.bell).setColor(Ui.PRIMARY)
            .setContentTitle(e.name).setCategory(Notification.CATEGORY_REMINDER)
            .setContentText(detail)
            .setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(PendingIntent.getActivity(c,0,open,FLAGS)).build();
        try {
            c.getSystemService(NotificationManager.class).notify("event"+e.id,1,n);
            e.sent=System.currentTimeMillis();
            store.save(e);
        } catch(SecurityException revoked) { Log.w(CHANNEL,"Notifications unavailable"); }
    }
}
