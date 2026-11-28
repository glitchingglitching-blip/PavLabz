package dev.offline.obbinstaller;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class ReleaseDownloadTest {
    public static void main(String[] args) throws IOException {
        byte[] full = "abcdefghij".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream received = new ByteArrayOutputStream();
        List<Long> offsets = new ArrayList<>();
        ReleaseDownload.transfer("test.part001", full.length, offset -> {
            offsets.add(offset);
            if (offset == 0) return reply(200, null, 10, Arrays.copyOf(full, 4));
            return reply(206, "bytes 4-9/10", 6, Arrays.copyOfRange(full, 4, full.length));
        }, (buffer, count) -> received.write(buffer, 0, count));
        if (!offsets.equals(Arrays.asList(0L, 4L)) || !Arrays.equals(full, received.toByteArray()))
            throw new AssertionError("Interrupted download did not resume byte for byte");

        received.reset();
        try {
            ReleaseDownload.transfer("test.part001", full.length,
                offset -> offset == 0 ? reply(200, null, 10, Arrays.copyOf(full, 4))
                                      : reply(206, "bytes 3-9/10", 7, Arrays.copyOfRange(full, 3, full.length)),
                (buffer, count) -> received.write(buffer, 0, count));
            throw new AssertionError("Incorrect range accepted");
        } catch (IOException expected) {
            if (received.size() != 4) throw new AssertionError("Invalid response appended data", expected);
        }

        offsets.clear();
        IOException destinationError = new IOException("Destination disconnected");
        try {
            ReleaseDownload.transfer("test.part001", full.length, offset -> {
                offsets.add(offset);
                return reply(200, null, 10, full);
            }, (buffer, count) -> { throw destinationError; });
            throw new AssertionError("Destination failure ignored");
        } catch (IOException expected) {
            if (expected != destinationError || !offsets.equals(Arrays.asList(0L)))
                throw new AssertionError("Destination write error was retried as a download", expected);
        }
        System.out.println("PASS: Exact resume after disconnect, rejection of wrong range, and no retry on a destination write error.");
    }

    private static HttpURLConnection reply(int status, String range, long length, byte[] body)
            throws IOException {
        return new HttpURLConnection(new URL("https://example.invalid/fixture")) {
            @Override public void connect() {}
            @Override public void disconnect() {}
            @Override public boolean usingProxy() { return false; }
            @Override public int getResponseCode() { return status; }
            @Override public long getContentLengthLong() { return length; }
            @Override public String getHeaderField(String field) {
                return "Content-Range".equals(field) ? range : null;
            }
            @Override public InputStream getInputStream() { return new ByteArrayInputStream(body); }
        };
    }
}
