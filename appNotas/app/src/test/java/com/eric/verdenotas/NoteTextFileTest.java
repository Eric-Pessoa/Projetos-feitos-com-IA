package com.eric.verdenotas;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class NoteTextFileTest {
    @Test
    public void exportedNotePreservesUnicodeCategoriesAndBodyExactly() throws IOException {
        NoteTextFile.Note original = new NoteTextFile.Note("Café \"ideias\"", "\nOlá!\r\n\nFim\n",
                "pessoal, coração");
        byte[] file = NoteTextFile.encode(original);
        NoteTextFile.Note imported = NoteTextFile.read(new ByteArrayInputStream(file), "nota.txt").get(0);
        assertEquals(original.title, imported.title);
        assertEquals(original.body, imported.body);
        assertEquals(original.categories, imported.categories);
        assertArrayEquals(file, NoteTextFile.encode(imported));
    }

    @Test
    public void plainTextUsesFilenameAsTitleAndPreservesBody() throws IOException {
        byte[] content = "\uFEFFPrimeira linha\n\nOutra linha".getBytes(StandardCharsets.UTF_8);
        NoteTextFile.Note note = NoteTextFile.read(new ByteArrayInputStream(content), "Ideias.TXT").get(0);
        assertEquals("Ideias", note.title);
        assertEquals("Primeira linha\n\nOutra linha", note.body);
        assertEquals("", note.categories);
    }

    @Test
    public void collectionKeepsDuplicateTitlesAndEmbeddedHeadersAndRejectsTruncation() throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        String text = "\nCafé \uD83C\uDF75\r\n# Verde Notas TXT 1\n\nFim\n";
        NoteTextFile.writeCollectionHeader(output, 2);
        NoteTextFile.writeCollectionEntry(output, new NoteTextFile.Note("Mesmo título", text, "Pessoal", 314));
        NoteTextFile.writeCollectionEntry(output, new NoteTextFile.Note("Mesmo título", "", "", 123));
        byte[] data = output.toByteArray();
        List<NoteTextFile.Note> notes = NoteTextFile.read(new ByteArrayInputStream(data), "todas.txt");
        assertEquals(2, notes.size());
        assertEquals("", notes.get(0).body);
        assertEquals(text, notes.get(1).body);
        assertEquals("Pessoal", notes.get(1).categories);
        assertEquals(314, notes.get(1).updatedAt);
        assertThrows(IOException.class, () -> NoteTextFile.read(
                new ByteArrayInputStream(Arrays.copyOf(data, data.length - 8)), "parcial.txt"));
    }

    @Test
    public void oneCollectionCanHoldMoreNotesThanTheIndividualFilePickerLimit() throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        NoteTextFile.writeCollectionHeader(output, 336);
        for (int i = 336; i > 0; i--) {
            NoteTextFile.writeCollectionEntry(output, new NoteTextFile.Note("Nota " + i, "Texto " + i, "", i));
        }
        List<NoteTextFile.Note> notes = NoteTextFile.read(new ByteArrayInputStream(output.toByteArray()), "todas.txt");
        assertEquals(336, notes.size());
        for (int i = 0; i < notes.size(); i++) {
            assertEquals("Nota " + (i + 1), notes.get(i).title);
            assertEquals("Texto " + (i + 1), notes.get(i).body);
        }
    }

    @Test
    public void rejectsInvalidMetadataEncodingAndOversizedFiles() {
        assertThrows(IOException.class, () -> NoteTextFile.read(new ByteArrayInputStream(
                "# Verde Notas TXT 1\n{}\n\ntexto".getBytes(StandardCharsets.UTF_8)), "nota.txt"));
        assertThrows(IOException.class, () -> NoteTextFile.read(
                new ByteArrayInputStream(new byte[]{(byte) 0xff}), "nota.txt"));
        assertThrows(IOException.class, () -> NoteTextFile.read(
                new ByteArrayInputStream(new byte[5 * 1024 * 1024 + 1]), "nota.txt"));
        assertThrows(IOException.class, () -> NoteTextFile.read(
                new ByteArrayInputStream(new byte[0]), "nota.pdf"));
    }
}
