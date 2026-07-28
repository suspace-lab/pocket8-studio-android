package com.pixtridge.studio;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class DirectoryProjectStorage implements ProjectStorage {
    static final int FORMAT_VERSION = 3;
    static final int AUDIO_IR_FORMAT_VERSION = 2;
    static final int LEGACY_SPLIT_FORMAT_VERSION = 1;
    static final String METADATA_FILE = "project.json";
    static final String CODE_DIRECTORY = "src";
    static final String SPRITES_FILE = "sprites/sprites.json";
    static final String SPRITE_METADATA_FILE = "sprites/metadata.json";
    static final String MAP_FILE = "maps/map.json";
    static final String SFX_FILE = "audio/sfx.json";
    static final String MUSIC_FILE = "audio/music.json";
    static final String PALETTES_FILE = "graphics/palettes.json";
    static final String VISUAL_SPRITES_FILE = "graphics/sprites.json";
    static final String TILEMAPS_FILE = "maps/maps.json";
    static final String ARTWORK_FILE = "artwork/artwork.json";
    static final String PLATFORM_FILE = "platform/pico8.json";
    static final String TIC80_PLATFORM_FILE = "platform/tic80.json";
    static final String COVER_FILE = "cover.png";

    private static final Set<String> SPLIT_SECTIONS = Collections.unmodifiableSet(new HashSet<>(
            Arrays.asList("lua", "gfx", "gff", "label", "map", "sfx", "music")));
    private final String defaultCart;

    DirectoryProjectStorage(String defaultCart) {
        this.defaultCart = defaultCart;
    }

    @Override public ProjectStore.Project readProject(File directory) throws IOException, JSONException {
        JSONObject metadata = readJson(new File(directory, METADATA_FILE));
        int formatVersion = requireSupportedFormat(metadata);
        String id = metadata.getString("projectId");
        if (!id.equals(directory.getName())) throw new JSONException("projectId does not match directory");
        String name = ProjectStore.cleanName(metadata.optString("name", "Untitled"));
        JSONArray orderJson = metadata.optJSONArray("fileOrder");
        List<ProjectStore.ProjectFile> files = readSourceFiles(directory, orderJson);
        String target = metadata.optString("target", Pico8CompatibleTarget.ID);
        if (Tic80Target.ID.equals(target)) {
            JSONObject platform = readJson(new File(directory, TIC80_PLATFORM_FILE));
            String encoded = platform.getString("cartridgeBase64");
            Tic80Cartridge cartridge = Tic80Target.deserialize(
                    Tic80Target.SOURCE_PREFIX + encoded);
            if (formatVersion < FORMAT_VERSION) {
                JSONObject resources = Tic80EditorResources.toJson(cartridge);
                mergeTic80Resources(directory, SPRITES_FILE, resources);
                mergeTic80Resources(directory, SPRITE_METADATA_FILE, resources);
                mergeTic80Resources(directory, MAP_FILE, resources);
                if (formatVersion == LEGACY_SPLIT_FORMAT_VERSION) {
                    mergeTic80Resources(directory, SFX_FILE, resources);
                    mergeTic80Resources(directory, MUSIC_FILE, resources);
                }
                cartridge = Tic80EditorResources.apply(cartridge, resources);
            }
            cartridge = cartridge.withCode(CodeTargetAdapters.require(target).compile(files).source);
            String source = Tic80Target.serialize(cartridge);
            AudioResources audio = formatVersion >= AUDIO_IR_FORMAT_VERSION
                    ? readAudio(directory) : AudioTargetAdapters.require(target).importAudio(source);
            VisualResources visual = formatVersion == FORMAT_VERSION
                    ? readVisual(directory) : VisualTargetAdapters.require(target).importVisual(source);
            source = VisualTargetAdapters.require(target).compileIntoCarrier(source, visual);
            source = AudioTargetAdapters.require(target).compileIntoCarrier(source, audio);
            File coverFile = new File(directory, COVER_FILE);
            byte[] cover = coverFile.isFile() ? Files.readAllBytes(coverFile.toPath()) : null;
            return new ProjectStore.Project(id, name, source,
                    metadata.optLong("createdAt", metadata.optLong("updatedAt", directory.lastModified())),
                    metadata.optLong("updatedAt", directory.lastModified()),
                    metadata.optBoolean("favorite", false), cover, files, target,
                    metadata.optString("entry", "src/main.lua"), audio, visual);
        }
        JSONObject platform = readJson(new File(directory, PLATFORM_FILE));
        String header = platform.optString("header", P8ProjectCodec.parse(defaultCart).header);
        List<String> order = jsonStrings(platform.optJSONArray("sectionOrder"));
        Map<String, String> sections = new LinkedHashMap<>();
        Map<String, String> markers = new LinkedHashMap<>();
        JSONObject extras = platform.optJSONObject("extraSections");
        if (extras != null) {
            Iterator<String> keys = extras.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                sections.put(key, extras.optString(key));
            }
        }
        JSONObject markerJson = platform.optJSONObject("sectionMarkers");
        if (markerJson != null) {
            Iterator<String> keys = markerJson.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                markers.put(key, markerJson.getString(key));
            }
        }
        sections.put("lua", ProjectStore.luaFromFiles(files));
        JSONObject sectionRows = platform.optJSONObject("knownSectionRows");
        restoreKnownVisualSectionShape(order, sections, sectionRows, "gfx", 128, 128);
        restoreKnownVisualSectionShape(order, sections, sectionRows, "map", 32, 256);
        restoreKnownVisualSectionShape(order, sections, sectionRows, "gff", 2, 256);
        restoreKnownVisualSectionShape(order, sections, sectionRows, "label", 128, 128);
        if (formatVersion < FORMAT_VERSION) {
            readSectionFile(directory, SPRITES_FILE, order, sections, "gfx", "gff");
            readSectionFile(directory, SPRITE_METADATA_FILE, order, sections, "label");
            readSectionFile(directory, MAP_FILE, order, sections, "map");
        }
        if (formatVersion == LEGACY_SPLIT_FORMAT_VERSION) {
            readSectionFile(directory, SFX_FILE, order, sections, "sfx");
            readSectionFile(directory, MUSIC_FILE, order, sections, "music");
        }
        String source = P8ProjectCodec.assemble(P8ProjectCodec.fromParts(
                header, order, sections, markers));
        AudioResources audio = formatVersion >= AUDIO_IR_FORMAT_VERSION
                ? readAudio(directory) : AudioTargetAdapters.require(target).importAudio(source);
        VisualResources visual = formatVersion == FORMAT_VERSION
                ? readVisual(directory) : VisualTargetAdapters.require(target).importVisual(source);
        source = VisualTargetAdapters.require(target).compileIntoCarrier(source, visual);
        source = AudioTargetAdapters.require(target).compileIntoCarrier(source, audio);
        File coverFile = new File(directory, COVER_FILE);
        byte[] cover = coverFile.isFile() ? Files.readAllBytes(coverFile.toPath())
                : CartThumbnail.pngForVisual(visual);
        return new ProjectStore.Project(id, name, source,
                metadata.optLong("createdAt", metadata.optLong("updatedAt", directory.lastModified())),
                metadata.optLong("updatedAt", directory.lastModified()),
                metadata.optBoolean("favorite", false), cover, files,
                metadata.optString("target", "pico8-compatible"),
                metadata.optString("entry", "src/main.lua"), audio, visual);
    }

    @Override public void writeProject(File directory, ProjectStore.Project project,
            ProjectStore.Project prior, Set<ProjectSection> dirty) throws IOException, JSONException {
        ensureDirectory(directory, "project");
        if (Tic80Target.ID.equals(project.target)) {
            writeTic80Project(directory, project, prior, dirty);
            ValidationResult validation = validateProject(directory);
            if (!validation.valid) {
                throw new IOException("Saved project failed validation: " + validation.message);
            }
            return;
        }
        P8ProjectCodec.Document document = P8ProjectCodec.parse(project.source);
        if (dirty.contains(ProjectSection.CODE)) writeSourceFiles(directory, project.files);
        if (dirty.contains(ProjectSection.SPRITES)) {
            writeVisualDocument(directory, PALETTES_FILE, requireVisual(project).palettes);
            writeVisualDocument(directory, VISUAL_SPRITES_FILE, requireVisual(project).sprites);
            writeVisualDocument(directory, ARTWORK_FILE, requireVisual(project).artwork);
        }
        if (dirty.contains(ProjectSection.MAPS)) writeVisualDocument(directory, TILEMAPS_FILE,
                requireVisual(project).tilemaps);
        if (dirty.contains(ProjectSection.SFX)) writeAudioDocument(directory, SFX_FILE,
                requireAudio(project).sfx);
        if (dirty.contains(ProjectSection.MUSIC)) writeAudioDocument(directory, MUSIC_FILE,
                requireAudio(project).music);
        if (dirty.contains(ProjectSection.PLATFORM)) writePlatform(directory, document);
        if (dirty.contains(ProjectSection.METADATA)) writeMetadata(directory, project);
        if (prior == null || !Arrays.equals(prior.coverPng, project.coverPng)) {
            writeAtomic(new File(directory, COVER_FILE), project.coverPng == null
                    ? CartThumbnail.pngForVisual(requireVisual(project)) : project.coverPng, false);
        }
        ValidationResult validation = validateProject(directory);
        if (!validation.valid) throw new IOException("Saved project failed validation: " + validation.message);
    }

    @Override public ValidationResult validateProject(File directory) {
        try {
            ProjectStore.Project project = readProject(directory);
            if (project.id.isEmpty()) return ValidationResult.invalid("projectId is empty");
            if (Tic80Target.ID.equals(project.target)) {
                Tic80Target.deserialize(project.source);
                if (project.files.isEmpty()) return ValidationResult.invalid("Lua source is missing");
            } else {
                P8ProjectCodec.Document parsed = P8ProjectCodec.parse(project.source);
                if (!parsed.sections.containsKey("lua")) {
                    return ValidationResult.invalid("Lua source is missing");
                }
            }
            List<Diagnostic> diagnostics = AudioTargetAdapters.require(project.target)
                    .validate(project.audio);
            for (Diagnostic diagnostic : diagnostics) {
                if (diagnostic.severity == Diagnostic.Severity.ERROR) {
                    return ValidationResult.invalid(diagnostic.code + ": " + diagnostic.message);
                }
            }
            diagnostics = VisualTargetAdapters.require(project.target).validate(project.visual);
            for (Diagnostic diagnostic : diagnostics) {
                if (diagnostic.severity == Diagnostic.Severity.ERROR) {
                    return ValidationResult.invalid(diagnostic.code + ": " + diagnostic.message);
                }
            }
            return ValidationResult.valid();
        } catch (Exception error) {
            return ValidationResult.invalid(error.getMessage() == null
                    ? error.getClass().getSimpleName() : error.getMessage());
        }
    }

    private void writeMetadata(File directory, ProjectStore.Project project)
            throws IOException, JSONException {
        JSONArray fileOrder = new JSONArray();
        for (ProjectStore.ProjectFile file : project.files) fileOrder.put(file.name);
        JSONObject json = new JSONObject()
                .put("formatVersion", FORMAT_VERSION)
                .put("projectId", project.id)
                .put("name", project.name)
                .put("target", project.target)
                .put("entry", project.entry)
                .put("createdAt", project.createdAt)
                .put("updatedAt", project.modifiedAt)
                .put("favorite", project.favorite)
                .put("fileOrder", fileOrder);
        writeJsonAtomic(new File(directory, METADATA_FILE), json);
    }

    private void writeTic80Project(File directory, ProjectStore.Project project,
            ProjectStore.Project prior, Set<ProjectSection> dirty)
            throws IOException, JSONException {
        Tic80Cartridge cartridge = Tic80Target.deserialize(project.source);
        if (dirty.contains(ProjectSection.CODE)) writeSourceFiles(directory, project.files);
        if (dirty.contains(ProjectSection.SPRITES)) {
            writeVisualDocument(directory, PALETTES_FILE, requireVisual(project).palettes);
            writeVisualDocument(directory, VISUAL_SPRITES_FILE, requireVisual(project).sprites);
            writeVisualDocument(directory, ARTWORK_FILE, requireVisual(project).artwork);
        }
        if (dirty.contains(ProjectSection.MAPS)) {
            writeVisualDocument(directory, TILEMAPS_FILE, requireVisual(project).tilemaps);
        }
        if (dirty.contains(ProjectSection.SFX)) {
            writeAudioDocument(directory, SFX_FILE, requireAudio(project).sfx);
        }
        if (dirty.contains(ProjectSection.MUSIC)) {
            writeAudioDocument(directory, MUSIC_FILE, requireAudio(project).music);
        }
        if (dirty.contains(ProjectSection.PLATFORM)) {
            String encoded = project.source.substring(Tic80Target.SOURCE_PREFIX.length());
            writeJsonAtomic(new File(directory, TIC80_PLATFORM_FILE), new JSONObject()
                    .put("formatVersion", FORMAT_VERSION)
                    .put("target", Tic80Target.ID)
                    .put("runtimeVersion", "v1.1.2837")
                    .put("runtimeCommit", "be42d6f146cfa520b9b1050feba10cc8c14fb3bd")
                    .put("cartridgeBase64", encoded));
        }
        if (dirty.contains(ProjectSection.METADATA)) writeMetadata(directory, project);
        if (project.coverPng != null
                && (prior == null || !Arrays.equals(prior.coverPng, project.coverPng))) {
            writeAtomic(new File(directory, COVER_FILE), project.coverPng, false);
        }
    }

    private void writePlatform(File directory, P8ProjectCodec.Document document)
            throws IOException, JSONException {
        JSONArray order = new JSONArray();
        for (String name : document.order) order.put(name);
        JSONObject extras = new JSONObject();
        JSONObject markers = new JSONObject();
        JSONObject knownSectionRows = new JSONObject();
        for (Map.Entry<String, String> section : document.sections.entrySet()) {
            if (!SPLIT_SECTIONS.contains(section.getKey())) {
                extras.put(section.getKey(), section.getValue());
                String marker = document.markers.get(section.getKey());
                if (marker != null && !marker.equals(section.getKey())) {
                    markers.put(section.getKey(), marker);
                }
            } else if (!"lua".equals(section.getKey())) {
                knownSectionRows.put(section.getKey(), section.getValue().isEmpty()
                        ? 0 : section.getValue().split("\\n", -1).length);
            }
        }
        writeJsonAtomic(new File(directory, PLATFORM_FILE), new JSONObject()
                .put("formatVersion", FORMAT_VERSION)
                .put("target", "pico8-compatible")
                .put("header", document.header)
                .put("sectionOrder", order)
                .put("extraSections", extras)
                .put("sectionMarkers", markers)
                .put("knownSectionRows", knownSectionRows));
    }

    private static void restoreKnownVisualSectionShape(List<String> order,
            Map<String, String> sections, JSONObject rows, String name,
            int defaultRows, int width) throws JSONException {
        if (!order.contains(name) || sections.containsKey(name)) return;
        int count = rows == null ? defaultRows : rows.optInt(name, defaultRows);
        if (count <= 0) {
            sections.put(name, "");
            return;
        }
        char[] zeros = new char[width];
        Arrays.fill(zeros, '0');
        String row = new String(zeros);
        List<String> values = new ArrayList<>();
        for (int index = 0; index < count; index++) values.add(row);
        sections.put(name, String.join("\n", values));
    }

    private static void mergeTic80Resources(File directory, String path, JSONObject target)
            throws IOException, JSONException {
        File file = new File(directory, path);
        if (!file.isFile()) return;
        JSONObject source = readJson(file);
        Iterator<String> keys = source.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!"formatVersion".equals(key) && !"target".equals(key)) {
                target.put(key, source.get(key));
            }
        }
    }

    private void writeSections(File directory, String path, P8ProjectCodec.Document document,
            String... names) throws IOException, JSONException {
        JSONObject sections = new JSONObject();
        for (String name : names) sections.put(name, toJsonLines(document.section(name)));
        writeJsonAtomic(new File(directory, path), new JSONObject()
                .put("formatVersion", FORMAT_VERSION).put("sections", sections));
    }

    private static void readSectionFile(File directory, String path, List<String> order,
            Map<String, String> target, String... names) throws IOException, JSONException {
        JSONObject sections = readJson(new File(directory, path)).getJSONObject("sections");
        for (String name : names) {
            String value = fromJsonLines(sections.optJSONArray(name));
            if (order.contains(name) || !value.isEmpty()) target.put(name, value);
        }
    }

    private void writeSourceFiles(File projectDirectory, List<ProjectStore.ProjectFile> files)
            throws IOException {
        File sourceDirectory = new File(projectDirectory, CODE_DIRECTORY);
        ensureDirectory(sourceDirectory, "source");
        Set<String> desired = new HashSet<>();
        for (ProjectStore.ProjectFile file : files) {
            String safe = ProjectStore.cleanFileName(file.name, desired.size());
            desired.add(safe.toLowerCase(Locale.ROOT));
            writeAtomic(new File(sourceDirectory, safe),
                    file.content.getBytes(StandardCharsets.UTF_8), false);
        }
        File[] existing = sourceDirectory.listFiles(File::isFile);
        if (existing != null) for (File file : existing) {
            if (!desired.contains(file.getName().toLowerCase(Locale.ROOT))) {
                Files.deleteIfExists(file.toPath());
            }
        }
    }

    private List<ProjectStore.ProjectFile> readSourceFiles(File projectDirectory, JSONArray order)
            throws IOException {
        File sourceDirectory = new File(projectDirectory, CODE_DIRECTORY);
        ensureDirectory(sourceDirectory, "source");
        List<ProjectStore.ProjectFile> result = new ArrayList<>();
        Set<String> included = new HashSet<>();
        if (order != null) for (int index = 0; index < order.length(); index++) {
            String name = ProjectStore.cleanFileName(order.optString(index), index);
            File file = new File(sourceDirectory, name);
            if (file.isFile()) {
                result.add(new ProjectStore.ProjectFile(name, readText(file)));
                included.add(name.toLowerCase(Locale.ROOT));
            }
        }
        File[] discovered = sourceDirectory.listFiles(File::isFile);
        if (discovered != null) {
            Arrays.sort(discovered, (left, right) ->
                    String.CASE_INSENSITIVE_ORDER.compare(left.getName(), right.getName()));
            for (File file : discovered) if (included.add(file.getName().toLowerCase(Locale.ROOT))) {
                result.add(new ProjectStore.ProjectFile(
                        ProjectStore.cleanFileName(file.getName(), result.size()), readText(file)));
            }
        }
        return result.isEmpty() ? ProjectStore.filesFromSource(defaultCart)
                : ProjectStore.normalizeFiles(result);
    }

    private static JSONArray toJsonLines(String value) {
        JSONArray result = new JSONArray();
        if (value != null && !value.isEmpty()) for (String line : value.split("\\n", -1)) result.put(line);
        return result;
    }

    private static String fromJsonLines(JSONArray lines) throws JSONException {
        if (lines == null) return "";
        List<String> values = new ArrayList<>();
        for (int index = 0; index < lines.length(); index++) values.add(lines.getString(index));
        return P8ProjectCodec.joinLines(values);
    }

    private static List<String> jsonStrings(JSONArray array) throws JSONException {
        List<String> result = new ArrayList<>();
        if (array != null) for (int index = 0; index < array.length(); index++) {
            result.add(array.getString(index));
        }
        return result;
    }

    private static int requireSupportedFormat(JSONObject metadata) throws JSONException {
        int version = metadata.optInt("formatVersion", 0);
        if (version != FORMAT_VERSION && version != AUDIO_IR_FORMAT_VERSION
                && version != LEGACY_SPLIT_FORMAT_VERSION) {
            throw new JSONException("Unsupported project format version");
        }
        return version;
    }

    private static AudioResources readAudio(File directory) throws IOException, JSONException {
        return new AudioResources(readJson(new File(directory, SFX_FILE)),
                readJson(new File(directory, MUSIC_FILE)));
    }

    private static VisualResources readVisual(File directory) throws IOException, JSONException {
        return new VisualResources(readJson(new File(directory, PALETTES_FILE)),
                readJson(new File(directory, VISUAL_SPRITES_FILE)),
                readJson(new File(directory, TILEMAPS_FILE)),
                readJson(new File(directory, ARTWORK_FILE)));
    }

    private static AudioResources requireAudio(ProjectStore.Project project) throws JSONException {
        if (project.audio != null) return project.audio;
        return AudioTargetAdapters.require(project.target).importAudio(project.source);
    }

    private static VisualResources requireVisual(ProjectStore.Project project)
            throws JSONException {
        if (project.visual != null) return project.visual;
        return VisualTargetAdapters.require(project.target).importVisual(project.source);
    }

    private static void writeAudioDocument(File directory, String path, JSONObject document)
            throws IOException, JSONException {
        writeJsonAtomic(new File(directory, path), AudioResources.deepCopy(document));
    }

    private static void writeVisualDocument(File directory, String path, JSONObject document)
            throws IOException, JSONException {
        writeJsonAtomic(new File(directory, path), VisualResources.deepCopy(document));
    }

    static void writeJsonAtomic(File target, JSONObject json) throws IOException, JSONException {
        writeAtomic(target, json.toString().getBytes(StandardCharsets.UTF_8), true);
    }

    static void writeAtomic(File target, byte[] bytes, boolean validateJson) throws IOException {
        ensureDirectory(target.getParentFile(), "project parent");
        File temporary = new File(target.getParentFile(), target.getName() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            output.write(bytes);
            output.flush();
            output.getFD().sync();
        }
        if (validateJson) {
            try {
                readJson(temporary);
            } catch (JSONException error) {
                throw new IOException("Temporary JSON is invalid for " + target.getName(), error);
            }
        } else if (!Arrays.equals(bytes, Files.readAllBytes(temporary.toPath()))) {
            throw new IOException("Temporary file verification failed for " + target.getName());
        }
        File backup = new File(target.getParentFile(), target.getName() + ".bak");
        if (target.isFile()) Files.copy(target.toPath(), backup.toPath(),
                StandardCopyOption.REPLACE_EXISTING);
        try {
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static JSONObject readJson(File file) throws IOException, JSONException {
        return new JSONObject(readText(file));
    }

    static String readText(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    static void ensureDirectory(File directory, String label) {
        if (!directory.mkdirs() && !directory.isDirectory()) {
            throw new IllegalStateException("Cannot create " + label + " directory");
        }
    }
}
