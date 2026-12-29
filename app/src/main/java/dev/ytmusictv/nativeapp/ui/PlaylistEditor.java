package dev.ytmusictv.nativeapp.ui;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.Toast;
import dev.ytmusictv.R;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.remote.Library;
import dev.ytmusictv.nativeapp.remote.Library.Playlist;
import dev.ytmusictv.nativeapp.remote.Library.Summary;
import dev.ytmusictv.nativeapp.remote.Problem;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Local playlist operations and the shared song/queue destination picker. */
final class PlaylistEditor implements AutoCloseable {
    private final NativeTvActivity tv;
    private final Library library;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private AlertDialog panel;
    private int generation;
    private boolean pending;

    PlaylistEditor(NativeTvActivity tv) {
        this.tv = tv;
        library = new Library(tv);
    }

    // Leave committed writes in order, but never open a late picker or move focus on a new page.
    void leave() {
        generation++;
        pending = false;
        if (panel != null) panel.dismiss();
        panel = null;
    }

    @Override public void close() {
        leave();
        worker.shutdown();
    }

    private <T> void run(Callable<T> task, Consumer<T> done, Consumer<String> failed) {
        if (pending) {
            notice("Please wait for the current playlist change.");
            return;
        }
        int request = generation;
        pending = true;
        worker.execute(() -> {
            Runnable result;
            try {
                T data = task.call();
                result = () -> done.accept(data);
            } catch (Exception error) {
                String message = error instanceof Problem ? error.getMessage()
                        : "Couldn’t access TV playlists. Check storage and try again.";
                result = () -> failed.accept(message);
            }
            Runnable deliver = result;
            tv.runOnUiThread(() -> {
                if (request != generation || tv.isFinishing()) return;
                pending = false;
                deliver.run();
            });
        });
    }

    private void notice(String text) {
        Toast.makeText(tv, text, Toast.LENGTH_SHORT).show();
    }

    private void show(AlertDialog dialog) {
        panel = dialog;
        dialog.setOnDismissListener(d -> { if (panel == d) panel = null; });
        tv.showPanel(dialog);
    }

    void lists(Consumer<List<Summary>> loaded, Consumer<String> failed) {
        run(library::lists, loaded, failed);
    }

    void open(String id, Consumer<Playlist> loaded, Consumer<String> failed) {
        run(() -> library.open(id), loaded, failed);
    }

    void edit(Playlist item, List<NativeTrack> tracks, Consumer<Playlist> saved) {
        run(() -> library.save(item, item.title, tracks), saved, this::notice);
    }

    void confirmDelete(Playlist item, Runnable deleted) {
        AlertDialog dialog = new AlertDialog.Builder(tv, R.style.AppDialogTheme)
                .setTitle("Delete playlist?").setMessage("Delete “" + item.title + "” from this TV and connected phones?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, which) -> run(() -> {
                    library.delete(item);
                    return null;
                }, result -> deleted.run(), this::notice)).create();
        show(dialog);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    void choose(List<NativeTrack> songs, Consumer<Playlist> saved) {
        if (songs.isEmpty()) {
            notice("Choose a song first.");
            return;
        }
        Consumer<Playlist> success = list -> {
            notice("Added to " + list.title);
            saved.accept(list);
        };
        run(library::lists, lists -> {
            if (lists.isEmpty()) {
                name(null, songs, success);
                return;
            }
            // AlertDialog's ListView recycles items and scrolls with the D-pad, up to 100 lists.
            String[] labels = new String[lists.size() + 1];
            labels[0] = "New playlist";
            for (int i = 0; i < lists.size(); i++) {
                Summary item = lists.get(i);
                labels[i+1] = item.title + "  ·  " + count(item.count);
            }
            show(new AlertDialog.Builder(tv, R.style.AppDialogTheme).setTitle("Add to playlist")
                    .setItems(labels, (dialog, which) -> {
                        if (which == 0) name(null, songs, success);
                        else run(() -> library.append(lists.get(which-1), songs), success, this::notice);
                    }).setNegativeButton("Cancel", null).create());
        }, this::notice);
    }

    static String count(int songs) { return songs + (songs == 1 ? " song" : " songs"); }

    void name(Playlist previous, List<NativeTrack> songs, Consumer<Playlist> saved) {
        name(previous, songs, saved, previous == null ? "" : previous.title);
    }

    void importList(String suggestion, List<NativeTrack> songs, Consumer<Playlist> saved) {
        name(null, songs, saved, suggestion);
    }

    private void name(Playlist previous, List<NativeTrack> songs, Consumer<Playlist> saved, String suggestion) {
        EditText input = new EditText(tv);
        input.setHint("Playlist name");
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        if (!suggestion.isEmpty()) {
            input.setText(suggestion);
            input.selectAll();
        }
        AlertDialog dialog = new AlertDialog.Builder(tv, R.style.AppDialogTheme)
                .setTitle(previous == null ? "New playlist" : "Rename playlist")
                .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create();
        show(dialog);
        input.requestFocus();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String title;
            try {
                title = Library.validTitle(input.getText().toString());
            } catch (Problem invalid) {
                input.setError(invalid.getMessage());
                input.requestFocus();
                return;
            }
            dialog.dismiss();
            run(() -> library.save(previous, title, songs), saved, this::notice);
        });
        input.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
    }
}
