package com.pixtridge.studio;

import java.util.List;

interface ConsoleTarget {
    String id();
    String displayName();
    TargetCapabilities capabilities();
    String defaultProjectSource();
    List<ProjectStore.ProjectFile> defaultProjectFiles();
    List<Diagnostic> validate(ProjectStore.Project project);
    CompileResult compile(ProjectStore.Project project);
    default TargetResourceAdapters resourceAdapters() {
        return new TargetResourceAdapters(id());
    }
}
