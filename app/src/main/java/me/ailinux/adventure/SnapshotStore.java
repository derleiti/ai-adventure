package me.ailinux.adventure;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;

/** One compressed, atomic checkpoint per distinct committed state. No pruning. */
final class SnapshotStore {
    private final File root;
    SnapshotStore(File root) throws IOException {
        this.root = root;
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("Cannot create snapshots");
    }
    List<File> list() {
        File[] files = root.listFiles((d,n) -> n.matches("[0-9]{16}-[0-9a-f-]+\\.json\\.gz"));
        List<File> result = files == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(files));
        result.sort(Comparator.comparing(File::getName).reversed());
        return result;
    }
    JSONObject read(File file) throws Exception {
        try (InputStream in = new GZIPInputStream(new FileInputStream(file))) {
            return new JSONObject(SaveTransfer.read(in));
        }
    }
    JSONObject latest() throws Exception {
        for (File file : list()) {
            try { JSONObject o = read(file); SaveTransfer.parse(o.toString()); return o; }
            catch (Exception ignored) { /* retain damaged checkpoint for recovery */ }
        }
        return null;
    }
    void save(JSONObject data) throws Exception {
        List<File> files = list();
        if (!files.isEmpty()) {
            try {
                JSONObject previous = read(files.get(0));
                if (previous.toString().equals(data.toString())) return;
            } catch (Exception ignored) {}
        }
        long sequence = files.isEmpty() ? 1 : Long.parseLong(files.get(0).getName().substring(0,16)) + 1;
        File target = new File(root,String.format(Locale.ROOT,"%016d-%s.json.gz",sequence,UUID.randomUUID()));
        File temp = File.createTempFile("checkpoint-", ".tmp",root);
        try {
            try (FileOutputStream stream = new FileOutputStream(temp);
                 GZIPOutputStream gzip = new GZIPOutputStream(stream)) {
                gzip.write(data.toString().getBytes(StandardCharsets.UTF_8));
                gzip.finish(); gzip.flush(); stream.getFD().sync();
            }
            Files.move(temp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE);
        } finally { temp.delete(); }
    }
}
