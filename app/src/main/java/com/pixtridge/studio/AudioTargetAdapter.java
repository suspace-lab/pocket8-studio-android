package com.pixtridge.studio;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;

interface AudioTargetAdapter {
    String targetId();
    AudioResources createDefault() throws JSONException;
    AudioResources importAudio(String carrier) throws JSONException;
    List<Diagnostic> validate(AudioResources audio);
    String compileIntoCarrier(String carrier, AudioResources audio) throws JSONException;
    JSONObject previewProfile() throws JSONException;
}
