package com.pixtridge.studio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class CodeResources {
    final List<ProjectStore.ProjectFile> files;

    CodeResources(List<ProjectStore.ProjectFile> files) {
        this.files = Collections.unmodifiableList(new ArrayList<>(
                ProjectStore.normalizeFiles(files)));
    }
}
