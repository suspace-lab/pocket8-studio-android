package com.pixtridge.studio;

import android.content.res.AssetManager;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

final class HtmlExporter {
    private static final String TEMPLATE = "html-export/player.html";
    private static final String RUNTIME = "html-export/fake08-runtime.js";

    private HtmlExporter() {}

    static byte[] build(AssetManager assets, String projectId, String title, String source) throws Exception {
        String template = read(assets, TEMPLATE);
        String runtime = read(assets, RUNTIME).replace("</script", "<\\/script");
        String notices = read(assets, "licenses/THIRD_PARTY_NOTICES.md") + "\n\n"
                + read(assets, "licenses/HTML_EXPORT_TOOLCHAIN_NOTICES.md") + "\n\n"
                + read(assets, "licenses/APACHE-2.0.txt");
        String cart = Base64.encodeToString(source.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        String html = template.replace("{{TITLE}}", escape(title))
                .replace("{{CART_BASE64}}", cart)
                .replace("{{SAVE_NAMESPACE}}", namespace(projectId))
                .replace("{{NOTICES}}", escape(notices))
                .replace("{{RUNTIME_JS}}", runtime);
        return html.getBytes(StandardCharsets.UTF_8);
    }

    private static String read(AssetManager assets, String path) throws Exception {
        try (InputStream input = assets.open(path); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[16 * 1024];
            int count;
            while ((count = input.read(buffer)) >= 0) output.write(buffer, 0, count);
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String namespace(String projectId) {
        String value = projectId == null ? "cart" : projectId.replaceAll("[^A-Za-z0-9_-]", "_");
        return value.isEmpty() ? "cart" : value;
    }
}
