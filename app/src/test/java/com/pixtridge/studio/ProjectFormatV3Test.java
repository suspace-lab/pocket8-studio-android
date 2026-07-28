package com.pixtridge.studio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;

public final class ProjectFormatV3Test {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    private static String cart() {
        return "pico-8 cartridge // http://www.pico-8.com\n"
                + "version 42\n__lua__\nprint('visual ir')\n";
    }

    @Test public void newProjectPersistsAuthoritativeVisualDocuments() throws Exception {
        File filesRoot = temporary.newFolder("files");
        ProjectStore store = new ProjectStore(filesRoot, cart());
        ProjectStore.Project created = store.create("v3", cart(), new byte[] {1, 2, 3},
                Collections.singletonList(new ProjectStore.ProjectFile(
                        "main.lua", "print('visual ir')")));

        File project = new File(new File(filesRoot, "projects"), created.id);
        assertEquals(3, new JSONObject(new String(Files.readAllBytes(
                new File(project, "project.json").toPath()), StandardCharsets.UTF_8))
                .getInt("formatVersion"));
        assertTrue(new File(project, DirectoryProjectStorage.PALETTES_FILE).isFile());
        assertTrue(new File(project, DirectoryProjectStorage.VISUAL_SPRITES_FILE).isFile());
        assertTrue(new File(project, DirectoryProjectStorage.TILEMAPS_FILE).isFile());
        assertTrue(new File(project, DirectoryProjectStorage.ARTWORK_FILE).isFile());

        JSONObject editor = created.toEditorJson();
        assertEquals(2, editor.getJSONObject("resources").length());
        assertNotNull(editor.getJSONObject("resources").getJSONObject("visual"));
        assertNotNull(store.open(created.id).visual);
    }

    @Test public void versionTwoProjectMigratesTransactionallyToVersionThree()
            throws Exception {
        File filesRoot = temporary.newFolder("migration");
        File root = new File(filesRoot, "projects");
        File backups = new File(filesRoot, "legacy-backups");
        root.mkdirs();backups.mkdirs();
        String id = "11111111-1111-4111-8111-111111111111";
        File directory = new File(root, id);
        new File(directory, "src").mkdirs();
        Files.write(new File(directory, "src/main.lua").toPath(),
                "print('visual ir')".getBytes(StandardCharsets.UTF_8));
        P8ProjectCodec.Document parsed = P8ProjectCodec.parse(cart());
        AudioResources audio = new Pico8AudioAdapter().importAudio(cart());
        DirectoryProjectStorage.writeJsonAtomic(new File(directory, "project.json"),
                new JSONObject().put("formatVersion", 2).put("projectId", id)
                        .put("name", "legacy").put("target", Pico8CompatibleTarget.ID)
                        .put("entry", "src/main.lua").put("createdAt", 1).put("updatedAt", 2)
                        .put("favorite", false).put("fileOrder",
                                new org.json.JSONArray().put("main.lua")));
        DirectoryProjectStorage.writeJsonAtomic(new File(directory,
                        DirectoryProjectStorage.PLATFORM_FILE),
                new JSONObject().put("formatVersion", 2)
                        .put("target", Pico8CompatibleTarget.ID)
                        .put("header", parsed.header).put("sectionOrder",
                                new org.json.JSONArray().put("lua").put("gfx").put("gff")
                                        .put("map").put("sfx").put("music").put("label"))
                        .put("extraSections", new JSONObject()));
        writeLegacySections(directory, DirectoryProjectStorage.SPRITES_FILE,
                "gfx", parsed.section("gfx"), "gff", parsed.section("gff"));
        writeLegacySections(directory, DirectoryProjectStorage.SPRITE_METADATA_FILE,
                "label", parsed.section("label"));
        writeLegacySections(directory, DirectoryProjectStorage.MAP_FILE,
                "map", parsed.section("map"));
        DirectoryProjectStorage.writeJsonAtomic(new File(directory,
                DirectoryProjectStorage.SFX_FILE), audio.sfx);
        DirectoryProjectStorage.writeJsonAtomic(new File(directory,
                DirectoryProjectStorage.MUSIC_FILE), audio.music);
        Files.write(new File(directory, DirectoryProjectStorage.COVER_FILE).toPath(),
                new byte[] {1, 2, 3});

        ProjectStore store = new ProjectStore(filesRoot, cart());
        ProjectStore.Project migrated = store.open(id);
        assertNotNull(migrated.visual);
        assertEquals(3, DirectoryProjectStorage.readJson(
                new File(directory, "project.json")).getInt("formatVersion"));
        assertTrue(new File(backups, id + "-directory-v2").isDirectory());
    }

