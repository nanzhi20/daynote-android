package cn.daynote.daily;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.time.YearMonth;
import java.util.*;
import org.json.*;

/** Per-book metadata, backed up and restored in the same transaction as entries. */
final class Accounts {
    static final String[] ICONS={"餐饮","交通","购物","日用","学习","娱乐","住房","医疗","工资","奖助学金","咖啡","其他"};
    static final class Category {
        final boolean income;
        final String name, icon;
        final boolean active;
        Category(boolean income,String name,String icon,boolean active) {
            this.income=income; this.name=name; this.icon=icon; this.active=active;
        }
    }
    final List<Category> categories=new ArrayList<>();
    final Map<YearMonth,Long> budgets=new TreeMap<>();

    static Accounts defaults() {
        Accounts book=new Accounts();
        for(boolean income:new boolean[]{false,true}) {
            for(String name:income?Entry.IN:Entry.OUT) {
                String icon=Arrays.asList(ICONS).contains(name)?name:"工资";
                book.categories.add(new Category(income,name,icon,true));
            }
        }
        return book;
    }
    static void create(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE categories(income INTEGER NOT NULL, name TEXT NOT NULL, icon TEXT NOT NULL, active INTEGER NOT NULL, position INTEGER NOT NULL, PRIMARY KEY(income,name))");
        db.execSQL("CREATE TABLE budgets(month TEXT PRIMARY KEY, cents INTEGER NOT NULL CHECK(cents>0))");
        defaults().write(db);
    }
    static Accounts read(SQLiteDatabase db) {
        Accounts book=new Accounts();
        try(Cursor c=db.rawQuery("SELECT income,name,icon,active FROM categories ORDER BY position",null)) {
            while(c.moveToNext()) book.categories.add(new Category(c.getInt(0)!=0,c.getString(1),c.getString(2),c.getInt(3)!=0));
        }
        try(Cursor c=db.rawQuery("SELECT month,cents FROM budgets",null)) {
            while(c.moveToNext()) book.budgets.put(YearMonth.parse(c.getString(0)),c.getLong(1));
        }
        return book;
    }
    private void writeCategories(SQLiteDatabase db) {
        db.delete("categories",null,null);
        int pos=0;
        for(Category c:categories)
            db.execSQL("INSERT INTO categories VALUES(?,?,?,?,?)",new Object[]{c.income?1:0,c.name,c.icon,c.active?1:0,pos++});
    }
    void write(SQLiteDatabase db) {
        writeCategories(db);
        db.delete("budgets",null,null);
        for(Map.Entry<YearMonth,Long> item:budgets.entrySet())
            db.execSQL("INSERT INTO budgets VALUES(?,?)",new Object[]{item.getKey().toString(),item.getValue()});
    }
    static void setBudget(Store store,YearMonth month,long cents) {
        SQLiteDatabase db=store.getWritableDatabase();
        if(cents==0) db.delete("budgets","month=?",new String[]{month.toString()});
        else {
            if(cents<0 || cents>99999999999L) throw new IllegalArgumentException();
            db.execSQL("INSERT OR REPLACE INTO budgets VALUES(?,?)",new Object[]{month.toString(),cents});
        }
    }
    List<Category> byType(boolean income) {
        List<Category> selected=new ArrayList<>();
        for(Category c:categories) if(c.income==income) selected.add(c);
        return selected;
    }
    String[] choices(boolean income,String existing) {
        Set<String> names=new LinkedHashSet<>();
        for(Category c:categories) if(c.income==income && c.active) names.add(c.name);
        if(existing!=null) names.add(existing);
        return names.toArray(new String[0]);
    }
    String icon(boolean income,String name) {
        for(Category c:categories) if(c.income==income && c.name.equals(name)) return c.icon;
        return name;
    }
    private static boolean validName(String name) {
        return !name.isEmpty() && name.length()<=12 && name.trim().equals(name) &&
            !name.equals("更多") && !name.equals("全部分类") && !name.contains("\n");
    }
    private void validate(Category old,Category next) {
        if(!validName(next.name)) throw new IllegalArgumentException("请输入 1 到 12 个字符，不能使用「更多」或「全部分类」");
        if(!Arrays.asList(ICONS).contains(next.icon)) throw new IllegalArgumentException("请选择图标");
        boolean enabled=next.active;
        for(Category c:categories) if(c!=old && c.income==next.income) {
            if(c.name.equalsIgnoreCase(next.name)) throw new IllegalArgumentException("分类名称已存在");
            enabled|=c.active;
        }
        if(!enabled) throw new IllegalArgumentException("至少保留一个可用分类");
    }
    void change(Store store,Category old,Category next) {
        if(old!=null && (old.income!=next.income || !categories.contains(old))) throw new IllegalArgumentException("分类已变化");
        validate(old,next);
        SQLiteDatabase db=store.getWritableDatabase();
        db.beginTransaction();
        try {
            if(old==null) categories.add(next);
            else {
                categories.set(categories.indexOf(old),next);
                if(!old.name.equals(next.name)) db.execSQL("UPDATE entries SET category=? WHERE category=? AND cents"+
                    (old.income?">0":"<0"),new Object[]{next.name,old.name});
            }
            writeCategories(db);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    void move(Store store,Category c,int step) {
        List<Category> items=byType(c.income);
        int target=items.indexOf(c)+step;
        if(target<0 || target>=items.size()) return;
        Collections.swap(categories,categories.indexOf(c),categories.indexOf(items.get(target)));
        SQLiteDatabase db=store.getWritableDatabase();
        db.beginTransaction();
        try { writeCategories(db); db.setTransactionSuccessful(); } finally { db.endTransaction(); }
    }
    void exportTo(JSONObject root) throws JSONException {
        JSONArray items=new JSONArray();
        for(Category c:categories) items.put(new JSONObject().put("income",c.income).put("name",c.name)
            .put("icon",c.icon).put("active",c.active));
        JSONObject limits=new JSONObject();
        for(Map.Entry<YearMonth,Long> b:budgets.entrySet()) limits.put(b.getKey().toString(),b.getValue());
        root.put("categories",items).put("budgets",limits);
    }
    static Accounts decode(JSONObject root) throws JSONException {
        Accounts book=new Accounts();
        JSONArray items=root.getJSONArray("categories");
        Set<String> keys=new HashSet<>();
        for(int i=0;i<items.length();i++) {
            JSONObject item=items.getJSONObject(i);
            Category c=new Category(item.getBoolean("income"),item.getString("name"),item.getString("icon"),item.getBoolean("active"));
            if(!validName(c.name) || !Arrays.asList(ICONS).contains(c.icon)
                || !keys.add(c.income+":"+c.name.toLowerCase(Locale.ROOT))) throw new JSONException("category");
            book.categories.add(c);
        }
        if(book.choices(false,null).length==0 || book.choices(true,null).length==0) throw new JSONException("empty categories");
        JSONObject limits=root.getJSONObject("budgets");
        for(Iterator<String> it=limits.keys();it.hasNext();) {
            String key=it.next(); YearMonth month=YearMonth.parse(key);
            long value=Long.parseLong(limits.getString(key));
            if(month.getYear()<1 || month.getYear()>9999 || value<=0 || value>99999999999L) throw new JSONException("budget");
            book.budgets.put(month,value);
        }
        return book;
    }
}
