package dev.ytmusictv.nativeapp.playback;

import static org.junit.Assert.*;

import android.content.Context;
import dev.ytmusictv.nativeapp.InstallDefaults;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class PlaybackDefaultsTest {
    private final Context context = RuntimeEnvironment.getApplication();

    private NativePlaybackEngine open() {
        return new NativePlaybackEngine(context, (track, video) -> { throw new AssertionError(); });
    }

    @Test public void newPlayerEnablesBackgroundButKeepsLoggingOptIn() {
        try (NativePlaybackEngine engine = open()) {
            assertTrue(engine.snapshot().getBoolean("background"));
            assertFalse(new PlaybackDiagnostics(context).isEnabled());
            engine.handle(NativePlaybackCommands.SET_BACKGROUND, NativePlaybackCommands.boolArgs(false));
        }
        assertTrue(InstallDefaults.useSleekDefaults(context));
        try (NativePlaybackEngine engine = open()) {
            assertFalse(engine.snapshot().getBoolean("background"));
            engine.handle(NativePlaybackCommands.SET_BACKGROUND, NativePlaybackCommands.boolArgs(true));
        }
        try (NativePlaybackEngine engine = open()) {
            assertTrue(engine.snapshot().getBoolean("background"));
        }
    }

    @Test public void anOldQueueAlonePreservesThePriorProfile() {
        context.getSharedPreferences("native_playback", 0).edit()
                .putString("checkpoint", "{\"entries\":[],\"background\":false}").apply();
        try (NativePlaybackEngine engine = open()) {
            assertFalse(engine.snapshot().getBoolean("background"));
            assertFalse(InstallDefaults.useSleekDefaults(context));
        }
    }
}
