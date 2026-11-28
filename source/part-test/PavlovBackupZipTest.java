package dev.offline.obbinstaller;

import java.io.IOException;
import java.nio.file.*;
import java.util.Map;
import java.util.zip.*;

public final class PavlovBackupZipTest {
    private static final String PAK = "pakchunk1011-Android_ASTC.pak";
    private static final Map<String, Pavlov2483.Entry> EXPECTED = Map.of(PAK, new Pavlov2483.Entry(3, ""));

    public static void main(String[] args) throws Exception {
        Path archive = Files.createTempFile("pavlabz-backup-", ".zip");
        try {
            write(archive, 3, "backup/paks/" + PAK, "README.txt");
            try (ZipFile zip = new ZipFile(archive.toFile())) {
                Map<String, ZipEntry> index = PavlovBackupZip.index(zip, EXPECTED);
                if (index.size() != 1) throw new AssertionError("Expected one recognized PAK");
                try (java.io.InputStream data = zip.getInputStream(index.get(PAK))) {
                    if (!java.util.Arrays.equals(data.readAllBytes(), new byte[3]))
                        throw new AssertionError("Indexed PAK content differs");
                }
            }
            reject(archive, 3, "a/" + PAK, "b/" + PAK);
            reject(archive, 3, "../" + PAK);
            write(archive, 4, PAK);
            try (ZipFile zip = new ZipFile(archive.toFile())) {
                if (PavlovBackupZip.index(zip, EXPECTED).size() != 1) throw new AssertionError("Different size rejected");
            }
            reject(archive, 3, "unrelated.pak");
        } finally {
            Files.delete(archive);
        }
        System.out.println("PASS: ZIP PAK selection, nesting, duplicate rejection, path checks, different sizes.");
    }

    private static void write(Path path, int size, String... names) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(path))) {
            for (String name : names) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(new byte[size]);
                zip.closeEntry();
            }
        }
    }

    private static void reject(Path archive, int size, String... names) throws Exception {
        write(archive, size, names);
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            try {
                PavlovBackupZip.index(zip, EXPECTED);
            } catch (IOException rejected) {
                return;
            }
        }
        throw new AssertionError("Invalid archive accepted");
    }
}
