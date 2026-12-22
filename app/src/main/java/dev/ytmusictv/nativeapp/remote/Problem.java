package dev.ytmusictv.nativeapp.remote;

/** Only intentional, user-facing errors cross the phone boundary. */
public final class Problem extends RuntimeException {
    public Problem(String message) { super(message); }
}
