package com.pixtridge.studio;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.EnumSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ProjectStore implements ProjectRepository {
    static final String DEFAULT_CART_NAME = "leaptower";
    private static final String DEFAULT_CART_ASSET = "carts/leaptower.p8";
    private static final String INITIALIZED_MARKER = ".initialized";
    private static final String METADATA_FILE = DirectoryProjectStorage.METADATA_FILE;
    private static final String FILES_DIRECTORY = "files";
    private static final String SNAPSHOTS_DIRECTORY = ".snapshots";
    private static final String RECOVERY_DIRECTORY = ".recovery";
    private static final String LEGACY_BACKUPS_DIRECTORY = "legacy-backups";
    private static final long MAX_POCKET_ENTRY_BYTES = 4L * 1024L * 1024L;
    private static final long MAX_POCKET_TOTAL_BYTES = 16L * 1024L * 1024L;
    private static final Pattern LUA_SECTION = Pattern.compile("(?m)^__lua__\\s*$");
    private static final Pattern NEXT_SECTION = Pattern.compile("(?m)^__[a-z0-9_:.-]+__\\s*$",
            Pattern.CASE_INSENSITIVE);

    static final class ProjectFile {
        final String name;
        final String content;

        ProjectFile(String name, String content) {
            this.name = name;
            this.content = content == null ? "" : content;
        }

        JSONObject toJson() throws JSONException {
            return new JSONObject().put("name", name).put("content", content);
        }
    }

    static final class Project {
        final String id;
        final String name;
        final String source;
        final long createdAt;
        final long modifiedAt;
        final boolean favorite;
        final byte[] coverPng;
        final List<ProjectFile> files;
        final String target;
        final String entry;
        final AudioResources audio;
        final VisualResources visual;

        Project(String id, String name, String source, long modifiedAt,
                boolean favorite, byte[] coverPng) {
            this(id, name, source, modifiedAt, favorite, coverPng, filesFromSource(source));
        }

        Project(String id, String name, String source, long modifiedAt,
                boolean favorite, byte[] coverPng, List<ProjectFile> files) {
            this(id, name, source, modifiedAt, modifiedAt, favorite, coverPng, files,
                    "pico8-compatible", "src/main.lua");
        }

        Project(String id, String name, String source, long createdAt, long modifiedAt,
                boolean favorite, byte[] coverPng, List<ProjectFile> files,
                String target, String entry) {
            this(id, name, source, createdAt, modifiedAt, favorite, coverPng, files,
                    target, entry, inferAudio(target, source), inferVisual(target, source));
        }

        Project(String id, String name, String source, long createdAt, long modifiedAt,
                boolean favorite, byte[] coverPng, List<ProjectFile> files,
                String target, String entry, AudioResources audio) {
            this(id, name, source, createdAt, modifiedAt, favorite, coverPng, files,
                    target, entry, audio, inferVisual(target, source));
        }

        Project(String id, String name, String source, long createdAt, long modifiedAt,
                boolean favorite, byte[] coverPng, List<ProjectFile> files,
                String target, String entry, AudioResources audio, VisualResources visual) {
            this.id = id;
            this.name = name;
            this.source = source;
            this.createdAt = createdAt;
            this.modifiedAt = modifiedAt;
            this.favorite = favorite;
            this.coverPng = copy(coverPng);
            this.files = Collections.unmodifiableList(copyFiles(files));
            this.target = target == null || target.isEmpty() ? "pico8-compatible" : target;
            this.entry = entry == null || entry.isEmpty() ? "src/main.lua" : entry;
            this.audio = audio;
            this.visual = visual;
        }

        JSONObject toJson() throws JSONException {
            JSONArray fileJson = new JSONArray();
            for (ProjectFile file : files) fileJson.put(file.toJson());
            JSONObject result = new JSONObject().put("id", id).put("projectId", id).put("name", name)
                    .put("source", source).put("modifiedAt", modifiedAt)
                    .put("createdAt", createdAt).put("target", target).put("entry", entry)
                    .put("favorite", favorite).put("artifact", artifactName(name))
                    .put("files", fileJson);
            if (audio != null) result.put("audio", audio.toJson());
            if (visual != null) result.put("visual", visual.toJson());
            return result;
        }

        ProjectResources resources() {
            return new ProjectResources(new CodeResources(files), visual, audio);
        }

        JSONObject toEditorJson() throws JSONException {
            JSONArray fileJson = new JSONArray();
            for (ProjectFile file : files) fileJson.put(file.toJson());
            ConsoleTarget consoleTarget = new ConsoleTargets("").require(target);
            JSONObject resources = new JSONObject();
            AudioResources resolvedAudio = audio == null
                    ? AudioTargetAdapters.require(target).importAudio(source) : audio;
            VisualResources resolvedVisual = visual == null
                    ? VisualTargetAdapters.require(target).importVisual(source) : visual;
            resources.put("audio", resolvedAudio.toJson());
            resources.put("visual", resolvedVisual.toJson());
            return new JSONObject().put("id", id).put("projectId", id).put("name", name)
                    .put("modifiedAt", modifiedAt).put("createdAt", createdAt)
                    .put("target", target).put("entry", entry).put("favorite", favorite)
                    .put("files", fileJson)
                    .put("capabilities", consoleTarget.capabilities().toJson())
                    .put("resources", resources);
        }

        private static AudioResources inferAudio(String target, String source) {
            if (source == null || source.isEmpty()) return null;
            try {
                return AudioTargetAdapters.require(target == null || target.isEmpty()
                        ? Pico8CompatibleTarget.ID : target).importAudio(source);
            } catch (Exception ignored) {
                return null;
            }
        }

        private static VisualResources inferVisual(String target, String source) {
            if (source == null || source.isEmpty()) return null;
            try {
                return VisualTargetAdapters.require(target == null || target.isEmpty()
                        ? Pico8CompatibleTarget.ID : target).importVisual(source);
            } catch (Exception ignored) {
                return null;
            }
        }
    }

    private final File root;
    private final File legacySnapshots;
    private final File legacyCovers;
    private final File initializedMarker;
    private final File legacyBackups;
    private final String defaultCart;
    private final DirectoryProjectStorage storage;
    private final ConsoleTargets targets;

    ProjectStore(Context context) {
        this(context.getFilesDir(), readDefaultCart(context));
    }

    ProjectStore(File filesDirectory, String defaultCart) {
        this.defaultCart = defaultCart;
        root = new File(filesDirectory, "projects");
        legacySnapshots = new File(filesDirectory, "snapshots");
        legacyCovers = new File(filesDirectory, "project-covers");
        legacyBackups = new File(filesDirectory, LEGACY_BACKUPS_DIRECTORY);
        initializedMarker = new File(root, INITIALIZED_MARKER);
        storage = new DirectoryProjectStorage(defaultCart);
        targets = new ConsoleTargets(defaultCart);
        ensureDirectory(root, "projects");
        ensureDirectory(legacyBackups, "legacy backups");
        try {
            recoverAbandonedTransactions();
            migrateLegacyProjects();
        } catch (Exception error) {
            throw new IllegalStateException("Cannot migrate projects", error);
        }
    }

    synchronized Project initialProject() throws IOException, JSONException {
        List<Project> projects = list();
        if (projects.isEmpty()) {
            if (initializedMarker.isFile()) return null;
            return create(DEFAULT_CART_NAME, defaultCart);
        }
        markInitialized();
        Project current = get(projects.get(0).id);
        if (projects.size() == 1 && isUntouchedLegacyDefault(current)) {
            return save(current.id, DEFAULT_CART_NAME, defaultCart, filesFromSource(defaultCart));
        }
        return current;
    }

    String defaultCart() { return defaultCart; }

    @Override public synchronized Project create(String name, String source) throws IOException, JSONException {
        return create(name, source, null, filesFromSource(source));
    }

    synchronized Project create(String name, String source, byte[] coverPng) throws IOException, JSONException {
        return create(name, source, coverPng, filesFromSource(source));
    }

    synchronized Project create(String name, String source, byte[] coverPng,
            List<ProjectFile> files) throws IOException, JSONException {
        return createWithTarget(name, source, coverPng, files, Pico8CompatibleTarget.ID);
    }

    synchronized Project createForTarget(String name, String targetId)
            throws IOException, JSONException {
        ConsoleTarget target = targets.require(targetId);
        return createWithTarget(name, target.defaultProjectSource(), null,
                target.defaultProjectFiles(), target.id());
    }

    synchronized Project importTic80(String name, byte[] cartridge)
            throws IOException, JSONException {
        Tic80Target.Imported imported = Tic80Target.importCartridge(cartridge);
        return createWithTarget(name, imported.source, null, imported.files, Tic80Target.ID);
    }

    private Project createWithTarget(String name, String source, byte[] coverPng,
            List<ProjectFile> files, String targetId) throws IOException, JSONException {
        return createWithTarget(name, source, coverPng, files, targetId, null);
    }

    private Project createWithTarget(String name, String source, byte[] coverPng,
            List<ProjectFile> files, String targetId, AudioResources suppliedAudio)
            throws IOException, JSONException {
        return createWithTarget(name, source, coverPng, files, targetId, suppliedAudio, null);
    }

    private Project createWithTarget(String name, String source, byte[] coverPng,
            List<ProjectFile> files, String targetId, AudioResources suppliedAudio,
            VisualResources suppliedVisual) throws IOException, JSONException {
        String clean = cleanName(name);
        List<ProjectFile> normalized = normalizeFiles(files);
        ConsoleTarget target = targets.require(targetId);
        String built = Tic80Target.ID.equals(target.id())
                ? source : buildSource(source, normalized);
        AudioTargetAdapter audioTarget = AudioTargetAdapters.require(target.id());
        VisualTargetAdapter visualTarget = VisualTargetAdapters.require(target.id());
        AudioResources audio = suppliedAudio == null
                ? audioTarget.importAudio(built) : suppliedAudio;
        VisualResources visual = suppliedVisual == null
                ? visualTarget.importVisual(built) : suppliedVisual;
        built = visualTarget.compileIntoCarrier(built, visual);
        built = audioTarget.compileIntoCarrier(built, audio);
        byte[] cover = coverPng == null
                ? CartThumbnail.pngForVisual(visual)
                : copy(coverPng);
        long now = System.currentTimeMillis();
        Project project = new Project(UUID.randomUUID().toString(), clean, built,
                now, now, false, cover, normalized, target.id(), "src/main.lua", audio, visual);
        writeProject(project, null, EnumSet.allOf(ProjectSection.class));
        markInitialized();
        return project;
    }

    synchronized Project save(String id, String name, String source) throws IOException, JSONException {
        Project prior = get(id);
        List<ProjectFile> merged = mergeFilesFromSource(prior == null ? null : prior.files, source);
        return save(id, name, source, merged);
    }

    @Override public synchronized Project save(String id, String name, String source,
            List<ProjectFile> files) throws IOException, JSONException {
        Project prior = get(id);
        if (prior == null) throw new IllegalArgumentException("Project not found");
        List<ProjectFile> normalized = normalizeFiles(files);
        String built = Tic80Target.ID.equals(prior.target)
                ? prior.source : buildSource(source, normalized);
        AudioResources audio = prior.audio == null
                ? AudioTargetAdapters.require(prior.target).importAudio(prior.source)
                : prior.audio;
        VisualResources visual = prior.visual == null
                ? VisualTargetAdapters.require(prior.target).importVisual(prior.source)
                : prior.visual;
        built = VisualTargetAdapters.require(prior.target).compileIntoCarrier(built, visual);
        built = AudioTargetAdapters.require(prior.target).compileIntoCarrier(built, audio);
        boolean contentChanged = !prior.source.equals(built) || !sameFiles(prior.files, normalized);
        if (contentChanged) snapshot(prior);
        String clean = cleanName(name);
        if (!contentChanged && prior.name.equals(clean)) return prior;
        byte[] cover = contentChanged && !Tic80Target.ID.equals(prior.target)
                ? CartThumbnail.pngForVisual(visual) : prior.coverPng;
        Project project = new Project(id, clean, built, prior.createdAt, System.currentTimeMillis(),
                prior.favorite, cover, normalized, prior.target, prior.entry, audio, visual);
        Set<ProjectSection> dirty = dirtySections(prior, project);
        writeProject(project, prior, dirty);
        pruneSnapshots(id, 12);
        return project;
    }

    synchronized Project saveStructured(String id, String name, List<ProjectFile> files,
            JSONObject resources) throws IOException, JSONException {
        Project prior = requireProject(id);
        List<ProjectFile> normalized = normalizeFiles(files);
        java.util.Iterator<String> resourceKeys = resources.keys();
        while (resourceKeys.hasNext()) {
            String key = resourceKeys.next();
            if (!"audio".equals(key) && !"visual".equals(key)) {
                throw new JSONException("resources/" + key
                        + ": legacy platform resource aliases are not accepted");
            }
        }
        AudioResources audio = AudioResources.fromEditorResources(resources, prior.audio);
        VisualResources visual = VisualResources.fromEditorResources(resources, prior.visual);
        String carrier;
        if (Tic80Target.ID.equals(prior.target)) {
            carrier = Tic80Target.serialize(Tic80Target.deserialize(prior.source)
                    .withCode(CodeTargetAdapters.require(prior.target).compile(normalized).source));
        } else {
            P8ProjectCodec.Document document = P8ProjectCodec.parse(prior.source);
            Map<String, String> sections = new LinkedHashMap<>(document.sections);
            sections.put("lua", luaFromFiles(normalized));
            carrier = P8ProjectCodec.assemble(P8ProjectCodec.fromParts(
                    document.header, document.order, sections));
        }
        carrier = VisualTargetAdapters.require(prior.target)
                .compileIntoCarrier(carrier, visual);
        carrier = AudioTargetAdapters.require(prior.target)
                .compileIntoCarrier(carrier, audio);
        String clean = cleanName(name);
        Project updated = new Project(prior.id, clean, carrier, prior.createdAt,
                System.currentTimeMillis(), prior.favorite,
                Tic80Target.ID.equals(prior.target) ? prior.coverPng
                        : CartThumbnail.pngForVisual(visual),
                normalized, prior.target, prior.entry, audio, visual);
        boolean contentChanged = !prior.source.equals(updated.source)
                || !sameFiles(prior.files, updated.files)
                || !sameAudio(prior.audio, updated.audio)
                || !sameVisual(prior.visual, updated.visual);
        if (contentChanged) snapshot(prior);
        if (!contentChanged && prior.name.equals(clean)) return prior;
        writeProject(updated, prior, dirtySections(prior, updated));
        pruneSnapshots(id, 12);
        return updated;
    }

    @Override public synchronized Project open(String projectId) throws IOException, JSONException {
        return get(projectId);
    }

    @Override public synchronized Project rename(String projectId, String newName)
            throws IOException, JSONException {
        Project project = requireProject(projectId);
        return save(projectId, newName, project.source, project.files);
    }

    @Override public synchronized Project duplicate(String projectId, String newName)
            throws IOException, JSONException {
        Project project = requireProject(projectId);
        return createWithTarget(newName, project.source, project.coverPng,
                project.files, project.target, project.audio, project.visual);
    }

    synchronized Project setFavorite(String id, boolean favorite) throws IOException, JSONException {
        Project prior = get(id);
        if (prior == null) throw new IllegalArgumentException("Project not found");
        Project project = new Project(prior.id, prior.name, prior.source, prior.createdAt,
                prior.modifiedAt, favorite, prior.coverPng, prior.files, prior.target, prior.entry,
                prior.audio, prior.visual);
        writeProject(project, prior, EnumSet.of(ProjectSection.METADATA));
        return project;
    }

    synchronized Project get(String id) throws IOException, JSONException {
        File directory = directoryFor(id);
        File metadata = new File(directory, METADATA_FILE);
        return metadata.isFile() ? readProject(directory) : null;
    }

    @Override public synchronized List<Project> list() throws IOException, JSONException {
        File[] directories = root.listFiles(file -> file.isDirectory()
                && isProjectId(file.getName()) && new File(file, METADATA_FILE).isFile());
        List<Project> result = new ArrayList<>();
        if (directories != null) for (File directory : directories) {
            try {
                result.add(readSummary(directory));
            } catch (Exception error) {
                logFailure("Skipping damaged project " + directory.getName(), error);
            }
        }
        result.sort(Comparator.comparing((Project item) -> item.favorite).reversed()
                .thenComparing(Comparator.comparingLong((Project item) -> item.modifiedAt).reversed()));
        return result;
    }

    synchronized JSONArray listJson() throws IOException, JSONException {
        JSONArray json = new JSONArray();
        for (Project project : list()) {
            json.put(new JSONObject().put("id", project.id).put("name", project.name)
                    .put("modifiedAt", project.modifiedAt).put("favorite", project.favorite)
                    .put("target", project.target)
                    .put("artifact", project.name
                            + targets.require(project.target).capabilities().cartridgeExtension)
                    .put("fileCount", project.files.size()));
        }
        return json;
    }

    @Override public synchronized void delete(String id) throws IOException {
        deleteRecursively(directoryFor(id));
        Files.deleteIfExists(new File(legacyCovers, id + ".png").toPath());
        File[] legacy = legacySnapshots.listFiles((dir, name) -> name.startsWith(id + "-")
                && name.endsWith(".json"));
        if (legacy != null) for (File file : legacy) Files.deleteIfExists(file.toPath());
        markInitialized();
    }

    synchronized boolean hasSnapshot(String id) {
        File[] files = snapshotDirectory(id).listFiles((dir, name) -> name.endsWith(".json"));
        return files != null && files.length > 0;
    }

    synchronized long latestSnapshotTime(String id) {
        File[] files = snapshotDirectory(id).listFiles((dir, name) -> name.endsWith(".json"));
        long latest = 0L;
        if (files != null) for (File file : files) latest = Math.max(latest, file.lastModified());
        return latest;
    }

    synchronized Project restoreLatest(String id) throws IOException, JSONException {
        Project current = get(id);
        if (current == null) throw new IllegalArgumentException("Project not found");
        File[] files = snapshotDirectory(id).listFiles((dir, name) -> name.endsWith(".json"));
        if (files == null || files.length == 0) throw new IllegalStateException("No recovery snapshot is available");
        List<File> ordered = new ArrayList<>();
        Collections.addAll(ordered, files);
        ordered.sort(Comparator.comparingLong(File::lastModified).reversed());
        Project recovered = readSnapshot(ordered.get(0), id);
        snapshot(current);
        Project restored = new Project(id, recovered.name, recovered.source, current.createdAt,
                System.currentTimeMillis(), current.favorite,
                Tic80Target.ID.equals(current.target) ? recovered.coverPng
                        : CartThumbnail.pngForVisual(recovered.visual),
                recovered.files,
                current.target, current.entry, recovered.audio, recovered.visual);
        writeProject(restored, current, EnumSet.allOf(ProjectSection.class));
        pruneSnapshots(id, 12);
        return restored;
    }

    static List<ProjectFile> filesFromJson(String raw) throws JSONException {
        return filesFromJson(new JSONArray(raw == null || raw.isEmpty() ? "[]" : raw));
    }

    static List<ProjectFile> filesFromJson(JSONArray array) throws JSONException {
        List<ProjectFile> result = new ArrayList<>();
        if (array != null) for (int index = 0; index < array.length(); index++) {
            JSONObject item = array.getJSONObject(index);
            result.add(new ProjectFile(item.optString("name"), item.optString("content")));
        }
        return normalizeFiles(result);
    }

    private Project readProject(File directory) throws IOException, JSONException {
        try {
            JSONObject metadata = readJson(new File(directory, METADATA_FILE));
            int formatVersion = metadata.optInt("formatVersion", 0);
            if (formatVersion == DirectoryProjectStorage.FORMAT_VERSION) {
                return storage.readProject(directory);
            }
            if (formatVersion == DirectoryProjectStorage.LEGACY_SPLIT_FORMAT_VERSION
                    || formatVersion == DirectoryProjectStorage.AUDIO_IR_FORMAT_VERSION) {
                return migrateSplitProject(directory);
            }
            return migrateLegacyDirectory(directory, metadata);
        } catch (Exception failure) {
            Project recovered = recoverProject(directory, failure);
            if (recovered != null) return recovered;
            if (failure instanceof IOException) throw (IOException) failure;
            if (failure instanceof JSONException) throw (JSONException) failure;
            throw new IOException("Cannot open project " + directory.getName(), failure);
        }
    }

    private Project readSnapshot(File file, String fallbackId) throws IOException, JSONException {
        JSONObject json = readJson(file);
        String source = json.optString("source", defaultCart);
        List<ProjectFile> files = json.has("files")
                ? filesFromJson(json.optJSONArray("files")) : filesFromSource(source);
        long modified = json.optLong("modifiedAt", file.lastModified());
        String target = json.optString("target", "pico8-compatible");
        AudioResources audio = json.optJSONObject("audio") == null ? null
                : new AudioResources(json.getJSONObject("audio").getJSONObject("sfx"),
                        json.getJSONObject("audio").getJSONObject("music"));
        VisualResources visual = json.optJSONObject("visual") == null ? null
                : new VisualResources(json.getJSONObject("visual").getJSONObject("palettes"),
                        json.getJSONObject("visual").getJSONObject("sprites"),
                        json.getJSONObject("visual").getJSONObject("tilemaps"),
                        json.getJSONObject("visual").getJSONObject("artwork"));
        String built = Tic80Target.ID.equals(target) ? source : buildSource(source, files);
        AudioTargetAdapter audioTarget = AudioTargetAdapters.require(target);
        VisualTargetAdapter visualTarget = VisualTargetAdapters.require(target);
        if (audio == null) audio = audioTarget.importAudio(built);
        if (visual == null) visual = visualTarget.importVisual(built);
        built = visualTarget.compileIntoCarrier(built, visual);
        built = audioTarget.compileIntoCarrier(built, audio);
        return new Project(json.optString("id", fallbackId), json.optString("name", "Untitled"),
                built, json.optLong("createdAt", modified), modified,
                json.optBoolean("favorite", false), null, files,
                target, json.optString("entry", "src/main.lua"), audio, visual);
    }

    private void writeProject(Project project, Project prior, Set<ProjectSection> dirty)
            throws IOException, JSONException {
        storage.writeProject(directoryFor(project.id), project, prior, dirty);
    }

    private void writeMetadata(Project project) throws IOException, JSONException {
        writeProject(project, project, EnumSet.of(ProjectSection.METADATA));
    }

    private void writeSourceFiles(File projectDirectory, List<ProjectFile> files) throws IOException {
        File sourceDirectory = new File(projectDirectory, FILES_DIRECTORY);
        ensureDirectory(sourceDirectory, "project files");
        Set<String> desired = new HashSet<>();
        for (ProjectFile file : files) {
            desired.add(file.name.toLowerCase(Locale.ROOT));
            writeAtomic(new File(sourceDirectory, file.name), file.content.getBytes(StandardCharsets.UTF_8));
        }
        File[] existing = sourceDirectory.listFiles(File::isFile);
        if (existing != null) for (File file : existing) {
            if (!desired.contains(file.getName().toLowerCase(Locale.ROOT))) Files.deleteIfExists(file.toPath());
        }
    }

    private List<ProjectFile> readSourceFiles(File projectDirectory, JSONArray order) throws IOException {
        File sourceDirectory = new File(projectDirectory, FILES_DIRECTORY);
        ensureDirectory(sourceDirectory, "project files");
        List<ProjectFile> result = new ArrayList<>();
        Set<String> included = new HashSet<>();
        if (order != null) for (int index = 0; index < order.length(); index++) {
            String name = cleanFileName(order.optString(index), index);
            File file = new File(sourceDirectory, name);
            if (file.isFile()) {
                result.add(new ProjectFile(name, readText(file)));
                included.add(name.toLowerCase(Locale.ROOT));
            }
        }
        File[] discovered = sourceDirectory.listFiles(File::isFile);
        if (discovered != null) {
            List<File> sorted = new ArrayList<>();
            Collections.addAll(sorted, discovered);
            sorted.sort(Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            for (File file : sorted) if (included.add(file.getName().toLowerCase(Locale.ROOT))) {
                result.add(new ProjectFile(cleanFileName(file.getName(), result.size()), readText(file)));
            }
        }
        return result.isEmpty() ? filesFromSource(defaultCart) : normalizeFiles(result);
    }

    private void snapshot(Project project) throws IOException, JSONException {
        File directory = snapshotDirectory(project.id);
        ensureDirectory(directory, "project snapshots");
        writeAtomic(new File(directory, System.currentTimeMillis() + ".json"),
                project.toJson().toString().getBytes(StandardCharsets.UTF_8));
    }

    private void pruneSnapshots(String id, int keep) {
        File[] files = snapshotDirectory(id).listFiles((dir, name) -> name.endsWith(".json"));
        if (files == null || files.length <= keep) return;
        List<File> ordered = new ArrayList<>();
        Collections.addAll(ordered, files);
        ordered.sort(Comparator.comparingLong(File::lastModified).reversed());
        for (int index = keep; index < ordered.size(); index++) ordered.get(index).delete();
    }

    private Project readSummary(File directory) throws IOException, JSONException {
        JSONObject metadata = readJson(new File(directory, METADATA_FILE));
        if (metadata.optInt("formatVersion", 0) != DirectoryProjectStorage.FORMAT_VERSION) {
            Project migrated = readProject(directory);
            return summaryOf(migrated);
        }
        String id = metadata.optString("projectId");
        if (!id.equals(directory.getName())) throw new JSONException("projectId does not match directory");
        File coverFile = new File(directory, DirectoryProjectStorage.COVER_FILE);
        byte[] cover = coverFile.isFile() ? Files.readAllBytes(coverFile.toPath()) : null;
        List<ProjectFile> filePlaceholders = new ArrayList<>();
        JSONArray order = metadata.optJSONArray("fileOrder");
        if (order != null) for (int index = 0; index < order.length(); index++) {
            filePlaceholders.add(new ProjectFile(cleanFileName(order.optString(index), index), ""));
        }
        return new Project(id, cleanName(metadata.optString("name")), "",
                metadata.optLong("createdAt"), metadata.optLong("updatedAt"),
                metadata.optBoolean("favorite"), cover, filePlaceholders,
                metadata.optString("target", "pico8-compatible"),
                metadata.optString("entry", "src/main.lua"));
    }

    private static Project summaryOf(Project project) {
        return new Project(project.id, project.name, "", project.createdAt, project.modifiedAt,
                project.favorite, project.coverPng, Collections.emptyList(),
                project.target, project.entry);
    }

    private Project migrateLegacyDirectory(File directory, JSONObject metadata)
            throws IOException, JSONException {
        String id = metadata.optString("id", directory.getName());
        if (!id.equals(directory.getName()) || !isProjectId(id)) {
            throw new JSONException("Legacy project id does not match directory");
        }
        String name = cleanName(metadata.optString("name", "Untitled"));
        List<ProjectFile> files = readSourceFiles(directory, metadata.optJSONArray("fileOrder"));
        File artifact = new File(directory, legacyArtifactName(name));
        String source = artifact.isFile() ? readText(artifact) : buildSource(defaultCart, files);
        AudioTargetAdapter audioTarget = AudioTargetAdapters.require(Pico8CompatibleTarget.ID);
        VisualTargetAdapter visualTarget = VisualTargetAdapters.require(Pico8CompatibleTarget.ID);
        AudioResources audio = audioTarget.importAudio(source);
        VisualResources visual = visualTarget.importVisual(source);
        source = visualTarget.compileIntoCarrier(source, visual);
        source = audioTarget.compileIntoCarrier(source, audio);
        File oldCover = new File(directory, artifact.getName() + ".png");
        byte[] cover = oldCover.isFile() ? Files.readAllBytes(oldCover.toPath())
                : CartThumbnail.pngForVisual(visual);
        long modified = metadata.optLong("modifiedAt", artifact.lastModified());
        Project migrated = new Project(id, name, source, modified, modified,
                metadata.optBoolean("favorite", false), cover, files,
                "pico8-compatible", "src/main.lua", audio, visual);

        File backup = new File(legacyBackups, id + "-directory-v0");
        if (!backup.exists()) {
            movePath(directory, backup);
        } else {
            deleteRecursively(directory);
        }
        try {
            writeProject(migrated, null, EnumSet.allOf(ProjectSection.class));
            copyDirectoryContents(new File(backup, SNAPSHOTS_DIRECTORY),
                    new File(directory, SNAPSHOTS_DIRECTORY));
            Project verified = storage.readProject(directory);
            assertEquivalent(migrated, verified);
            return verified;
        } catch (Exception error) {
            deleteRecursively(directory);
            if (backup.isDirectory()) {
                movePath(backup, directory);
            }
            if (error instanceof IOException) throw (IOException) error;
            if (error instanceof JSONException) throw (JSONException) error;
            throw new IOException("Legacy directory migration failed", error);
        }
    }

    private Project migrateSplitProject(File directory) throws IOException, JSONException {
        int originalVersion = readJson(new File(directory, METADATA_FILE))
                .getInt("formatVersion");
        Project decoded = storage.readProject(directory);
        File backup = new File(legacyBackups, decoded.id + "-directory-v" + originalVersion);
        if (!backup.exists()) copyDirectoryContents(directory, backup);
        File migrationRoot = new File(root, ".resource-ir-migration-" + UUID.randomUUID());
        File staged = new File(migrationRoot, decoded.id);
        File displaced = new File(migrationRoot, decoded.id + "-original");
        try {
            ensureDirectory(migrationRoot, "audio migration");
            storage.writeProject(staged, decoded, null,
                    EnumSet.allOf(ProjectSection.class));
            ProjectStorage.ValidationResult validation = storage.validateProject(staged);
            if (!validation.valid) {
                throw new IOException("Audio IR migration validation failed: "
                        + validation.message);
            }
            Project migrated = storage.readProject(staged);
            assertEquivalent(decoded, migrated);
            CompileResult build = targets.require(migrated.target).compile(migrated);
            if (!build.succeeded()) {
                throw new IOException("Audio IR migration compile failed: "
                        + (build.diagnostics.isEmpty() ? "unknown error"
                                : build.diagnostics.get(0).message));
            }
            AudioResources compiledAudio;
            if (Tic80Target.ID.equals(migrated.target)) {
                compiledAudio = AudioTargetAdapters.require(migrated.target).importAudio(
                        Tic80Target.serialize(Tic80Cartridge.parse(build.cartridge)));
            } else {
                compiledAudio = AudioTargetAdapters.require(migrated.target).importAudio(
                        new String(build.cartridge, StandardCharsets.UTF_8));
            }
            if (!sameAudio(migrated.audio, compiledAudio)) {
                throw new IOException("Audio IR migration semantic round-trip failed");
            }
            String compiledCarrier = Tic80Target.ID.equals(migrated.target)
                    ? Tic80Target.serialize(Tic80Cartridge.parse(build.cartridge))
                    : new String(build.cartridge, StandardCharsets.UTF_8);
            VisualResources compiledVisual = VisualTargetAdapters.require(migrated.target)
                    .importVisual(compiledCarrier);
            if (!sameVisual(migrated.visual, compiledVisual)) {
                throw new IOException("Visual IR migration semantic round-trip failed");
            }

            movePath(directory, displaced);
            try {
                movePath(staged, directory);
            } catch (Exception replaceFailure) {
                movePath(displaced, directory);
                throw replaceFailure;
            }
            deleteRecursively(displaced);
            deleteRecursively(migrationRoot);
            return storage.readProject(directory);
        } catch (Exception failure) {
            deleteRecursively(migrationRoot);
            if (!directory.exists()) {
                copyDirectoryContents(backup, directory);
            } else {
                try {
                    JSONObject current = readJson(new File(directory, METADATA_FILE));
                    if (current.optInt("formatVersion", 0)
                            != originalVersion) {
                        deleteRecursively(directory);
                        copyDirectoryContents(backup, directory);
                    }
                } catch (Exception damaged) {
                    deleteRecursively(directory);
                    copyDirectoryContents(backup, directory);
                }
            }
            if (failure instanceof IOException) throw (IOException) failure;
            if (failure instanceof JSONException) throw (JSONException) failure;
            throw new IOException("Cannot migrate project to project format v3", failure);
        }
    }

    private void migrateLegacyProjects() throws IOException, JSONException {
        File[] legacy = root.listFiles((dir, name) -> name.endsWith(".json") && isProjectId(
                name.substring(0, name.length() - ".json".length())));
        if (legacy == null) return;
        for (File file : legacy) {
            try {
                JSONObject json = readJson(file);
                String id = json.getString("id");
                File directory = directoryFor(id);
                String source = json.getString("source");
                File legacyCover = new File(legacyCovers, id + ".png");
                byte[] coverBytes = legacyCover.isFile() ? Files.readAllBytes(legacyCover.toPath())
                        : null;
                List<ProjectFile> files = filesFromSource(source);
                long modified = json.optLong("modifiedAt", file.lastModified());
                String built = buildSource(source, files);
                AudioTargetAdapter audioTarget =
                        AudioTargetAdapters.require(Pico8CompatibleTarget.ID);
                AudioResources audio = audioTarget.importAudio(built);
                VisualTargetAdapter visualTarget =
                        VisualTargetAdapters.require(Pico8CompatibleTarget.ID);
                VisualResources visual = visualTarget.importVisual(built);
                built = visualTarget.compileIntoCarrier(built, visual);
                built = audioTarget.compileIntoCarrier(built, audio);
                if (coverBytes == null) coverBytes = CartThumbnail.pngForVisual(visual);
                Project project = new Project(id, cleanName(json.optString("name")),
                        built, modified, modified,
                        json.optBoolean("favorite", false), coverBytes, files,
                        "pico8-compatible", "src/main.lua", audio, visual);
                boolean verified = false;
                if (new File(directory, METADATA_FILE).isFile()) {
                    ProjectStorage.ValidationResult validation = storage.validateProject(directory);
                    if (validation.valid) {
                        Project existing = storage.readProject(directory);
                        assertEquivalent(project, existing);
                        verified = true;
                    } else {
                        deleteRecursively(directory);
                    }
                }
                if (!verified) {
                    writeProject(project, null, EnumSet.allOf(ProjectSection.class));
                    assertEquivalent(project, storage.readProject(directory));
                    migrateLegacySnapshots(id);
                }
                moveLegacyBackup(file, new File(legacyBackups, file.getName()));
                File cover = new File(legacyCovers, id + ".png");
                if (cover.isFile()) moveLegacyBackup(cover, new File(legacyBackups, cover.getName()));
            } catch (Exception error) {
                logFailure("Legacy migration kept original " + file.getName(), error);
            }
        }
    }

    private void migrateLegacySnapshots(String id) throws IOException {
        File[] files = legacySnapshots.listFiles((dir, name) -> name.startsWith(id + "-")
                && name.endsWith(".json"));
        if (files == null || files.length == 0) return;
        File target = snapshotDirectory(id);
        ensureDirectory(target, "project snapshots");
        for (File file : files) {
            String name = file.getName().substring(id.length() + 1);
            Files.move(file.toPath(), new File(target, name).toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    @Override public synchronized void exportPocket(String projectId, java.io.OutputStream destination)
            throws IOException, JSONException {
        Project project = requireProject(projectId);
        File directory = directoryFor(project.id);
        ProjectStorage.ValidationResult validation = storage.validateProject(directory);
        if (!validation.valid) throw new IOException("Cannot export invalid project: " + validation.message);
        try (ZipOutputStream zip = new ZipOutputStream(destination)) {
            zipDirectory(directory, directory, zip);
            zip.finish();
        }
    }

    @Override public synchronized Project importPocket(java.io.InputStream source)
            throws IOException, JSONException {
        File temporary = new File(root, ".import-" + UUID.randomUUID());
        ensureDirectory(temporary, "project import");
        long total = 0L;
        try (ZipInputStream zip = new ZipInputStream(source)) {
            ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName().replace('\\', '/');
                if (name.isEmpty() || name.startsWith("/") || name.contains("../")
                        || name.equals("..") || name.indexOf('\0') >= 0) {
                    throw new IOException("Unsafe ZIP entry: " + name);
                }
                File output = new File(temporary, name);
                String rootPath = temporary.getCanonicalPath() + File.separator;
                if (!output.getCanonicalPath().startsWith(rootPath)) {
                    throw new IOException("ZIP entry escapes project: " + name);
                }
                if (entry.isDirectory()) {
                    ensureDirectory(output, "import entry");
                    continue;
                }
                ensureDirectory(output.getParentFile(), "import entry parent");
                long entryBytes = 0L;
                try (FileOutputStream file = new FileOutputStream(output)) {
                    int count;
                    while ((count = zip.read(buffer)) != -1) {
                        entryBytes += count;
                        total += count;
                        if (entryBytes > MAX_POCKET_ENTRY_BYTES || total > MAX_POCKET_TOTAL_BYTES) {
                            throw new IOException("Pocket project is too large");
                        }
                        file.write(buffer, 0, count);
                    }
                    file.flush();
                    file.getFD().sync();
                }
            }
        } catch (Exception error) {
            deleteRecursively(temporary);
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("Pocket import failed", error);
        }
        try {
            File metadataFile = new File(temporary, METADATA_FILE);
            JSONObject metadata = readJson(metadataFile);
            int formatVersion = metadata.optInt("formatVersion", 0);
            if (formatVersion != DirectoryProjectStorage.FORMAT_VERSION
                    && formatVersion != DirectoryProjectStorage.AUDIO_IR_FORMAT_VERSION
                    && formatVersion != DirectoryProjectStorage.LEGACY_SPLIT_FORMAT_VERSION) {
                throw new IOException("Unsupported pocket project format");
            }
            String incoming = metadata.optString("projectId");
            String id = isProjectId(incoming) && !directoryFor(incoming).exists()
                    ? incoming : UUID.randomUUID().toString();
            metadata.put("projectId", id);
            DirectoryProjectStorage.writeJsonAtomic(metadataFile, metadata);
            File target = directoryFor(id);
            movePath(temporary, target);
            Project imported = readProject(target);
            ProjectStorage.ValidationResult validation = storage.validateProject(target);
            if (!validation.valid) {
                deleteRecursively(target);
                throw new IOException("Invalid pocket project: " + validation.message);
            }
            Project normalized = new Project(imported.id, imported.name, imported.source,
                    imported.createdAt, System.currentTimeMillis(), imported.favorite,
                    imported.coverPng, imported.files, imported.target, imported.entry,
                    imported.audio, imported.visual);
            writeProject(normalized, imported, EnumSet.of(ProjectSection.METADATA));
            markInitialized();
            return normalized;
        } catch (Exception error) {
            deleteRecursively(temporary);
            if (error instanceof IOException) throw (IOException) error;
            if (error instanceof JSONException) throw (JSONException) error;
            throw new IOException("Pocket import failed", error);
        }
    }

    private static void zipDirectory(File root, File current, ZipOutputStream zip) throws IOException {
        File[] children = current.listFiles();
        if (children == null) return;
        Arrays.sort(children, Comparator.comparing(File::getName));
        for (File child : children) {
            String name = root.toPath().relativize(child.toPath()).toString().replace(File.separatorChar, '/');
            if (child.isDirectory()) {
                if (name.startsWith(".") || name.equals(SNAPSHOTS_DIRECTORY)
                        || name.equals(RECOVERY_DIRECTORY)) continue;
                zipDirectory(root, child, zip);
            } else {
                if (name.endsWith(".tmp") || name.endsWith(".bak") || name.startsWith(".")) continue;
                zip.putNextEntry(new ZipEntry(name));
                Files.copy(child.toPath(), zip);
                zip.closeEntry();
            }
        }
    }

    private static Set<ProjectSection> dirtySections(Project prior, Project next) {
        EnumSet<ProjectSection> dirty = EnumSet.of(ProjectSection.METADATA);
        if (!sameFiles(prior.files, next.files)) dirty.add(ProjectSection.CODE);
        if (!sameAudioDocument(prior.audio == null ? null : prior.audio.sfx,
                next.audio == null ? null : next.audio.sfx)) {
            dirty.add(ProjectSection.SFX);
        }
        if (!sameAudioDocument(prior.audio == null ? null : prior.audio.music,
                next.audio == null ? null : next.audio.music)) {
            dirty.add(ProjectSection.MUSIC);
        }
        if (!sameJson(prior.visual == null ? null : prior.visual.palettes,
                next.visual == null ? null : next.visual.palettes)
                || !sameJson(prior.visual == null ? null : prior.visual.sprites,
                        next.visual == null ? null : next.visual.sprites)
                || !sameJson(prior.visual == null ? null : prior.visual.artwork,
                        next.visual == null ? null : next.visual.artwork)) {
            dirty.add(ProjectSection.SPRITES);
        }
        if (!sameJson(prior.visual == null ? null : prior.visual.tilemaps,
                next.visual == null ? null : next.visual.tilemaps)) {
            dirty.add(ProjectSection.MAPS);
        }
        if (Tic80Target.ID.equals(prior.target) || Tic80Target.ID.equals(next.target)) {
            if (!prior.source.equals(next.source)) {
                dirty.add(ProjectSection.PLATFORM);
            }
            return dirty;
        }
        P8ProjectCodec.Document before = P8ProjectCodec.parse(prior.source);
        P8ProjectCodec.Document after = P8ProjectCodec.parse(next.source);
        if (!before.section("lua").equals(after.section("lua"))) dirty.add(ProjectSection.CODE);
        if (!before.section("gfx").equals(after.section("gfx"))
                || !before.section("gff").equals(after.section("gff"))
                || !before.section("label").equals(after.section("label"))) {
            dirty.add(ProjectSection.SPRITES);
        }
        if (!before.section("map").equals(after.section("map"))) dirty.add(ProjectSection.MAPS);
        if (!before.section("sfx").equals(after.section("sfx"))) dirty.add(ProjectSection.SFX);
        if (!before.section("music").equals(after.section("music"))) dirty.add(ProjectSection.MUSIC);
        if (!before.header.equals(after.header) || !before.order.equals(after.order)
                || !extraSections(before).equals(extraSections(after))) {
            dirty.add(ProjectSection.PLATFORM);
        }
        return dirty;
    }

    private static boolean sameAudio(AudioResources left, AudioResources right) {
        return sameAudioDocument(left == null ? null : left.sfx, right == null ? null : right.sfx)
                && sameAudioDocument(left == null ? null : left.music,
                        right == null ? null : right.music);
    }

    private static boolean sameAudioDocument(JSONObject left, JSONObject right) {
        return left == null ? right == null : right != null && left.toString().equals(right.toString());
    }

    private static boolean sameJson(JSONObject left, JSONObject right) {
        return left == null ? right == null : right != null && left.toString().equals(right.toString());
    }

    private static boolean sameVisual(VisualResources left, VisualResources right) {
        return sameJson(left == null ? null : left.palettes, right == null ? null : right.palettes)
                && sameJson(left == null ? null : left.sprites, right == null ? null : right.sprites)
                && sameJson(left == null ? null : left.tilemaps, right == null ? null : right.tilemaps)
                && sameJson(left == null ? null : left.artwork, right == null ? null : right.artwork);
    }

    private static java.util.Map<String, String> extraSections(P8ProjectCodec.Document document) {
        java.util.Map<String, String> result = new LinkedHashMap<>();
        for (java.util.Map.Entry<String, String> item : document.sections.entrySet()) {
            String name = item.getKey();
            if (!name.equals("lua") && !name.equals("gfx") && !name.equals("gff")
                    && !name.equals("label") && !name.equals("map")
                    && !name.equals("sfx") && !name.equals("music")) {
                result.put(name, item.getValue());
            }
        }
        return result;
    }

    private Project requireProject(String projectId) throws IOException, JSONException {
        Project project = get(projectId);
        if (project == null) throw new IllegalArgumentException("Project not found");
        return project;
    }

    private static void assertEquivalent(Project expected, Project actual) throws IOException {
        if (!expected.id.equals(actual.id) || !expected.name.equals(actual.name)
                || !expected.target.equals(actual.target)
                || !sameFiles(expected.files, actual.files)
                || !sameAudio(expected.audio, actual.audio)
                || !sameVisual(expected.visual, actual.visual)) {
            throw new IOException("Migrated project does not match legacy semantics");
        }
    }

    private static void moveLegacyBackup(File source, File destination) throws IOException {
        if (!source.exists()) return;
        if (destination.exists()) {
            Files.deleteIfExists(source.toPath());
            return;
        }
        movePath(source, destination);
    }

    private static void movePath(File source, File destination) throws IOException {
        try {
            Files.move(source.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
            Files.move(source.toPath(), destination.toPath());
        }
    }

    private static void logFailure(String message, Exception error) {
        System.err.println("ProjectStore: " + message + ": " + error);
    }

    private void recoverAbandonedTransactions() throws IOException {
        File[] transactions = root.listFiles(file -> file.isDirectory()
                && (file.getName().startsWith(".resource-ir-migration-")
                        || file.getName().startsWith(".audio-ir-migration-")
                        || file.getName().startsWith(".import-")));
        if (transactions == null) return;
        for (File transaction : transactions) {
            File[] displaced = transaction.listFiles(file -> file.isDirectory()
                    && file.getName().endsWith("-original"));
            if (displaced != null) for (File original : displaced) {
                String id = original.getName().substring(0,
                        original.getName().length() - "-original".length());
                if (isProjectId(id) && !directoryFor(id).exists()) {
                    movePath(original, directoryFor(id));
                }
            }
            deleteRecursively(transaction);
        }
    }

    private Project recoverProject(File directory, Exception original) {
        try {
            File snapshots = new File(directory, SNAPSHOTS_DIRECTORY);
            File[] files = snapshots.listFiles((dir, name) -> name.endsWith(".json"));
            if (files != null && files.length > 0) {
                Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
                Project snapshot = readSnapshot(files[0], directory.getName());
                Project recovered = new Project(directory.getName(), snapshot.name, snapshot.source,
                        snapshot.createdAt, System.currentTimeMillis(), snapshot.favorite,
                        Tic80Target.ID.equals(snapshot.target) ? snapshot.coverPng
                                : CartThumbnail.pngForVisual(snapshot.visual),
                        snapshot.files, snapshot.target, snapshot.entry,
                        snapshot.audio, snapshot.visual);
                writeProject(recovered, null, EnumSet.allOf(ProjectSection.class));
                logFailure("Recovered project " + directory.getName() + " from latest snapshot", original);
                return storage.readProject(directory);
            }
        } catch (Exception snapshotFailure) {
            logFailure("Snapshot recovery failed for " + directory.getName(), snapshotFailure);
        }
        try {
            if (restoreBackupFiles(directory)) {
                Project recovered = storage.readProject(directory);
                logFailure("Recovered project " + directory.getName() + " from atomic backups", original);
                return recovered;
            }
        } catch (Exception backupFailure) {
            logFailure("Atomic backup recovery failed for " + directory.getName(), backupFailure);
        }
        return null;
    }

    private static boolean restoreBackupFiles(File directory) throws IOException {
        if (directory == null || !directory.isDirectory()) return false;
        boolean restored = false;
        File[] children = directory.listFiles();
        if (children == null) return false;
        for (File child : children) {
            if (child.isDirectory()) {
                restored |= restoreBackupFiles(child);
            } else if (child.getName().endsWith(".bak")) {
                String targetName = child.getName().substring(0, child.getName().length() - 4);
                Files.copy(child.toPath(), new File(child.getParentFile(), targetName).toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
                restored = true;
            }
        }
        return restored;
    }

    private static void copyDirectoryContents(File source, File destination) throws IOException {
        if (source == null || !source.isDirectory()) return;
        ensureDirectory(destination, "migrated recovery snapshots");
        File[] children = source.listFiles();
        if (children == null) return;
        for (File child : children) {
            File target = new File(destination, child.getName());
            if (child.isDirectory()) copyDirectoryContents(child, target);
            else Files.copy(child.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private File directoryFor(String id) {
        if (!isProjectId(id)) throw new IllegalArgumentException("Invalid project id");
        return new File(root, id);
    }

    private File snapshotDirectory(String id) {
        return new File(directoryFor(id), SNAPSHOTS_DIRECTORY);
    }

    private void markInitialized() throws IOException {
        if (!initializedMarker.isFile() && !initializedMarker.createNewFile()) {
            throw new IOException("Cannot mark project store as initialized");
        }
    }

    private static List<ProjectFile> mergeFilesFromSource(List<ProjectFile> prior, String source) {
        List<ProjectFile> lua = filesFromSource(source);
        List<ProjectFile> merged = new ArrayList<>(lua);
        if (prior != null) for (ProjectFile file : prior) {
            if (!isLua(file.name)) merged.add(file);
        }
        return normalizeFiles(merged);
    }

    static List<ProjectFile> filesFromSource(String source) {
        String lua = readLua(source);
        List<ProjectFile> result = new ArrayList<>();
        String name = "main.lua";
        StringBuilder content = new StringBuilder();
        String[] lines = lua.split("\\n", -1);
        for (String line : lines) {
            if (line.startsWith("-->8") && (line.length() == 4 || Character.isWhitespace(line.charAt(4)))) {
                result.add(new ProjectFile(name, trimFinalNewline(content.toString())));
                name = line.length() > 4 ? line.substring(4).trim() : "";
                content.setLength(0);
            } else {
                if (content.length() > 0) content.append('\n');
                content.append(line);
            }
        }
        result.add(new ProjectFile(name, trimFinalNewline(content.toString())));
        return normalizeFiles(result);
    }

    private static String buildSource(String base, List<ProjectFile> files) {
        return writeLua(base, luaFromFiles(files));
    }

    static String luaFromFiles(List<ProjectFile> files) {
        StringBuilder lua = new StringBuilder();
        int luaIndex = 0;
        for (ProjectFile file : normalizeFiles(files)) {
            if (!isLua(file.name)) continue;
            if (luaIndex++ > 0) lua.append("\n-->8 ").append(file.name).append('\n');
            lua.append(file.content.replace("\r\n", "\n").replace('\r', '\n'));
        }
        return lua.toString();
    }

    private static String readLua(String source) {
        String normalized = (source == null ? "" : source).replace("\r\n", "\n").replace('\r', '\n');
        Matcher marker = LUA_SECTION.matcher(normalized);
        if (!marker.find()) return normalized.replaceFirst("\\n+$", "");
        int start = marker.end();
        if (start < normalized.length() && normalized.charAt(start) == '\n') start++;
        Matcher next = NEXT_SECTION.matcher(normalized);
        next.region(start, normalized.length());
        int end = next.find() ? next.start() : normalized.length();
        return normalized.substring(start, end).replaceFirst("\\n+$", "");
    }

    private static String writeLua(String source, String lua) {
        String normalized = (source == null ? "" : source).replace("\r\n", "\n").replace('\r', '\n');
        String body = trimFinalNewline(lua) + "\n";
        Matcher marker = LUA_SECTION.matcher(normalized);
        if (!marker.find()) return body;
        int start = marker.end();
        if (start < normalized.length() && normalized.charAt(start) == '\n') start++;
        Matcher next = NEXT_SECTION.matcher(normalized);
        next.region(start, normalized.length());
        int end = next.find() ? next.start() : normalized.length();
        String suffix = normalized.substring(end).replaceFirst("^\\n+", "");
        return normalized.substring(0, start) + body + suffix;
    }

    static List<ProjectFile> normalizeFiles(List<ProjectFile> input) {
        LinkedHashMap<String, ProjectFile> unique = new LinkedHashMap<>();
        if (input != null) for (ProjectFile raw : input) {
            String candidate = cleanFileName(raw == null ? null : raw.name, unique.size());
            candidate = uniqueName(candidate, unique.keySet());
            String content = raw == null || raw.content == null ? "" : raw.content;
            if (content.length() > 1_048_576) throw new IllegalArgumentException(candidate + " is larger than 1 MB");
            unique.put(candidate.toLowerCase(Locale.ROOT), new ProjectFile(candidate, content));
            if (unique.size() > 128) throw new IllegalArgumentException("A project can contain at most 128 files");
        }
        if (unique.isEmpty()) unique.put("main.lua", new ProjectFile("main.lua", ""));
        return new ArrayList<>(unique.values());
    }

    private static String uniqueName(String name, Set<String> used) {
        String candidate = name;
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        int suffix = 2;
        while (used.contains(candidate.toLowerCase(Locale.ROOT))) {
            candidate = stem + " " + suffix++ + extension;
        }
        return candidate;
    }

    private static boolean sameFiles(List<ProjectFile> first, List<ProjectFile> second) {
        if (first.size() != second.size()) return false;
        for (int index = 0; index < first.size(); index++) {
            ProjectFile left = first.get(index);
            ProjectFile right = second.get(index);
            if (!left.name.equals(right.name) || !left.content.equals(right.content)) return false;
        }
        return true;
    }

    private static List<ProjectFile> copyFiles(List<ProjectFile> files) {
        List<ProjectFile> result = new ArrayList<>();
        if (files != null) for (ProjectFile file : files) {
            result.add(new ProjectFile(file.name, file.content));
        }
        return result;
    }

    static String cleanName(String name) {
        String clean = name == null ? "Untitled" : name.trim();
        clean = clean.replaceAll("[\\x00-\\x1f]+", " ");
        if (clean.isEmpty()) clean = "Untitled";
        return clean.substring(0, Math.min(80, clean.length()));
    }

    static String cleanFileName(String name, int index) {
        String clean = name == null ? "" : name.trim();
        clean = clean.replaceAll("[\\\\/\\x00-\\x1f]+", "-");
        clean = clean.replaceAll("^[. ]+|[. ]+$", "");
        if (clean.isEmpty()) clean = index == 0 ? "main.lua" : "file " + (index + 1) + ".lua";
        if (clean.lastIndexOf('.') <= 0) clean += ".lua";
        return clean.substring(0, Math.min(80, clean.length()));
    }

    private static String artifactName(String projectName) {
        return cleanName(projectName) + ".p8";
    }

    private static String legacyArtifactName(String projectName) {
        String safe = cleanName(projectName).replaceAll("[\\\\/]+", "-")
                .replaceAll("^[. ]+|[. ]+$", "");
        return (safe.isEmpty() ? "Untitled" : safe) + ".p8";
    }

    private static boolean isLua(String name) {
        return name != null && name.toLowerCase(Locale.ROOT).endsWith(".lua");
    }

    private static boolean isProjectId(String value) {
        return value != null && value.matches("[a-fA-F0-9-]{36}");
    }

    private static void writeAtomic(File target, byte[] bytes) throws IOException {
        ensureDirectory(target.getParentFile(), "project parent");
        File temporary = new File(target.getParentFile(), target.getName() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            output.write(bytes);
            output.getFD().sync();
        }
        Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE);
    }

    private static JSONObject readJson(File file) throws IOException, JSONException {
        return new JSONObject(readText(file));
    }

    private static String readText(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static void ensureDirectory(File directory, String label) {
        if (!directory.mkdirs() && !directory.isDirectory()) {
            throw new IllegalStateException("Cannot create " + label + " directory");
        }
    }

    private static void deleteRecursively(File file) throws IOException {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        Files.deleteIfExists(file.toPath());
    }

    private static String trimFinalNewline(String value) {
        return value == null ? "" : value.replaceFirst("\\n+$", "");
    }

    private static byte[] copy(byte[] value) {
        return value == null ? null : java.util.Arrays.copyOf(value, value.length);
    }

    private static String readDefaultCart(Context context) {
        try (InputStream input = context.getAssets().open(DEFAULT_CART_ASSET);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString(StandardCharsets.UTF_8.name());
        } catch (IOException error) {
            throw new IllegalStateException("Cannot load default cartridge " + DEFAULT_CART_ASSET, error);
        }
    }

    private static boolean isUntouchedLegacyDefault(Project project) {
        return "My first cart".equals(project.name) && legacyDefaultCart().equals(project.source);
    }

    private static String legacyDefaultCart() {
        return "pico-8 cartridge // http://www.pico-8.com\n" +
                "version 42\n__lua__\n" +
                "x=64\ny=64\n\nfunction _update()\n" +
                "  if btn(0) then x-=1 end\n  if btn(1) then x+=1 end\n" +
                "  if btn(2) then y-=1 end\n  if btn(3) then y+=1 end\nend\n\n" +
                "function _draw()\n  cls(1)\n  circfill(x,y,5,8)\n" +
                "  print(\"hello from android\",24,12,7)\nend\n" +
                "__gfx__\n" + zeroLine() + "\n";
    }

    private static String zeroLine() {
        StringBuilder line = new StringBuilder(128);
        for (int index = 0; index < 128; index++) line.append('0');
        return line.toString();
    }
}
