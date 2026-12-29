package dev.ytmusictv.nativeapp.playback;

import androidx.media3.datasource.HttpDataSource;
import java.io.IOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import javax.net.ssl.SSLException;
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.exceptions.ParsingException;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException;

/** Keep a safe reason across Media3's source boundary without retaining provider text or URLs. */
@android.annotation.SuppressLint("UnsafeOptInUsageError")
final class PlaybackIssue extends IOException {
    private final String reason;

    PlaybackIssue(Throwable failure) {
        super("The track source could not be loaded. Retry or choose another track.");
        reason = category(failure);
    }

    static String category(Throwable error) {
        String fallback = "OTHER";
        for (int depth = 0; error != null && depth < 12; depth++, error = error.getCause()) {
            if (error instanceof PlaybackIssue issue) return issue.reason;
            if (error instanceof HttpDataSource.InvalidResponseCodeException response) {
                int status = response.responseCode;
                return status >= 100 && status <= 599 ? "HTTP_" + status : "HTTP";
            }
            if (error instanceof UnknownHostException) return "DNS";
            if (error instanceof SocketTimeoutException) return "TIMEOUT";
            if (error instanceof SocketException) return "CONNECT";
            if (error instanceof SSLException) return "TLS";
            if (error instanceof SignInConfirmNotBotException || error instanceof ReCaptchaException)
                return "VERIFICATION_REQUIRED";
            if (error instanceof ContentNotAvailableException) return "CONTENT_UNAVAILABLE";
            if (error instanceof ParsingException) fallback = "PARSING";
            else if (error instanceof ExtractionException) fallback = "EXTRACTION";
            else if (error instanceof IOException) fallback = "IO";
        }
        return fallback;
    }

    static String forTv(Throwable failure) {
        return switch (category(failure)) {
            case "DNS", "TIMEOUT", "CONNECT" -> "Connection failed. Check the TV network and retry.";
            case "TLS" -> "Secure connection failed. Check the TV date and time.";
            case "VERIFICATION_REQUIRED" -> "YouTube requires verification. Try again later.";
            case "CONTENT_UNAVAILABLE" -> "This recording is unavailable. Try another result.";
            case "HTTP_403", "HTTP_410" -> "Stream link rejected. Retry or choose another recording.";
            case "HTTP_429" -> "Too many requests. Wait a while before retrying.";
            default -> "Playback could not continue. Retry this track or skip to the next.";
        };
    }
}