    @Test public void ticVersionTwoProjectMigratesAllNativeResources() throws Exception {
        File filesRoot = temporary.newFolder("tic-migration");
        File directory = new File(new File(filesRoot, "projects"),
                "22222222-2222-4222-8222-222222222222");
        new File(directory, "src").mkdirs();
        Files.write(new File(directory, "src/main.lua").toPath(),
                "function TIC() end".getBytes(StandardCharsets.UTF_8));
        String carrier = Tic80Target.serialize(
                Tic80Cartridge.defaultLua("function TIC() end"));
        AudioResources audio = new Tic80AudioAdapter().importAudio(carrier);
        DirectoryProjectStorage.writeJsonAtomic(new File(directory, "project.json"),
                new JSONObject().put("formatVersion", 2)
                        .put("projectId", directory.getName()).put("name", "tic legacy")
                        .put("target", Tic80Target.ID).put("entry", "src/main.lua")
                        .put("createdAt", 1).put("updatedAt", 2).put("favorite", false)
                        .put("fileOrder", new org.json.JSONArray().put("main.lua")));
        DirectoryProjectStorage.writeJsonAtomic(new File(directory,
                        DirectoryProjectStorage.TIC80_PLATFORM_FILE),
                new JSONObject().put("formatVersion", 2).put("target", Tic80Target.ID)
                        .put("cartridgeBase64",
                                carrier.substring(Tic80Target.SOURCE_PREFIX.length())));
        DirectoryProjectStorage.writeJsonAtomic(new File(directory,
                DirectoryProjectStorage.SFX_FILE), audio.sfx);
        DirectoryProjectStorage.writeJsonAtomic(new File(directory,
                DirectoryProjectStorage.MUSIC_FILE), audio.music);

        ProjectStore store = new ProjectStore(filesRoot, cart());
        ProjectStore.Project migrated = store.open(directory.getName());
        assertEquals(Tic80Target.ID, migrated.visual.profileId());
        assertEquals(8, migrated.visual.sprites.getJSONArray("banks").length());
        assertEquals(3, DirectoryProjectStorage.readJson(
                new File(directory, "project.json")).getInt("formatVersion"));
        assertTrue(new File(new File(filesRoot, "legacy-backups"),
                directory.getName() + "-directory-v2").isDirectory());
    }

    @Test public void startupRestoresDirectoryDisplacedByInterruptedMigration()
            throws Exception {
        File filesRoot = temporary.newFolder("interrupted");
        ProjectStore first = new ProjectStore(filesRoot, cart());
        ProjectStore.Project created = first.create("interrupted", cart(), new byte[] {1},
                Collections.singletonList(new ProjectStore.ProjectFile(
                        "main.lua", "print('ok')")));
        File projects = new File(filesRoot, "projects");
        File directory = new File(projects, created.id);
        File transaction = new File(projects, ".resource-ir-migration-test");
        transaction.mkdirs();
        Files.move(directory.toPath(),
                new File(transaction, created.id + "-original").toPath());

        ProjectStore recovered = new ProjectStore(filesRoot, cart());
        assertTrue(directory.isDirectory());
        assertNotNull(recovered.open(created.id));
        assertTrue(!transaction.exists());
    }

    @Test public void structuredSaveRejectsLegacyVisualAliasesWithoutChangingProject()
            throws Exception {
        File filesRoot = temporary.newFolder("legacy-alias");
        ProjectStore store = new ProjectStore(filesRoot, cart());
        ProjectStore.Project created = store.create("strict", cart(), new byte[] {1},
                Collections.singletonList(new ProjectStore.ProjectFile(
                        "main.lua", "print('ok')")));
        JSONObject resources = created.toEditorJson().getJSONObject("resources");
        resources.put("gfx", new org.json.JSONArray().put("deadbeef"));
        try {
            store.saveStructured(created.id, created.name, created.files, resources);
            fail("legacy alias must be rejected");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("legacy platform resource aliases"));
        }
        assertEquals(created.source, store.open(created.id).source);
    }

    private static void writeLegacySections(File directory, String path, String... values)
            throws Exception {
        JSONObject sections = new JSONObject();
        for (int index = 0; index < values.length; index += 2) {
            org.json.JSONArray lines = new org.json.JSONArray();
            if (!values[index + 1].isEmpty()) {
                for (String line : values[index + 1].split("\\n", -1)) lines.put(line);
            }
            sections.put(values[index], lines);
        }
        DirectoryProjectStorage.writeJsonAtomic(new File(directory, path),
                new JSONObject().put("formatVersion", 2).put("sections", sections));
    }
}
