package dev.ytmusictv.nativeapp.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import dev.ytmusictv.R;
import dev.ytmusictv.nativeapp.model.NativeSongPage;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider;
import dev.ytmusictv.nativeapp.remote.Library;
import dev.ytmusictv.nativeapp.remote.Problem;
import dev.ytmusictv.nativeapp.spotify.SongChoice;
import dev.ytmusictv.nativeapp.spotify.SpotifyApi;
import dev.ytmusictv.nativeapp.spotify.SpotifyApi.Part;
import dev.ytmusictv.nativeapp.spotify.SpotifyApi.Source;
import dev.ytmusictv.nativeapp.spotify.TvAuthorization;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** TV-only library transfer. No phone listener, phone permissions or shared Spotify session. */
final class SpotifyPanel implements AutoCloseable {
    private final NativeTvActivity tv;
    private final SpotifyApi api;
    private final Consumer<Library.Playlist> saved;
    private final PlaylistEditor editor;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Future<?> task;
    private AlertDialog dialog;
    private TvAuthorization listener;
    private boolean paused, signingIn;
    private Runnable afterBrowser;
    private int generation;

    SpotifyPanel(NativeTvActivity tv, PlaylistEditor editor, Consumer<Library.Playlist> saved) {
        this.tv = tv;
        this.editor = editor;
        this.saved = saved;
        api = new SpotifyApi(tv);
    }

    private AlertDialog.Builder panel(String title) {
        return new AlertDialog.Builder(tv, R.style.AppDialogTheme).setTitle(title);
    }

    private void display(AlertDialog.Builder builder) {
        if (dialog != null) dialog.dismiss();
        dialog = builder.create();
        tv.showPanel(dialog);
    }

    private void stop() {
        generation++;
        if (task != null) task.cancel(true);
        if (listener != null) listener.close();
        listener = null;
        signingIn = false;
        afterBrowser = null;
        if (dialog != null) dialog.dismiss();
        dialog = null;
    }

    void pause() {
        paused = true;
        if (!signingIn) stop();
    }

    void resume() {
        paused = false;
        if (afterBrowser != null) {
            Runnable next = afterBrowser;
            afterBrowser = null;
            next.run();
        }
    }

    @Override public void close() { stop(); worker.shutdownNow(); }

    private void error(String message) {
        display(panel("Spotify").setMessage(message).setPositiveButton("Try again", (d,w) -> open())
                .setNegativeButton("Close", null));
    }

    private <T> void run(String status, Callable<T> action, Consumer<T> done) {
        int token = ++generation;
        display(panel("Spotify").setMessage(status).setNegativeButton("Cancel", (d,w) -> stop())
                .setOnCancelListener(d -> stop()));
        task = worker.submit(() -> {
            Runnable result;
            try {
                T data = action.call();
                result = () -> done.accept(data);
            } catch (Exception failure) {
                String message = failure instanceof Problem ? failure.getMessage() :
                        "Could not load Spotify. Check the TV connection and try again.";
                result = () -> error(message);
            }
            Runnable deliver = result;
            tv.runOnUiThread(() -> {
                if (token != generation || tv.isFinishing()) return;
                signingIn = false;
                listener = null;
                if (dialog != null) dialog.dismiss();
                if (paused) afterBrowser = deliver;
                else deliver.run();
            });
        });
    }

    void open() {
        run("Checking connection…", api::connected, connected -> {
            if (connected) menu();
            else display(panel("Connect Spotify").setMessage("Sign in using the TV browser. This TV will remember your account until you disconnect or Spotify requires sign-in again. Anyone using this TV can access your lists. After approval, return to TV Music.")
                    .setPositiveButton("Sign in on TV", (d,w) -> startLogin()).setNegativeButton("Cancel", null));
        });
    }

    private void startLogin() {
        signingIn = true;
        int token = generation + 1;
        run("Finish signing in with Spotify in the TV browser. Return to TV Music when done.", () -> {
            try (TvAuthorization attempt = new TvAuthorization()) {
                Uri link = Uri.parse(attempt.url());
                tv.runOnUiThread(() -> {
                    if (token != generation || paused || tv.isFinishing()) { attempt.close(); return; }
                    listener = attempt;
                    try {
                        tv.startActivity(new Intent(Intent.ACTION_VIEW, link).addCategory(Intent.CATEGORY_BROWSABLE));
                    } catch (RuntimeException missing) {
                        stop();
                        error("Install a browser on this TV or use Connect Spotify on the phone remote.");
                    }
                });
                String code = attempt.await();
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                api.connect(attempt, code);
                return true;
            }
        }, success -> menu());
    }

