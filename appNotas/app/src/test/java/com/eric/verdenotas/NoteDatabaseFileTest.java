package com.eric.verdenotas;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class NoteDatabaseFileTest {
    @Test
    public void blackNoteRestoresTextDatesAndOptionalCategoriesAndSkipsPrivateOrDeletedNotes() throws IOException {
        Context context = RuntimeEnvironment.getApplication();
        File file = File.createTempFile("blacknote-", ".db", context.getCacheDir());
        try {
            try (SQLiteDatabase source = SQLiteDatabase.openOrCreateDatabase(file, null)) {
                source.execSQL("CREATE TABLE category (category_id INTEGER PRIMARY KEY, "
                        + "category_name TEXT, password TEXT)");
                source.execSQL("CREATE TABLE note (note_id INTEGER PRIMARY KEY, title TEXT, "
                        + "no_title TEXT, content TEXT, category INTEGER, is_deleted BOOLEAN, "
                        + "password TEXT, modifiedTime DATETIME)");
                source.execSQL("INSERT INTO category VALUES (8, 'Estudo', ''), (9, 'Privada', 'locked')");
                source.execSQL("INSERT INTO note VALUES "
                        + "(1, 'Última', '', 'Ação', 8, 'false', NULL, '2026-12-29 18:17:16'),"
                        + "(2, '', 'Linha 1\nLinha 2', 'Linha 1\nLinha 2\n', -1, 0, '', '2026-12-27 10:00:00'),"
                        + "(3, NULL, NULL, 'Sem título original', NULL, 'false', '', '2026-12-28 10:00:00'),"
                        + "(4, 'Lixeira', '', '', 8, 'true', '', '2026-12-27 10:00:00'),"
                        + "(5, 'Protegida', '', '', 8, 'false', 'locked', '2026-12-27 10:00:00'),"
                        + "(6, 'Categoria protegida', '', '', 9, 'false', '', '2026-12-27 10:00:00')");
            }
            try (FileInputStream input = new FileInputStream(file)) {
                List<NoteTextFile.Note> notes = NoteDatabaseFile.read(context, input);
                assertEquals(3, notes.size());
                assertEquals("Linha 1", notes.get(0).title);
                assertEquals("Linha 1\nLinha 2\n", notes.get(0).body);
                assertEquals("", notes.get(0).categories);
                assertEquals("Sem título original", notes.get(1).title);
                assertEquals("Última", notes.get(2).title);
                assertEquals("Ação", notes.get(2).body);
                assertEquals("Estudo", notes.get(2).categories);
                assertEquals("2026-12-29 18:17:16", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
                        .format(new Date(notes.get(2).updatedAt)));
            }
        } finally {
            if (!file.delete()) throw new IOException("Could not remove test database");
        }
    }

    @Test
    public void importsEachValidNoteInDatabaseOrder() throws IOException {
        Context context = RuntimeEnvironment.getApplication();
        File file = File.createTempFile("source-notes-", ".db", context.getCacheDir());
        try {
            try (SQLiteDatabase source = SQLiteDatabase.openOrCreateDatabase(file, null)) {
                source.execSQL("CREATE TABLE notes (id INTEGER, title TEXT, body TEXT, categories TEXT, sort_order INTEGER)");
                source.execSQL("INSERT INTO notes VALUES (1, 'Mais recente', 'dois', 'treino', 2)");
                source.execSQL("INSERT INTO notes VALUES (2, 'Mais antiga', 'um', 'pessoal', 1)");
            }
            try (FileInputStream input = new FileInputStream(file)) {
                List<NoteTextFile.Note> notes = NoteDatabaseFile.read(context, input);
                assertEquals(2, notes.size());
                assertEquals("Mais antiga", notes.get(0).title);
                assertEquals("um", notes.get(0).body);
                assertEquals("Mais recente", notes.get(1).title);
                assertEquals("treino", notes.get(1).categories);
            }
        } finally {
            if (!file.delete()) throw new IOException("Could not remove test database");
        }
    }

    @Test
    public void rejectsUnknownSchemaAndInvalidRecords() throws IOException {
        Context context = RuntimeEnvironment.getApplication();
        File file = File.createTempFile("source-notes-", ".db", context.getCacheDir());
        try {
            try (SQLiteDatabase source = SQLiteDatabase.openOrCreateDatabase(file, null)) {
                source.execSQL("CREATE TABLE notes (title TEXT)");
            }
            try (FileInputStream input = new FileInputStream(file)) {
                assertThrows(IOException.class, () -> NoteDatabaseFile.read(context, input));
            }
            try (SQLiteDatabase source = SQLiteDatabase.openDatabase(file.getPath(), null,
                    SQLiteDatabase.OPEN_READWRITE)) {
                source.execSQL("DROP TABLE notes");
                source.execSQL("CREATE TABLE notes (title TEXT, body TEXT, categories TEXT)");
                source.execSQL("INSERT INTO notes VALUES ('Valida', 'texto', '')");
                source.execSQL("INSERT INTO notes VALUES ('', 'texto', '')");
            }
            try (FileInputStream input = new FileInputStream(file)) {
                assertThrows(IOException.class, () -> NoteDatabaseFile.read(context, input));
            }
            assertThrows(Exception.class, () -> NoteDatabaseFile.read(context,
                    new ByteArrayInputStream("não é um banco".getBytes())));
        } finally {
            if (!file.delete()) throw new IOException("Could not remove test database");
        }
    }
}
