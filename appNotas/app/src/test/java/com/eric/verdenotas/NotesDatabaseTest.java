package com.eric.verdenotas;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Set;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class NotesDatabaseTest {
    private Context context;
    private NotesDatabase database;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.deleteDatabase("notes.db");
        database = new NotesDatabase(context);
    }

    @After
    public void tearDown() {
        database.close();
        context.deleteDatabase("notes.db");
    }

    @Test
    public void notesPersistAndEditsMoveToTopEvenWithEqualTimestamps() {
        database.createCategory("ideias");
        database.createCategory("pessoal");
        database.createCategory("trabalho");
        database.save(0, "Primeira", "Texto", "pessoal, ideias");
        database.save(0, "Segunda", "", "");
        long firstId;
        try (Cursor cursor = database.list()) {
            assertEquals(2, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            assertEquals("Segunda", cursor.getString(cursor.getColumnIndexOrThrow("title")));
            assertTrue(cursor.moveToNext());
            firstId = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
        }
        database.save(firstId, "Editada", "Novo texto", "trabalho");
        database.getWritableDatabase().execSQL("UPDATE notes SET updated_at = 1");
        database.close();
        database = new NotesDatabase(context);

        try (Cursor cursor = database.list()) {
            assertTrue(cursor.moveToFirst());
            assertEquals(firstId, cursor.getLong(cursor.getColumnIndexOrThrow("id")));
            assertEquals("Editada", cursor.getString(cursor.getColumnIndexOrThrow("title")));
            assertEquals("Novo texto", cursor.getString(cursor.getColumnIndexOrThrow("body")));
            assertEquals("trabalho", cursor.getString(cursor.getColumnIndexOrThrow("categories")));
        }
        database.delete(firstId);
        try (Cursor cursor = database.find(firstId)) {
            assertFalse(cursor.moveToFirst());
        }
        try (Cursor cursor = database.list()) {
            assertEquals(1, cursor.getCount());
        }
    }

    @Test
    public void migrationKeepsOldNotesAndRegistersExistingCategoriesOnlyOnce() {
        try (SQLiteDatabase old = context.openOrCreateDatabase("notes.db", Context.MODE_PRIVATE, null)) {
            old.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY, title TEXT, body TEXT, "
                    + "categories TEXT, updated_at INTEGER, sort_order INTEGER)");
            old.execSQL("INSERT INTO notes VALUES (7, 'Ideias', 'conteúdo', 'Saúde, Estudo', 100, 1)");
            old.execSQL("INSERT INTO notes VALUES (9, 'Planos', '', ' SAÚDE, , Trabalho', 200, 2)");
            old.setVersion(1);
        }
        assertEquals(3, database.listCategories().size());
        assertTrue(database.listCategories().containsAll(Arrays.asList("saúde", "estudo", "Trabalho")));
        try (Cursor notes = database.list()) {
            assertEquals(2, notes.getCount());
            assertTrue(notes.moveToFirst());
            assertEquals(9, notes.getLong(notes.getColumnIndexOrThrow("id")));
            assertTrue(notes.moveToNext());
            assertEquals("conteúdo", notes.getString(notes.getColumnIndexOrThrow("body")));
            assertEquals("Saúde, Estudo", notes.getString(notes.getColumnIndexOrThrow("categories")));
        }
    }

    @Test
    public void upgradeFromBeforeTheExamplesDoesNotAddAny() {
        try (SQLiteDatabase old = context.openOrCreateDatabase("notes.db", Context.MODE_PRIVATE, null)) {
            old.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY, title TEXT, body TEXT, "
                    + "categories TEXT, updated_at INTEGER, sort_order INTEGER)");
            old.execSQL("CREATE TABLE categories (name TEXT NOT NULL PRIMARY KEY)");
            old.execSQL("INSERT INTO categories VALUES ('TRABALHO')");
            old.execSQL("INSERT INTO notes VALUES (42, 'Minha nota', 'Texto original', 'TRABALHO', 1700000000000, 1)");
            old.setVersion(2);
        }
        assertEquals(1, database.listCategories().size());
        assertTrue(database.listCategories().contains("Trabalho"));
        try (Cursor notes = database.list()) {
            assertEquals(1, notes.getCount());
            assertTrue(notes.moveToFirst());
            assertEquals(42, notes.getLong(notes.getColumnIndexOrThrow("id")));
            assertEquals("Texto original", notes.getString(notes.getColumnIndexOrThrow("body")));
        }
    }

    private void createLegacyLibrary() {
        try (SQLiteDatabase old = context.openOrCreateDatabase("notes.db", Context.MODE_PRIVATE, null)) {
            old.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, body TEXT, "
                    + "categories TEXT, updated_at INTEGER, sort_order INTEGER)");
            old.execSQL("CREATE INDEX notes_by_recency ON notes(sort_order DESC)");
            old.execSQL("CREATE TABLE categories (name TEXT NOT NULL PRIMARY KEY)");
            for (String name : Arrays.asList("Academia 2026", "Exemplos", "Modelo ABC", "Treino de perna",
                    "Pessoal", "Trabalho", "Estudos")) {
                old.execSQL("INSERT INTO categories VALUES (?)", new Object[]{name});
            }
            int order = 0;
            for (NoteTextFile.Note note : LegacyExamples.originals(1700000000000L)) {
                old.execSQL("INSERT INTO notes (title, body, categories, updated_at, sort_order) "
                                + "VALUES (?, ?, ?, ?, ?)",
                        new Object[]{note.title, note.body, note.categories, note.updatedAt, order--});
            }
            old.setVersion(4);
        }
    }

    @Test
    public void upgradeCleansTheOldTestLibraryOnlyOnce() {
        createLegacyLibrary();
        assertEquals(0, database.countNotes());
        assertTrue(database.listCategories().isEmpty());
        database.importNotes(LegacyExamples.originals(1700000000000L));
        database.close();
        database = new NotesDatabase(context);
        assertEquals(24, database.countNotes());
    }

    @Test
    public void cleanupKeepsUserNotesEditedExamplesImportedCopiesAndTheirCategories() {
        createLegacyLibrary();
        try (SQLiteDatabase old = context.openOrCreateDatabase("notes.db", Context.MODE_PRIVATE, null)) {
            old.execSQL("DELETE FROM notes WHERE id = 24");
            old.execSQL("UPDATE notes SET body = 'Minha edição', sort_order = 1 WHERE id = 2");
            old.execSQL("INSERT INTO categories VALUES ('Viagem')");
            old.execSQL("INSERT INTO notes VALUES (25, 'Treino C', 'Meu texto', 'trabalho', 123, 2)");
            old.execSQL("INSERT INTO notes SELECT 26, title, body, categories, updated_at, 3 "
                    + "FROM notes WHERE id = 1");
        }
        try (Cursor notes = database.list()) {
            assertEquals(3, notes.getCount());
            assertTrue(notes.moveToNext());
            assertEquals(26, notes.getLong(notes.getColumnIndexOrThrow("id")));
            assertTrue(notes.moveToNext());
            assertEquals("Meu texto", notes.getString(notes.getColumnIndexOrThrow("body")));
            assertTrue(notes.moveToNext());
            assertEquals("Minha edição", notes.getString(notes.getColumnIndexOrThrow("body")));
        }
        Set<String> categories = database.listCategories();
        assertTrue(categories.containsAll(Arrays.asList("Exemplos", "Academia 2026", "Modelo ABC",
                "Treino de perna", "Pessoal", "Trabalho", "Viagem")));
        assertFalse(categories.contains("Estudos"));
    }

    @Test
    public void upgradeFromVersionThreeKeepsOnlyExistingNotesAndPaginatesByRecency() {
        try (SQLiteDatabase old = context.openOrCreateDatabase("notes.db", Context.MODE_PRIVATE, null)) {
            old.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY, title TEXT, body TEXT, "
                    + "categories TEXT, updated_at INTEGER, sort_order INTEGER)");
            old.execSQL("CREATE TABLE categories (name TEXT NOT NULL PRIMARY KEY)");
            old.execSQL("INSERT INTO categories VALUES ('Pessoal')");
            for (int i = 1; i <= 13; i++) {
                old.execSQL("INSERT INTO notes VALUES (?, ?, 'Texto original', 'Pessoal', 100, ?)",
                        new Object[]{i, "Nota " + i, 14 - i});
            }
            old.setVersion(3);
        }
        assertEquals(13, database.countNotes());
        try (Cursor first = database.previews(0, null); Cursor last = database.previews(12, null)) {
            assertEquals(12, first.getCount());
            assertTrue(first.moveToFirst());
            assertEquals("Nota 1", first.getString(first.getColumnIndexOrThrow("title")));
            assertEquals(1, last.getCount());
            assertTrue(last.moveToFirst());
            assertEquals("Nota 13", last.getString(last.getColumnIndexOrThrow("title")));
            assertEquals("Texto original", last.getString(last.getColumnIndexOrThrow("body")));
        }
        assertTrue(database.listCategories().contains("Pessoal"));
    }

    @Test
    public void categoriesMustExistBeforeUseAndOutliveTheirNotes() {
        assertThrows(SQLiteException.class, () -> database.save(0, "Teste", "", "Saúde"));
        assertThrows(IllegalArgumentException.class, () -> database.createCategory("  "));
        assertThrows(IllegalArgumentException.class, () -> database.createCategory("um, dois"));
        database.createCategory(" Saúde ");
        assertThrows(IllegalArgumentException.class, () -> database.createCategory("SAÚDE"));
        database.save(0, "Teste", "", "Saúde");
        try (Cursor notes = database.list()) {
            assertTrue(notes.moveToFirst());
            database.delete(notes.getLong(notes.getColumnIndexOrThrow("id")));
        }
        database.close();
        database = new NotesDatabase(context);
        assertTrue(database.listCategories().contains("Saúde"));
    }

    @Test
    public void updatingOrDeletingMissingNoteReportsFailure() {
        try {
            database.save(123, "Título", "", "");
            fail("Updating a missing note must fail");
        } catch (SQLiteException expected) {
            // Expected.
        }
        try {
            database.delete(123);
            fail("Deleting a missing note must fail");
        } catch (SQLiteException expected) {
            // Expected.
        }
    }

    @Test
    public void importIsAtomicWhenSavingOneOfTheNotesFails() {
        Set<String> before = database.listCategories();
        try {
            database.importNotes(Arrays.asList(
                    new NoteTextFile.Note("Válida", "texto", "Viagem"),
                    new NoteTextFile.Note("Inválida", null, "")));
            fail("Importing an invalid note must fail");
        } catch (SQLiteException expected) {
            assertEquals(before, database.listCategories());
            try (Cursor cursor = database.list()) {
                assertEquals(0, cursor.getCount());
            }
        }
    }
}
