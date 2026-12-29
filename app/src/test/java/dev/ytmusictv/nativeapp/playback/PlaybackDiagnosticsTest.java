package dev.ytmusictv.nativeapp.playback;

import static dev.ytmusictv.nativeapp.playback.PlaybackDiagnostics.Event.*;
import static org.junit.Assert.*;

import android.content.Context;
import android.net.Uri;
import androidx.media3.common.PlaybackException;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import java.io.IOException;
import java.net.UnknownHostException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class PlaybackDiagnosticsTest {
    private final Context context = RuntimeEnvironment.getApplication();
    private final PlaybackDiagnostics player = new PlaybackDiagnostics(context);

    @Test public void optInAndDeletionAreSharedAcrossReadersAndWriters() {
        var settings = new PlaybackDiagnostics(context);
        var storage = context.getSharedPreferences("playback_diagnostics", Context.MODE_PRIVATE);
        assertFalse(settings.isEnabled());
        player.record(PLAYBACK_FAILED);
        assertTrue(storage.getAll().isEmpty());

        settings.setEnabled(true);
        assertTrue(player.isEnabled());
        assertEquals("", player.read());
        player.record(AUDIO_REQUESTED);
        assertTrue(new PlaybackDiagnostics(context).read().endsWith(" AUDIO_REQUESTED"));

        settings.setEnabled(false);
        player.record(READY);
        assertTrue(storage.getAll().isEmpty());
        assertEquals("", player.read());
        settings.setEnabled(true);
        assertEquals("", new PlaybackDiagnostics(context).read());
    }

    @Test public void historyRotatesInOrderWithUtcTimestamps() {
        player.setEnabled(true);
        player.record(MANUAL_RETRY);
        player.record(AUDIO_REQUESTED);
        for (int i = 0; i < 98; i++) player.record(READY);
        player.record(VIDEO_FALLBACK);
        String[] lines = new PlaybackDiagnostics(context).read().split("\n");
        assertEquals(101, lines.length);
        assertTrue(lines[0].contains("ISO 8601 UTC"));
        assertTrue(lines[1].endsWith(" AUDIO_REQUESTED"));
        assertTrue(lines[100].endsWith(" VIDEO_FALLBACK"));
        for (int i = 1; i < lines.length; i++) {
            String timestamp = lines[i].split(" ")[0];
            assertTrue(timestamp.endsWith("Z"));
            Instant.parse(timestamp);
        }
    }

    @Test public void keepsOnlyTypedFailureDetailsEvenWithNestedErrors() {
        String secret = "private-track?token=secret";
        var response = new HttpDataSource.InvalidResponseCodeException(403, secret, null,
                Map.of("Cookie", List.of(secret)), new DataSpec(Uri.parse("https://example.invalid/" + secret)),
                secret.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        player.setEnabled(true);
        player.record(AUTO_RETRY, new PlaybackException(secret, response, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS));
        player.record(AUDIO_RESOLUTION_FAILED, new IOException(secret, new UnknownHostException(secret)));
        player.record(AUDIO_RESOLUTION_FAILED, new SignInConfirmNotBotException(secret));
        player.record(PLAYBACK_FAILED, new Exception(secret));
        String[] lines = player.read().split("\n");
        assertTrue(lines[1].endsWith(" AUTO_RETRY media3=" + PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS + " cause=HTTP_403"));
        assertTrue(lines[2].endsWith(" AUDIO_RESOLUTION_FAILED cause=DNS"));
        assertTrue(lines[3].endsWith(" AUDIO_RESOLUTION_FAILED cause=VERIFICATION_REQUIRED"));
        assertTrue(lines[4].endsWith(" PLAYBACK_FAILED cause=OTHER"));
        String persisted = context.getSharedPreferences("playback_diagnostics", Context.MODE_PRIVATE).getAll().toString();
        assertFalse(persisted.contains(secret));
        assertFalse(persisted.contains("Cookie"));
        assertFalse(persisted.contains("https"));
    }
}
