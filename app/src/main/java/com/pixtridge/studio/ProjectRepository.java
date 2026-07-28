package com.pixtridge.studio;

import org.json.JSONException;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

interface ProjectRepository {
    List<ProjectStore.Project> list() throws IOException, JSONException;
    ProjectStore.Project create(String name, String source) throws IOException, JSONException;
    ProjectStore.Project open(String projectId) throws IOException, JSONException;
    ProjectStore.Project save(String projectId, String name, String source,
            List<ProjectStore.ProjectFile> files) throws IOException, JSONException;
    ProjectStore.Project rename(String projectId, String newName) throws IOException, JSONException;
    ProjectStore.Project duplicate(String projectId, String newName) throws IOException, JSONException;
    void delete(String projectId) throws IOException;
    void exportPocket(String projectId, OutputStream destination) throws IOException, JSONException;
    ProjectStore.Project importPocket(InputStream source) throws IOException, JSONException;
}