    private void menu() {
        display(panel("Spotify").setItems(new String[]{"Liked Songs", "My playlists", "Disconnect Spotify"},
                (d,which) -> {
                    if (which == 0) load(SpotifyApi.likes(), 0);
                    else if (which == 1) run("Loading your playlists…", api::playlists, this::playlists);
                    else display(panel("Disconnect Spotify?").setMessage("Remove Spotify access from TV Music. Saved TV playlists and the browser’s own sign-in stay on this TV.")
                            .setNegativeButton("Cancel", null).setPositiveButton("Disconnect", (a,w) ->
                                run("Disconnecting…", () -> { api.disconnect(); return true; },
                                    ok -> Toast.makeText(tv,"Spotify disconnected",Toast.LENGTH_SHORT).show())));
                }).setNegativeButton("Close", null));
    }

    private void playlists(List<Source> choices) {
        if (choices.isEmpty()) {
            display(panel("My playlists").setMessage("No playlists owned by this account.")
                    .setPositiveButton("Back", (d,w) -> menu()));
            return;
        }
        String[] labels = new String[choices.size()];
        for (int i=0; i<labels.length; i++) labels[i] = choices.get(i).name;
        display(panel("My playlists").setItems(labels,(d,w) -> load(choices.get(w),0))
                .setNegativeButton("Back", (d,w) -> menu()));
    }

    private void load(Source source, int offset) {
        run("Loading songs…", () -> api.songs(source, offset), part -> {
            String range = part.total > 200 ? "Entries "+(offset+1)+"–"+Math.min(part.total,offset+200)+" of "+part.total+". " : "";
            String skip = part.skipped==0 ? "" : part.skipped+" unavailable entries skipped. ";
            String info = part.songs.isEmpty() ? "No supported songs here." :
                    "Match "+PlaylistEditor.count(part.songs.size())+" by sending titles and artists to YouTube Music. Review matches before saving a new shared TV playlist.";
            AlertDialog.Builder prompt = panel(source.name).setMessage(range+skip+info).setNegativeButton("Cancel",null);
            if (!part.songs.isEmpty()) prompt.setPositiveButton("Match",(d,w) -> match(source,part));
            if (part.more()) prompt.setNeutralButton("Next part",(d,w) -> load(source,offset+200));
            display(prompt);
        });
    }

    private void match(Source source, Part part) {
        int token = generation+1;
        run("Matching songs…", () -> {
            List<SongChoice> choices = new ArrayList<>();
            Map<String,List<NativeTrack>> cache = new HashMap<>();
            try (NativeMusicProvider provider = new NativeMusicProvider(null,null)) {
                for (SpotifyApi.Song song : part.songs) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                    String query = song.title+" "+song.artist;
                    int number = choices.size()+1;
                    tv.runOnUiThread(() -> {
                        if (token==generation && dialog!=null)
                            dialog.setMessage("Matching "+number+" of "+part.songs.size()+"\n"+song.title);
                    });
                    List<NativeTrack> options = cache.get(query);
                    if (options==null) {
                        if (number>1) Thread.sleep(350);
                        options = provider.searchPage(query, NativeSongPage.Filter.SONG).tracks;
                        cache.put(query, options);
                    }
                    choices.add(new SongChoice(song, options));
                }
            }
            return choices;
        }, choices -> review(source,part,choices,0));
    }

    private void review(Source source, Part part, List<SongChoice> choices, int focus) {
        String[] labels = new String[choices.size()];
        List<NativeTrack> selected = new ArrayList<>();
        for (int i=0; i<choices.size(); i++) {
            SongChoice row = choices.get(i);
            if (row.selected!=null) selected.add(row.selected);
            labels[i] = row.selected==null ? "Skip · "+row.song.title+" · "+row.song.artist :
                    "✓ "+row.selected.title+" · "+row.selected.artist;
        }
        String suffix = part.total<=200 ? "" : " · Part "+(part.start/200+1);
        String title = source.name.substring(0,Math.min(source.name.length(),100-suffix.length()))
                .replaceAll("[\\uD800-\\uDBFF]$","").trim()+suffix;
        AlertDialog.Builder review = panel(selected.size()+" of "+choices.size()+" selected")
                .setItems(labels, (d,i) -> {
                    SongChoice row = choices.get(i);
                    String[] recordings = new String[row.matches.size()+1];
                    recordings[0] = row.matches.isEmpty() ? "No matches · Skip" : "Skip";
                    for (int j=0; j<row.matches.size(); j++) {
                        NativeTrack t = row.matches.get(j);
                        recordings[j+1] = t.title+" · "+t.artist+" · "+t.album;
                    }
                    display(panel(row.song.title+" · "+row.song.artist)
                            .setItems(recordings, (a,n) -> {
                                row.selected = n==0 ? null : row.matches.get(n-1);
                                review(source,part,choices,i);
                            }).setOnCancelListener(a -> review(source,part,choices,i)));
                }).setNegativeButton("Cancel",null);
        if (!selected.isEmpty()) review.setPositiveButton("Save as new", (d,w) -> editor.importList(title,selected,saved));
        display(review);
        dialog.getListView().setSelection(focus);
    }
}
