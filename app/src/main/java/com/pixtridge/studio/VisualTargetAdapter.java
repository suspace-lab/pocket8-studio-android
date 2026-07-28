package com.pixtridge.studio;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;

interface VisualTargetAdapter {
    String targetId();
    VisualResources createDefault() throws JSONException;
    VisualResources importVisual(String carrier) throws JSONException;
    List<Diagnostic> validate(VisualResources visual);
    String compileIntoCarrier(String carrier, VisualResources visual) throws JSONException;
    JSONObject previewProfile() throws JSONException;
}
