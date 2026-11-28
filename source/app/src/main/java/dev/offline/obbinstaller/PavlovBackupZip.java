package dev.offline.obbinstaller;

import java.io.IOException;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class PavlovBackupZip {
    static Map<String, ZipEntry> index(ZipFile zip, Map<String, Pavlov2483.Entry> expected)
            throws IOException {
        if (zip.size() > 4096) throw new IOException("ZIP contains too many entries");
        Map<String, ZipEntry> files = new LinkedHashMap<>();
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String path = entry.getName();
            if (path.startsWith("/") || path.contains("\\") || path.contains(":"))
                throw new IOException("Invalid path in the ZIP");
            for (String segment : path.split("/")) {
                if (segment.equals("..")) throw new IOException("Invalid path in the ZIP");
            }
            if (entry.isDirectory()) continue;
            String name = path.substring(path.lastIndexOf('/') + 1);
            Pavlov2483.Entry reference = expected.get(name);
            if (reference == null) continue;
            if (entry.getSize() != reference.size)
                throw new IOException("Backup size does not match 2483: " + name);
            if (files.put(name, entry) != null)
                throw new IOException("ZIP contains more than one " + name);
        }
        if (files.isEmpty()) throw new IOException("No recognized Pavlov 2483 PAKs in the ZIP");
        return files;
    }
}
