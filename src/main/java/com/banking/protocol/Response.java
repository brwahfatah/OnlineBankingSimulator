package com.banking.protocol;

/**
 * Formats server responses in a consistent way.
 *
 * Every response follows this format:
 *   STATUS message
 *   [optional detail lines]
 *   END
 *
 * STATUS is either OK or ERROR. The END marker lets the client know
 * when the full response has been received.
 */
public final class Response {

    public static final String END_MARKER = "END";

    private Response() { }

    /** Single-line success response. */
    public static String ok(String message) {
        return "OK " + message + "\n" + END_MARKER;
    }

    /** Multi-line success response (e.g. for history). */
    public static String ok(String header, String body) {
        return "OK " + header + "\n" + body + "\n" + END_MARKER;
    }

    /** Error response. */
    public static String error(String message) {
        return "ERROR " + message + "\n" + END_MARKER;
    }
}
