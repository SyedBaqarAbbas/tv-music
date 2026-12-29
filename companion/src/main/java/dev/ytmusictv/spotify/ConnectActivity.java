package dev.ytmusictv.spotify;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;
import com.spotify.sdk.android.auth.AuthorizationClient;
import com.spotify.sdk.android.auth.AuthorizationRequest;
import com.spotify.sdk.android.auth.AuthorizationResponse;
import com.spotify.sdk.android.auth.PKCEInformation;
import java.util.UUID;

/** Only bridges a code to the fixed HTTPS page. The original tab holds the verifier. */
public final class ConnectActivity extends Activity {
    static final String REDIRECT = "dev.ytmusictv.spotify://auth/callback";
    static final String PAGE = "https://syedbaqarabbas.github.io/tv-music/spotify.html";
    static final String CLIENT = "df82402f354b4ca1868f75f3ee7c707e";
    private static final int LOGIN = 42;
    private String state;

    static boolean valid(Uri uri) {
        if (uri == null || !uri.isHierarchical() || !"dev.ytmusictv.spotify".equals(uri.getScheme())
                || !"signin".equals(uri.getAuthority()) || !"/start".equals(uri.getPath())
                || uri.getFragment() != null || uri.getQueryParameterNames().size() != 2) return false;
        for (String key : new String[]{"state", "challenge"}) {
            if (uri.getQueryParameters(key).size() != 1 || !uri.getQueryParameter(key).matches("[A-Za-z0-9_-]{43}"))
                return false;
        }
        return true;
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Uri link = getIntent().getData();
        if (!Intent.ACTION_VIEW.equals(getIntent().getAction()) || !valid(link)) { finish(); return; }
        if (saved != null && (state = saved.getString("state")) != null) return;
        new AlertDialog.Builder(this).setTitle("Connect Spotify to TV Music?")
                .setMessage("Continue only if you started this from TV Music. Your browser will let you choose Liked Songs or a playlist to copy.")
                .setPositiveButton("Continue", (dialog, which) -> start(link))
                .setNegativeButton("Cancel", (dialog, which) -> finish())
                .setOnCancelListener(dialog -> finish()).show();
    }

    private void start(Uri link) {
        state = UUID.randomUUID().toString();
        AuthorizationRequest request = new AuthorizationRequest.Builder(CLIENT, AuthorizationResponse.Type.CODE, REDIRECT)
                .setState(state)
                .setScopes(new String[]{"user-library-read", "playlist-read-private"})
                .setPkceInformation(new PKCEInformation("", link.getQueryParameter("challenge"), "S256"))
                .build();
        try {
            AuthorizationClient.openLoginActivity(this, LOGIN, request);
        } catch (RuntimeException unavailable) {
            failed();
        }
    }

    @Override protected void onSaveInstanceState(Bundle saved) {
        super.onSaveInstanceState(saved);
        saved.putString("state", state);
    }

    static Uri destination(String browserState, String code) {
        String fragment = new Uri.Builder().appendQueryParameter("android", "1")
                .appendQueryParameter("state", browserState).appendQueryParameter("code", code).build().getEncodedQuery();
        return Uri.parse(PAGE).buildUpon().encodedFragment(fragment).build();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != LOGIN || state == null) return;
        try {
            AuthorizationResponse response = AuthorizationClient.getResponse(result, data);
            if (response.getType() != AuthorizationResponse.Type.CODE || response.getCode() == null
                    || !state.equals(response.getState())) { failed(); return; }
            String browserState = getIntent().getData().getQueryParameter("state");
            // Never return codes to a caller-provided URI, package or activity result.
            Intent browser = new Intent(Intent.ACTION_VIEW, destination(browserState, response.getCode()))
                    .addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(browser);
            finish();
        } catch (RuntimeException unavailable) { failed(); }
    }

    private void failed() {
        Toast.makeText(this, "Sign-in stopped. Return to TV Music and try browser sign-in.", Toast.LENGTH_LONG).show();
        finish();
    }
}
