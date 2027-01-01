package com.eric.verdenotas;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class NoteDatabaseFile {
    private static final long MAX_BYTES = 25L * 1024 * 1024;
    private static final long MAX_CHARACTERS = 5L * 1024 * 1024;
    private static final int MAX_NOTES = 10000;

    static List<NoteTextFile.Note> read(Context context, InputStream input) throws IOException {
        File copy = File.createTempFile("notes-import-", ".db", context.getCacheDir());
        try {
            try (OutputStream output = new FileOutputStream(copy)) {
                byte[] buffer = new byte[8192];
                long total = 0;
                int count;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_BYTES) throw new IOException("O banco excede o limite de 25 MB.");
                    output.write(buffer, 0, count);
                }
            }
            try (SQLiteDatabase source = SQLiteDatabase.openDatabase(copy.getPath(), null,
                    SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS)) {
                try (Cursor check = source.rawQuery("PRAGMA quick_check(1)", null)) {
                    if (!check.moveToFirst() || !"ok".equals(check.getString(0))) {
                        throw new IOException("O banco de dados está danificado.");
                    }
                }
                return readNotes(source);
            }
        } finally {
            if (!copy.delete()) Log.w("VerdeNotas", "Não foi possível remover o banco temporário: " + copy);
        }
    }

    private static Set<String> columns(SQLiteDatabase source, String table) {
        Set<String> names = new HashSet<>();
        try (Cursor found = source.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",
                new String[]{table})) {
            if (!found.moveToFirst()) return names;
        }
        try (Cursor info = source.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            int name = info.getColumnIndexOrThrow("name");
            while (info.moveToNext()) names.add(info.getString(name));
        }
        return names;
    }

    private static List<NoteTextFile.Note> readNotes(SQLiteDatabase source) throws IOException {
        Set<String> nativeColumns = columns(source, "notes");
        boolean blackNote = nativeColumns.isEmpty();
        String query;
        if (blackNote && columns(source, "note").containsAll(Arrays.asList("note_id", "title",
                "no_title", "content", "category", "is_deleted", "password", "modifiedTime"))
                && columns(source, "category").containsAll(Arrays.asList("category_id", "category_name", "password"))) {
            // BlackNote stores boolean flags as text and uses a category ID even for unfiled notes.
            query = "SELECT coalesce(n.title,''), n.content, coalesce(c.category_name,''), "
                    + "coalesce(n.no_title,''), strftime('%s', n.modifiedTime, 'utc') * 1000 "
                    + "FROM note n LEFT JOIN category c ON c.category_id = n.category "
                    + "WHERE lower(trim(n.is_deleted)) IN ('false', '0') "
                    + "AND coalesce(n.password,'') = '' AND coalesce(c.password,'') = '' "
                    + "ORDER BY n.modifiedTime ASC, n.note_id ASC";
        } else if (nativeColumns.containsAll(Arrays.asList("title", "body", "categories"))) {
            String order = nativeColumns.contains("sort_order") ? " ORDER BY sort_order ASC"
                    : nativeColumns.contains("id") ? " ORDER BY id ASC" : "";
            query = "SELECT title, body, categories FROM notes" + order;
        } else {
            throw new IOException("Banco incompatível. Selecione um banco do Notas ou do BlackNote.");
        }

        List<NoteTextFile.Note> notes = new ArrayList<>();
        long characters = 0;
        try (Cursor rows = source.rawQuery(query, null)) {
            while (rows.moveToNext()) {
                if (rows.getType(0) != Cursor.FIELD_TYPE_STRING
                        || rows.getType(1) != Cursor.FIELD_TYPE_STRING
                        || rows.getType(2) != Cursor.FIELD_TYPE_STRING) {
                    throw new IOException("O banco contém uma nota com dados inválidos.");
                }
                String title = rows.getString(0);
                String body = rows.getString(1);
                String categories = rows.getString(2);
                if (blackNote && title.trim().isEmpty()) {
                    String suggested = rows.getString(3).trim();
                    if (suggested.isEmpty()) suggested = body.trim();
                    title = suggested.isEmpty() ? "Sem título" : suggested.split("[\\r\\n]", 2)[0].trim();
                }
                if (title.trim().isEmpty()) throw new IOException("O banco contém uma nota sem título.");
                characters += (long) title.length() + body.length() + categories.length();
                if (characters > MAX_CHARACTERS || notes.size() >= MAX_NOTES) {
                    throw new IOException("O banco excede o limite de 10.000 notas ou 5 milhões de caracteres.");
                }
                if (blackNote && rows.isNull(4)) {
                    throw new IOException("Uma nota do BlackNote tem data de modificação inválida.");
                }
                notes.add(blackNote ? new NoteTextFile.Note(title, body, categories, rows.getLong(4))
                        : new NoteTextFile.Note(title, body, categories));
            }
        }
        return notes;
    }
}
