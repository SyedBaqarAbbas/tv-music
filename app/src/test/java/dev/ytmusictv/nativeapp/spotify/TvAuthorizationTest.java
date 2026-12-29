package dev.ytmusictv.nativeapp.spotify;

import java.net.*;
import java.io.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;
import org.junit.Test;

public class TvAuthorizationTest {
    private void send(String query) throws Exception {
        try(Socket socket=new Socket("127.0.0.1",8765)){
            socket.setSoTimeout(4000);
            PrintWriter writer=new PrintWriter(socket.getOutputStream());
            writer.print("GET /callback?"+query+" HTTP/1.1\r\nHost: 127.0.0.1:8765\r\n\r\n");
            writer.flush();
            String response=new String(socket.getInputStream().readAllBytes());
            assertFalse(response.contains("one-time"));
        }
    }

    @Test public void acceptsOnlyTheLocalCallbackForThisBrowserAttempt() throws Exception {
        try(TvAuthorization auth=new TvAuthorization()){
            String url=auth.url();
            assertTrue(url.startsWith("https://accounts.spotify.com/authorize?"));
            assertTrue(url.contains("code_challenge_method=S256"));
            assertFalse(url.contains(auth.verifier));
            String state=url.split("&state=")[1].split("&")[0];
            FutureTask<String> code=new FutureTask<>(auth::await);
            new Thread(code).start();
            send("code=wrong&state=other");
            send("code=wrong&state="+state+"&state="+state);
            assertFalse(code.isDone());
            send("state="+state+"&code=one-time");
            assertEquals("one-time",code.get(3,TimeUnit.SECONDS));
        }
    }
}
