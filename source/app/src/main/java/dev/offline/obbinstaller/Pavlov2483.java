package dev.offline.obbinstaller;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.*;

final class Pavlov2483 {
    static final String PACKAGE = "com.vankrupt.pavlov";
    static final String ASSET = "pavlov-2483-reference.tsv";
    static final String OPERATION = "PAVLOV_REPAIR_V1";
    static final int VERSION = 2483;
    static final int FILE_COUNT = 225;
    private static final Set<String> REPAIR_NAMES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "pakchunk0-Android_ASTC.pak", "pakchunk100-Android_ASTC.pak",
            "pakchunk1000-Android_ASTC.pak", "pakchunk1022-Android_ASTC.pak",
            "pakchunk1024-Android_ASTC.pak", "pakchunk1100-Android_ASTC.pak",
            "pakchunk1101-Android_ASTC.pak", "pakchunk1103-Android_ASTC.pak")));
    final String manifestHash;
    final Map<String, Entry> files = new LinkedHashMap<>();

    static final class Entry {
        final long size;
        final String sha256;

        Entry(long size, String sha256) {
            this.size = size;
            this.sha256 = sha256;
        }
    }

    Pavlov2483(InputStream input) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (bytes.size() + count > 65536) throw new IOException("Pavlov reference is too large");
            bytes.write(buffer, 0, count);
        }
        byte[] raw = bytes.toByteArray();
        manifestHash = Payload.hex(MessageDigest.getInstance("SHA-256").digest(raw));
        String[] lines = new String(raw, StandardCharsets.UTF_8).split("\n");
        if (lines.length != FILE_COUNT + 1 || !lines[0].equals(Integer.toString(VERSION))) {
            throw new IOException("Wrong Pavlov reference build or file count");
        }
        for (int line = 1; line < lines.length; line++) {
            String[] fields = lines[line].split("\t", -1);
            if (fields.length != 3 || !fields[0].matches("pakchunk[0-9]+(?:optional)?-Android_ASTC\\.pak")
                    || !fields[1].matches("[1-9][0-9]{0,10}") || !fields[2].matches("[a-f0-9]{64}")
                    || files.put(fields[0], new Entry(Long.parseLong(fields[1]), fields[2])) != null) {
                throw new IOException("Invalid Pavlov reference entry");
            }
        }
    }

    interface DeviceCheck {
        void verify() throws Exception;
    }

    void repair(File dir, DataInputStream in, DataOutputStream out, int profile) throws Exception {
        repair(dir, in, out, () -> requireCompatibleDevice(profile));
    }

    void repair(File dir, DataInputStream in, DataOutputStream out, DeviceCheck device) throws Exception {
        int count = in.readInt();
        if (count < 1 || count > FILE_COUNT) throw new IOException("Select at least one backup PAK");
        Set<String> provided = new HashSet<>();
        for (int i = 0; i < count; i++) {
            String name = in.readUTF();
            if (!files.containsKey(name) || !provided.add(name)) throw new IOException("Invalid backup filename: " + name);
        }
        device.verify();
        checkLayout(dir);
        Helper.say(out, "Checking the eight Pavlov 2483 repair PAKs…");
        List<String> pending = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        long required = 64L * 1024 * 1024;
        for (Map.Entry<String, Entry> entry : files.entrySet()) {
            String name = entry.getKey();
            if (!REPAIR_NAMES.contains(name)) continue;
            if (!matches(new File(dir, name), entry.getValue())) {
                pending.add(name);
                if (!provided.contains(name)) missing.add(name);
                required = Math.addExact(required, entry.getValue().size);
            }
        }
        if (!missing.isEmpty()) {
            String list = String.join(", ", missing.subList(0, Math.min(missing.size(), 8)));
            throw new IOException("Select " + missing.size() + " more backup PAK(s): " + list
                    + (missing.size() > 8 ? ", …" : "") + ". No files replaced");
        }
        if (pending.isEmpty()) {
            Helper.say(out, "DONE: The eight repair PAKs already match the saved 2483 reference.");
            return;
        }
        if (dir.getUsableSpace() < required) {
            throw new IOException("Repair needs " + ((required + 1048575) / 1048576)
                    + " MiB free to verify all replacements before writing them");
        }

        Map<String, File> staged = new LinkedHashMap<>();
        try {
            for (String name : pending) {
                Entry entry = files.get(name);
                File stage = File.createTempFile(".pavlov-stock-", ".part", dir);
                staged.put(name, stage);
                Helper.say(out, "PAK:" + name);
                if (in.readLong() != entry.size) throw new IOException("Incorrect backup size: " + name);
                try (FileOutputStream sink = new FileOutputStream(stage)) {
                    copyExactly(in, sink, entry.size);
                    if (!in.readBoolean()) throw new IOException("Backup has unexpected extra data: " + name);
                    sink.getFD().sync();
                }
                if (!matches(stage, entry)) throw new IOException("Backup SHA-256 differs from the saved reference: " + name);
            }
            device.verify();
            checkLayout(dir);
            Helper.say(out, "All selected replacements verified. Writing exact filenames…");
            for (Map.Entry<String, File> entry : staged.entrySet()) {
                String name = entry.getKey();
                File target = new File(dir, name);
                Files.move(entry.getValue().toPath(), target.toPath(),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                if (!matches(target, files.get(name))) throw new IOException("Written PAK failed verification: " + name);
            }
            Helper.say(out, "DONE: Repaired " + pending.size() + " PAK(s). The eight repair PAKs match the saved Quest reference.");
        } finally {
            for (File stage : staged.values()) {
                if (stage.exists() && !stage.delete()) System.err.println("Staging file remains: " + stage.getName());
            }
        }
    }

    static void copyExactly(InputStream in, OutputStream out, long size) throws IOException {
        byte[] buffer = new byte[1024 * 1024];
        for (long remaining = size; remaining > 0;) {
            int read = in.read(buffer, 0, (int) Math.min(remaining, buffer.length));
            if (read < 0) throw new EOFException("Backup ended early");
            out.write(buffer, 0, read);
            remaining -= read;
        }
    }

    private void checkLayout(File dir) throws IOException {
        File[] listing = dir.listFiles();
        if (listing == null || !Files.isDirectory(dir.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Cannot read the Pavlov 2483 game folder");
        }
        File emptyUpdate = null;
        for (File entry : listing) {
            String name = entry.getName();
            if (!entry.getCanonicalFile().equals(entry.getAbsoluteFile()))
                throw new IOException("Redirected Pavlov entry: " + name);
            if (entry.isDirectory()) {
                String[] children = "update".equals(name) ? entry.list() : null;
                if (children != null && children.length == 0) {
                    emptyUpdate = entry;
                    continue;
                }
                throw new IOException("Subfolder contains files or cannot be inspected: " + name
                        + ". Open View Pavlov OBB folder to inspect it");
            }
            if (name.toLowerCase(Locale.ROOT).endsWith(".pak") && !files.containsKey(name))
                throw new IOException("Unexpected Pavlov PAK: " + name);
            if (name.matches("(?:main|patch)\\.[0-9]+\\.com\\.vankrupt\\.pavlov\\.obb"))
                throw new IOException("Legacy Pavlov OBB found: " + name + ". Restore the 2483 folder before repairing");
        }
        if (emptyUpdate != null) Files.deleteIfExists(emptyUpdate.toPath());
    }

    static boolean matches(File path, Entry entry) throws Exception {
        return Files.isRegularFile(path.toPath(), LinkOption.NOFOLLOW_LINKS) && path.length() == entry.size
                && Payload.hash(path).equals(entry.sha256);
    }

    private static void requireCompatibleDevice(int profile) throws Exception {
        String user = Integer.toString(profile);
        if (!readCommand("/system/bin/am", "get-current-user").trim().equals(user))
            throw new IOException("Switch to the Quest profile running the installer");
        String installed = readCommand("/system/bin/pm", "list", "packages", "--show-versioncode",
                "--user", user, PACKAGE);
        if (!Arrays.asList(installed.split("\n")).contains("package:" + PACKAGE + " versionCode:" + VERSION))
            throw new IOException("Pavlov build 2483 (1.0.32) must already be installed");
        if (!readCommand("/system/bin/pidof", PACKAGE).trim().isEmpty())
            throw new IOException("Close Pavlov before repairing its files");
    }

    private static String readCommand(String... command) throws Exception {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) output.append(line).append('\n');
        }
        int status = process.waitFor();
        if (status != 0 && !(command[0].endsWith("/pidof") && status == 1 && output.length() == 0))
            throw new IOException("Could not check the installed Pavlov build or profile");
        return output.toString();
    }
}
