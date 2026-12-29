package dev.ytmusictv.nativeapp.remote;

import static org.junit.Assert.*;

import android.os.Looper;
import dev.ytmusictv.nativeapp.playback.PlaybackDiagnostics;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, manifest = Config.NONE)
public class PlaybackLogsRemoteTest {
    private final PlaybackDiagnostics logs = new PlaybackDiagnostics(RuntimeEnvironment.getApplication());
    private final RemoteHost host = new RemoteHost(RuntimeEnvironment.getApplication(), new RemoteHost.Listener() {
        public void refresh() {}
        public void stopped(String reason) { fail(reason); }
        public void confirm(String summary, CompletableFuture<Boolean> decision) { fail(summary); }
    });

    private JSONObject request(String token, String op) throws Exception {
        var task = new FutureTask<>(() -> host.call(token, new JSONObject().put("op", op).put("name", "Phone")));
        new Thread(task).start();
        for (int i = 0; i < 200 && !task.isDone(); i++) {
            Thread.sleep(5);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        return task.get(1, TimeUnit.SECONDS);
    }

    private void denied(String token) {
        var failure = assertThrows(ExecutionException.class, () -> request(token, "playbackLogs"));
        assertTrue(failure.getCause() instanceof Problem);
    }

    @Test public void requiresBothTvOptInAndAnIndependentGrantForEachPhone() throws Exception {
        try {
            host.panel(true);
            assertTrue(request("", "playbackLogs").getBoolean("disconnected"));
            String first = request("", "pair").getString("token");
            String second = request("", "pair").getString("token");
            assertTrue(request(first, "playbackLogs").has("waiting"));
            var phone = host.devices().get(0);
            host.allow(phone);
            host.allow(host.devices().get(1));
            host.grant(phone, Phones.LOCAL | Phones.LOGS);
            assertEquals(Phones.LOCAL, phone.rights());
            logs.setEnabled(true);
            logs.record(PlaybackDiagnostics.Event.READY);
            denied(first);
            host.grant(phone, Phones.LOCAL | Phones.LOGS);
            assertEquals(logs.read(), request(first, "playbackLogs").getString("log"));
            denied(second);
            logs.setEnabled(false);
            denied(first);
            host.revokePlaybackLogs();
            logs.setEnabled(true);
            assertEquals(Phones.LOCAL, phone.rights());
            denied(first);
            host.grant(phone, Phones.LOGS);
            assertEquals("", request(first, "playbackLogs").getString("log"));
            host.remove(phone);
            assertTrue(request(first, "playbackLogs").getBoolean("disconnected"));
        } finally {
            host.close();
        }
    }
}
