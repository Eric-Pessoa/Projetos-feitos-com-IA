package com.eric.verdenotas;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

final class NoteTextFile {
    private static final String MAGIC = "# Verde Notas TXT 1";
    private static final byte[] COLLECTION = "# Notas - Coleção TXT 1\n".getBytes(StandardCharsets.UTF_8);
    private static final int MAX_BYTES = 5 * 1024 * 1024;

    static final class Note {
        final String title;
        final String body;
        final String categories;
        final long updatedAt;

        Note(String title, String body, String categories) {
            this(title, body, categories, System.currentTimeMillis());
        }

        Note(String title, String body, String categories, long updatedAt) {
            this.title = title;
            this.body = body;
            this.categories = categories;
            this.updatedAt = updatedAt;
        }
    }

    static byte[] encode(Note note) throws IOException {
        return encode(note, false);
    }

    private static byte[] encode(Note note, boolean collection) throws IOException {
        try {
            JSONObject metadata = new JSONObject();
            metadata.put("title", note.title);
            metadata.put("categories", note.categories);
            if (collection) metadata.put("updatedAt", note.updatedAt);
            byte[] data = (MAGIC + "\n" + metadata + "\n\n" + note.body)
                    .getBytes(StandardCharsets.UTF_8);
            if (data.length > MAX_BYTES) {
                throw new IOException("A nota excede o limite de 5 MB.");
            }
            return data;
        } catch (JSONException e) {
            throw new IOException("Não foi possível preparar a nota.", e);
        }
    }

    static void writeCollectionHeader(OutputStream output, int count) throws IOException {
        output.write(COLLECTION);
        output.write((count + "\n").getBytes(StandardCharsets.UTF_8));
    }

    static void writeCollectionEntry(OutputStream output, Note note) throws IOException {
        byte[] data = encode(note, true);
        // Byte lengths let the body contain any separator, including another complete TXT.
        output.write((data.length + "\n").getBytes(StandardCharsets.UTF_8));
        output.write(data);
        output.write('\n');
    }

    static List<Note> read(InputStream input, String filename) throws IOException {
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".txt")) {
            throw new IOException("Selecione apenas arquivos com extensão .txt.");
        }
        DataInputStream stream = new DataInputStream(new BufferedInputStream(input));
        stream.mark(COLLECTION.length);
        for (byte expected : COLLECTION) {
            if (stream.read() != (expected & 0xff)) {
                stream.reset();
                return Collections.singletonList(readSingle(stream, filename));
            }
        }
        try {
            int count = readNumber(stream, 10000);
            List<Note> notes = new ArrayList<>();
            long characters = 0;
            for (int i = 0; i < count; i++) {
                byte[] data = new byte[readNumber(stream, MAX_BYTES)];
                stream.readFully(data);
                if (stream.read() != '\n') throw new IOException("Separador de notas inválido.");
                Note note = decode(data, filename, true);
                characters += (long) note.title.length() + note.body.length() + note.categories.length();
                if (characters > MAX_BYTES) throw new IOException("A coleção excede 5 milhões de caracteres.");
                notes.add(note);
            }
            if (stream.read() != -1) throw new IOException("Dados extras após a última nota.");
            // The file is newest first; the database inserts the last record at the top.
            Collections.reverse(notes);
            return notes;
        } catch (EOFException e) {
            throw new IOException("Coleção TXT incompleta.", e);
        }
    }

    private static int readNumber(InputStream input, int limit) throws IOException {
        int value = 0;
        int ch;
        while ((ch = input.read()) != '\n') {
            if (ch == -1) throw new EOFException();
            if (ch < '0' || ch > '9') throw new IOException("Coleção TXT inválida.");
            value = value * 10 + ch - '0';
            if (value > limit) throw new IOException("Coleção TXT acima do limite permitido.");
        }
        if (value == 0) throw new IOException("Coleção TXT inválida.");
        return value;
    }

    private static Note readSingle(InputStream input, String filename) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (bytes.size() + count > MAX_BYTES) {
                throw new IOException("O arquivo " + filename + " excede o limite de 5 MB.");
            }
            bytes.write(buffer, 0, count);
        }
        return decode(bytes.toByteArray(), filename, false);
    }

    private static Note decode(byte[] bytes, String filename, boolean collection) throws IOException {
        String content;
        try {
            content = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw new IOException("O arquivo " + filename + " não está em UTF-8.", e);
        }
        if (content.startsWith("\uFEFF")) content = content.substring(1);
        if (content.startsWith(MAGIC + "\n") || content.startsWith(MAGIC + "\r\n")) {
            int headerEnd = content.indexOf('\n');
            int metadataEnd = content.indexOf('\n', headerEnd + 1);
            if (metadataEnd < 0) throw new IOException("Arquivo do app Notas inválido: " + filename);
            String metadataLine = content.substring(headerEnd + 1, metadataEnd);
            int bodyStart = metadataEnd + 1;
            if (content.startsWith("\r\n", bodyStart)) {
                bodyStart += 2;
            } else if (content.startsWith("\n", bodyStart)) {
                bodyStart++;
            } else {
                throw new IOException("Arquivo do app Notas inválido: " + filename);
            }
            try {
                JSONObject metadata = new JSONObject(metadataLine);
                Object title = metadata.get("title");
                Object categories = metadata.get("categories");
                if (!(title instanceof String) || ((String) title).trim().isEmpty()
                        || !(categories instanceof String)) {
                    throw new IOException("Metadados inválidos no arquivo " + filename);
                }
                long updatedAt = collection ? metadata.getLong("updatedAt") : System.currentTimeMillis();
                return new Note((String) title, content.substring(bodyStart), (String) categories, updatedAt);
            } catch (JSONException e) {
                throw new IOException("Metadados inválidos no arquivo " + filename, e);
            }
        }
        if (collection) throw new IOException("Nota inválida na coleção TXT.");
        String title = filename.substring(0, filename.length() - 4).trim();
        return new Note(title.isEmpty() ? "Nota importada" : title, content, "");
    }

    static String filename(String title) {
        String name = title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        if (name.length() > 80) name = name.substring(0, 80);
        if (name.isEmpty() || name.equals(".") || name.equals("..")) name = "nota";
        return name + ".txt";
    }
}
