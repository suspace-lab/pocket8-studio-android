package com.pixtridge.studio;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class GitHubImporterTest {
    @Test public void convertsGitHubBlobUrlToRawContent() throws Exception {
        assertEquals("https://raw.githubusercontent.com/owner/repo/main/carts/game.p8",
                GitHubImporter.rawUrl("https://github.com/owner/repo/blob/main/carts/game.p8").toString());
        assertEquals("game.p8", GitHubImporter.filename(
                "https://github.com/owner/repo/blob/main/carts/game.p8"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNonGithubHosts() throws Exception {
        GitHubImporter.rawUrl("https://example.com/game.p8");
    }
}
