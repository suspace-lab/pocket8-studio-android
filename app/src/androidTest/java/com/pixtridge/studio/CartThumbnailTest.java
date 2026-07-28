package com.pixtridge.studio;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

@RunWith(AndroidJUnit4.class)
public final class CartThumbnailTest {
    @Test public void rendersPico8LabelPalette() {
        String source = "pico-8 cartridge\nversion 42\n__label__\n8g\n";
        ProjectStore.Project project = new ProjectStore.Project("id", "label", source,
                1L, false, null);
        Bitmap bitmap = CartThumbnail.forProject(project);
        assertEquals(Color.rgb(255, 0, 77), bitmap.getPixel(0, 0));
        assertEquals(Color.rgb(41, 24, 20), bitmap.getPixel(1, 0));
        bitmap.recycle();
    }

    @Test public void fallsBackToSpriteSheetWhenLabelIsMissing() {
        String source = "pico-8 cartridge\nversion 42\n__gfx__\nc\n";
        ProjectStore.Project project = new ProjectStore.Project("id", "gfx", source,
                1L, false, null);
        Bitmap bitmap = CartThumbnail.forProject(project);
        assertEquals(Color.rgb(41, 173, 255), bitmap.getPixel(0, 0));
        bitmap.recycle();
    }

    @Test public void importedPngIsStoredAsBoundedSquareThumbnail() {
        Bitmap source = Bitmap.createBitmap(160, 205, Bitmap.Config.ARGB_8888);
        source.eraseColor(Color.MAGENTA);
        ByteArrayOutputStream input = new ByteArrayOutputStream();
        source.compress(Bitmap.CompressFormat.PNG, 100, input);
        source.recycle();

        byte[] normalized = CartThumbnail.normalizeImportedPng(input.toByteArray());
        assertNotNull(normalized);
        Bitmap result = BitmapFactory.decodeByteArray(normalized, 0, normalized.length);
        assertEquals(128, result.getWidth());
        assertEquals(128, result.getHeight());
        assertEquals(Color.MAGENTA, result.getPixel(64, 64));
        result.recycle();
    }
}
