package com.eric.verdenotas;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteException;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity implements TransferFragment.Listener {
    private static final int REQUEST_IMPORT = 1;
    private static final int REQUEST_EXPORT = 2;
    private static final int REQUEST_IMPORT_DB = 3;
    private static final long EXPORT_ALL = -1;
    private static final int BACKGROUND = Color.rgb(12, 17, 14);
    private static final int SURFACE = Color.rgb(24, 33, 27);
    private static final int OUTLINE = Color.rgb(50, 70, 54);
    private static final int GREEN = Color.rgb(145, 232, 157);
    private static final int TEXT = Color.rgb(239, 247, 239);
    private static final int MUTED = Color.rgb(163, 183, 166);

    private NotesDatabase database;
    private final ExecutorService previewReader = Executors.newSingleThreadExecutor();
    private NotesAdapter activeNotes;
    private View openCreationMenu;
    private TransferFragment transfer;
    private long pendingExportId;
    private long editingId;
    private boolean editing;
    private EditText titleInput;
    private EditText bodyInput;
    private TextView noteCategories;
    private EditText categoryName;
    private String originalTitle = "";
    private String originalBody = "";
    private String originalCategories = "";
    private final Set<String> selectedCategories = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        database = new NotesDatabase(this);
        transfer = (TransferFragment) getFragmentManager().findFragmentByTag("transfer");
        if (transfer == null) {
            transfer = new TransferFragment();
            getFragmentManager().beginTransaction().add(transfer, "transfer").commit();
        }
        if (state != null) {
            pendingExportId = state.getLong("pendingExportId");
            ArrayList<String> selected = state.getStringArrayList("selectedCategories");
            if (selected != null) selectedCategories.addAll(selected);
        }
        if (state != null && state.getBoolean("editing")) {
            editingId = state.getLong("id");
            originalTitle = state.getString("originalTitle", "");
            originalBody = state.getString("originalBody", "");
            originalCategories = state.getString("originalCategories", "");
            showEditor(state.getString("title", ""), state.getString("body", ""),
                    state.getString("categories", ""));
        } else if (state == null || !state.containsKey("categoryName")) {
            showList();
        }
        if (state != null && state.containsKey("categoryName")) {
            showCategoryScreen(state.getString("categoryName"));
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong("pendingExportId", pendingExportId);
        state.putStringArrayList("selectedCategories", new ArrayList<>(selectedCategories));
        state.putBoolean("editing", editing);
        if (categoryName != null) state.putString("categoryName", categoryName.getText().toString());
        if (editing) {
            state.putLong("id", editingId);
            state.putString("title", titleInput.getText().toString());
            state.putString("body", bodyInput.getText().toString());
            state.putString("categories", noteCategories.getText().toString());
            state.putString("originalTitle", originalTitle);
            state.putString("originalBody", originalBody);
            state.putString("originalCategories", originalCategories);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        transfer.attachListener(this);
    }

    @Override
    protected void onPause() {
        transfer.detachListener();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        activeNotes = null;
        previewReader.execute(database::close);
        previewReader.shutdown();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (openCreationMenu != null) {
            openCreationMenu.performClick();
        } else if (categoryName != null) {
            leaveCategoryScreen();
        } else if (editing) {
            leaveEditor();
        } else {
            super.onBackPressed();
        }
    }

    private void showList() {
        editing = false;
        FrameLayout container = new FrameLayout(this);
        container.setBackgroundColor(BACKGROUND);
        LinearLayout root = screen();
        container.addView(root, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("Notas", 30, TEXT, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton importButton = iconButton(R.drawable.ic_import, "Importar notas");
        importButton.setOnClickListener(v -> chooseImportType());
        header.addView(importButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        ImageButton exportButton = iconButton(R.drawable.ic_export, "Exportar notas");
        exportButton.setOnClickListener(v -> chooseNoteToExport());
        LinearLayout.LayoutParams exportParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        exportParams.setMarginStart(dp(12));
        header.addView(exportButton, exportParams);
        root.addView(header);

        LinearLayout.LayoutParams categoryParams = new LinearLayout.LayoutParams(-1, -2);
        categoryParams.setMargins(0, dp(16), 0, dp(16));
        root.addView(categoryActions(), categoryParams);
        if (!selectedCategories.isEmpty()) {
            TextView selected = text(TextUtils.join(" · ", selectedCategories), 12, GREEN, false);
            selected.setMaxLines(2);
            selected.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams selectedParams = new LinearLayout.LayoutParams(-1, -2);
            selectedParams.setMargins(0, dp(-8), 0, dp(12));
            root.addView(selected, selectedParams);
        }

        TextView label = text("RECENTES", 11, MUTED, true);
        label.setGravity(Gravity.CENTER);
        label.setLetterSpacing(0.1f);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-1, -2);
        labelParams.bottomMargin = dp(12);
        root.addView(label, labelParams);

        TextView empty = text(selectedCategories.isEmpty()
                ? "Nenhuma nota ainda. Toque em + para criar."
                : "Nenhuma nota contém todas as categorias selecionadas.", 14, MUTED, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(16), dp(48), dp(16), 0);
        empty.setVisibility(View.GONE);
        root.addView(empty);

        GridView grid = new GridView(this);
        grid.setNumColumns(2);
        grid.setHorizontalSpacing(dp(12));
        grid.setVerticalSpacing(dp(12));
        grid.setPadding(0, 0, 0, dp(90));
        grid.setClipToPadding(false);
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        activeNotes = new NotesAdapter(label, empty);
        grid.setAdapter(activeNotes);

        addCreationMenu(container, root);
        setContentView(container);
        activeNotes.loadNextPage();
    }

    private void addCreationMenu(FrameLayout container, View list) {
        openCreationMenu = null;
        LinearLayout menu = vertical();
        menu.setGravity(Gravity.BOTTOM | Gravity.END);
        menu.setPadding(dp(20), 0, dp(20), dp(92));
        menu.setBackgroundColor(Color.argb(165, 0, 0, 0));
        menu.setVisibility(View.GONE);
        container.addView(menu, new FrameLayout.LayoutParams(-1, -1));

        Button add = button("+", true);
        add.setTextSize(32);
        add.setContentDescription("Criar nota");
        add.setOnClickListener(v -> {
            boolean opening = menu.getVisibility() != View.VISIBLE;
            menu.setVisibility(opening ? View.VISIBLE : View.GONE);
            openCreationMenu = opening ? menu : null;
            list.setImportantForAccessibility(opening ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            add.setText(opening ? "×" : "+");
            add.setContentDescription(opening ? "Fechar menu" : "Criar nota");
        });
        menu.setOnClickListener(v -> add.performClick());
        Button regular = creationOption(menu, "Nova nota", R.drawable.ic_note, false);
        menu.addView(regular, new LinearLayout.LayoutParams(-2, -2));
        Button workout = creationOption(menu, "Academia", R.drawable.ic_dumbbell, true);
        workout.setContentDescription("Nova nota de academia");
        LinearLayout.LayoutParams workoutParams = new LinearLayout.LayoutParams(-2, -2);
        workoutParams.topMargin = dp(12);
        menu.addView(workout, workoutParams);

        FrameLayout.LayoutParams addParams = new FrameLayout.LayoutParams(dp(60), dp(60),
                Gravity.BOTTOM | Gravity.END);
        addParams.setMargins(0, 0, dp(20), dp(20));
        container.addView(add, addParams);
    }

    private Button creationOption(View menu, String label, int icon, boolean workout) {
        Button option = button(label, false);
        option.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, icon, 0);
        option.setCompoundDrawablePadding(dp(16));
        option.setPadding(dp(18), dp(12), dp(16), dp(12));
        option.setOnClickListener(v -> {
            menu.performClick();
            openNewNote(workout, Calendar.getInstance(Locale.ROOT));
        });
        return option;
    }

    private final class NotesAdapter extends BaseAdapter {
        private final TextView label;
        private final TextView empty;
        private final Set<String> filter = new TreeSet<>(selectedCategories);
        private final List<NoteEntry> notes = new ArrayList<>();
        private final DateFormat dateFormat = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        private List<Long> filteredIds;
        private int total = -1;
        private boolean loading;

        NotesAdapter(TextView label, TextView empty) {
            this.label = label;
            this.empty = empty;
        }

        @Override
        public int getCount() {
            return notes.size();
        }

        @Override
        public NoteEntry getItem(int position) {
            return notes.get(position);
        }

        @Override
        public long getItemId(int position) {
            return getItem(position).id;
        }

        @Override
        public boolean hasStableIds() {
            return true;
        }

        @Override
        public View getView(int position, View recycled, ViewGroup parent) {
            if (position >= getCount() - 2) loadNextPage();
            SquareCard card = recycled == null ? new SquareCard() : (SquareCard) recycled;
            NoteEntry note = getItem(position);
            card.bind(note, dateFormat);
            card.setOnClickListener(v -> openNote(note.id));
            card.setOnLongClickListener(v -> {
                showDeleteMenu(v, note);
                return true;
            });
            return card;
        }

        private void loadNextPage() {
            if (activeNotes != this || loading || notes.size() == total) return;
            int offset = notes.size();
            int previousTotal = total;
            List<Long> previousIds = filteredIds;
            loading = true;
            previewReader.execute(() -> {
                try {
                    List<Long> ids = previousTotal < 0 && !filter.isEmpty()
                            ? database.matchingIds(filter) : previousIds;
                    int count = previousTotal >= 0 ? previousTotal
                            : ids == null ? database.countNotes() : ids.size();
                    List<NoteEntry> page = new ArrayList<>();
                    if (offset < count) {
                        try (Cursor cursor = database.previews(offset, ids)) {
                            while (cursor.moveToNext()) page.add(new NoteEntry(cursor));
                        }
                    }
                    runOnUiThread(() -> {
                        if (activeNotes != this) return;
                        loading = false;
                        if (offset != notes.size()) {
                            // A deletion shifted the page while SQLite was reading it.
                            loadNextPage();
                            return;
                        }
                        filteredIds = ids;
                        total = count;
                        notes.addAll(page);
                        refresh();
                    });
                } catch (SQLiteException e) {
                    runOnUiThread(() -> {
                        if (activeNotes != this) return;
                        loading = false;
                        showError("Não foi possível carregar as notas.", e);
                    });
                }
            });
        }

        private void refresh() {
            label.setText("RECENTES  ·  " + total);
            empty.setVisibility(total == 0 ? View.VISIBLE : View.GONE);
            notifyDataSetChanged();
        }

        private void showDeleteMenu(View anchor, NoteEntry note) {
            PopupMenu menu = new PopupMenu(MainActivity.this, anchor);
            SpannableString action = new SpannableString("Excluir nota");
            action.setSpan(new ForegroundColorSpan(Color.rgb(255, 155, 155)),
                    0, action.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            menu.getMenu().add(action);
            menu.setOnMenuItemClickListener(item -> {
                try {
                    database.delete(note.id);
                    notes.remove(note);
                    if (filteredIds != null) {
                        filteredIds = new ArrayList<>(filteredIds);
                        filteredIds.remove(Long.valueOf(note.id));
                    }
                    total--;
                    refresh();
                    Toast.makeText(MainActivity.this, "Nota excluída.", Toast.LENGTH_SHORT).show();
                } catch (SQLiteException e) {
                    showError("Não foi possível excluir a nota.", e);
                }
                return true;
            });
            menu.show();
        }
    }

    private static final class NoteEntry {
        final long id;
        final String title;
        final String body;
        final String categories;
        final long updatedAt;

        NoteEntry(Cursor cursor) {
            id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
            title = cursor.getString(cursor.getColumnIndexOrThrow("title"));
            body = cursor.getString(cursor.getColumnIndexOrThrow("body"));
            categories = cursor.getString(cursor.getColumnIndexOrThrow("categories"));
            updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow("updated_at"));
        }
    }

    private final class SquareCard extends LinearLayout {
        private final TextView title = text("", 16, TEXT, true);
        private final TextView preview = text("", 13, MUTED, false);
        private final TextView tags = text("", 12, GREEN, true);
        private final TextView updated = text("", 10, MUTED, false);

        SquareCard() {
            super(MainActivity.this);
            setOrientation(VERTICAL);
            setPadding(dp(12), dp(12), dp(12), dp(12));
            setBackground(shape(SURFACE, OUTLINE, 16));
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            addView(title);
            preview.setMaxLines(3);
            preview.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-1, 0, 1);
            previewParams.topMargin = dp(6);
            addView(preview, previewParams);
            tags.setMaxLines(1);
            tags.setEllipsize(TextUtils.TruncateAt.END);
            addView(tags);
            LinearLayout.LayoutParams dateParams = new LinearLayout.LayoutParams(-1, -2);
            dateParams.topMargin = dp(4);
            addView(updated, dateParams);
        }

        void bind(NoteEntry note, DateFormat dateFormat) {
            title.setText(note.title);
            preview.setText(note.body.trim());
            tags.setText(note.categories);
            tags.setVisibility(note.categories.trim().isEmpty() ? View.GONE : View.VISIBLE);
            updated.setText(dateFormat.format(new Date(note.updatedAt)));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY));
        }
    }

    private LinearLayout categoryActions() {
        LinearLayout row = new LinearLayout(this);
        String filter = selectedCategories.isEmpty() ? "Categorias" : "Categorias · " + selectedCategories.size();
        Button select = button(editing ? "Selecionar" : filter, false);
        select.setOnClickListener(v -> chooseCategories());
        row.addView(select, new LinearLayout.LayoutParams(0, -2, 1));
        Button create = button("+ Categoria", false);
        create.setTextColor(GREEN);
        create.setOnClickListener(v -> showCategoryScreen(""));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.setMarginStart(dp(12));
        row.addView(create, params);
        return row;
    }

    private void showCategoryScreen(String draft) {
        activeNotes = null;
        hideKeyboard();
        LinearLayout root = screen();
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        Button back = button("‹ Voltar", false);
        back.setOnClickListener(v -> leaveCategoryScreen());
        header.addView(back);
        TextView title = text("Categorias", 24, TEXT, true);
        title.setPadding(dp(16), 0, 0, 0);
        header.addView(title);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        LinearLayout form = vertical();
        form.setPadding(0, dp(24), 0, dp(24));
        scroll.addView(form);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        form.addView(fieldLabel("NOVA CATEGORIA"));
        categoryName = input("Nome da categoria", false);
        categoryName.setSingleLine(true);
        categoryName.setText(draft);
        form.addView(categoryName, fieldParams());
        Button create = button("Criar categoria", true);
        form.addView(create, new LinearLayout.LayoutParams(-1, dp(48)));
        TextView registered = fieldLabel("CATEGORIAS CADASTRADAS");
        registered.setPadding(0, dp(28), 0, dp(8));
        form.addView(registered);
        LinearLayout list = vertical();
        form.addView(list);
        create.setOnClickListener(v -> {
            try {
                database.createCategory(categoryName.getText().toString());
                categoryName.setText("");
                hideKeyboard();
                displayCategories(list);
                Toast.makeText(this, "Categoria criada.", Toast.LENGTH_SHORT).show();
            } catch (IllegalArgumentException e) {
                categoryName.setError(e.getMessage());
                categoryName.requestFocus();
            } catch (SQLiteException e) {
                showError("Não foi possível criar a categoria.", e);
            }
        });
        setContentView(root);
        displayCategories(list);
    }

    private void displayCategories(LinearLayout list) {
        try {
            Set<String> names = database.listCategories();
            list.removeAllViews();
            if (names.isEmpty()) {
                list.addView(text("Nenhuma categoria cadastrada.", 14, MUTED, false));
            }
            for (String name : names) {
                TextView row = text(name, 16, TEXT, false);
                row.setBackground(shape(SURFACE, OUTLINE, 12));
                row.setPadding(dp(16), dp(12), dp(16), dp(12));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
                params.topMargin = dp(8);
                list.addView(row, params);
            }
        } catch (SQLiteException e) {
            showError("Não foi possível carregar as categorias.", e);
        }
    }

    private void leaveCategoryScreen() {
        hideKeyboard();
        categoryName = null;
        if (editing) {
            showEditor(titleInput.getText().toString(), bodyInput.getText().toString(),
                    noteCategories.getText().toString());
        } else {
            showList();
        }
    }

    private void chooseCategories() {
        String[] names;
        try {
            names = database.listCategories().toArray(new String[0]);
        } catch (SQLiteException e) {
            showError("Não foi possível carregar as categorias.", e);
            return;
        }
        if (names.length == 0) {
            new AlertDialog.Builder(this).setTitle("Nenhuma categoria")
                    .setMessage("Crie sua primeira categoria para poder selecioná-la.")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Criar categoria", (dialog, which) -> showCategoryScreen(""))
                    .show();
            return;
        }
        boolean[] checked = new boolean[names.length];
        Set<String> choice = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        choice.addAll(editing ? CategoryFilter.parse(noteCategories.getText().toString()) : selectedCategories);
        for (int i = 0; i < names.length; i++) checked[i] = choice.contains(names[i]);
        new AlertDialog.Builder(this)
                .setTitle(editing ? "Categorias da nota" : "Exigir todas as categorias")
                .setMultiChoiceItems(names, checked, (dialog, which, selected) -> {
                    if (selected) choice.add(names[which]); else choice.remove(names[which]);
                })
                .setNegativeButton("Cancelar", null)
                .setNeutralButton("Limpar", (dialog, which) -> {
                    choice.clear();
                    applyCategories(choice);
                })
                .setPositiveButton("Aplicar", (dialog, which) -> applyCategories(choice)).show();
    }

    private void applyCategories(Set<String> choice) {
        if (editing) {
            if (!choice.equals(CategoryFilter.parse(noteCategories.getText().toString()))) {
                noteCategories.setText(TextUtils.join(", ", choice));
            }
            noteCategories.setVisibility(choice.isEmpty() ? View.GONE : View.VISIBLE);
        } else {
            selectedCategories.clear();
            selectedCategories.addAll(choice);
            showList();
        }
    }

    void openNewNote(boolean workout, Calendar today) {
        String categories = "";
        if (workout) {
            try {
                categories = database.getOrCreateCategory("Academia " + today.get(Calendar.YEAR));
            } catch (SQLiteException e) {
                showError("Não foi possível preparar a categoria de academia.", e);
                return;
            }
        }
        editingId = 0;
        originalTitle = String.format(Locale.ROOT, "%1$td/%1$tm/%1$tY", today);
        originalBody = "";
        originalCategories = categories;
        showEditor(originalTitle, originalBody, originalCategories);
    }

    private void openNote(long id) {
        try (Cursor cursor = database.find(id)) {
            if (!cursor.moveToFirst()) {
                Toast.makeText(this, "Nota não encontrada.", Toast.LENGTH_LONG).show();
                showList();
                return;
            }
            editingId = id;
            originalTitle = cursor.getString(cursor.getColumnIndexOrThrow("title"));
            originalBody = cursor.getString(cursor.getColumnIndexOrThrow("body"));
            originalCategories = cursor.getString(cursor.getColumnIndexOrThrow("categories"));
            showEditor(originalTitle, originalBody, originalCategories);
        } catch (SQLiteException e) {
            showError("Não foi possível abrir a nota.", e);
        }
    }

    private void showEditor(String title, String body, String categories) {
        activeNotes = null;
        editing = true;
        LinearLayout root = screen();
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        Button back = button("‹ Voltar", false);
        back.setOnClickListener(v -> leaveEditor());
        header.addView(back);
        TextView heading = text(editingId == 0 ? "Nova nota" : "Editar nota", 22, TEXT, true);
        heading.setGravity(Gravity.CENTER);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        Button save = button("Salvar", true);
        save.setOnClickListener(v -> saveNote());
        header.addView(save);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout form = vertical();
        form.setPadding(0, dp(12), 0, dp(12));
        scroll.addView(form);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        form.addView(fieldLabel("TÍTULO"));
        titleInput = input("Dê um título à sua nota", false);
        titleInput.setSingleLine(true);
        titleInput.setText(title);
        form.addView(titleInput, fieldParams());

        form.addView(fieldLabel("CATEGORIAS"));
        form.addView(categoryActions(), fieldParams());
        noteCategories = text(categories, 14, GREEN, false);
        noteCategories.setVisibility(categories.isEmpty() ? View.GONE : View.VISIBLE);
        LinearLayout.LayoutParams namesParams = new LinearLayout.LayoutParams(-1, -2);
        namesParams.setMargins(0, dp(-8), 0, dp(20));
        form.addView(noteCategories, namesParams);

        form.addView(fieldLabel("NOTA"));
        bodyInput = input("Escreva seus pensamentos aqui...", true);
        bodyInput.setMinLines(5);
        bodyInput.setText(body);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(-1, -2, 1);
        bodyParams.topMargin = dp(6);
        form.addView(bodyInput, bodyParams);
        setContentView(root);
    }

    private void saveNote() {
        String title = titleInput.getText().toString().trim();
        if (title.isEmpty()) {
            titleInput.setError("Digite um título.");
            titleInput.requestFocus();
            return;
        }
        try {
            database.save(editingId, title, bodyInput.getText().toString(),
                    noteCategories.getText().toString());
            hideKeyboard();
            showList();
            Toast.makeText(this, "Nota salva.", Toast.LENGTH_SHORT).show();
        } catch (SQLiteException e) {
            showError("Não foi possível salvar a nota.", e);
        }
    }

    private void leaveEditor() {
        if (hasChanges()) {
            new AlertDialog.Builder(this)
                    .setTitle("Descartar alterações?")
                    .setMessage("As alterações ainda não foram salvas.")
                    .setNegativeButton("Continuar editando", null)
                    .setPositiveButton("Descartar", (dialog, which) -> {
                        hideKeyboard();
                        showList();
                    }).show();
        } else {
            hideKeyboard();
            showList();
        }
    }

    private boolean hasChanges() {
        return !originalTitle.equals(titleInput.getText().toString())
                || !originalBody.equals(bodyInput.getText().toString())
                || !originalCategories.equals(noteCategories.getText().toString());
    }

    private boolean canTransfer() {
        if (transfer.isRunning()) {
            Toast.makeText(this, "Aguarde a transferência atual terminar.", Toast.LENGTH_LONG).show();
            return false;
        }
        return true;
    }

    private void chooseImportType() {
        if (!canTransfer()) return;
        new AlertDialog.Builder(this).setTitle("Importar do Drive")
                .setItems(new String[]{"Arquivos TXT", "Banco de notas (DB)"}, (dialog, which) -> {
                    if (which == 0) chooseImport(); else chooseDatabase();
                }).setNegativeButton("Cancelar", null).show();
    }

    private void chooseImport() {
        if (!canTransfer()) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(intent, REQUEST_IMPORT);
        } catch (ActivityNotFoundException e) {
            showError("Nenhum seletor de arquivos disponível.", e);
        }
    }

    private void chooseDatabase() {
        if (!canTransfer()) return;
        new AlertDialog.Builder(this).setTitle("Importar banco de notas")
                .setMessage("Escolha um banco do Notas ou do BlackNote. Cada nota será adicionada "
                        + "como uma nova cópia. Notas apagadas ou protegidas do BlackNote não serão importadas.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Selecionar banco", (dialog, which) -> openDatabasePicker())
                .show();
    }

    private void openDatabasePicker() {
        if (!canTransfer()) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_IMPORT_DB);
        } catch (ActivityNotFoundException e) {
            showError("Nenhum seletor de arquivos disponível.", e);
        }
    }

    private void chooseNoteToExport() {
        if (!canTransfer()) return;
        List<Long> ids = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        try (Cursor cursor = database.list()) {
            while (cursor.moveToNext()) {
                ids.add(cursor.getLong(cursor.getColumnIndexOrThrow("id")));
                titles.add(cursor.getString(cursor.getColumnIndexOrThrow("title")));
            }
        } catch (SQLiteException e) {
            showError("Não foi possível carregar as notas.", e);
            return;
        }
        if (ids.isEmpty()) {
            Toast.makeText(this, "Não há notas para exportar.", Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Exportar para o Drive")
                .setItems(titles.toArray(new String[0]),
                        (dialog, which) -> launchExport(ids.get(which), titles.get(which)))
                .setPositiveButton("Todas em um TXT", (dialog, which) ->
                        launchExport(EXPORT_ALL, "Todas as notas"))
                .setNegativeButton("Cancelar", null).show();
    }

    private void launchExport(long id, String title) {
        if (!canTransfer()) return;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TITLE, NoteTextFile.filename(title));
        pendingExportId = id;
        try {
            startActivityForResult(intent, REQUEST_EXPORT);
        } catch (ActivityNotFoundException e) {
            pendingExportId = 0;
            showError("Nenhum seletor de arquivos disponível.", e);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_EXPORT) {
            long id = pendingExportId;
            pendingExportId = 0;
            if (resultCode != RESULT_OK) return;
            if (data == null || data.getData() == null || id == 0) {
                Toast.makeText(this, "Não foi possível identificar o destino da exportação.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (canTransfer()) {
                if (id == EXPORT_ALL) {
                    transfer.exportAll(data.getData());
                } else {
                    transfer.exportNote(data.getData(), id);
                }
                Toast.makeText(this, "Exportando...", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQUEST_IMPORT_DB && resultCode == RESULT_OK) {
            if (data == null || data.getData() == null) {
                Toast.makeText(this, "Selecione um banco de notas.", Toast.LENGTH_LONG).show();
            } else if (canTransfer()) {
                transfer.importDatabase(data.getData());
                Toast.makeText(this, "Importando banco de notas...", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQUEST_IMPORT && resultCode == RESULT_OK) {
            LinkedHashSet<Uri> uris = new LinkedHashSet<>();
            if (data != null) {
                ClipData clips = data.getClipData();
                if (clips != null) {
                    for (int i = 0; i < clips.getItemCount(); i++) {
                        Uri uri = clips.getItemAt(i).getUri();
                        if (uri != null) uris.add(uri);
                    }
                }
                if (data.getData() != null) uris.add(data.getData());
            }
            if (uris.isEmpty() || uris.size() > 50) {
                Toast.makeText(this, "Selecione de 1 a 50 arquivos TXT.", Toast.LENGTH_LONG).show();
            } else if (canTransfer()) {
                transfer.importNotes(new ArrayList<>(uris));
                Toast.makeText(this, "Importando notas...", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    public void onTransferFinished(String message, boolean imported, boolean success) {
        if (imported && categoryName != null) {
            showCategoryScreen(categoryName.getText().toString());
        } else if (imported && !editing) {
            showList();
        }
        if (success) {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        } else {
            new AlertDialog.Builder(this).setTitle("Não foi possível concluir")
                    .setMessage(message).setPositiveButton("OK", null).show();
        }
    }

    private void showError(String message, Exception error) {
        android.util.Log.e("VerdeNotas", message, error);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void hideKeyboard() {
        View focused = getCurrentFocus();
        if (focused != null) {
            InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            keyboard.hideSoftInputFromWindow(focused.getWindowToken(), 0);
        }
    }

    private LinearLayout screen() {
        LinearLayout layout = vertical();
        layout.setBackgroundColor(BACKGROUND);
        layout.setPadding(dp(20), dp(20), dp(20), 0);
        return layout;
    }

    private LinearLayout vertical() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private TextView fieldLabel(String value) {
        TextView label = text(value, 11, GREEN, true);
        label.setLetterSpacing(0.1f);
        return label;
    }

    private EditText input(String hint, boolean multiline) {
        EditText input = new EditText(this);
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        input.setTextSize(16);
        input.setHint(hint);
        input.setBackground(shape(SURFACE, OUTLINE, 12));
        input.setPadding(dp(16), dp(14), dp(16), dp(14));
        if (multiline) {
            input.setGravity(Gravity.TOP | Gravity.START);
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        } else {
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        }
        return input;
    }

    private LinearLayout.LayoutParams fieldParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(8), 0, dp(20));
        return params;
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setPadding(dp(14), 0, dp(14), 0);
        button.setTextColor(primary ? BACKGROUND : TEXT);
        button.setBackgroundTintList(null);
        button.setBackground(shape(primary ? GREEN : SURFACE, primary ? GREEN : OUTLINE, 12));
        return button;
    }

    private ImageButton iconButton(int resource, String description) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(resource);
        button.setContentDescription(description);
        button.setBackground(shape(SURFACE, OUTLINE, 12));
        return button;
    }

    private GradientDrawable shape(int color, int border, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), border);
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
