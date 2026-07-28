package com.pixtridge.studio;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class ProjectStoreTest {
    private static final String DEFAULT_SOURCE = "pico-8 cartridge\nversion 42\n__lua__\n"
            + "__gfx__\n00000000\n__map__\n0000\n__gff__\n00\n"
            + "__sfx__\n00000000\n__music__\n00 41424344\n";
    private File directory;

    @Before public void setUp() throws Exception {
        File cache = InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir();
        directory = new File(cache, "project-store-test-" + UUID.randomUUID());
        assertTrue(directory.mkdirs());
    }

    @After public void tearDown() throws Exception { deleteRecursively(directory); }

    @Test public void freshStoreCreatesStarterOnlyOnceAndThenAllowsEmptyLibrary() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        ProjectStore.Project starter = store.initialProject();
        assertEquals(ProjectStore.DEFAULT_CART_NAME, starter.name);
        assertProjectLayout(starter);

        store.delete(starter.id);
        ProjectStore reopened = new ProjectStore(directory, DEFAULT_SOURCE);
        assertNull(reopened.initialProject());
        assertTrue(reopened.list().isEmpty());
    }

    @Test public void projectFolderStoresSourceAndResourcesWithoutBuildArtifacts() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        List<ProjectStore.ProjectFile> files = Arrays.asList(
                new ProjectStore.ProjectFile("main.lua", "print('main')"),
                new ProjectStore.ProjectFile("helpers.lua", "function helper() end"),
                new ProjectStore.ProjectFile("notes.md", "# design notes"));

        ProjectStore.Project project = store.create("moon base", DEFAULT_SOURCE, null, files);
        assertProjectLayout(project);
        File projectDirectory = projectDirectory(project.id);
        assertEquals("# design notes", read(new File(projectDirectory, "src/notes.md")));
        assertTrue(new JSONObject(read(new File(projectDirectory, "project.json"))).has("formatVersion"));
        assertTrue(new File(projectDirectory, "graphics/palettes.json").isFile());
        assertTrue(new File(projectDirectory, "graphics/sprites.json").isFile());
        assertTrue(new File(projectDirectory, "maps/maps.json").isFile());
        assertTrue(new File(projectDirectory, "artwork/artwork.json").isFile());
        assertTrue(new File(projectDirectory, "audio/sfx.json").isFile());
        assertTrue(new File(projectDirectory, "audio/music.json").isFile());
        assertTrue(new File(projectDirectory, "platform/pico8.json").isFile());
        JSONObject metadata = new JSONObject(read(new File(projectDirectory, "project.json")));
        assertEquals(3, metadata.getInt("formatVersion"));
        JSONObject sfx = new JSONObject(read(new File(projectDirectory, "audio/sfx.json")));
        JSONObject music = new JSONObject(read(new File(projectDirectory, "audio/music.json")));
        assertEquals("pixtridge.sfx", sfx.getString("format"));
        assertEquals("urn:pixtridge:audio:sfx:1", sfx.getString("$schema"));
        assertEquals("pixtridge.music", music.getString("format"));
        assertEquals("pico8-compatible", sfx.getJSONObject("profile").getString("id"));
        assertFalse(new File(projectDirectory, "moon base.p8").exists());

        ProjectStore.Project renamed = store.save(project.id, "lunar", project.source, project.files);
        assertEquals("lunar", renamed.name);
        assertEquals(project.id, renamed.id);
        assertFalse(new File(projectDirectory, "lunar.p8").exists());
    }

    @Test public void legacyJsonProjectMigratesIntoProjectFolder() throws Exception {
        File root = new File(directory, "projects");
        assertTrue(root.mkdirs());
        String id = UUID.randomUUID().toString();
        String source = DEFAULT_SOURCE.replace("__lua__\n", "__lua__\nprint('legacy')\n");
        JSONObject legacy = new JSONObject().put("id", id).put("name", "legacy")
                .put("source", source).put("modifiedAt", 42L).put("favorite", true);
        File json = new File(root, id + ".json");
        Files.write(json.toPath(), legacy.toString().getBytes(StandardCharsets.UTF_8));

        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        ProjectStore.Project migrated = store.get(id);
        assertEquals("legacy", migrated.name);
        assertTrue(migrated.favorite);
        assertFalse(json.exists());
        assertTrue(new File(directory, "legacy-backups/" + id + ".json").isFile());
        assertProjectLayout(migrated);
        assertEquals("print('legacy')", migrated.files.get(0).content);
        ProjectStore reopened = new ProjectStore(directory, DEFAULT_SOURCE);
        assertEquals(1, reopened.list().size());
        assertEquals(id, reopened.get(id).id);
    }

    @Test public void interruptedLegacyMigrationRetriesWithoutDuplicatingProject() throws Exception {
        File root = new File(directory, "projects");
        assertTrue(root.mkdirs());
        String id = UUID.randomUUID().toString();
        String source = DEFAULT_SOURCE.replace("__lua__\n", "__lua__\nprint('retry')\n");
        File json = new File(root, id + ".json");
        Files.write(json.toPath(), new JSONObject().put("id", id).put("name", "retry")
                .put("source", source).toString().getBytes(StandardCharsets.UTF_8));
        File partial = new File(root, id);
        assertTrue(partial.mkdirs());
        Files.write(new File(partial, "project.json").toPath(),
                "{\"formatVersion\":1".getBytes(StandardCharsets.UTF_8));

        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);

        assertEquals(1, store.list().size());
        assertTrue(store.get(id).source.contains("print('retry')"));
        assertTrue(new File(directory, "legacy-backups/" + id + ".json").isFile());
    }

    @Test public void favoritePersistsSortsFirstAndSurvivesSave() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        ProjectStore.Project first = store.create("first", DEFAULT_SOURCE);
        ProjectStore.Project second = store.create("second", DEFAULT_SOURCE);

        ProjectStore.Project favorite = store.setFavorite(first.id, true);
        assertTrue(favorite.favorite);
        List<ProjectStore.Project> ordered = store.list();
        assertEquals(first.id, ordered.get(0).id);
        assertEquals(second.id, ordered.get(1).id);

        ProjectStore.Project saved = store.save(first.id, "first renamed", DEFAULT_SOURCE + "print(1)\n");
        assertTrue(saved.favorite);
        assertTrue(store.get(first.id).favorite);
    }

    @Test public void coverAndSnapshotsAreRemovedWithProject() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        byte[] cover = {1, 2, 3, 4};
        ProjectStore.Project project = store.create("covered", DEFAULT_SOURCE, cover);
        assertArrayEquals(cover, store.get(project.id).coverPng);

        store.save(project.id, project.name,
                DEFAULT_SOURCE.replace("__lua__\n", "__lua__\nprint(1)\n"));
        assertTrue(store.hasSnapshot(project.id));
        store.delete(project.id);

        assertNull(store.get(project.id));
        assertFalse(store.hasSnapshot(project.id));
    }

    @Test public void unicodeNameAndSectionSpecificSaveRoundTrip() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        ProjectStore.Project project = store.create("月球 基地 ✨", DEFAULT_SOURCE);
        File root = projectDirectory(project.id);
        long musicModified = new File(root, "audio/music.json").lastModified();
        Thread.sleep(10);

        String changed = project.source.replace("__lua__\n", "__lua__\nprint('new')\n");
        ProjectStore.Project saved = store.save(project.id, project.name, changed);

        assertEquals("月球 基地 ✨", saved.name);
        assertEquals(musicModified, new File(root, "audio/music.json").lastModified());
        assertEquals(saved.source, store.get(project.id).source);
    }

    @Test public void resourceSaveKeepsCodeAndRapidSavesKeepNewestState() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        String withCode = DEFAULT_SOURCE.replace("__lua__\n", "__lua__\nprint('keep')\n");
        ProjectStore.Project project = store.create("safe", withCode);
        ProjectStore.Project second = store.save(project.id, project.name,
                project.source.replace("print('keep')", "print('second')"));
        ProjectStore.Project third = store.save(project.id, project.name,
                second.source.replace("print('second')", "print('third')"));
        assertTrue(store.get(project.id).source.contains("print('third')"));
        assertFalse(store.get(project.id).source.contains("print('second')"));
    }

    @Test public void editorUsesStructuredResourcesAndRunCompilerCreatesP8() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        ProjectStore.Project project = store.create("structured", DEFAULT_SOURCE);
        JSONObject editorProject = project.toEditorJson();
        assertFalse(editorProject.has("source"));

        JSONObject resources = editorProject.getJSONObject("resources");
        JSONObject visual = resources.getJSONObject("visual");
        JSONObject sheet = VisualResources.sheet(VisualResources.bank(
                visual.getJSONObject("sprites"), 0), "shared");
        byte[] pixels = VisualResources.decodeRaster(sheet.getJSONObject("raster"), "sheet");
        pixels[0] = 1;
        sheet.put("raster", VisualResources.raster(128, 64, pixels));
        List<ProjectStore.ProjectFile> files = Arrays.asList(
                new ProjectStore.ProjectFile("main.lua", "print('compiled')"));
        ProjectStore.Project saved = store.saveStructured(project.id, project.name, files, resources);

        assertEquals(1, VisualResources.decodeRaster(new JSONObject(read(new File(
                projectDirectory(project.id), "graphics/sprites.json")))
                .getJSONArray("banks").getJSONObject(0).getJSONArray("sheets")
                .getJSONObject(0).getJSONObject("raster"), "stored")[0]);
        String compiled = new String(new Pico8ProjectCompiler().compile(saved).cartridge,
                StandardCharsets.UTF_8);
        assertTrue(compiled.startsWith("pico-8 cartridge"));
        assertTrue(compiled.contains("__lua__\nprint('compiled')"));
        assertTrue(compiled.contains("__gfx__\n1"));
    }

    @Test public void tic80ProjectPersistsExpandedResourcesAndCompilesStandardCart()
            throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        ProjectStore.Project project = store.createForTarget("tic starter", Tic80Target.ID);
        JSONObject editor = project.toEditorJson();
        JSONObject resources = editor.getJSONObject("resources");
        JSONObject visual = resources.getJSONObject("visual");
        assertEquals("#1a1c2c", VisualResources.palette(
                visual.getJSONObject("palettes"), 0, "vbank0")
                .getJSONArray("colors").getString(0));
        JSONObject tileSheet = VisualResources.sheet(VisualResources.bank(
                visual.getJSONObject("sprites"), 0), "tiles");
        byte[] tilePixels = VisualResources.decodeRaster(
                tileSheet.getJSONObject("raster"), "tiles");
        tilePixels[0] = 13;
        tileSheet.put("raster", VisualResources.raster(128, 128, tilePixels));
        JSONObject mapObject = VisualResources.map(VisualResources.bank(
                visual.getJSONObject("tilemaps"), 0), 0);
        byte[] mapCells = VisualResources.decodeRaster(mapObject.getJSONArray("layers")
                .getJSONObject(0).getJSONObject("cells"), "map");
        mapCells[240 * 135 + 239] = 42;
        mapObject.getJSONArray("layers").getJSONObject(0)
                .put("cells", VisualResources.raster(240, 136, mapCells));
        List<ProjectStore.ProjectFile> files = Arrays.asList(
                new ProjectStore.ProjectFile("main.lua",
                        "function TIC()\n cls(2)\n pix(0,0,15)\nend"));

        ProjectStore.Project saved = store.saveStructured(
                project.id, project.name, files, resources);
        CompileResult build = new Tic80Target().compile(saved);

        assertTrue(build.succeeded());
        assertEquals("tic starter.tic", build.filename);
        Tic80Cartridge compiled = Tic80Cartridge.parse(build.cartridge);
        assertTrue(compiled.code().contains("pix(0,0,15)"));
        JSONObject compiledResources = Tic80EditorResources.toJson(compiled);
        assertEquals('d', compiledResources.getJSONArray("gfx").getString(0).charAt(0));
        assertTrue(compiledResources.getJSONArray("map").getString(135).endsWith("2a"));

        File root = projectDirectory(project.id);
        assertTrue(new File(root, "platform/tic80.json").isFile());
        assertEquals("pixtridge.sprites", new JSONObject(read(
                new File(root, "graphics/sprites.json"))).getString("format"));
        assertEquals("pixtridge.tilemaps", new JSONObject(read(
                new File(root, "maps/maps.json"))).getString("format"));
        JSONObject sfxDocument = new JSONObject(read(new File(root, "audio/sfx.json")));
        JSONObject musicDocument = new JSONObject(read(new File(root, "audio/music.json")));
        assertEquals("tic80", sfxDocument.getJSONObject("profile").getString("id"));
        assertEquals(30, sfxDocument.getJSONArray("banks").getJSONObject(0)
                .getJSONArray("sounds").getJSONObject(0).getInt("tickCount"));
        assertEquals(60, musicDocument.getJSONArray("banks").getJSONObject(0)
                .getJSONArray("patterns").length());
        assertEquals(8, musicDocument.getJSONArray("banks").getJSONObject(0)
                .getJSONArray("sequences").length());
        ProjectStore.Project reopened = new ProjectStore(directory, DEFAULT_SOURCE).get(project.id);
        assertEquals(Tic80Target.ID, reopened.target);
        assertTrue(reopened.files.get(0).content.contains("pix(0,0,15)"));
        assertArrayEquals(build.cartridge, new Tic80Target().compile(reopened).cartridge);
    }

    @Test public void splitV1ProjectMigratesAtomicallyToAudioIrAndIsIdempotent()
            throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        ProjectStore.Project project = store.create("migrate audio", DEFAULT_SOURCE);
        File root = projectDirectory(project.id);
        writeLegacyVisualFiles(root, project.source);
        JSONObject metadata = new JSONObject(read(new File(root, "project.json")));
        metadata.put("formatVersion", 1);
        Files.write(new File(root, "project.json").toPath(),
                metadata.toString().getBytes(StandardCharsets.UTF_8));
        P8ProjectCodec.Document carrier = P8ProjectCodec.parse(project.source);
        Files.write(new File(root, "audio/sfx.json").toPath(), legacySections(
                "sfx", carrier.section("sfx")).toString().getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "audio/music.json").toPath(), legacySections(
                "music", carrier.section("music")).toString().getBytes(StandardCharsets.UTF_8));

        ProjectStore.Project migrated = new ProjectStore(directory, DEFAULT_SOURCE).get(project.id);

        assertEquals(3, new JSONObject(read(new File(root, "project.json")))
                .getInt("formatVersion"));
        assertEquals("pixtridge.sfx",
                new JSONObject(read(new File(root, "audio/sfx.json"))).getString("format"));
        assertTrue(new File(directory,
                "legacy-backups/" + project.id + "-directory-v1/project.json").isFile());
        assertEquals(project.id, migrated.id);
        assertEquals(migrated.source,
                new ProjectStore(directory, DEFAULT_SOURCE).get(project.id).source);
        File[] interrupted = new File(directory, "projects").listFiles(
                (dir, name) -> name.startsWith(".resource-ir-migration-"));
        assertTrue(interrupted == null || interrupted.length == 0);
    }

    @Test public void damagedV1AudioLeavesOriginalProjectUntouched() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        ProjectStore.Project project = store.create("broken migration", DEFAULT_SOURCE);
        File root = projectDirectory(project.id);
        writeLegacyVisualFiles(root, project.source);
        JSONObject metadata = new JSONObject(read(new File(root, "project.json")));
        metadata.put("formatVersion", 1);
        Files.write(new File(root, "project.json").toPath(),
                metadata.toString().getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "audio/sfx.json").toPath(),
                "{broken".getBytes(StandardCharsets.UTF_8));

        boolean failed = false;
        try {
            new ProjectStore(directory, DEFAULT_SOURCE).get(project.id);
        } catch (Exception expected) {
            failed = true;
        }

        assertTrue(failed);
        assertEquals(1, new JSONObject(read(new File(root, "project.json")))
                .getInt("formatVersion"));
        assertEquals("{broken", read(new File(root, "audio/sfx.json")));
    }

    @Test public void damagedCurrentFilesRecoverLatestSuccessfulSnapshot() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        String first = DEFAULT_SOURCE.replace("__lua__\n", "__lua__\nprint('first')\n");
        ProjectStore.Project project = store.create("recovery", first);
        String second = first.replace("print('first')", "print('second')");
        store.save(project.id, project.name, second);
        Files.write(new File(projectDirectory(project.id), "maps/maps.json").toPath(),
                "{broken".getBytes(StandardCharsets.UTF_8));

        ProjectStore.Project recovered = store.get(project.id);

        assertTrue(recovered.source.contains("print('first')"));
        assertFalse(recovered.source.contains("print('second')"));
        assertEquals(recovered.source, new ProjectStore(directory, DEFAULT_SOURCE).get(project.id).source);
    }

    @Test public void renameAndDuplicatePreserveOrRegenerateIdentity() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        ProjectStore.Project project = store.create("原始", DEFAULT_SOURCE);
        ProjectStore.Project renamed = store.rename(project.id, "新 名称 / safe");
        ProjectStore.Project duplicate = store.duplicate(project.id, "副本");
        assertEquals(project.id, renamed.id);
        assertEquals("新 名称 / safe", renamed.name);
        assertFalse(project.id.equals(duplicate.id));
        assertEquals(renamed.source, duplicate.source);
    }

    @Test public void damagedProjectAndTemporaryDirectoriesDoNotBreakList() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        ProjectStore.Project healthy = store.create("healthy", DEFAULT_SOURCE);
        File damaged = projectDirectory(UUID.randomUUID().toString());
        assertTrue(damaged.mkdirs());
        Files.write(new File(damaged, "project.json").toPath(),
                "{broken".getBytes(StandardCharsets.UTF_8));
        assertTrue(new File(directory, "projects/.import-leftover").mkdirs());

        List<ProjectStore.Project> projects = store.list();
        assertEquals(1, projects.size());
        assertEquals(healthy.id, projects.get(0).id);
    }

    @Test public void pocketRoundTripChangesConflictingId() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        ProjectStore.Project original = store.create("archive",
                DEFAULT_SOURCE.replace("__lua__\n", "__lua__\nprint('zip')\n"));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        store.exportPocket(original.id, bytes);

        ProjectStore.Project imported = store.importPocket(new ByteArrayInputStream(bytes.toByteArray()));

        assertFalse(original.id.equals(imported.id));
        assertEquals(original.name, imported.name);
        assertEquals(original.source, imported.source);
        assertEquals(2, store.list().size());
    }

    @Test public void pocketRejectsZipSlipAndLeavesLibraryUntouched() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        int before = store.list().size();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("../escaped"));
            zip.write(1);
            zip.closeEntry();
        }
        boolean rejected = false;
        try {
            store.importPocket(new ByteArrayInputStream(bytes.toByteArray()));
        } catch (Exception expected) {
            rejected = true;
        }
        assertTrue(rejected);
        assertEquals(before, store.list().size());
        assertFalse(new File(directory, "escaped").exists());
    }

    @Test public void corruptedPocketIsRejectedWithoutPartialProject() throws Exception {
        ProjectStore store = new ProjectStore(directory, DEFAULT_SOURCE);
        int before = store.list().size();
        boolean rejected = false;
        try {
            store.importPocket(new ByteArrayInputStream(new byte[]{0x50, 0x4b, 3, 4, 1, 2, 3}));
        } catch (Exception expected) {
            rejected = true;
        }
        assertTrue(rejected);
        assertEquals(before, store.list().size());
    }

    private static void deleteRecursively(File file) throws Exception {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        Files.deleteIfExists(file.toPath());
    }

    private File projectDirectory(String id) { return new File(directory, "projects/" + id); }

    private void assertProjectLayout(ProjectStore.Project project) {
        File root = projectDirectory(project.id);
        assertTrue(root.isDirectory());
        assertTrue(new File(root, "project.json").isFile());
        assertTrue(new File(root, "src/main.lua").isFile());
        assertTrue(new File(root, "platform/pico8.json").isFile());
    }

    private static String read(File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static JSONObject legacySections(String name, String text) throws Exception {
        JSONArray lines = new JSONArray();
        if (!text.isEmpty()) for (String line : text.split("\\n", -1)) lines.put(line);
        return new JSONObject().put("formatVersion", 1)
                .put("sections", new JSONObject().put(name, lines));
    }

    private static void writeLegacyVisualFiles(File root, String source) throws Exception {
        P8ProjectCodec.Document carrier = P8ProjectCodec.parse(source);
        File sprites = new File(root, "sprites");
        assertTrue(sprites.mkdirs() || sprites.isDirectory());
        Files.write(new File(sprites, "sprites.json").toPath(),
                legacySections("gfx", carrier.section("gfx"))
                        .put("sections", legacySections("gfx", carrier.section("gfx"))
                                .getJSONObject("sections").put("gff",
                                        lines(carrier.section("gff"))))
                        .toString().getBytes(StandardCharsets.UTF_8));
        Files.write(new File(sprites, "metadata.json").toPath(),
                legacySections("label", carrier.section("label")).toString()
                        .getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "maps/map.json").toPath(),
                legacySections("map", carrier.section("map")).toString()
                        .getBytes(StandardCharsets.UTF_8));
    }

    private static JSONArray lines(String text) {
        JSONArray result = new JSONArray();
        if (!text.isEmpty()) for (String line : text.split("\\n", -1)) result.put(line);
        return result;
    }
}
