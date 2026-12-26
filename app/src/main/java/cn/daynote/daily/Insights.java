package cn.daynote.daily;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import static cn.daynote.daily.Ui.*;
import static cn.daynote.daily.Entry.display;

final class Insights {
    final long[] daily;
    final Map<String,Long> groups=new LinkedHashMap<>();
    final List<String> ranking;
    final int elapsed;
    long total, current, previous;
    private static final int[] COLORS={0xff7241ce,0xff349c92,0xffee905e,0xff5878d5,0xffca5685,
        0xffa57941,0xff648943,0xffb069ce,0xff697492};
    Insights(YearMonth month,LocalDate today,List<Entry> bills,List<Entry> prior) {
        daily=new long[month.lengthOfMonth()];
        elapsed=month.equals(YearMonth.from(today))?today.getDayOfMonth():daily.length;
        for(Entry e:bills) if(e.cents<0) {
            int d=e.date.getDayOfMonth();
            daily[d-1]-=e.cents;
            total-=e.cents;
            if(d<=elapsed) current-=e.cents;
            groups.merge(e.group,-e.cents,Long::sum);
        }
        for(Entry e:prior) if(e.cents<0 && (!month.equals(YearMonth.from(today)) || e.date.getDayOfMonth()<=elapsed))
            previous-=e.cents;
        ranking=new ArrayList<>(groups.keySet());
        ranking.sort((a,b)->Long.compare(groups.get(b),groups.get(a)));
    }
    String comparison() {
        if(previous==0) return "上月同期无支出";
        long diff=current-previous;
        if(diff==0) return "与上月同期持平";
        return (diff>0?"比上月同期多 ":"比上月同期少 ")+display(Math.abs(diff))+" 元";
    }
    void show(Ui a,LinearLayout page) {
        LinearLayout hero=a.row(page);
        hero.setBackground(new Petals(a.dp(20))); a.pad(hero,14,15);
        LinearLayout col=a.add(hero,a.box(false),0,W,1);
        a.text(col,"月支出（元）",13,INK,false);
        TextView amount=a.add(col,a.label(display(total),24,INK,true),F,37,0); a.fit(amount,24);
        a.text(col,"日均 "+display(Math.round((double)current/elapsed)),14,INK,true);
        a.gap(col,7);
        a.text(col,comparison(),12,SUB,false);
        if(total>0) a.add(hero,new Chart(a,true),102,102,0);
        if(total==0) {
            a.gap(page,14);a.empty(a.card(page),"这个月还没有支出记录",null);return;
        }
        a.gap(page,14);
        LinearLayout trend=a.card(page);
        a.pad(a.text(trend,"每日支出",17,INK,true),0,7);
        int peak=0;
        for(int i=1;i<daily.length;i++) if(daily[i]>daily[peak]) peak=i;
        a.text(trend,"最高支出  ·  "+(peak+1)+" 日   ¥ "+display(daily[peak]),13,SUB,false);
        a.add(trend,new Chart(a,false),F,147,0);
        a.gap(trend,4);
        a.gap(page,14);
        LinearLayout list=a.card(page);
        a.pad(a.text(list,"分类排行",17,INK,true),0,8);
        for(int i=0;i<ranking.size();i++) {
            String name=ranking.get(i);
            long value=groups.get(name);
            if(i>0) a.line(list);
            LinearLayout row=a.row(list);a.pad(row,0,12);
            a.add(row,new View(a),10,10,0).setBackground(a.round(COLORS[i%COLORS.length],5));
            a.gap(row,9);
            a.left(row,name,15,INK,true);
            a.add(row,a.label(String.format(Locale.CHINA,"%.1f%%",value*100.0/total),13,SUB,false),W,W,0);
            a.gap(row,13); a.add(row,a.label(display(value),15,INK,true),W,W,0);
        }
    }
    private final class Chart extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final boolean ring;
        Chart(Ui a,boolean ring) { super(a); this.ring=ring; }
        @Override protected void onDraw(Canvas c) {
            float unit=getResources().getDisplayMetrics().density;
            c.scale(unit,unit);
            float w=getWidth()/unit,h=getHeight()/unit;
            paint.setStyle(Paint.Style.STROKE);
            if(ring) {
                float angle=-90;
                paint.setStrokeWidth(15);
                for(int i=0;i<ranking.size();i++) {
                    paint.setColor(COLORS[i%COLORS.length]);
                    float arc=360f*groups.get(ranking.get(i))/total;
                    c.drawArc(9,9,w-9,h-9,angle,arc,false,paint);angle+=arc;
                }
                return;
            }
            float base=h-23;
            long max=1;for(long v:daily) max=Math.max(max,v);
            paint.setTextSize(11);paint.setStyle(Paint.Style.FILL);
            String top=display(max);
            float left=Math.min(w/3,paint.measureText(top)+9), right=w-10;
            paint.setTextAlign(Paint.Align.RIGHT);paint.setStrokeWidth(1);
            for(int n=0;n<=2;n++) {
                float y=base-(base-16)*n/2;
                paint.setColor(LINE); c.drawLine(left,y,right,y,paint);
                paint.setColor(SUB);
                String label=n==0?"0":n==1?display(Math.round(max/2.0)):top;
                c.drawText(label,left-7,y+4,paint);
            }
            paint.setTextAlign(Paint.Align.CENTER);
            for(int day:new int[]{1,8,15,22,daily.length})
                c.drawText(day+"",left+(right-left)*(day-1)/(daily.length-1),h-5,paint);
            Path path=new Path();
            for(int i=0;i<daily.length;i++) {
                if(i>=elapsed && total==current) break;
                float x=left+(right-left)*i/(daily.length-1), y=base-(base-16)*daily[i]/max;
                if(i==0) path.moveTo(x,y); else path.lineTo(x,y);
                paint.setStyle(Paint.Style.FILL);paint.setColor(PRIMARY);
                c.drawCircle(x,y,2.3f,paint);
            }
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(PRIMARY);paint.setStrokeWidth(2); c.drawPath(path,paint);
        }
    }
}
