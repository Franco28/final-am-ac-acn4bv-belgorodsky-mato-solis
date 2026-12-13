package com.lms.hidratateapp.model.persistence;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.SQLException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import com.lms.hidratateapp.model.WaterRecord;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Los consumos de una cuenta nunca se consultan ni modifican usando el UID de otra. */
public final class WaterDatabaseHelper extends SQLiteOpenHelper {
    // Una sola cola ordena lecturas, escrituras y cierres, incluso al rotar la pantalla.
    private static final java.util.concurrent.Executor OPERATIONS =
            new java.util.concurrent.ThreadPoolExecutor(0, 1, 30, java.util.concurrent.TimeUnit.SECONDS,
                    new java.util.concurrent.LinkedBlockingQueue<>());

    public static void execute(Runnable operation) {
        OPERATIONS.execute(operation);
    }

    private static final String DATABASE_NAME = "hydration_records.db";
    private static final int DATABASE_VERSION = 2;
    private static final String TABLE_NAME = "water_records";

    public WaterDatabaseHelper(Context context) {
        this(context, DATABASE_NAME);
    }

    // Permite probar las migraciones con una base aislada, sin tocar datos reales.
    WaterDatabaseHelper(Context context, String databaseName) {
        super(context.getApplicationContext(), databaseName, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_NAME + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "amount_ml INTEGER NOT NULL CHECK(amount_ml > 0), " +
                "recorded_at INTEGER NOT NULL, " +
                "user_uid TEXT)");
        createUserIndex(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            // No asignamos registros anteriores a ninguna cuenta: no tenían propietario.
            // SQLiteOpenHelper ejecuta onUpgrade dentro de una transacción.
            db.execSQL("ALTER TABLE " + TABLE_NAME + " ADD COLUMN user_uid TEXT");
            createUserIndex(db);
        }
    }

    private static void createUserIndex(SQLiteDatabase db) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_water_user_day " +
                "ON " + TABLE_NAME + "(user_uid, recorded_at DESC, id DESC)");
    }

    private static String requireUid(String uid) {
        if (uid == null || uid.trim().isEmpty()) {
            throw new IllegalArgumentException("Se requiere un UID de Firebase válido");
        }
        return uid;
    }

    /** Cantidad de registros v1 que se conservaron sin propietario después de la migración. */
    public int countLegacyRecords() {
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM " + TABLE_NAME + " WHERE user_uid IS NULL", null)) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }

    /**
     * Reclamo voluntario y único de registros anteriores a Firebase.
     * Solo debe ejecutarse después de mostrar al usuario que no puede conocerse su dueño original.
     */
    public int claimLegacyRecords(String uid) {
        requireUid(uid);
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put("user_uid", uid);
            int updated = db.update(TABLE_NAME, values, "user_uid IS NULL", null);
            db.setTransactionSuccessful();
            return updated;
        } finally {
            db.endTransaction();
        }
    }

    public long insertRecord(String uid, int amountMl, long timestamp) {
        requireUid(uid);
        if (amountMl <= 0 || amountMl > 5000) {
            throw new IllegalArgumentException("Cantidad de agua inválida");
        }
        ContentValues values = new ContentValues();
        values.put("user_uid", uid);
        values.put("amount_ml", amountMl);
        values.put("recorded_at", timestamp);
        long id = getWritableDatabase().insertOrThrow(TABLE_NAME, null, values);
        if (id <= 0) {
            throw new SQLException("No se pudo insertar el registro");
        }
        return id;
    }

    public boolean deleteRecord(String uid, long recordId) {
        requireUid(uid);
        return getWritableDatabase().delete(TABLE_NAME, "id = ? AND user_uid = ?",
                new String[]{String.valueOf(recordId), uid}) == 1;
    }

    public List<WaterRecord> findRecordsForDay(String uid, long timestamp) {
        requireUid(uid);
        Calendar start = Calendar.getInstance();
        start.setTimeInMillis(timestamp);
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);

        Calendar end = (Calendar) start.clone();
        end.add(Calendar.DAY_OF_YEAR, 1);

        List<WaterRecord> records = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_NAME,
                new String[]{"id", "amount_ml", "recorded_at"},
                "user_uid = ? AND recorded_at >= ? AND recorded_at < ?",
                new String[]{uid, String.valueOf(start.getTimeInMillis()),
                        String.valueOf(end.getTimeInMillis())},
                null, null, "recorded_at DESC, id DESC")) {
            while (cursor.moveToNext()) {
                records.add(new WaterRecord(cursor.getLong(0), cursor.getInt(1),
                        cursor.getLong(2)));
            }
        }
        return records;
    }
}
