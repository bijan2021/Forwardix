package ir.forwardix.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.concurrent.CopyOnWriteArraySet;

final class DepositStore extends SQLiteOpenHelper {
    private static final CopyOnWriteArraySet<Runnable> observers = new CopyOnWriteArraySet<>();

    static void observe(Runnable listener) { observers.add(listener); }
    static void unobserve(Runnable listener) { observers.remove(listener); }
    DepositStore(Context context) { super(context.getApplicationContext(), "deposits.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE deposits (_id INTEGER PRIMARY KEY, fingerprint TEXT NOT NULL UNIQUE, "
                + "received INTEGER NOT NULL, day TEXT NOT NULL, at TEXT NOT NULL, target TEXT NOT NULL, "
                + "rial TEXT NOT NULL, reference TEXT, message TEXT NOT NULL, delayed TEXT NOT NULL, "
                + "chat TEXT NOT NULL, state TEXT NOT NULL DEFAULT 'pending')");
        db.execSQL("CREATE INDEX deposits_state ON deposits(state, _id)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {}

    void add(String fingerprint, long received, Deposit deposit, String target, String message, String delayed, String chat) {
        ContentValues fields = new ContentValues();
        fields.put("fingerprint", fingerprint);
        fields.put("received", received);
        fields.put("day", deposit.day);
        fields.put("at", deposit.time);
        fields.put("target", target);
        fields.put("rial", deposit.rial.toString());
        fields.put("reference", deposit.reference);
        fields.put("message", message);
        fields.put("delayed", delayed);
        fields.put("chat", chat);
        if (getWritableDatabase().insertWithOnConflict("deposits", null, fields, SQLiteDatabase.CONFLICT_IGNORE) != -1) {
            for (Runnable listener : observers) listener.run();
        }
    }

    Cursor pending() {
        return getReadableDatabase().rawQuery("SELECT _id,received,message,delayed,chat FROM deposits WHERE state='pending' ORDER BY _id LIMIT 30", null);
    }

    Cursor history(boolean recentOnly) {
        return getReadableDatabase().rawQuery("SELECT day,at,target,rial,state,reference FROM deposits ORDER BY _id DESC"
                + (recentOnly ? " LIMIT 40" : ""), null);
    }

    Cursor day(String day) {
        return getReadableDatabase().rawQuery("SELECT target,rial FROM deposits WHERE day=?", new String[]{day});
    }

    void state(long id, String state) {
        ContentValues values = new ContentValues();
        values.put("state", state);
        getWritableDatabase().update("deposits", values, "_id=?", new String[]{Long.toString(id)});
    }

    void recover() {
        getWritableDatabase().execSQL("UPDATE deposits SET state='unknown' WHERE state='sending'");
    }
}
