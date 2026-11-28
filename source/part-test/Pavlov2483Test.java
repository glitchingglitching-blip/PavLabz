package dev.offline.obbinstaller;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;

public final class Pavlov2483Test {
    public static void main(String[] args) throws Exception {
        final String first = "pakchunk0-Android_ASTC.pak";
        final String second = "pakchunk100-Android_ASTC.pak";
        Pavlov2483 reference;
        try (InputStream manifest = Files.newInputStream(Path.of(args[0]))) {
            reference = new Pavlov2483(manifest);
        }
        if (reference.files.size() != 225 || !reference.files.containsKey("pakchunk1011-Android_ASTC.pak"))
            throw new AssertionError("Build 2483 reference is incomplete");

        byte[] original = "previous".getBytes(StandardCharsets.UTF_8);
        byte[] stock = "verified".getBytes(StandardCharsets.UTF_8);
        String digest = Payload.hex(MessageDigest.getInstance("SHA-256").digest(stock));
        reference.files.clear();
        for (String name : new String[]{first, second})
            reference.files.put(name, new Pavlov2483.Entry(stock.length, digest));

        reference.files.put("pakchunk1011-Android_ASTC.pak", new Pavlov2483.Entry(stock.length, digest));

        Path dir = Files.createTempDirectory("pavlov-2483-test");
        Path target = Files.write(dir.resolve(first), original);
        Path absent = dir.resolve(second);
        Path overflow = Files.write(dir.resolve("overflow1.2483.com.vankrupt.pavlov.obb"), original);
        Path update = Files.createDirectory(dir.resolve("update"));
        Path unknown = Files.write(update.resolve("existing-file"), original);
        try {
            try {
                reference.repair(dir.toFile(), wire(new String[]{first, second}, stock, stock),
                        new DataOutputStream(new ByteArrayOutputStream()), () -> {});
                throw new AssertionError("Nonempty update folder accepted");
            } catch (IOException error) {
                if (!error.getMessage().contains("update") || !Files.exists(unknown)) throw error;
            }
            Files.delete(unknown);
            try {
                reference.repair(dir.toFile(), wire(new String[]{first}, stock, stock),
                        new DataOutputStream(new ByteArrayOutputStream()), () -> {});
                throw new AssertionError("Incomplete selected backup accepted");
            } catch (IOException error) {
                if (!error.getMessage().contains(second)) throw error;
            }
            try {
                reference.repair(dir.toFile(), wire(new String[]{first, second}, stock, original),
                        new DataOutputStream(new ByteArrayOutputStream()), () -> {});
                throw new AssertionError("Same-size corrupt backup accepted");
            } catch (IOException error) {
                if (!error.getMessage().contains("SHA-256")) throw error;
            }
            if (!Arrays.equals(Files.readAllBytes(target), original) || Files.exists(absent))
                throw new AssertionError("A rejected set partially replaced the game files");
            try {
                final int[] preflight = {0};
                reference.repair(dir.toFile(), wire(new String[]{first, second}, stock, stock),
                        new DataOutputStream(new ByteArrayOutputStream()), () -> {
                            if (++preflight[0] == 2) throw new IOException("Wrong installed version");
                        });
                throw new AssertionError("Version change before commit accepted");
            } catch (IOException error) {
                if (!error.getMessage().contains("version")) throw error;
            }
            if (!Arrays.equals(Files.readAllBytes(target), original) || Files.exists(absent))
                throw new AssertionError("Version mismatch partially replaced the game files");
            reference.repair(dir.toFile(), wire(new String[]{first, second}, stock, stock),
                    new DataOutputStream(new ByteArrayOutputStream()), () -> {});
            if (Files.exists(update)) throw new AssertionError("Empty update folder remains");
            if (!Arrays.equals(Files.readAllBytes(target), stock) || !Arrays.equals(Files.readAllBytes(absent), stock)
                    || !Arrays.equals(Files.readAllBytes(overflow), original))
                throw new AssertionError("Repair failed to preserve exact layout");
            try (java.util.stream.Stream<Path> files = Files.list(dir)) {
                if (files.count() != 3) throw new AssertionError("Temporary or unexpected file left behind");
            }
        } finally {
            Files.deleteIfExists(target);
            Files.deleteIfExists(absent);
            Files.deleteIfExists(overflow);
            Files.deleteIfExists(unknown);
            Files.deleteIfExists(update);
            Files.delete(dir);
        }
        System.out.println("PASS: 2483 reference, incomplete selection, corrupt backup, version recheck, exact-name restore, and overflow preservation.");
    }

    private static DataInputStream wire(String[] names, byte[]... files) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(names.length);
        for (String name : names) out.writeUTF(name);
        for (byte[] file : files) {
            out.writeLong(file.length);
            out.write(file);
            out.writeBoolean(true);
        }
        return new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
    }
}
