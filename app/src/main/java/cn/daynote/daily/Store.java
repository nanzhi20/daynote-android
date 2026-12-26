package cn.daynote.daily;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.time.*;
import java.util.*;
import org.json.*;

final class Store extends SQLiteOpenHelper {
    private static Store instance;
    static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }
    private Store(Context c) { super(c,"daynote.db",null,3); }
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT, day TEXT NOT NULL, clock TEXT NOT NULL, cents INTEGER NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, lead_min INTEGER NOT NULL, done INTEGER NOT NULL, sent INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX by_date ON entries(day,clock)");
        addScheduleFields(db);
        addPersonalSettings(db);
    }
    public void onUpgrade(SQLiteDatabase db,int old,int next) {
        if(old<2) addScheduleFields(db);
        if(old<3 && next>=3) addPersonalSettings(db);
    }
    private static void addPersonalSettings(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE entries ADD COLUMN extra_leads INTEGER NOT NULL DEFAULT 0");
        Accounts.create(db);
    }
    static void addScheduleFields(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE entries ADD COLUMN all_day INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE entries ADD COLUMN series TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE entries ADD COLUMN repeat_type INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE entries ADD COLUMN weekdays INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE entries ADD COLUMN until_day TEXT");
        db.execSQL("ALTER TABLE entries ADD COLUMN anchor INTEGER NOT NULL DEFAULT 0");
        db.execSQL("CREATE INDEX by_series ON entries(series,day)");
    }
    List<Entry> list(String where,String... args) {
        List<Entry> result=new ArrayList<>();
        try (Cursor c=getReadableDatabase().query("entries",null,where,args,null,null,"day ASC, all_day DESC, clock ASC, id ASC")) {
            while(c.moveToNext()) {
                Entry e = new Entry(LocalDate.parse(c.getString(1)),false);
                e.id=c.getLong(0); e.time=LocalTime.parse(c.getString(2));
                e.cents=c.getLong(3); e.name=c.getString(4); e.group=c.getString(5);
                e.note=c.getString(6); e.lead=c.getInt(7); e.done=c.getInt(8)!=0; e.sent=c.getLong(9);
                e.allDay=c.getInt(10)!=0; e.series=c.getString(11); e.repeat=c.getInt(12);
                e.weekdays=c.getInt(13); e.until=c.isNull(14)?null:LocalDate.parse(c.getString(14));
                e.anchor=c.getInt(15); e.extraLeads=c.getInt(16);
                result.add(e);
            }
        }
        return result;
    }
    List<Entry> month(YearMonth m,boolean tasks) {
        return list("day>=? AND day<? AND cents"+(tasks?"=0":"<>0"),m.atDay(1).toString(),m.plusMonths(1).atDay(1).toString());
    }
    long monthExpense(YearMonth m) {
        String sql="SELECT COALESCE(-SUM(cents),0) FROM entries WHERE cents<0 AND day>=? AND day<?";
        try(Cursor c=getReadableDatabase().rawQuery(sql,new String[]{m.atDay(1).toString(),m.plusMonths(1).atDay(1).toString()})) {
            return c.moveToFirst()?c.getLong(0):0;
        }
    }
    Entry nextDayTask(LocalDate today) {
        String sql="SELECT id FROM entries WHERE cents=0 AND done=0 AND day>? ORDER BY day,all_day DESC,clock,id LIMIT 1";
        try(Cursor c=getReadableDatabase().rawQuery(sql,new String[]{today.toString()})) {
            return c.moveToFirst()?find(c.getLong(0)):null;
        }
    }
    Entry find(long id) {
        List<Entry> rows=list("id=?",Long.toString(id));
        return rows.isEmpty()?null:rows.get(0);
    }
    void save(Entry e) {
        ContentValues v = new ContentValues();
        v.put("day",e.date.toString()); v.put("clock",e.time.toString());
        v.put("cents",e.cents); v.put("title",e.name); v.put("category",e.group); v.put("note",e.note);
        v.put("lead_min",e.lead); v.put("done",e.done); v.put("sent",e.sent);
        v.put("all_day",e.allDay); v.put("series",e.series); v.put("repeat_type",e.repeat);
        v.put("weekdays",e.weekdays); v.put("until_day",e.until==null?null:e.until.toString());
        v.put("anchor",e.anchor); v.put("extra_leads",e.extraLeads);
        if (e.id==0) e.id=getWritableDatabase().insertOrThrow("entries",null,v);
        else getWritableDatabase().update("entries",v,"id=?",new String[]{Long.toString(e.id)});
    }
    void delete(Entry e) { getWritableDatabase().delete("entries","id=?",new String[]{Long.toString(e.id)}); }
    // Splitting a series never rewrites earlier occurrences or detached edits.
    List<Entry> changeSeries(Entry old, Entry model) {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            Map<LocalDate,Entry> existing=new LinkedHashMap<>();
            boolean series=old!=null && !old.series.isEmpty();
            if(series) {
                String[] args={old.series,old.date.toString()};
                for(Entry row:list("series=? AND day>=?",args)) existing.put(row.date,row);
                db.delete("entries","series=? AND day>=?",args);
                db.execSQL("UPDATE entries SET until_day=? WHERE series=?",
                    new Object[]{old.date.minusDays(1).toString(),old.series});
            } else if(old!=null) {
                existing.put(old.date,old); delete(old);
            }
            if(model!=null) {
                // When extending the end date keep individual edits and skipped days intact.
                boolean sameRule=series && old.date.equals(model.date) && old.repeat==model.repeat
                    && old.weekdays==model.weekdays;
                if(model.repeat==0) Series.detach(model);
                else {
                    model.series=UUID.randomUUID().toString();
                    if(model.anchor==0) model.anchor=model.date.getDayOfMonth();
                }
                List<LocalDate> dates=Series.dates(model);
                if(sameRule) dates.removeIf(d->!d.isAfter(old.until) && !existing.containsKey(d));
                boolean first=true;
                for(LocalDate d:dates) {
                    Entry row=Series.occurrence(model,d,existing.get(d));
                    if(first && old!=null && !model.date.equals(old.date)) row.done=old.done;
                    save(row);
                    if(first) { model.id=row.id; model.date=d; first=false; }
                }
            }
            db.setTransactionSuccessful();
            return new ArrayList<>(existing.values());
        } finally { db.endTransaction(); }
    }
    Accounts accounts() { return Accounts.read(getReadableDatabase()); }
    String exportData() throws JSONException {
        SQLiteDatabase db=getReadableDatabase();
        db.beginTransactionNonExclusive();
        try {
            String text=encode();
            db.setTransactionSuccessful();
            return text;
        } finally { db.endTransaction(); }
    }
    private String encode() throws JSONException {
        JSONArray rows = new JSONArray();
        for (Entry e:list(null)) {
            rows.put(new JSONObject().put("date",e.date.toString()).put("time",e.time.toString()).put("cents",e.cents)
                .put("name",e.name).put("group",e.group).put("note",e.note).put("lead",e.lead).put("mask",e.mask())
                .put("done",e.done).put("sent",e.sent).put("allDay",e.allDay)
                .put("series",e.series).put("repeat",e.repeat).put("weekdays",e.weekdays)
                .put("anchor",e.anchor).put("until",e.until==null?"":e.until.toString()));
        }
        JSONObject root=new JSONObject().put("format","daynote-3").put("entries",rows);
        accounts().exportTo(root);
        return root.toString();
    }
    static final class Backup {
        final List<Entry> rows;
        final Accounts book;
        Backup(List<Entry> entries,Accounts accounts) { rows=entries;book=accounts; }
    }
    static Backup decode(String text) throws JSONException {
        JSONObject root = new JSONObject(text);
        boolean modern="daynote-3".equals(root.getString("format"));
        boolean current=modern || "daynote-2".equals(root.getString("format"));
        if (!current && !"daynote-1".equals(root.getString("format"))) throw new JSONException("format");
        Map<String,Set<LocalDate>> groups=new HashMap<>();
        JSONArray rows = root.getJSONArray("entries");
        List<Entry> data = new ArrayList<>();
        for (int i=0;i<rows.length();i++) {
            JSONObject r=rows.getJSONObject(i);
            Entry e=new Entry(LocalDate.parse(r.getString("date")),false);
            e.time=LocalTime.parse(r.getString("time"));
            e.cents=Long.parseLong(r.getString("cents"));
            e.name=r.getString("name"); e.group=r.getString("group"); e.note=r.getString("note");
            e.lead=Integer.parseInt(r.getString("lead")); e.done=r.getBoolean("done"); e.sent=r.getLong("sent");
            if(current) {
                e.allDay=r.getBoolean("allDay"); e.series=r.getString("series"); e.repeat=r.getInt("repeat");
                e.weekdays=r.getInt("weekdays"); e.anchor=r.getInt("anchor");
                String until=r.getString("until");
                if(!until.isEmpty()) e.until=LocalDate.parse(until);
                if(e.allDay && (!e.task() || (e.lead!=-1 && e.lead!=0 && e.lead!=1440)))
                    throw new JSONException("all day");
                if(e.repeat==0) {
                    if(!e.series.isEmpty() || e.until!=null) throw new JSONException("series");
                } else {
                    if(!e.task() || e.repeat<1 || e.repeat>Series.CUSTOM || e.anchor<1 || e.anchor>31
                        || e.weekdays<0 || e.weekdays>127 || (e.repeat==Series.CUSTOM && e.weekdays==0)
                        || e.until==null || e.until.isBefore(e.date) || e.until.getYear()>9999
                        || !UUID.fromString(e.series).toString().equals(e.series)) throw new JSONException("rule");
                    Set<LocalDate> days=groups.computeIfAbsent(e.series,k->new HashSet<>());
                    if(!days.add(e.date) || days.size()>Series.LIMIT) throw new JSONException("duplicate");
                }
            }
            if (e.date.getYear()<1 || e.date.getYear()>9999 || e.group.length()>30 || e.group.isEmpty()
                || e.name.length()>80 || e.note.length()>200 || e.cents < -99999999999L || e.cents > 99999999999L
                || e.alertIndex()<0 || (e.task()?e.name.trim().isEmpty():e.lead!=-1) || e.sent<0)
                throw new JSONException("invalid entry");
            if(modern) {
                int lead=e.lead;
                e.select(Integer.parseInt(r.getString("mask")));
                if(e.lead!=lead) throw new JSONException("inconsistent reminders");
            }
            data.add(e);
        }
        return new Backup(data,modern?Accounts.decode(root):Accounts.defaults());
    }
    void replace(Backup backup) {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("entries",null,null);
            backup.book.write(db);
            for (Entry e:backup.rows) {
                e.id=0;
                save(e);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
}
