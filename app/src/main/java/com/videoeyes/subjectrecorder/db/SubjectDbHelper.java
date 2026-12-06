package com.videoeyes.subjectrecorder.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.videoeyes.subjectrecorder.model.Subject;
import com.videoeyes.subjectrecorder.util.StorageUtil;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 被试信息的本地数据库。表结构简单，不做 ORM，直接写 SQL。
 */
public class SubjectDbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "subjects.db";
    private static final int DB_VERSION = 1;

    private static final String TABLE = "subjects";

    private static SubjectDbHelper instance;

    private final Context appContext;

    public static synchronized SubjectDbHelper get(Context context) {
        if (instance == null) {
            instance = new SubjectDbHelper(context.getApplicationContext());
        }
        return instance;
    }

    private SubjectDbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
        this.appContext = context;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "code TEXT NOT NULL,"
                + "name TEXT,"
                + "gender TEXT,"
                + "birth_date TEXT,"
                + "age INTEGER,"
                + "school TEXT,"
                + "grade TEXT,"
                + "student_no TEXT,"
                + "phone TEXT,"
                + "vision TEXT,"
                + "glasses TEXT,"
                + "notes TEXT,"
                + "created_at INTEGER,"
                + "updated_at INTEGER"
                + ")");
        db.execSQL("CREATE UNIQUE INDEX idx_code ON " + TABLE + "(code)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // 目前只有 v1，后续加字段时在这里写 ALTER TABLE
    }

    public long insert(Subject s) {
        long now = System.currentTimeMillis();
        s.createdAt = now;
        s.updatedAt = now;
        ContentValues cv = toValues(s);
        cv.put("created_at", now);
        cv.put("updated_at", now);
        long id = getWritableDatabase().insert(TABLE, null, cv);
        s.id = id;
        return id;
    }

    public int update(Subject s) {
        s.updatedAt = System.currentTimeMillis();
        ContentValues cv = toValues(s);
        cv.put("updated_at", s.updatedAt);
        return getWritableDatabase().update(TABLE, cv, "id=?", new String[]{String.valueOf(s.id)});
    }

    public int delete(long id) {
        return getWritableDatabase().delete(TABLE, "id=?", new String[]{String.valueOf(id)});
    }

    public Subject findById(long id) {
        Cursor c = getReadableDatabase().query(TABLE, null, "id=?",
                new String[]{String.valueOf(id)}, null, null, null);
        Subject s = c.moveToFirst() ? read(c) : null;
        c.close();
        if (s != null) {
            fillMediaState(s);
        }
        return s;
    }

    public Subject findByCode(String code) {
        Cursor c = getReadableDatabase().query(TABLE, null, "code=?",
                new String[]{code}, null, null, null);
        Subject s = c.moveToFirst() ? read(c) : null;
        c.close();
        return s;
    }

    /**
     * @param keyword 为空时返回全部；否则按姓名 / 编号 / 学校模糊匹配
     */
    public List<Subject> query(String keyword) {
        List<Subject> list = new ArrayList<>();
        String where = null;
        String[] args = null;
        if (keyword != null && !keyword.trim().isEmpty()) {
            String like = "%" + keyword.trim() + "%";
            where = "name LIKE ? OR code LIKE ? OR school LIKE ?";
            args = new String[]{like, like, like};
        }
        Cursor c = getReadableDatabase().query(TABLE, null, where, args,
                null, null, "created_at DESC");
        while (c.moveToNext()) {
            Subject s = read(c);
            fillMediaState(s);
            list.add(s);
        }
        c.close();
        return list;
    }

    /** 编号是否已被别的被试占用 */
    public boolean codeExists(String code, long excludeId) {
        Cursor c = getReadableDatabase().query(TABLE, new String[]{"id"}, "code=?",
                new String[]{code}, null, null, null);
        boolean exists = false;
        if (c.moveToFirst()) {
            exists = c.getLong(0) != excludeId;
        }
        c.close();
        return exists;
    }

    /** 生成当天序号编号：S + yyMMdd + - + 两位序号，例如 S261205-01 */
    public String nextCode() {
        String prefix = "S" + new SimpleDateFormat("yyMMdd", Locale.getDefault()).format(new Date()) + "-";
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT code FROM " + TABLE + " WHERE code LIKE ? ORDER BY code DESC LIMIT 1",
                new String[]{prefix + "%"});
        int next = 1;
        if (c.moveToFirst()) {
            String last = c.getString(0);
            try {
                next = Integer.parseInt(last.substring(prefix.length())) + 1;
            } catch (Exception ignored) {
            }
        }
        c.close();
        return prefix + String.format(Locale.getDefault(), "%02d", next);
    }

    private void fillMediaState(Subject s) {
        s.hasFace = StorageUtil.mediaFile(appContext, s.code, StorageUtil.FILE_FACE).exists();
        s.hasMaterial = StorageUtil.mediaFile(appContext, s.code, StorageUtil.FILE_MATERIAL).exists();
        s.hasScene = StorageUtil.mediaFile(appContext, s.code, StorageUtil.FILE_SCENE).exists();
        s.hasVideo = StorageUtil.mediaFile(appContext, s.code, StorageUtil.FILE_VIDEO).exists();
    }

    private ContentValues toValues(Subject s) {
        ContentValues cv = new ContentValues();
        cv.put("code", s.code);
        cv.put("name", s.name);
        cv.put("gender", s.gender);
        cv.put("birth_date", s.birthDate);
        cv.put("age", s.age);
        cv.put("school", s.school);
        cv.put("grade", s.grade);
        cv.put("student_no", s.studentNo);
        cv.put("phone", s.phone);
        cv.put("vision", s.vision);
        cv.put("glasses", s.glasses);
        cv.put("notes", s.notes);
        return cv;
    }

    private Subject read(Cursor c) {
        Subject s = new Subject();
        s.id = c.getLong(c.getColumnIndexOrThrow("id"));
        s.code = str(c, "code");
        s.name = str(c, "name");
        s.gender = str(c, "gender");
        s.birthDate = str(c, "birth_date");
        s.age = c.getInt(c.getColumnIndexOrThrow("age"));
        s.school = str(c, "school");
        s.grade = str(c, "grade");
        s.studentNo = str(c, "student_no");
        s.phone = str(c, "phone");
        s.vision = str(c, "vision");
        s.glasses = str(c, "glasses");
        s.notes = str(c, "notes");
        s.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
        s.updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"));
        return s;
    }

    private String str(Cursor c, String column) {
        String v = c.getString(c.getColumnIndexOrThrow(column));
        return v == null ? "" : v;
    }
}
