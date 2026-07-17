package com.pocket8.studio;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

final class ProjectStore {
    static final String DEFAULT_CART = "pico-8 cartridge // http://www.pico-8.com\n" +
            "version 42\n__lua__\n" +
            "x=64\ny=64\n\nfunction _update()\n" +
            " if btn(0) then x-=1 end\n if btn(1) then x+=1 end\n" +
            " if btn(2) then y-=1 end\n if btn(3) then y+=1 end\nend\n\n" +
            "function _draw()\n cls(1)\n circfill(x,y,5,8)\n print(\"hello from android\",24,12,7)\nend\n" +
            "__gfx__\n" + zeroLine() + "\n";

    static final class Project {
        final String id;
        final String name;
        final String source;
        final long modifiedAt;

        Project(String id, String name, String source, long modifiedAt) {
            this.id = id;
            this.name = name;
            this.source = source;
            this.modifiedAt = modifiedAt;
        }

        JSONObject toJson() throws JSONException {
            return new JSONObject().put("id", id).put("name", name)
                    .put("source", source).put("modifiedAt", modifiedAt);
        }
    }

    private final File root;
    private final File snapshots;

    ProjectStore(Context context) {
        root = new File(context.getFilesDir(), "projects");
        snapshots = new File(context.getFilesDir(), "snapshots");
        if (!root.mkdirs() && !root.isDirectory()) throw new IllegalStateException("Cannot create projects directory");
        if (!snapshots.mkdirs() && !snapshots.isDirectory()) throw new IllegalStateException("Cannot create snapshots directory");
    }

    synchronized Project ensureDefault() throws IOException, JSONException {
        List<Project> projects = list();
        return projects.isEmpty() ? create("My first cart", DEFAULT_CART) : projects.get(0);
    }

    synchronized Project create(String name, String source) throws IOException, JSONException {
        Project project = new Project(UUID.randomUUID().toString(), cleanName(name), source, System.currentTimeMillis());
        write(project);
        return project;
    }

    synchronized Project save(String id, String name, String source) throws IOException, JSONException {
        Project prior = get(id);
        if (prior != null && !prior.source.equals(source)) snapshot(prior);
        Project project = new Project(id, cleanName(name), source, System.currentTimeMillis());
        write(project);
        pruneSnapshots(id, 12);
        return project;
    }

    synchronized Project get(String id) throws IOException, JSONException {
        File file = fileFor(id);
        return file.isFile() ? read(file) : null;
    }

    synchronized List<Project> list() throws IOException, JSONException {
        File[] files = root.listFiles((dir, name) -> name.endsWith(".json"));
        List<Project> result = new ArrayList<>();
        if (files != null) for (File file : files) result.add(read(file));
        result.sort(Comparator.comparingLong((Project item) -> item.modifiedAt).reversed());
        return result;
    }

    synchronized JSONArray listJson() throws IOException, JSONException {
        JSONArray json = new JSONArray();
        for (Project project : list()) {
            json.put(new JSONObject().put("id", project.id).put("name", project.name)
                    .put("modifiedAt", project.modifiedAt));
        }
        return json;
    }

    synchronized void delete(String id) throws IOException, JSONException {
        Project project = get(id);
        if (project != null) snapshot(project);
        Files.deleteIfExists(fileFor(id).toPath());
    }

    synchronized Project restoreLatest(String id) throws IOException, JSONException {
        Project current = get(id);
        if (current == null) throw new IllegalArgumentException("Project not found");
        File[] files = snapshots.listFiles((dir, name) -> name.startsWith(id + "-") && name.endsWith(".json"));
        if (files == null || files.length == 0) throw new IllegalStateException("No recovery snapshot is available");
        List<File> ordered = new ArrayList<>();
        Collections.addAll(ordered, files);
        ordered.sort(Comparator.comparingLong(File::lastModified).reversed());
        Project recovered = read(ordered.get(0));
        snapshot(current);
        Project restored = new Project(id, recovered.name, recovered.source, System.currentTimeMillis());
        write(restored);
        return restored;
    }

    private Project read(File file) throws IOException, JSONException {
        byte[] bytes = Files.readAllBytes(file.toPath());
        JSONObject json = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        return new Project(json.getString("id"), json.getString("name"),
                json.getString("source"), json.getLong("modifiedAt"));
    }

    private void write(Project project) throws IOException, JSONException {
        File target = fileFor(project.id);
        File temporary = new File(root, project.id + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            output.write(project.toJson().toString().getBytes(StandardCharsets.UTF_8));
            output.getFD().sync();
        }
        Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE);
    }

    private void snapshot(Project project) throws IOException, JSONException {
        String filename = project.id + "-" + System.currentTimeMillis() + ".json";
        try (FileOutputStream output = new FileOutputStream(new File(snapshots, filename))) {
            output.write(project.toJson().toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    private void pruneSnapshots(String id, int keep) {
        File[] files = snapshots.listFiles((dir, name) -> name.startsWith(id + "-") && name.endsWith(".json"));
        if (files == null || files.length <= keep) return;
        List<File> ordered = new ArrayList<>();
        Collections.addAll(ordered, files);
        ordered.sort(Comparator.comparingLong(File::lastModified).reversed());
        for (int i = keep; i < ordered.size(); i++) ordered.get(i).delete();
    }

    private File fileFor(String id) {
        if (!id.matches("[a-fA-F0-9-]{36}")) throw new IllegalArgumentException("Invalid project id");
        return new File(root, id + ".json");
    }

    private static String cleanName(String name) {
        String clean = name == null ? "Untitled" : name.trim();
        if (clean.isEmpty()) clean = "Untitled";
        return clean.substring(0, Math.min(80, clean.length()));
    }

    private static String zeroLine() {
        StringBuilder line = new StringBuilder(128);
        for (int i = 0; i < 128; i++) line.append('0');
        return line.toString();
    }
}
