package cn.daynote.daily;

import java.math.BigDecimal;
import java.time.*;
import java.util.Locale;

final class Entry {
    static final int[] LEADS = {-1, 0, 5, 10, 15, 30, 60, 1440};
    static final String[] ALERTS = {"不提醒", "准时提醒", "提前 5 分钟", "提前 10 分钟", "提前 15 分钟", "提前 30 分钟", "提前 1 小时", "提前 1 天"};
    static final String[] OUT = {"餐饮","交通","购物","日用","学习","娱乐","住房","医疗","其他"};
    static final String[] IN = {"生活费","工资","奖助学金","兼职","退款","其他"};
    static final String[] TYPES = {"生活","课程","科研","工作","运动","其他"};
    long id, cents, sent;
    final LocalDate requestedDay;
    LocalDate date;
    LocalTime time;
    String name = "", group = "", note = "";
    boolean done, allDay;
    String series = "";
    int repeat, weekdays, anchor;
    LocalDate until;
    String clockLabel() { return allDay?"全天":time.toString(); }
    String alertLabel() {
        return allDay && lead>=0 ? (lead==1440?"前一天 ":"当天 ")+time : ALERTS[alertIndex()];
    }
    int lead = -1;
    Entry(LocalDate day, boolean task) {
        requestedDay=day;
        date = day;
        time = LocalTime.now().withNano(0).withSecond(0);
        if (task) {
            group = TYPES[0];
            if (day.equals(LocalDate.now())) {
                LocalDateTime next = date.atTime(time).plusMinutes(30);
                date = next.toLocalDate();
                time = next.toLocalTime();
            } else time = LocalTime.of(9,0);
        } else {
            cents = -1;
            group = OUT[0];
        }
    }
    boolean task() { return cents == 0; }
    LocalDateTime start() { return date.atTime(time); }
    LocalDateTime reminderTime() { return start().minusMinutes(lead); }
    long trigger() { return reminderTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); }
    boolean pending() { return task() && !done && lead >= 0 && sent == 0; }
    static long sum(Iterable<Entry> data, boolean income) {
        long total = 0;
        for (Entry e : data) if ((e.cents > 0) == income) total += Math.abs(e.cents);
        return total;
    }
    int alertIndex() {
        for (int i=0; i<LEADS.length; i++) if (LEADS[i]==lead) return i;
        return -1;
    }
    static String key(String amount,String input) {
        if ("delete".equals(input)) return amount.isEmpty()?"":amount.substring(0,amount.length()-1);
        if (".".equals(input)) return amount.contains(".")?amount:amount.isEmpty()?"0.":amount+".";
        if (!input.matches("[0-9]")) return amount;
        if ("0".equals(amount)) return input;
        int dot=amount.indexOf('.');
        if (dot<0 ? amount.length()>=9 : amount.length()-dot>2) return amount;
        return amount+input;
    }
    static long parse(String input, boolean income) {
        String s = input.trim();
        if (!s.matches("[0-9]{1,9}(?:[.][0-9]{1,2})?")) throw new IllegalArgumentException();
        long value = new BigDecimal(s).movePointRight(2).longValueExact();
        if (value < 1) throw new IllegalArgumentException();
        return income ? value : -value;
    }
    static String money(long cents) { return BigDecimal.valueOf(cents, 2).toPlainString(); }
    static String display(long cents) { return String.format(Locale.US, "%,.2f", BigDecimal.valueOf(cents, 2)); }
}
