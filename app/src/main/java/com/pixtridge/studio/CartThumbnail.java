package com.pixtridge.studio;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;

import java.io.ByteArrayOutputStream;
import org.json.JSONArray;
import org.json.JSONObject;

final class CartThumbnail {
    private static final int SIZE = 128;
    private CartThumbnail() {}

    static Bitmap forProject(ProjectStore.Project project) {
        if (project.coverPng != null && project.coverPng.length > 0) {
            Bitmap cover = BitmapFactory.decodeByteArray(project.coverPng, 0, project.coverPng.length);
            if (cover != null) return cover;
        }
        if (project.visual != null) {
            Bitmap visual = forVisual(project.visual);
            if (visual != null) return visual;
        }
        return placeholder();
    }

    static byte[] pngForVisual(VisualResources visual) {
        Bitmap bitmap = forVisual(visual);
        if (bitmap == null) bitmap = placeholder();
        return toPng(bitmap);
    }

    private static byte[] toPng(Bitmap bitmap) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
        bitmap.recycle();
        return output.toByteArray();
    }

    private static Bitmap forVisual(VisualResources visual) {
        try {
            JSONObject item = visual.artwork.getJSONArray("items").optJSONObject(0);
            JSONObject raster;
            JSONObject paletteRef;
            if (item != null && !isZero(VisualResources.decodeRaster(
                    item.getJSONObject("raster"), "thumbnail artwork"))) {
                raster = item.getJSONObject("raster");
                paletteRef = item.getJSONObject("palette");
            } else {
                JSONObject bank = VisualResources.bank(visual.sprites, 0);
                JSONObject sheet = VisualResources.sheet(bank, "tiles");
                if (sheet == null) sheet = VisualResources.sheet(bank, "shared");
                if (sheet == null) return null;
                raster = sheet.getJSONObject("raster");
                paletteRef = sheet.getJSONObject("palette");
            }
            JSONObject palette = VisualResources.palette(visual.palettes,
                    paletteRef.getInt("bank"), paletteRef.getString("id"));
            if (palette == null) return null;
            JSONArray colors = palette.getJSONArray("colors");
            byte[] values = VisualResources.decodeRaster(raster, "thumbnail");
            int width = raster.getInt("width"), height = raster.getInt("height");
            Bitmap source = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            int[] pixels = new int[values.length];
            for (int index = 0; index < values.length; index++) {
                int color = values[index] & 255;
                pixels[index] = Color.parseColor(colors.optString(color, "#000000"));
            }
            source.setPixels(pixels, 0, width, 0, 0, width, height);
            if (width == SIZE && height == SIZE) return source;
            Bitmap result = Bitmap.createScaledBitmap(source, SIZE, SIZE, false);
            source.recycle();
            return result;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean isZero(byte[] values) {
        for (byte value : values) if (value != 0) return false;
        return true;
    }

    static byte[] normalizeImportedPng(byte[] source) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(source, 0, source.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0
                || bounds.outWidth > 4096 || bounds.outHeight > 4096) return null;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 1;
        int largest = Math.max(bounds.outWidth, bounds.outHeight);
        while (largest / options.inSampleSize > 512) options.inSampleSize *= 2;
        Bitmap decoded = BitmapFactory.decodeByteArray(source, 0, source.length, options);
        if (decoded == null) return null;
        Bitmap result = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        canvas.drawColor(IdeTheme.BACKGROUND_EDITOR);
        float scale = Math.min((float) SIZE / decoded.getWidth(), (float) SIZE / decoded.getHeight());
        int width = Math.max(1, Math.round(decoded.getWidth() * scale));
        int height = Math.max(1, Math.round(decoded.getHeight() * scale));
        int left = (SIZE - width) / 2;
        int top = (SIZE - height) / 2;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(decoded, null, new Rect(left, top, left + width, top + height), paint);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        result.compress(Bitmap.CompressFormat.PNG, 100, output);
        decoded.recycle();
        result.recycle();
        return output.toByteArray();
    }

    private static Bitmap placeholder() {
        Bitmap result = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        canvas.drawColor(IdeTheme.BACKGROUND_EDITOR);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(IdeTheme.ACCENT_SOFT);
        int cell = SIZE / 8;
        for (int y = 1; y < 7; y++) for (int x = 1; x < 7; x++) {
            if ((x + y) % 2 == 0) canvas.drawRect(x * cell, y * cell,
                    (x + 1) * cell, (y + 1) * cell, paint);
        }
        return result;
    }
}
