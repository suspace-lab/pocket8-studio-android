package com.pixtridge.studio;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

final class TargetCapabilities {
    final String targetId;
    final int screenWidth;
    final int screenHeight;
    final int paletteSize;
    final int tileWidth;
    final int tileHeight;
    final int spriteCount;
    final int spriteBanks;
    final int mapWidth;
    final int mapHeight;
    final int flagCount;
    final int sfxCount;
    final int musicTracks;
    final int musicPatterns;
    final int inputButtons;
    final String language;
    final String cartridgeExtension;
    final List<String> callbacks;
    final boolean codeEditor;
    final boolean spriteEditor;
    final boolean mapEditor;
    final boolean sfxEditor;
    final boolean musicEditor;

    TargetCapabilities(String targetId, int screenWidth, int screenHeight, int paletteSize,
            int tileWidth, int tileHeight, int spriteCount, int spriteBanks,
            int mapWidth, int mapHeight, int flagCount, int sfxCount,
            int musicTracks, int musicPatterns, int inputButtons, String language,
            String cartridgeExtension, boolean codeEditor, boolean spriteEditor,
            boolean mapEditor, boolean sfxEditor, boolean musicEditor, String... callbacks) {
        this.targetId = targetId;
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        this.paletteSize = paletteSize;
        this.tileWidth = tileWidth;
        this.tileHeight = tileHeight;
        this.spriteCount = spriteCount;
        this.spriteBanks = spriteBanks;
        this.mapWidth = mapWidth;
        this.mapHeight = mapHeight;
        this.flagCount = flagCount;
        this.sfxCount = sfxCount;
        this.musicTracks = musicTracks;
        this.musicPatterns = musicPatterns;
        this.inputButtons = inputButtons;
        this.language = language;
        this.cartridgeExtension = cartridgeExtension;
        this.codeEditor = codeEditor;
        this.spriteEditor = spriteEditor;
        this.mapEditor = mapEditor;
        this.sfxEditor = sfxEditor;
        this.musicEditor = musicEditor;
        this.callbacks = Collections.unmodifiableList(Arrays.asList(callbacks));
    }

    JSONObject toJson() throws JSONException {
        return new JSONObject()
                .put("target", targetId)
                .put("screenWidth", screenWidth).put("screenHeight", screenHeight)
                .put("paletteSize", paletteSize)
                .put("tileWidth", tileWidth).put("tileHeight", tileHeight)
                .put("spriteCount", spriteCount).put("spriteBanks", spriteBanks)
                .put("mapWidth", mapWidth).put("mapHeight", mapHeight)
                .put("flagCount", flagCount).put("sfxCount", sfxCount)
                .put("musicTracks", musicTracks).put("musicPatterns", musicPatterns)
                .put("inputButtons", inputButtons).put("language", language)
                .put("cartridgeExtension", cartridgeExtension)
                .put("callbacks", new JSONArray(callbacks))
                .put("audio", AudioTargetAdapters.require(targetId).previewProfile())
                .put("visual", VisualTargetAdapters.require(targetId).previewProfile())
                .put("code", CodeTargetAdapters.require(targetId).editorProfile())
                .put("editors", new JSONObject().put("code", codeEditor)
                        .put("sprites", spriteEditor).put("map", mapEditor)
                        .put("sfx", sfxEditor).put("music", musicEditor));
    }
}
