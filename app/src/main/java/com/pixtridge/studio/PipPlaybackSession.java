package com.pixtridge.studio;

import java.util.Arrays;

/** Process-local handoff between the editor and the dedicated PiP runtime activity. */
final class PipPlaybackSession {
    static final class Snapshot {
        final long revision;
        final String projectId;
        final String projectName;
        final String targetId;
        final String filename;
        final byte[] cartridge;

        Snapshot(long revision, String projectId, String projectName, String targetId,
                String filename, byte[] cartridge) {
            this.revision = revision;
            this.projectId = projectId;
            this.projectName = projectName;
            this.targetId = targetId;
            this.filename = filename;
            this.cartridge = Arrays.copyOf(cartridge, cartridge.length);
        }

        Snapshot copy() {
            return new Snapshot(revision, projectId, projectName, targetId, filename, cartridge);
        }
    }

    private static long revision;
    private static Snapshot current;

    private PipPlaybackSession() {}

    static synchronized Snapshot publish(ProjectStore.Project project, CompileResult build) {
        current = new Snapshot(++revision, project.id, project.name, project.target,
                build.filename, build.cartridge);
        return current.copy();
    }

    static synchronized Snapshot current() {
        return current == null ? null : current.copy();
    }

    static synchronized void clearForTests() {
        current = null;
        revision = 0;
    }
}
