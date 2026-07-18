package com.pocket8.studio;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;

final class GitHubImporter {
    static URL rawUrl(String input) throws Exception {
        URI uri = new URI(input == null ? "" : input.trim());
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException("GitHub URL must use HTTPS");
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(java.util.Locale.US);
        if ("raw.githubusercontent.com".equals(host)) return uri.toURL();
        if (!"github.com".equals(host) && !"www.github.com".equals(host)) {
            throw new IllegalArgumentException("Use a github.com file URL");
        }
        String[] parts = uri.getPath().split("/");
        if (parts.length < 7 || !"blob".equals(parts[3])) {
            throw new IllegalArgumentException("Open a .p8 or .png file on GitHub and copy its URL");
        }
        StringBuilder path = new StringBuilder();
        for (int index = 5; index < parts.length; index++) path.append('/').append(parts[index]);
        return new URL("https", "raw.githubusercontent.com",
                "/" + parts[1] + "/" + parts[2] + "/" + parts[4] + path);
    }

    static byte[] download(String input, int maximumBytes) throws Exception {
        URL url = rawUrl(input);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(12_000);
        connection.setReadTimeout(18_000);
        connection.setRequestProperty("Accept", "text/plain,image/png,application/octet-stream");
        connection.setRequestProperty("User-Agent", "Pocket-8-Studio");
        try {
            int response = connection.getResponseCode();
            if (response < 200 || response >= 300) {
                throw new IllegalStateException("GitHub returned HTTP " + response);
            }
            int length = connection.getContentLength();
            if (length > maximumBytes) throw new IllegalArgumentException("GitHub file is larger than 4 MB");
            try (InputStream inputStream = connection.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = inputStream.read(buffer)) >= 0) {
                    if (output.size() + read > maximumBytes) {
                        throw new IllegalArgumentException("GitHub file is larger than 4 MB");
                    }
                    output.write(buffer, 0, read);
                }
                return output.toByteArray();
            }
        } finally {
            connection.disconnect();
        }
    }

    static String filename(String input) throws Exception {
        String path = rawUrl(input).getPath();
        int slash = path.lastIndexOf('/');
        return slash >= 0 && slash + 1 < path.length() ? path.substring(slash + 1) : "github.p8";
    }

    private GitHubImporter() {}
}
