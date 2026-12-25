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
        Entry a=new Entry(date,false),b=new Entry(date,false),c=new Entry(date,false);
        a.cents=-199; b.cents=-201; c.cents=511;
        List<Entry> all=Arrays.asList(a,b,c,e);
        check(Entry.sum(all,true)==511,"income");
        check(Entry.sum(all,false)==400,"expense");
        check(Entry.sum(all,true)-Entry.sum(all,false)==111,"net");
        System.out.println("PASSED "+checks+" checks");
    }
}
