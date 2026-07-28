package com.pixtridge.studio;

import android.webkit.JavascriptInterface;
import android.content.res.AssetManager;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

final class EditorBridge {
    interface Host {
        void onProjectChanged(ProjectStore.Project project);
        void onEditorMessage(EditorMessage message);
        void runProject(String projectId);
        void clearRuntimeData(String projectId);
        void onProjectsEmpty();
        void showMessage(String message);
        boolean isPro();
        void purchasePro();
    }

    private final ProjectStore store;
    private final Host host;
    private final AssetManager assets;

    EditorBridge(ProjectStore store, Host host, AssetManager assets) {
        this.store = store;
        this.host = host;
        this.assets = assets;
    }

    @JavascriptInterface public String bootstrap() {
        try {
            ProjectStore.Project project = store.initialProject();
            if (project == null) host.onProjectsEmpty(); else host.onProjectChanged(project);
            return new JSONObject().put("project", project == null ? JSONObject.NULL : project.toEditorJson())
                    .put("projects", store.listJson()).toString();
        } catch (Exception error) {
            return failure(error);
        }
    }

    @JavascriptInterface public String saveStructured(String id, String name, String filesJson,
            String resourcesJson) {
        try {
            ProjectStore.Project project = store.saveStructured(id, name,
                    ProjectStore.filesFromJson(filesJson), new JSONObject(resourcesJson));
            host.onProjectChanged(project);
            return project.toEditorJson().toString();
        } catch (Exception error) {
            return failure(error);
        }
    }

    @JavascriptInterface public String create(String name) {
        return createTarget(name, Pico8CompatibleTarget.ID);
    }

    @JavascriptInterface public String createTarget(String name, String targetId) {
        try {
            ProjectStore.Project project = store.createForTarget(name, targetId);
            host.onProjectChanged(project);
            return project.toEditorJson().toString();
        } catch (Exception error) {
            return failure(error);
        }
    }

    @JavascriptInterface public String open(String id) {
        try {
            ProjectStore.Project project = store.get(id);
            if (project == null) return failure(new IllegalArgumentException("Project not found"));
            host.onProjectChanged(project);
            return project.toEditorJson().toString();
        } catch (Exception error) {
            return failure(error);
        }
    }

    @JavascriptInterface public String projects() {
        try {
            return store.listJson().toString();
        } catch (Exception error) {
            return failure(error);
        }
    }

    @JavascriptInterface public String duplicate(String id) {
        try {
            ProjectStore.Project source = store.get(id);
            if (source == null) return failure(new IllegalArgumentException("Project not found"));
            ProjectStore.Project copy = store.duplicate(source.id, source.name + " copy");
            host.onProjectChanged(copy);
            return copy.toEditorJson().toString();
        } catch (Exception error) {
            return failure(error);
        }
    }

    @JavascriptInterface public String delete(String id) {
        try {
            store.delete(id);
            java.util.List<ProjectStore.Project> projects = store.list();
            ProjectStore.Project next = projects.isEmpty() ? null : store.get(projects.get(0).id);
            if (next == null) host.onProjectsEmpty(); else host.onProjectChanged(next);
            return new JSONObject().put("project", next == null ? JSONObject.NULL : next.toEditorJson())
                    .put("projects", store.listJson()).toString();
        } catch (Exception error) {
            return failure(error);
        }
    }

    @JavascriptInterface public String restoreLatest(String id) {
        try {
            ProjectStore.Project project = store.restoreLatest(id);
            host.onProjectChanged(project);
            return project.toEditorJson().toString();
        } catch (Exception error) {
            return failure(error);
        }
    }

    @JavascriptInterface public void run(String projectId) {
        host.runProject(projectId);
    }

    @JavascriptInterface public String clearRuntimeData(String projectId) {
        try {
            host.clearRuntimeData(projectId);
            return new JSONObject().put("cleared", true).toString();
        } catch (Exception error) {
            return failure(error);
        }
    }

    @JavascriptInterface public void notify(String message) {
        host.showMessage(message);
    }

    @JavascriptInterface public void postMessage(String raw) {
        try {
            host.onEditorMessage(EditorMessage.parse(raw));
        } catch (Exception error) {
            host.showMessage("Editor message rejected: " + (error.getMessage() == null ? "invalid message" : error.getMessage()));
        }
    }

    @JavascriptInterface public boolean isPro() { return host.isPro(); }
    @JavascriptInterface public void purchasePro() { host.purchasePro(); }

    @JavascriptInterface public String notices() {
        try {
            String text = readAsset("licenses/THIRD_PARTY_NOTICES.md")
                    + "\n\n---\n\n" + readAsset("licenses/HTML_EXPORT_TOOLCHAIN_NOTICES.md")
                    + "\n\n---\n\n" + readAsset("licenses/APACHE-2.0.txt")
                    + "\n\n---\n\n" + readAsset("licenses/TIC-80-MIT.txt")
                    + "\n\n---\n\n" + readAsset("licenses/BLIP-BUF-LGPL-2.1.txt");
            return new JSONObject().put("text", text).toString();
        } catch (Exception error) {
            return failure(error);
        }
    }

    private String readAsset(String path) throws Exception {
        try (InputStream input = assets.open(path)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) >= 0) output.write(buffer, 0, count);
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    private String failure(Exception error) {
        host.showMessage(error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
        try {
            return new JSONObject().put("error", error.toString()).toString();
        } catch (Exception ignored) {
            return "{\"error\":\"operation failed\"}";
        }
    }
}
