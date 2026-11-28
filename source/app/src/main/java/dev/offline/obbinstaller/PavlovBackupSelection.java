package dev.offline.obbinstaller;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;
import java.util.zip.ZipFile;

final class PavlovBackupSelection implements Closeable {
    interface Source {
        InputStream open() throws IOException;
    }

    private final List<Closeable> opened = new ArrayList<>();
    final Map<String, Source> sources = new LinkedHashMap<>();

    void add(ContentResolver resolver, Uri uri, Pavlov2483 reference, File cache) throws IOException {
        if (uri == null || !"content".equals(uri.getScheme())) throw new IOException("Invalid backup document");
        String name;
        try (Cursor info = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (info == null || !info.moveToFirst() || info.isNull(0))
                throw new IOException("Could not read backup filename");
            name = info.getString(0);
        }
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            ParcelFileDescriptor descriptor = resolver.openFileDescriptor(uri, "r");
            if (descriptor == null) throw new IOException("Could not open " + name);
            opened.add(descriptor);
            if (descriptor.getStatSize() < 0)
                throw new IOException("Copy the ZIP into Quest Downloads and select it there");
            ZipFile archive;
            try {
                archive = new ZipFile(new File("/proc/self/fd/" + descriptor.getFd()));
            } catch (IOException failure) {
                // Some providers grant stream access but disallow reopening the descriptor path.
                long length = descriptor.getStatSize();
                if (length <= 0 || cache.getUsableSpace() < length + 64L * 1024 * 1024)
                    throw new IOException("Cannot read this ZIP directly. Free space for a temporary copy or select loose PAKs", failure);
                File temporary = File.createTempFile("pavlov-backup-", ".zip", cache);
                opened.add(() -> {
                    if (temporary.exists() && !temporary.delete())
                        throw new IOException("Could not remove the temporary ZIP");
                });
                try (InputStream input = resolver.openInputStream(uri);
                     OutputStream output = new FileOutputStream(temporary)) {
                    if (input == null) throw new IOException("Could not reopen " + name);
                    Pavlov2483.copyExactly(input, output, length);
                    if (input.read() != -1) throw new IOException("ZIP changed during selection");
                }
                archive = new ZipFile(temporary);
            }
            ZipFile zip = archive;
            opened.add(zip);
            for (Map.Entry<String, java.util.zip.ZipEntry> entry : PavlovBackupZip.index(zip, reference.files).entrySet()) {
                java.util.zip.ZipEntry zipEntry = entry.getValue();
                put(entry.getKey(), () -> zip.getInputStream(zipEntry));
            }
        } else {
            if (!reference.files.containsKey(name)) throw new IOException("Select a 2483 backup PAK or ZIP: " + name);
            put(name, () -> resolver.openInputStream(uri));
        }
    }

    private void put(String name, Source source) throws IOException {
        if (sources.putIfAbsent(name, source) != null) throw new IOException("Selected two copies of " + name);
    }

    @Override public void close() throws IOException {
        IOException first = null;
        for (int i = opened.size() - 1; i >= 0; i--) {
            try {
                opened.get(i).close();
            } catch (IOException error) {
                if (first == null) first = error;
                else first.addSuppressed(error);
            }
        }
        if (first != null) throw first;
    }
}
