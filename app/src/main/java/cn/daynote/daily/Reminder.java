package cn.daynote.daily;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import java.time.format.DateTimeFormatter;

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
    private static PendingIntent alarm(Context c,Entry e) {
        Intent intent=new Intent(c,Reminder.class).setAction(FIRE).setData(
            e.series.isEmpty()?key(e):Uri.parse("daynote://series/"+e.series)).putExtra("id",e.id);
        return PendingIntent.getBroadcast(c,0,intent,FLAGS);
    }
    static void cancel(Context c, Entry e) {
        c.getSystemService(AlarmManager.class).cancel(alarm(c,e));
        c.getSystemService(NotificationManager.class).cancel("event"+e.id,1);
    }
    static void plan(Context c,Entry e) {
        if(e.series.isEmpty()) schedule(c,e);
        else next(c,e.series);
    }
    static void next(Context c,String series) {
        if(series.isEmpty()) return;
        for(Entry e:Store.get(c).list("series=? AND day>=? AND done=0 AND lead_min>=0 AND sent=0",
            series,java.time.LocalDate.now().toString())) {
            if(e.trigger()>System.currentTimeMillis()) { schedule(c,e); return; }
        }
    }
    static void schedule(Context c,Entry e) {
        if (!e.pending() || e.trigger()<=System.currentTimeMillis() || !enabled(c)) return;
        AlarmManager a=c.getSystemService(AlarmManager.class);
        PendingIntent p=alarm(c,e);
        if (exact(c)) {
            try {
                a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,e.trigger(),p);
                return;
            } catch (SecurityException revoked) { Log.w(CHANNEL,"Exact alarm unavailable"); }
        }
        a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,e.trigger(),p);
    }
    static void refresh(Context c) {
        channel(c);
        java.util.Set<String> scheduled=new java.util.HashSet<>();
        for (Entry e:Store.get(c).list("cents=0 AND day>=? AND done=0 AND lead_min>=0 AND sent=0",
                java.time.LocalDate.now().toString())) {
            if(e.trigger()<=System.currentTimeMillis()) continue;
            if(e.series.isEmpty() || scheduled.add(e.series)) schedule(c,e);
        }
    }
    @Override public void onReceive(Context c,Intent i) {
        if (!FIRE.equals(i.getAction())) {
            refresh(c);
            return;
        }
        Store store=Store.get(c);
        Entry e=store.find(i.getLongExtra("id",-1));
        if (e==null || !e.pending() || !enabled(c)) return;
        if (e.trigger()>System.currentTimeMillis()) { plan(c,e); return; }
        Intent open=new Intent(c,MainActivity.class).setData(key(e)).putExtra("id",e.id)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        Notification n=new Notification.Builder(c,CHANNEL)
            .setSmallIcon(R.drawable.bell).setColor(Ui.PRIMARY)
            .setContentTitle(e.name).setCategory(Notification.CATEGORY_REMINDER)
            .setContentText(e.date.format(DateTimeFormatter.ofPattern("M月d日"))+" "+e.clockLabel()+"  ·  "+e.group)
            .setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(PendingIntent.getActivity(c,0,open,FLAGS)).build();
        try {
            c.getSystemService(NotificationManager.class).notify("event"+e.id,1,n);
            e.sent=System.currentTimeMillis();
            store.save(e);
            next(c,e.series);
        } catch(SecurityException revoked) { Log.w(CHANNEL,"Notifications unavailable"); }
    }
}
