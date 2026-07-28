package com.pixtridge.studio;

import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

interface CodeTargetAdapter {
    CodeResources importCode(String carrier);
    List<Diagnostic> validate(CodeResources resources);
    CompiledCode compile(CodeResources resources);
    JSONObject editorProfile() throws JSONException;

    default CompiledCode compile(List<ProjectStore.ProjectFile> files) {
        return compile(new CodeResources(files));
    }
}
