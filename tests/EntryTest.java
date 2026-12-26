package cn.daynote.daily;

import java.time.*;
import java.util.*;

public class EntryTest {
    private static int checks;
    static void check(boolean ok, String description) {
        if (!ok) throw new AssertionError(description);
        checks++;
    }
    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
        check(Entry.parse("12.30", false)==-1230,"expense");
        check(Entry.parse("0.01",true)==1,"one cent");
        check(Entry.parse("0.1",true)+Entry.parse("0.2",true)==30,"exact addition");
        check(Entry.parse("999999999.99",true)==99999999999L,"maximum");
        check("1,234.50".equals(Entry.display(123450)),"display");
        check("0.".equals(Entry.key("",".")),"leading decimal point");
        check("5".equals(Entry.key("0","5")),"replace leading zero");
        check("0.08".equals(Entry.key("0.0","8")),"cent keypad");
        check("0.08".equals(Entry.key("0.08","9")),"reject third decimal");
        check("0.0".equals(Entry.key("0.0",".")),"reject duplicate point");
        check("999999999".equals(Entry.key("999999999","9")),"nine whole digits");
        check("12.".equals(Entry.key("12.3","delete")),"backspace");
        check("".equals(Entry.key("","delete")),"empty backspace");
        for(String invalid:new String[]{"0","0.00","","-2","20.001","1e3","1000000000","1,000","1.2.3"}) {
            try { Entry.parse(invalid,true); throw new AssertionError("accepted "+invalid); }
            catch(IllegalArgumentException expected) { checks++; }
        }
        LocalDate date=LocalDate.of(2027,1,1);
        Entry e=new Entry(date,true);
        e.time=LocalTime.of(0,5);
        check(!e.pending(),"no alert by default");
        e.lead=15;
        check(e.pending(),"new alert");
        check(e.reminderTime().equals(LocalDateTime.of(2026,12,31,23,50)),"cross-day preview");
        check(e.trigger()==Instant.parse("2026-12-31T15:50:00Z").toEpochMilli(),"cross year");
        e.lead=1440; e.date=LocalDate.of(2028,3,1);
        check(e.trigger()==Instant.parse("2028-02-28T16:05:00Z").toEpochMilli(),"leap day");
        e.done=true;
        check(!e.pending(),"complete cancels");
        e.done=false;
        check(e.pending(),"undo completion");
        e.sent=123;
        check(!e.pending(),"no repeat");
        for(int i=0;i<Entry.LEADS.length;i++) {
            e.lead=Entry.LEADS[i]; check(e.alertIndex()==i,"lead "+i);
        }
        Entry series=new Entry(LocalDate.of(2028,3,1),true);
        series.time=LocalTime.of(0,5);
        for(int bits=0; bits<=Entry.TIMED_MASK; bits+=2) {
            series.select(bits);
            check(series.mask()==bits,"round trip "+bits);
            long cursor=0;
            int count=0;
            while((cursor=series.nextAfter(cursor))!=Long.MAX_VALUE) {
                if(++count>7) throw new AssertionError("non-advancing reminder");
            }
            check(count==Integer.bitCount(bits),"every selected time exactly once "+bits);
        }
        series.allDay=true;
        series.select(Entry.ALL_DAY_MASK);
        long first=series.nextAfter(0);
        check(first==Instant.parse("2028-02-28T16:05:00Z").toEpochMilli(),"day before");
        series.sent=first;
        check(series.nextAfter(0)==series.triggerAt(1),"on the day");
        series.sent=series.triggerAt(1);
        check(!series.pending(),"all alerts delivered");
        try { series.select(1<<3); throw new AssertionError("invalid all-day selection"); }
        catch(IllegalArgumentException expected) {checks++;}
        Entry a=new Entry(date,false),b=new Entry(date,false),c=new Entry(date,false);
        a.cents=-199; b.cents=-201; c.cents=511;
        List<Entry> all=Arrays.asList(a,b,c,e);
        check(Entry.sum(all,true)==511,"income");
        check(Entry.sum(all,false)==400,"expense");
        check(Entry.sum(all,true)-Entry.sum(all,false)==111,"net");
        System.out.println("PASSED "+checks+" checks");
    }
}
