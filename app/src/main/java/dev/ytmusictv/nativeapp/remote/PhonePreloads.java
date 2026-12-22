package dev.ytmusictv.nativeapp.remote;

import dev.ytmusictv.nativeapp.model.NativeSongPage;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.remote.Phones.Phone;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Main-thread view of approved phones' visible search results. Never accept URLs or arbitrary tracks. */
final class PhonePreloads {
    private static final long VISIBLE_MS = 5_000;
    private static final class Preview {
        final NativeSongPage page;
        final NativeTrack focus;
        long expires;
        Preview(NativeSongPage page, NativeTrack focus) { this.page = page; this.focus = focus; }
    }
    private final Map<Phone,Preview> active = new LinkedHashMap<>();

    boolean update(Phone phone, String firstId, String selection, long now) {
        NativeSongPage page = phone.more;
        if (!phone.allowed() || page == null || page.filter == null || page.tracks.isEmpty()
                || !page.tracks.get(0).videoId.equals(firstId)) return remove(phone);
        Preview old = active.get(phone);
        NativeTrack focused = null;
        if (!selection.isEmpty()) {
            for (NativeTrack row : page.tracks) {
                if (row.videoId.equals(selection)) { focused = row; break; }
            }
        }
        boolean changed = old == null || old.page != page || old.focus != focused;
        if (changed) {
            active.remove(phone);
            old = new Preview(page, focused);
            active.put(phone, old);
        }
        old.expires = now + VISIBLE_MS;
        return changed;
    }

    boolean remove(Phone phone) { return active.remove(phone) != null; }
    void clear() { active.clear(); }
    void expire(long now) {
        active.entrySet().removeIf(e -> !e.getKey().allowed() || e.getKey().more != e.getValue().page
                || e.getValue().expires <= now);
    }
    long nextExpiry() {
        long next = Long.MAX_VALUE;
        for (Preview p : active.values()) next = Math.min(next, p.expires);
        return next;
    }
    NativeTrack focus() {
        NativeTrack last = null;
        for (Preview p : active.values()) if (p.focus != null) last = p.focus;
        return last;
    }
    List<NativeTrack> rows() {
        // Interleave phones so a full cache still has room for other browsers' first results.
        List<Preview> recent = new ArrayList<>(active.values());
        List<NativeTrack> rows = new ArrayList<>();
        for (int index = 0; index < 3; index++) {
            for (int i = recent.size() - 1; i >= 0; i--) {
                List<NativeTrack> tracks = recent.get(i).page.tracks;
                if (index < tracks.size()) rows.add(tracks.get(index));
            }
        }
        return rows;
    }
}
