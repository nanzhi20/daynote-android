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
    private Store(Context c) { super(c,"daynote.db",null,1); }
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT, day TEXT NOT NULL, clock TEXT NOT NULL, cents INTEGER NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, lead_min INTEGER NOT NULL, done INTEGER NOT NULL, sent INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX by_date ON entries(day,clock)");
    }
    public void onUpgrade(SQLiteDatabase db,int old,int next) {
        throw new IllegalStateException("Missing database migration");
    }
    List<Entry> list(String where,String... args) {
        List<Entry> result=new ArrayList<>();
        try (Cursor c=getReadableDatabase().query("entries",null,where,args,null,null,"day ASC, clock ASC, id ASC")) {
            while(c.moveToNext()) {
                Entry e = new Entry(LocalDate.parse(c.getString(1)),false);
                e.id=c.getLong(0); e.time=LocalTime.parse(c.getString(2));
                e.cents=c.getLong(3); e.name=c.getString(4); e.group=c.getString(5);
                e.note=c.getString(6); e.lead=c.getInt(7); e.done=c.getInt(8)!=0; e.sent=c.getLong(9);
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
        String sql="SELECT id FROM entries WHERE cents=0 AND done=0 AND day>? ORDER BY day,clock,id LIMIT 1";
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
        if (e.id==0) e.id=getWritableDatabase().insertOrThrow("entries",null,v);
        else getWritableDatabase().update("entries",v,"id=?",new String[]{Long.toString(e.id)});
    }
    void delete(Entry e) { getWritableDatabase().delete("entries","id=?",new String[]{Long.toString(e.id)}); }
    String exportData() throws JSONException {
        JSONArray rows = new JSONArray();
        for (Entry e:list(null)) {
            rows.put(new JSONObject().put("date",e.date.toString()).put("time",e.time.toString()).put("cents",e.cents)
                .put("name",e.name).put("group",e.group).put("note",e.note).put("lead",e.lead)
                .put("done",e.done).put("sent",e.sent));
        }
        return new JSONObject().put("format","daynote-1").put("entries",rows).toString();
    }
    static List<Entry> decode(String text) throws JSONException {
        JSONObject root = new JSONObject(text);
        if (!"daynote-1".equals(root.getString("format"))) throw new JSONException("format");
        JSONArray rows = root.getJSONArray("entries");
        List<Entry> data = new ArrayList<>();
        for (int i=0;i<rows.length();i++) {
            JSONObject r=rows.getJSONObject(i);
            Entry e=new Entry(LocalDate.parse(r.getString("date")),false);
            e.time=LocalTime.parse(r.getString("time"));
            e.cents=Long.parseLong(r.getString("cents"));
            e.name=r.getString("name"); e.group=r.getString("group"); e.note=r.getString("note");
            e.lead=Integer.parseInt(r.getString("lead")); e.done=r.getBoolean("done"); e.sent=r.getLong("sent");
            if (e.date.getYear()<1 || e.date.getYear()>9999 || e.group.length()>30 || e.group.isEmpty()
                || e.name.length()>80 || e.note.length()>200 || e.cents < -99999999999L || e.cents > 99999999999L
                || e.alertIndex()<0 || (e.task()?e.name.trim().isEmpty():e.lead!=-1) || e.sent<0)
                throw new JSONException("invalid entry");
            data.add(e);
        }
        return data;
    }
    void replace(List<Entry> rows) {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("entries",null,null);
            for (Entry e:rows) save(e);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
}
