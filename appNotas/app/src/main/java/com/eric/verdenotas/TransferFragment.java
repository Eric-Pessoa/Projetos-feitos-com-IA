package com.eric.verdenotas;

import android.app.Fragment;
import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteException;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.Log;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public final class TransferFragment extends Fragment {
    interface Listener {
        void onTransferFinished(String message, boolean imported, boolean success);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Listener listener;
    private boolean running;
    private String result;
    private boolean resultImported;
    private boolean resultSuccess;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        setRetainInstance(true);
    }

    void attachListener(Listener listener) {
        this.listener = listener;
        deliverResult();
    }

    void detachListener() {
        listener = null;
    }

    boolean isRunning() {
        return running;
    }

    private static NoteTextFile.Note currentNote(Cursor cursor) {
        return new NoteTextFile.Note(
                cursor.getString(cursor.getColumnIndexOrThrow("title")),
                cursor.getString(cursor.getColumnIndexOrThrow("body")),
                cursor.getString(cursor.getColumnIndexOrThrow("categories")),
                cursor.getLong(cursor.getColumnIndexOrThrow("updated_at")));
    }

    private static OutputStream openDestination(Context context, Uri uri) throws IOException {
        OutputStream output = context.getContentResolver().openOutputStream(uri, "wt");
        if (output == null) throw new IOException("O destino não está disponível.");
        return new BufferedOutputStream(output);
    }

    void exportAll(Uri uri) {
        Context context = getActivity().getApplicationContext();
        start(() -> {
            try (NotesDatabase database = new NotesDatabase(context);
                 Cursor cursor = database.list()) {
                int count = cursor.getCount();
                if (count == 0) throw new IOException("Não há notas para exportar.");
                try (OutputStream output = openDestination(context, uri)) {
                    NoteTextFile.writeCollectionHeader(output, count);
                    while (cursor.moveToNext()) {
                        NoteTextFile.writeCollectionEntry(output, currentNote(cursor));
                    }
                }
                return count == 1 ? "1 nota exportada em TXT." : count + " notas exportadas em TXT.";
            }
        }, false);
    }

    void exportNote(Uri uri, long id) {
        Context context = getActivity().getApplicationContext();
        start(() -> {
            try (NotesDatabase database = new NotesDatabase(context);
                 Cursor cursor = database.find(id)) {
                if (!cursor.moveToFirst()) throw new IOException("Nota não encontrada.");
                byte[] data = NoteTextFile.encode(currentNote(cursor));
                try (OutputStream output = openDestination(context, uri)) {
                    output.write(data);
                }
            }
            return "Nota exportada em TXT.";
        }, false);
    }

    void importNotes(List<Uri> uris) {
        Context context = getActivity().getApplicationContext();
        start(() -> {
            ContentResolver resolver = context.getContentResolver();
            List<NoteTextFile.Note> notes = new ArrayList<>();
            long totalCharacters = 0;
            for (Uri uri : uris) {
                String name;
                try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                        null, null, null)) {
                    if (cursor == null || !cursor.moveToFirst()) {
                        throw new IOException("Não foi possível identificar um arquivo selecionado.");
                    }
                    name = cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME));
                }
                try (InputStream input = resolver.openInputStream(uri)) {
                    if (input == null) throw new IOException("Não foi possível abrir " + name + ".");
                    for (NoteTextFile.Note note : NoteTextFile.read(input, name)) {
                        totalCharacters += (long) note.title.length() + note.categories.length()
                                + note.body.length();
                        if (totalCharacters > 5 * 1024 * 1024) {
                            throw new IOException("Os arquivos juntos excedem o limite de 5 milhões de caracteres.");
                        }
                        notes.add(note);
                    }
                }
            }
            try (NotesDatabase database = new NotesDatabase(context)) {
                database.importNotes(notes);
            }
            return notes.size() == 1 ? "1 nota importada." : notes.size() + " notas importadas.";
        }, true);
    }

    void importDatabase(Uri uri) {
        Context context = getActivity().getApplicationContext();
        start(() -> {
            List<NoteTextFile.Note> notes;
            try (InputStream input = context.getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("Não foi possível abrir o banco selecionado.");
                notes = NoteDatabaseFile.read(context, input);
            }
            try (NotesDatabase database = new NotesDatabase(context)) {
                database.importNotes(notes);
            }
            return notes.size() == 1 ? "1 nota importada do banco."
                    : notes.size() + " notas importadas do banco.";
        }, true);
    }

    private void start(TransferOperation operation, boolean imported) {
        if (running) throw new IllegalStateException("Uma transferência já está em andamento.");
        running = true;
        new Thread(() -> {
            String message;
            boolean success = false;
            try {
                message = operation.run();
                success = true;
            } catch (IOException | SQLiteException | SecurityException | IllegalArgumentException e) {
                Log.e("VerdeNotas", "Falha na transferência de notas", e);
                message = "Falha na transferência: " + e.getMessage();
            }
            String completedMessage = message;
            boolean completedImport = imported && success;
            boolean completedSuccess = success;
            handler.post(() -> {
                running = false;
                result = completedMessage;
                resultImported = completedImport;
                resultSuccess = completedSuccess;
                deliverResult();
            });
        }, "note-transfer").start();
    }

    private void deliverResult() {
        if (listener != null && result != null) {
            String message = result;
            result = null;
            listener.onTransferFinished(message, resultImported, resultSuccess);
        }
    }

    private interface TransferOperation {
        String run() throws IOException;
    }
}
