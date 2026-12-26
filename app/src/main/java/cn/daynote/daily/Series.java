package cn.daynote.daily;

import java.time.*;
import java.util.*;

/** Finite series. Each occurrence owns its completion and notification status. */
final class Series {
    static final int NONE=0, DAILY=1, WEEKLY=2, MONTHLY=3, WEEKDAYS=4, CUSTOM=5;
    static final String[] LABELS={"不重复","每天","每周","每月","周一至周五","自定义星期"};
    static final String[] DAYS={"一","二","三","四","五","六","日"};
    static final int LIMIT=366;
    static int bit(LocalDate d) { return 1<<(d.getDayOfWeek().getValue()-1); }
    static String description(Entry e) {
        if(e.repeat!=CUSTOM) return LABELS[e.repeat];
        StringBuilder days=new StringBuilder("周");
        for(int i=0;i<7;i++) if((e.weekdays&(1<<i))!=0) days.append(DAYS[i]);
        return days.toString();
    }
    static void detach(Entry e) {
        e.series=""; e.repeat=NONE; e.anchor=e.weekdays=0; e.until=null;
    }
    static List<LocalDate> dates(Entry e) {
        if(e.repeat==NONE) return Collections.singletonList(e.date);
        if(e.until==null || e.until.isBefore(e.date)) throw new IllegalArgumentException("截止日期不能早于开始日期");
        int mask=e.repeat==WEEKDAYS?31:e.weekdays;
        if(e.repeat==CUSTOM && (mask<=0||mask>127)) throw new IllegalArgumentException("请至少选择一个星期");
        List<LocalDate> days=new ArrayList<>();
        int anchor=e.anchor>0?e.anchor:e.date.getDayOfMonth();
        for(LocalDate d=e.date; !d.isAfter(e.until); ) {
            if(e.repeat<WEEKDAYS || (mask&bit(d))!=0) days.add(d);
            if(days.size()>LIMIT) throw new IllegalArgumentException("最多重复 366 次，请缩短日期范围");
            if(e.repeat==MONTHLY) {
                YearMonth next=YearMonth.from(d).plusMonths(1);
                d=next.atDay(Math.min(anchor,next.lengthOfMonth()));
            } else d=d.plusDays(e.repeat==WEEKLY?7:1);
        }
        if(days.isEmpty()) throw new IllegalArgumentException("所选范围内没有符合规则的日期");
        return days;
    }
    static Entry occurrence(Entry model, LocalDate date, Entry old) {
        Entry row=new Entry(date,false);
        row.cents=0; row.name=model.name; row.group=model.group; row.note=model.note;
        row.time=model.time; row.allDay=model.allDay; row.select(model.mask());
        row.repeat=model.repeat; row.anchor=model.anchor; row.series=model.series;
        row.weekdays=model.weekdays; row.until=model.until;
        if(old!=null) {
            row.done=old.done;
            if(row.start().equals(old.start()) && row.mask()==old.mask()) row.sent=old.sent;
        }
        return row;
    }
}
