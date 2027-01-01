package com.eric.verdenotas;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowActivity.IntentForResult;
import org.robolectric.shadows.ShadowContentResolver;
import org.robolectric.shadows.ShadowPopupMenu;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class MainActivityTest {
    private ActivityController<MainActivity> controller;
    private MainActivity activity;

    @Before
    public void setUp() {
        RuntimeEnvironment.getApplication().deleteDatabase("notes.db");
        new Instrumentation().setInTouchMode(true);
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        activity = controller.get();
        awaitRecent(0);
    }

    @After
    public void tearDown() {
        controller.pause().stop().destroy();
        RuntimeEnvironment.getApplication().deleteDatabase("notes.db");
    }

    private void loadTestNotes() {
        List<NoteTextFile.Note> notes = LegacyExamples.originals(System.currentTimeMillis());
        Collections.reverse(notes);
        try (NotesDatabase db = new NotesDatabase(activity)) {
            db.importNotes(notes);
        }
        activity.onTransferFinished("Atualizado", true, true);
        awaitRecent(notes.size());
    }

    private void awaitRecent(int count) {
        await(() -> findByText(root(), "RECENTES  ·  " + count) != null);
        shadowOf(Looper.getMainLooper()).idle();
    }

    private void newRegularNote() {
        clickText("+");
        clickText("Nova nota");
    }

    @Test
    @Config(qualifiers = "w360dp-h720dp-mdpi")
    public void creationMenuStacksWorkoutAbovePlusAndBothDraftsUseLocalDate() {
        String today = new SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(new Date());
        String category = "Academia " + today.substring(6);
        clickText("+");
        shadowOf(Looper.getMainLooper()).idle();
        TextView workout = (TextView) findByDescription(root(), "Nova nota de academia");
        assertTrue(workout.isShown());
        assertNotNull(workout.getCompoundDrawablesRelative()[2]);
        assertTrue(workout.getBottom() < findByText(root(), "×").getTop());
        assertNull(findByHint(root(), "Dê um título à sua nota"));
        activity.onBackPressed();
        assertNotNull(findByText(root(), "+"));

        newRegularNote();
        assertEquals(today, ((EditText) findByHint(root(), "Dê um título à sua nota")).getText().toString());
        assertNull(findByText(root(), category));
        activity.onBackPressed();
        awaitRecent(0);
        clickText("+");
        clickDescription("Nova nota de academia");
        assertEquals(today, ((EditText) findByHint(root(), "Dê um título à sua nota")).getText().toString());
        assertNotNull(findByText(root(), category));
        clickText("Salvar");
        awaitRecent(1);
        clickText(today);
        assertNotNull(findByText(root(), category));
        try (NotesDatabase db = new NotesDatabase(activity)) {
            assertEquals(1, db.listCategories().size());
            assertTrue(db.listCategories().contains(category));
        }
    }

    @Test
    public void workoutReusesExistingSpellingAndSwitchesCategoryAtNewYear() {
        createCategory("ACADEMIA 2026");
        Calendar day = new GregorianCalendar(2026, Calendar.DECEMBER, 31, 23, 59);
        activity.openNewNote(true, day);
        assertNotNull(findByText(root(), "31/12/2026"));
        assertNotNull(findByText(root(), "ACADEMIA 2026"));
        activity.onBackPressed();
        awaitRecent(0);
        day.add(Calendar.MINUTE, 1);
        activity.openNewNote(true, day);
        assertNotNull(findByText(root(), "01/01/2027"));
        assertNotNull(findByText(root(), "Academia 2027"));
        assertNull(findByText(root(), "ACADEMIA 2026"));
        activity.onBackPressed();
        awaitRecent(0);
        try (NotesDatabase db = new NotesDatabase(activity)) {
            assertEquals(2, db.listCategories().size());
        }
    }

    @Test
    public void createEditAndDeleteNote() {
        newRegularNote();
        ((EditText) findByHint(root(), "Dê um título à sua nota")).setText("Minha nota");
        ((EditText) findByHint(root(), "Escreva seus pensamentos aqui...")).setText("Texto inicial");
        createCategory("pessoal");
        selectCategories("pessoal");
        clickText("Salvar");
        awaitRecent(1);
        assertNotNull(findByText(root(), "Minha nota"));
        assertNotNull(findByText(root(), "pessoal"));
        assertNotNull(findByText(root(), "Texto inicial"));

        clickText("Minha nota");
        ((EditText) findByHint(root(), "Dê um título à sua nota")).setText("Nota editada");
        clickText("Salvar");
        awaitRecent(1);
        assertNull(findByText(root(), "Minha nota"));
        View preview = (View) findByText(root(), "Nota editada").getParent();
        assertTrue(preview.performLongClick());
        PopupMenu popup = ShadowPopupMenu.getLatestPopupMenu();
        assertEquals("Excluir nota", popup.getMenu().getItem(0).getTitle().toString());
        popup.dismiss();
        assertNotNull(findByText(root(), "Nota editada"));
        deletePreview(preview);
        assertNull(findByText(root(), "Nota editada"));
        assertNotNull(findByText(root(), "Nenhuma nota ainda. Toque em + para criar."));
    }

    @Test
    public void requiresTitleAndConfirmsDiscard() {
        newRegularNote();
        EditText title = (EditText) findByHint(root(), "Dê um título à sua nota");
        title.setText("");
        clickText("Salvar");
        assertNotNull(title.getError());
        title.setText("Rascunho");
        activity.onBackPressed();
        AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestAlertDialog();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertNotNull(findByHint(root(), "Dê um título à sua nota"));
    }

    @Test
    public void exportThenImportMultipleDocumentsUsingAndroidPicker() throws Exception {
        createCategory("pessoal");
        newRegularNote();
        ((EditText) findByHint(root(), "Dê um título à sua nota")).setText("Minhas ideias");
        selectCategories("pessoal");
        ((EditText) findByHint(root(), "Escreva seus pensamentos aqui...")).setText("Texto\nfinal");
        clickText("Salvar");
        clickDescription("Exportar notas");
        AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestAlertDialog();
        dialog.getListView().performItemClick(dialog.getListView().getChildAt(0), 0, 0);
        shadowOf(Looper.getMainLooper()).idle();
        IntentForResult exportPicker = shadowOf(activity).getNextStartedActivityForResult();
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, exportPicker.intent.getAction());
        assertEquals("text/plain", exportPicker.intent.getType());
        assertEquals("Minhas ideias.txt", exportPicker.intent.getStringExtra(Intent.EXTRA_TITLE));

        Uri exportedUri = Uri.parse("content://test.documents/Minhas%20ideias.txt");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        shadowOf(activity.getContentResolver()).registerOutputStream(exportedUri, output);
        activity.onActivityResult(exportPicker.requestCode, Activity.RESULT_OK,
                new Intent().setData(exportedUri));
        TransferFragment transfer = (TransferFragment) activity.getFragmentManager()
                .findFragmentByTag("transfer");
        await(() -> !transfer.isRunning());
        assertTrue(output.size() > 0);

        chooseImport(0);
        IntentForResult importPicker = shadowOf(activity).getNextStartedActivityForResult();
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, importPicker.intent.getAction());
        assertTrue(importPicker.intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false));
        Uri plainUri = Uri.parse("content://test.documents/Outra.txt");
        ShadowContentResolver.registerProviderInternal("test.documents", new TestDocumentsProvider());
        shadowOf(activity.getContentResolver()).registerInputStream(exportedUri,
                new ByteArrayInputStream(output.toByteArray()));
        shadowOf(activity.getContentResolver()).registerInputStream(plainUri,
                new ByteArrayInputStream("Outra nota".getBytes(StandardCharsets.UTF_8)));
        ClipData selection = ClipData.newRawUri("notas", exportedUri);
        selection.addItem(new ClipData.Item(plainUri));
        Intent selectedFiles = new Intent();
        selectedFiles.setClipData(selection);
        activity.onActivityResult(importPicker.requestCode, Activity.RESULT_OK, selectedFiles);
        await(() -> !transfer.isRunning());

        try (NotesDatabase db = new NotesDatabase(activity);
             Cursor cursor = db.list()) {
            assertEquals(3, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            assertEquals("Outra", cursor.getString(cursor.getColumnIndexOrThrow("title")));
            assertEquals("Outra nota", cursor.getString(cursor.getColumnIndexOrThrow("body")));
            assertTrue(cursor.moveToNext());
            assertEquals("Minhas ideias", cursor.getString(cursor.getColumnIndexOrThrow("title")));
            assertEquals("pessoal", cursor.getString(cursor.getColumnIndexOrThrow("categories")));
            assertEquals("Texto\nfinal", cursor.getString(cursor.getColumnIndexOrThrow("body")));
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    public void noteBodyFillsRemainingViewportAndLongTextCanScroll() {
        loadTestNotes();
        clickText("Leitura");
        shadowOf(Looper.getMainLooper()).idle();
        assertNull(findByText(root(), "Exportar TXT para o Drive"));
        assertNull(findByText(root(), "Excluir nota"));
        EditText body = (EditText) findByHint(root(), "Escreva seus pensamentos aqui...");
        ScrollView scroll = (ScrollView) body.getParent().getParent();
        assertTrue(body.getHeight() > 220);
        assertEquals(scroll.getHeight() - 12, body.getBottom());
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 100; i++) longText.append("Linha ").append(i).append('\n');
        body.setText(longText);
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(scroll.canScrollVertically(1) || body.canScrollVertically(1));
    }

    @Test
    public void exportAllIncludesHiddenNotesAndRestoresOriginalOrder() throws Exception {
        loadTestNotes();
        applyWorkoutFilter(2);
        assertNotNull(findByText(root(), "RECENTES  ·  2"));
        clickDescription("Exportar notas");
        AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestAlertDialog();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        IntentForResult picker = shadowOf(activity).getNextStartedActivityForResult();
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, picker.intent.getAction());
        assertEquals("text/plain", picker.intent.getType());
        assertEquals("Todas as notas.txt", picker.intent.getStringExtra(Intent.EXTRA_TITLE));
        Uri uri = Uri.parse("content://test.documents/backup.txt");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        shadowOf(activity.getContentResolver()).registerOutputStream(uri, output);
        activity.onActivityResult(picker.requestCode, Activity.RESULT_OK, new Intent().setData(uri));
        TransferFragment transfer = (TransferFragment) activity.getFragmentManager()
                .findFragmentByTag("transfer");
        await(() -> !transfer.isRunning());
        String backup = output.toString("UTF-8");
        assertTrue(backup.contains("Treino C"));
        assertTrue(backup.contains("Um dia sem pressa"));

        try (NotesDatabase db = new NotesDatabase(activity)) {
            db.getWritableDatabase().delete("notes", null, null);
            db.getWritableDatabase().delete("categories", null, null);
        }
        activity.onTransferFinished("Atualizado", true, true);
        awaitRecent(0);
        ShadowContentResolver.registerProviderInternal("test.documents", new TestDocumentsProvider());
        shadowOf(activity.getContentResolver()).registerInputStream(uri,
                new ByteArrayInputStream(output.toByteArray()));
        chooseImport(0);
        picker = shadowOf(activity).getNextStartedActivityForResult();
        activity.onActivityResult(picker.requestCode, Activity.RESULT_OK, new Intent().setData(uri));
        await(() -> !transfer.isRunning());
        try (NotesDatabase db = new NotesDatabase(activity); Cursor notes = db.list()) {
            assertEquals(24, notes.getCount());
            assertTrue(notes.moveToFirst());
            assertEquals("Treino C", notes.getString(notes.getColumnIndexOrThrow("title")));
            assertTrue(notes.moveToLast());
            assertEquals("Um dia sem pressa", notes.getString(notes.getColumnIndexOrThrow("title")));
        }
        awaitRecent(2);
    }

    @Test
    public void freshInstallHasNoNotesOrCategoriesAndCannotStartExport() {
        assertNotNull(findByText(root(), "Nenhuma nota ainda. Toque em + para criar."));
        clickDescription("Exportar notas");
        assertNull(shadowOf(activity).getNextStartedActivityForResult());
        assertNull(ShadowAlertDialog.getLatestAlertDialog());
        clickText("+ Categoria");
        assertNotNull(findByText(root(), "Nenhuma categoria cadastrada."));
    }

    @Test
    public void deletingAFilteredPreviewRemovesOnlyThePressedNoteWithoutConfirmation() {
        loadTestNotes();
        applyWorkoutFilter(2);
        deletePreview((View) findByText(root(), "Revisão do treino C").getParent());
        assertNull(findByText(root(), "Revisão do treino C"));
        assertNotNull(findByText(root(), "Treino C"));
        assertNotNull(findByText(root(), "RECENTES  ·  1"));
        try (NotesDatabase db = new NotesDatabase(activity); Cursor notes = db.list()) {
            assertEquals(23, notes.getCount());
        }
    }

    private void deletePreview(View preview) {
        assertTrue(preview.performLongClick());
        PopupMenu popup = ShadowPopupMenu.getLatestPopupMenu();
        assertTrue(popup.getMenu().performIdentifierAction(popup.getMenu().getItem(0).getItemId(), 0));
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void failedMultiFileImportDoesNotImportAnyNote() throws Exception {
        ShadowContentResolver.registerProviderInternal("test.documents", new TestDocumentsProvider());
        Uri valid = Uri.parse("content://test.documents/Valida.txt");
        Uri invalid = Uri.parse("content://test.documents/Invalida.txt");
        shadowOf(activity.getContentResolver()).registerInputStream(valid,
                new ByteArrayInputStream("conteúdo".getBytes(StandardCharsets.UTF_8)));
        shadowOf(activity.getContentResolver()).registerInputStream(invalid,
                new ByteArrayInputStream(new byte[]{(byte) 0xff}));
        chooseImport(0);
        IntentForResult picker = shadowOf(activity).getNextStartedActivityForResult();
        ClipData selection = ClipData.newRawUri("notas", valid);
        selection.addItem(new ClipData.Item(invalid));
        Intent result = new Intent();
        result.setClipData(selection);
        activity.onActivityResult(picker.requestCode, Activity.RESULT_OK, result);
        TransferFragment transfer = (TransferFragment) activity.getFragmentManager()
                .findFragmentByTag("transfer");
        await(() -> !transfer.isRunning());
        try (NotesDatabase db = new NotesDatabase(activity); Cursor cursor = db.list()) {
            assertEquals(0, cursor.getCount());
        }
        assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
    }

    @Test
    public void categoriesFilterRequiresEverySelectedCategory() {
        loadTestNotes();
        assertNotNull(findByText(root(), "RECENTES  ·  24"));
        applyWorkoutFilter(2);
        assertNotNull(findByText(root(), "Treino C"));
        assertNotNull(findByText(root(), "Revisão do treino C"));
        assertNull(findByText(root(), "Diário da academia"));
        assertNull(findByText(root(), "Agenda de treinos"));
        assertNotNull(findByText(root(), "RECENTES  ·  2"));
    }

    @Test
    @Config(qualifiers = "w360dp-h720dp-mdpi")
    public void filteredPagingContinuesAfterDeletingFromTheFirstPage() {
        loadTestNotes();
        List<NoteTextFile.Note> notes = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            notes.add(new NoteTextFile.Note("Treino " + i, "", "academia 2026, Modelo ABC, Treino de perna"));
            notes.add(new NoteTextFile.Note("Outra " + i, "", "Academia 2026, Modelo ABC"));
        }
        try (NotesDatabase db = new NotesDatabase(activity)) {
            db.importNotes(notes);
        }
        applyWorkoutFilter(14);
        View first = (View) findByText(root(), "Treino 12").getParent();
        GridView grid = (GridView) first.getParent();
        assertEquals(12, grid.getCount());
        deletePreview(first);
        awaitRecent(13);
        scrollToLoadedEnd(grid);
        await(() -> grid.getCount() == 13);
        scrollToLoadedEnd(grid);
        assertNotNull(findByText(root(), "Treino C"));
        assertNotNull(findByText(root(), "Revisão do treino C"));
        assertNotNull(findByText(root(), "RECENTES  ·  13"));
    }

    private void applyWorkoutFilter(int matches) {
        clickText("Categorias");
        AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestAlertDialog();
        ListView choices = dialog.getListView();
        for (int i = 0; i < choices.getCount(); i++) {
            String name = choices.getItemAtPosition(i).toString();
            if (name.equals("Academia 2026") || name.equals("Treino de perna") || name.equals("Modelo ABC")) {
                choices.performItemClick(choices.getChildAt(i), i, choices.getItemIdAtPosition(i));
            }
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        awaitRecent(matches);
    }

    @Test
    public void editorSelectsRegisteredCategoriesAndCancellingPreservesSelection() {
        createCategory("Academia");
        createCategory("Treino");
        newRegularNote();
        ((EditText) findByHint(root(), "Dê um título à sua nota")).setText("Perna");
        selectCategories("Treino", "Academia");
        clickText("Salvar");
        awaitRecent(1);
        clickText("Perna");
        AlertDialog dialog = openCategoryPicker();
        ListView choices = dialog.getListView();
        assertTrue(choices.isItemChecked(0));
        assertTrue(choices.isItemChecked(1));
        choices.performItemClick(choices.getChildAt(0), 0, 0);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertNotNull(findByText(root(), "Academia, Treino"));
        selectCategories("Treino");
        clickText("Salvar");
        awaitRecent(1);
        assertNotNull(findByText(root(), "Academia"));
        assertNull(findByText(root(), "Academia, Treino"));
    }

    private void createCategory(String name) {
        clickText("+ Categoria");
        ((EditText) findByHint(root(), "Nome da categoria")).setText(name);
        clickText("Criar categoria");
        assertNotNull(findByText(root(), name));
        clickText("‹ Voltar");
    }

    private AlertDialog openCategoryPicker() {
        clickText("Selecionar");
        shadowOf(Looper.getMainLooper()).idle();
        return (AlertDialog) ShadowAlertDialog.getLatestAlertDialog();
    }

    private void selectCategories(String... names) {
        AlertDialog dialog = openCategoryPicker();
        ListView choices = dialog.getListView();
        for (String name : names) {
            int position = 0;
            while (position < choices.getCount() && !name.equals(choices.getItemAtPosition(position))) position++;
            assertTrue("Missing category: " + name, position < choices.getCount());
            choices.performItemClick(choices.getChildAt(position), position, choices.getItemIdAtPosition(position));
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void exportIconOffersSavedNotes() {
        try (NotesDatabase db = new NotesDatabase(activity)) {
            db.save(0, "Teste", "texto", "");
        }
        activity.onTransferFinished("Atualizado", true, true);
        clickDescription("Exportar notas");
        AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestAlertDialog();
        dialog.getListView().performItemClick(dialog.getListView().getChildAt(0), 0, 0);
        shadowOf(Looper.getMainLooper()).idle();
        IntentForResult picker = shadowOf(activity).getNextStartedActivityForResult();
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, picker.intent.getAction());
        assertEquals("Teste.txt", picker.intent.getStringExtra(Intent.EXTRA_TITLE));
    }

    @Test
    public void importsEachDatabaseRecordWithoutReplacingExistingNotes() throws Exception {
        try (NotesDatabase db = new NotesDatabase(activity)) {
            db.save(0, "Existente", "preservada", "");
        }
        File sourceFile = File.createTempFile("test-import-", ".db", activity.getCacheDir());
        byte[] source;
        try {
            try (SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(sourceFile, null)) {
                db.execSQL("CREATE TABLE notes (id INTEGER, title TEXT, body TEXT, categories TEXT)");
                db.execSQL("INSERT INTO notes VALUES (1, 'Importada 1', 'conteúdo 1', 'Academia')");
                db.execSQL("INSERT INTO notes VALUES (2, 'Importada 2', 'conteúdo 2', 'Trabalho')");
            }
            source = Files.readAllBytes(sourceFile.toPath());
        } finally {
            assertTrue(sourceFile.delete());
        }
        Uri uri = Uri.parse("content://test.documents/backup.db");
        shadowOf(activity.getContentResolver()).registerInputStream(uri, new ByteArrayInputStream(source));
        chooseImport(1);
        AlertDialog confirm = (AlertDialog) ShadowAlertDialog.getLatestAlertDialog();
        confirm.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        IntentForResult picker = shadowOf(activity).getNextStartedActivityForResult();
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, picker.intent.getAction());
        activity.onActivityResult(picker.requestCode, Activity.RESULT_OK, new Intent().setData(uri));
        TransferFragment transfer = (TransferFragment) activity.getFragmentManager()
                .findFragmentByTag("transfer");
        await(() -> !transfer.isRunning());
        try (NotesDatabase db = new NotesDatabase(activity); Cursor cursor = db.list()) {
            assertEquals(3, cursor.getCount());
            assertTrue(db.listCategories().contains("Academia"));
            assertTrue(db.listCategories().contains("Trabalho"));
            assertTrue(cursor.moveToFirst());
            assertEquals("Importada 2", cursor.getString(cursor.getColumnIndexOrThrow("title")));
            assertEquals("Trabalho", cursor.getString(cursor.getColumnIndexOrThrow("categories")));
            assertTrue(cursor.moveToNext());
            assertEquals("Importada 1", cursor.getString(cursor.getColumnIndexOrThrow("title")));
            assertTrue(cursor.moveToNext());
            assertEquals("Existente", cursor.getString(cursor.getColumnIndexOrThrow("title")));
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h720dp-mdpi")
    public void samplePreviewsUseTwoSquareColumnsAndScrollToTheLastRow() {
        loadTestNotes();
        shadowOf(Looper.getMainLooper()).idle();
        View root = root();
        View importButton = findByDescription(root, "Importar notas");
        View exportButton = findByDescription(root, "Exportar notas");
        assertTrue(exportButton.getLeft() - importButton.getRight()
                >= Math.round(12 * activity.getResources().getDisplayMetrics().density));
        View left = (View) findByText(root, "Treino C").getParent();
        View right = (View) findByText(root, "Feira de sábado").getParent();
        assertTrue(left.getWidth() > 0);
        assertEquals(left.getWidth(), left.getHeight());
        assertEquals(right.getWidth(), right.getHeight());
        assertTrue(left.getRight() < right.getLeft());
        assertEquals(left.getTop(), right.getTop());
        GridView grid = (GridView) left.getParent();
        assertEquals(12, grid.getCount());
        assertNull(findByText(root, "Um dia sem pressa"));
        scrollToLoadedEnd(grid);
        await(() -> grid.getCount() == 24);
        scrollToLoadedEnd(grid);
        View last = findByText(root, "Um dia sem pressa");
        assertNotNull(last);
        Rect bounds = new Rect();
        last.getDrawingRect(bounds);
        grid.offsetDescendantRectToMyCoords(last, bounds);
        assertTrue(bounds.top >= 0);
        assertTrue(bounds.bottom <= grid.getHeight());
        clickText("Um dia sem pressa");
        assertNotNull(findByText(root(), "Editar nota"));
    }

    @Test
    @Config(qualifiers = "w360dp-h720dp-mdpi")
    public void scrollingLargeLibraryLoadsTwelveAtATimeAndOpensFullLastNote() {
        String longBody = "Conteúdo completo. ".repeat(200);
        List<NoteTextFile.Note> notes = new ArrayList<>();
        for (int i = 1; i <= 337; i++) {
            notes.add(new NoteTextFile.Note("Nota " + i, i == 1 ? longBody : "Texto " + i, ""));
        }
        try (NotesDatabase db = new NotesDatabase(activity)) {
            db.importNotes(notes);
            activity.onTransferFinished("Atualizado", true, true);
            awaitRecent(337);
            GridView grid = (GridView) findByText(root(), "Nota 337").getParent().getParent();
            assertEquals(12, grid.getCount());
            for (int loaded = 12; loaded < 337; loaded += 12) {
                int next = Math.min(loaded + 12, 337);
                scrollToLoadedEnd(grid);
                await(() -> grid.getCount() >= next);
                assertEquals(next, grid.getCount());
            }
            try (Cursor cursor = db.list()) {
                while (cursor.moveToNext()) {
                    assertEquals(cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                            grid.getItemIdAtPosition(cursor.getPosition()));
                }
            }
            scrollToLoadedEnd(grid);
            assertTrue(grid.getChildCount() < 12);
            assertNull(findByText(root(), longBody));
            clickText("Nota 1");
            assertNotNull(findByText(root(), longBody));
        }
    }

    private void scrollToLoadedEnd(GridView grid) {
        shadowOf(Looper.getMainLooper()).idle();
        int last = grid.getCount() - 1;
        for (int i = 0; i < 10 && grid.getLastVisiblePosition() < last; i++) {
            grid.scrollListBy(grid.getHeight() / 2);
        }
        assertEquals(last, grid.getLastVisiblePosition());
        shadowOf(Looper.getMainLooper()).idle();
    }

    private void chooseImport(int option) {
        clickDescription("Importar notas");
        AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestAlertDialog();
        dialog.getListView().performItemClick(dialog.getListView().getChildAt(option), option, option);
        shadowOf(Looper.getMainLooper()).idle();
    }

    private void clickDescription(String description) {
        View view = findByDescription(root(), description);
        assertNotNull("Missing: " + description, view);
        view.performClick();
    }

    private View findByDescription(View view, String description) {
        if (description.contentEquals(view.getContentDescription() == null
                ? "" : view.getContentDescription())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByDescription(group.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void await(BooleanSupplier done) {
        long deadline = System.nanoTime() + 10_000_000_000L;
        while (!done.getAsBoolean() && System.nanoTime() < deadline) {
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue("A atualização não terminou", done.getAsBoolean());
    }

    public static final class TestDocumentsProvider extends ContentProvider {
        @Override public boolean onCreate() { return true; }
        @Override public Cursor query(Uri uri, String[] projection, String selection,
                                      String[] args, String order) {
            MatrixCursor cursor = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME});
            cursor.addRow(new Object[]{uri.getLastPathSegment()});
            return cursor;
        }
        @Override public String getType(Uri uri) { return "text/plain"; }
        @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
        @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
        @Override public int update(Uri uri, ContentValues values, String selection, String[] args) {
            throw new UnsupportedOperationException();
        }
    }

    private View root() {
        return activity.getWindow().getDecorView();
    }

    private void clickText(String text) {
        View view = findByText(root(), text);
        assertNotNull("Missing: " + text, view);
        while (view != null && !view.isClickable()) {
            view = view.getParent() instanceof View ? (View) view.getParent() : null;
        }
        assertNotNull("Not clickable: " + text, view);
        view.performClick();
    }

    private View findByText(View view, String text) {
        if (view.getVisibility() == View.GONE) return null;
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private View findByHint(View view, String hint) {
        if (view instanceof EditText && hint.contentEquals(((EditText) view).getHint())) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByHint(group.getChildAt(i), hint);
                if (found != null) return found;
            }
        }
        return null;
    }
}
