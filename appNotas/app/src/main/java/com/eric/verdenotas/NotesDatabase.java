package com.eric.verdenotas;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteOpenHelper;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

final class NotesDatabase extends SQLiteOpenHelper {
    private static final int PAGE_SIZE = 12;

    NotesDatabase(Context context) {
        super(context, "notes.db", null, 5);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "title TEXT NOT NULL, body TEXT NOT NULL, categories TEXT NOT NULL, "
                + "updated_at INTEGER NOT NULL, sort_order INTEGER NOT NULL)");
        createOrderIndex(db);
        createCategoryTable(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion == 1) {
            createCategoryTable(db);
            Set<String> known = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            try (Cursor notes = db.rawQuery("SELECT categories FROM notes ORDER BY sort_order DESC", null)) {
                while (notes.moveToNext()) registerCategories(db, known, notes.getString(0));
            }
        }
        if (oldVersion < 4 && newVersion >= 4) createOrderIndex(db);
        if (oldVersion >= 3 && oldVersion < 5 && newVersion >= 5) LegacyExamples.removeFrom(db);
    }

    private static void createOrderIndex(SQLiteDatabase db) {
        db.execSQL("CREATE INDEX notes_by_recency ON notes(sort_order DESC)");
    }

    private static void createCategoryTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE categories (name TEXT NOT NULL PRIMARY KEY)");
    }

    Set<String> listCategories() {
        return listCategories(getReadableDatabase());
    }

    private static Set<String> listCategories(SQLiteDatabase db) {
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        try (Cursor cursor = db.rawQuery("SELECT name FROM categories", null)) {
            while (cursor.moveToNext()) names.add(cursor.getString(0));
        }
        return names;
    }

    void createCategory(String input) {
        registerCategory(input, false);
    }

    String getOrCreateCategory(String input) {
        return registerCategory(input, true);
    }

    private String registerCategory(String input, boolean reuseExisting) {
        String name = input.trim();
        if (name.isEmpty()) throw new IllegalArgumentException("Digite o nome da categoria.");
        if (name.contains(",")) throw new IllegalArgumentException("Crie uma categoria por vez, sem vírgulas.");
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Set<String> known = listCategories(db);
            for (String existing : known) {
                if (!existing.equalsIgnoreCase(name)) continue;
                if (!reuseExisting) throw new IllegalArgumentException("Essa categoria já existe.");
                db.setTransactionSuccessful();
                return existing;
            }
            registerCategories(db, known, name);
            db.setTransactionSuccessful();
            return name;
        } finally {
            db.endTransaction();
        }
    }

    private static void registerCategories(SQLiteDatabase db, Set<String> known, String categories) {
        for (String name : CategoryFilter.parse(categories)) {
            if (known.add(name)) {
                db.execSQL("INSERT INTO categories (name) VALUES (?)", new Object[]{name});
            }
        }
    }

    Cursor list() {
        return getReadableDatabase().query("notes", null, null, null, null, null,
                "sort_order DESC");
    }

    int countNotes() {
        return (int) DatabaseUtils.queryNumEntries(getReadableDatabase(), "notes");
    }

    List<Long> matchingIds(Set<String> selected) {
        List<Long> ids = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT id, categories FROM notes ORDER BY sort_order DESC", null)) {
            while (cursor.moveToNext()) {
                if (CategoryFilter.matches(cursor.getString(1), selected)) ids.add(cursor.getLong(0));
            }
        }
        return ids;
    }

    Cursor previews(int offset, List<Long> filteredIds) {
        String where = null;
        if (filteredIds != null) {
            List<Long> page = filteredIds.subList(offset, Math.min(offset + PAGE_SIZE, filteredIds.size()));
            where = "id IN (" + TextUtils.join(",", page) + ")";
            offset = 0;
        }
        return getReadableDatabase().query("notes",
                new String[]{"id", "substr(title, 1, 160) AS title", "substr(body, 1, 320) AS body",
                        "substr(categories, 1, 160) AS categories", "updated_at"},
                where, null, null, null, "sort_order DESC", offset + ", " + PAGE_SIZE);
    }

    Cursor find(long id) {
        return getReadableDatabase().query("notes", null, "id = ?",
                new String[]{Long.toString(id)}, null, null, null);
    }

    void save(long id, String title, String body, String categories) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (!categories.isEmpty() && !listCategories().containsAll(CategoryFilter.parse(categories))) {
                throw new SQLiteException("Cadastre as categorias antes de usá-las.");
            }
            saveInTransaction(db, id, new NoteTextFile.Note(title, body, categories), nextOrder(db));
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    void importNotes(List<NoteTextFile.Note> notes) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Set<String> known = listCategories();
            long order = nextOrder(db);
            for (NoteTextFile.Note note : notes) {
                registerCategories(db, known, note.categories);
                saveInTransaction(db, 0, note, order++);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static long nextOrder(SQLiteDatabase db) {
        return DatabaseUtils.longForQuery(db, "SELECT COALESCE(MAX(sort_order), 0) + 1 FROM notes", null);
    }

    private void saveInTransaction(SQLiteDatabase db, long id, NoteTextFile.Note note, long order) {
        ContentValues values = new ContentValues();
        values.put("title", note.title);
        values.put("body", note.body);
        values.put("categories", note.categories);
        values.put("updated_at", note.updatedAt);
        values.put("sort_order", order);
        if (id == 0) {
            db.insertOrThrow("notes", null, values);
        } else if (db.update("notes", values, "id = ?", new String[]{Long.toString(id)}) != 1) {
            throw new SQLiteException("Nota não encontrada.");
        }
    }

    void delete(long id) {
        if (getWritableDatabase().delete("notes", "id = ?",
                new String[]{Long.toString(id)}) != 1) {
            throw new SQLiteException("Nota não encontrada.");
        }
    }
}
