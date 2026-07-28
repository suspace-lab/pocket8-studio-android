package com.pixtridge.studio;

import org.json.JSONException;

import java.io.File;
import java.io.IOException;
import java.util.Set;

interface ProjectStorage {
    ProjectStore.Project readProject(File projectDirectory) throws IOException, JSONException;
    void writeProject(File projectDirectory, ProjectStore.Project project,
            ProjectStore.Project prior, Set<ProjectSection> dirty) throws IOException, JSONException;
    ValidationResult validateProject(File projectDirectory);

    final class ValidationResult {
        final boolean valid;
        final String message;

        private ValidationResult(boolean valid, String message) {
            this.valid = valid;
            this.message = message;
        }

        static ValidationResult valid() { return new ValidationResult(true, ""); }
        static ValidationResult invalid(String message) { return new ValidationResult(false, message); }
    }
}
