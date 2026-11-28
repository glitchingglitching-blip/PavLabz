package dev.offline.obbinstaller;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;

/** Streams one release asset and resumes a transient network failure within the same install. */
final class ReleaseDownload {
    interface ConnectionFactory {
        HttpURLConnection open(long offset) throws IOException;
    }

    interface ChunkSink {
        void write(byte[] buffer, int length) throws IOException;
    }

    private static final int MAX_RETRIES = 3;

    static void transfer(String name, long size, ConnectionFactory factory, ChunkSink sink)
            throws IOException {
        byte[] buffer = new byte[1024 * 1024];
        long received = 0;
        int retries = 0;
        boolean complete = false;
        while (!complete) {
            HttpURLConnection connection = null;
            try {
                connection = open(factory, received);
                checkResponse(connection, name, received, size);
                try (InputStream input = openBody(connection)) {
                    while (received < size) {
                        int length = read(input, buffer, (int) Math.min(buffer.length, size - received));
                        if (length < 0) throw new Retryable(new IOException("Stream ended early"));
                        if (length == 0) continue;
                        sink.write(buffer, length);
                        received += length;
                    }
                    if (read(input, buffer, 1) != -1)
                        throw new IOException("GitHub part is larger than expected: " + name);
                }
                complete = true;
            } catch (Retryable failure) {
                if (received == size || retries == MAX_RETRIES || Thread.currentThread().isInterrupted()) {
                    throw new IOException("Download interrupted for " + name + " at " + received
                            + " of " + size + " bytes. Retry the installation.", failure.getCause());
                }
                retries++;
                try {
                    Thread.sleep(500L * retries);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Download interrupted: " + name, interrupted);
                }
            } finally {
                if (connection != null) connection.disconnect();
            }
        }
    }

    private static void checkResponse(HttpURLConnection response, String name, long offset, long size)
            throws IOException {
        int status;
        try {
            status = response.getResponseCode();
        } catch (IOException failure) {
            throw new Retryable(failure);
        }
        if (status == 408 || status == 429 || (status >= 500 && status <= 599))
            throw new Retryable(new IOException("GitHub returned HTTP " + status));
        String expectedRange = "bytes " + offset + "-" + (size - 1) + "/" + size;
        if (offset == 0 ? status != 200 :
                status != 206 || !expectedRange.equals(response.getHeaderField("Content-Range"))) {
            throw new IOException("Unexpected GitHub response for " + name + " at byte " + offset
                    + " (HTTP " + status + "). Retry the installation.");
        }
        long length = response.getContentLengthLong();
        String encoding = response.getContentEncoding();
        String type = response.getContentType();
        if ((length != -1 && length != size - offset)
                || (encoding != null && !encoding.equalsIgnoreCase("identity"))
                || (type != null && type.toLowerCase(java.util.Locale.ROOT).contains("text/html")))
            throw new IOException("Invalid GitHub response headers for " + name);
    }

    private static HttpURLConnection open(ConnectionFactory factory, long offset) throws Retryable {
        try {
            return factory.open(offset);
        } catch (IOException failure) {
            throw new Retryable(failure);
        }
    }

    private static InputStream openBody(HttpURLConnection response) throws Retryable {
        try {
            return response.getInputStream();
        } catch (IOException failure) {
            throw new Retryable(failure);
        }
    }

    private static int read(InputStream input, byte[] buffer, int count) throws Retryable {
        try {
            return input.read(buffer, 0, count);
        } catch (IOException failure) {
            throw new Retryable(failure);
        }
    }

    private static final class Retryable extends IOException {
        Retryable(IOException cause) { super(cause); }
    }
}
