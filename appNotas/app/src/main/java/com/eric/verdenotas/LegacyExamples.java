package com.eric.verdenotas;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;

final class LegacyExamples {
    static void removeFrom(SQLiteDatabase db) {
        List<NoteTextFile.Note> originals = originals(0);
        List<Long> ids = new ArrayList<>();
        long firstId = 0;
        long firstOrder = 0;
        long newest = 0;
        // Versions 1.5-1.7 inserted consecutive IDs in reverse sort order, three hours apart.
        try (Cursor rows = db.rawQuery("SELECT id, sort_order, updated_at, title, categories, body "
                + "FROM notes WHERE categories GLOB 'Exemplos, *' ORDER BY sort_order", null)) {
            while (rows.moveToNext()) {
                String title = rows.getString(3);
                for (int i = 0; i < originals.size(); i++) {
                    NoteTextFile.Note original = originals.get(i);
                    if (!original.title.equals(title) || !original.categories.equals(rows.getString(4))
                            || !original.body.equals(rows.getString(5))) continue;
                    if (ids.isEmpty()) {
                        firstId = rows.getLong(0) - i;
                        firstOrder = rows.getLong(1) + i;
                        newest = rows.getLong(2) - original.updatedAt;
                    }
                    if (rows.getLong(0) == firstId + i && rows.getLong(1) == firstOrder - i
                            && rows.getLong(2) == newest + original.updatedAt) {
                        ids.add(rows.getLong(0));
                    }
                    break;
                }
            }
        }
        if (ids.size() > 1 || firstOrder == 0) {
            for (long id : ids) db.delete("notes", "id = ?", new String[]{Long.toString(id)});
        }
        removeUnusedCategories(db, originals);
    }

    private static void removeUnusedCategories(SQLiteDatabase db, List<NoteTextFile.Note> originals) {
        Set<String> seeded = new LinkedHashSet<>();
        for (NoteTextFile.Note note : originals) seeded.addAll(CategoryFilter.parse(note.categories));
        List<String> registered = new ArrayList<>();
        try (Cursor rows = db.rawQuery("SELECT name FROM categories ORDER BY rowid", null)) {
            while (rows.moveToNext()) registered.add(rows.getString(0));
        }
        // A different registration order can mean that a category existed before the examples.
        if (Collections.indexOfSubList(registered, new ArrayList<>(seeded)) < 0) return;
        Set<String> used = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        try (Cursor rows = db.rawQuery("SELECT DISTINCT categories FROM notes", null)) {
            while (rows.moveToNext()) used.addAll(CategoryFilter.parse(rows.getString(0)));
        }
        for (String name : seeded) {
            if (!used.contains(name)) db.delete("categories", "name = ?", new String[]{name});
        }
    }

    static List<NoteTextFile.Note> originals(long newest) {
        long step = TimeUnit.HOURS.toMillis(3);
        return Arrays.asList(
                note(newest, "Academia 2026, Treino de perna, Modelo ABC", "Treino C",
                        "Levar a ficha de treino e anotar quais aparelhos estavam livres.\n\n"
                                + "Depois do treino, comparar as anotações com as da semana passada."),
                note(newest - step, "Pessoal", "Feira de sábado",
                        "Tomate\nManjericão\nLimão\nManga\nCafé em grãos"),
                note(newest - 2 * step, "Trabalho", "Reunião de planejamento da próxima semana",
                        "O que ficou pronto?\nO que precisa de revisão?\nQuem vai apresentar a primeira versão?"),
                note(newest - 3 * step, "Estudos", "Leitura",
                        "Retomar na página 42."),
                note(newest - 4 * step, "Pessoal, Estudos", "Fotografia no parque",
                        "Fotografar a mesma árvore de manhã e no fim da tarde. Comparar as sombras, "
                                + "as cores e os detalhes que aparecem em cada horário."),
                note(newest - 5 * step, "Academia 2026, Modelo ABC", "Agenda de treinos",
                        "Segunda: A\nQuarta: B\nSexta: C"),
                note(newest - 6 * step, "Trabalho", "Antes da apresentação",
                        "Conferir o projetor, testar o áudio e deixar uma cópia dos slides disponível offline."),
                note(newest - 7 * step, "Pessoal", "Fim de semana",
                        "Café na praça e cinema à tarde."),
                note(newest - 8 * step, "Estudos", "Vocabulário",
                        "Notebook — caderno\nBookmark — marcador de página\nDraft — rascunho"),
                note(newest - 9 * step, "Academia 2026, Treino de perna", "Diário da academia",
                        "Registrar a duração do treino e as dúvidas para o professor."),
                note(newest - 10 * step, "Trabalho, Estudos", "Oficina de escrita",
                        "Escolher um texto antigo. Reescrever o primeiro parágrafo em três frases "
                                + "e pedir a outra pessoa que resuma a ideia principal."),
                note(newest - 11 * step, "Pessoal", "Mala para a viagem",
                        "Documentos\nCarregador\nFones de ouvido\nLivro\nGarrafa de água\nCasaco"),
                note(newest - 12 * step, "Estudos", "Mapa mental",
                        "Tema central: cidades. Ramos: transporte, arquitetura, cultura e áreas verdes."),
                note(newest - 13 * step, "Pessoal", "Varanda",
                        "Ver se a hortelã precisa de um vaso maior."),
                note(newest - 14 * step, "Trabalho", "Ideias para a página inicial",
                        "Experimentar um título menor e comparar duas versões da navegação em telas pequenas."),
                note(newest - 15 * step, "Academia 2026, Treino de perna, Modelo ABC", "Revisão do treino C",
                        "Separar a ficha anterior e a atual para conversar sobre a ordem dos exercícios."),
                note(newest - 16 * step, "Estudos", "Clube do livro",
                        "Qual personagem mudou mais ao longo da história?\n\n"
                                + "Separar dois trechos para a conversa e trazer uma sugestão para o próximo mês."),
                note(newest - 17 * step, "Trabalho", "Retrospectiva",
                        "Manter: reuniões curtas.\nMelhorar: registro das decisões.\nExperimentar: revisão em dupla."),
                note(newest - 18 * step, "Pessoal", "Aniversários",
                        "Encomendar o bolo e escolher as fotos para o álbum."),
                note(newest - 19 * step, "Academia 2026, Pessoal", "Mochila",
                        "Toalha, garrafa, cadeado e camiseta extra."),
                note(newest - 20 * step, "Estudos, Trabalho", "Roteiro para explicar um projeto em cinco minutos",
                        "1. Apresentar o problema com um exemplo.\n2. Mostrar a solução em uso.\n"
                                + "3. Comparar o resultado com o ponto de partida.\n4. Reservar tempo para perguntas."),
                note(newest - 21 * step, "Pessoal", "Playlist para a estrada",
                        "Começar com músicas tranquilas. Deixar as favoritas para a chegada."),
                note(newest - 22 * step, "Estudos", "Biblioteca",
                        "Devolver os livros na quinta."),
                note(newest - 23 * step, "Pessoal", "Um dia sem pressa",
                        "Caminhar até a padaria, passar pela livraria e voltar pelo caminho mais longo.\n\n"
                                + "Se chover, aproveitar para organizar as fotos antigas e escrever no diário."));
    }

    private static NoteTextFile.Note note(long time, String categories, String title, String body) {
        return new NoteTextFile.Note(title, body, "Exemplos, " + categories, time);
    }
}
