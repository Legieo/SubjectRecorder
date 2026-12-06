package com.videoeyes.subjectrecorder.util;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import androidx.annotation.Nullable;
import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 极简缩略图加载器：后台线程解码 + 内存缓存，避免列表滚动卡顿。
 * 不引第三方图片库，方便后续自己改。
 */
public final class ThumbnailLoader {

    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(60);
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ThumbnailLoader() {
    }

    public static void load(ImageView view, @Nullable File file, int reqSize) {
        if (file == null || !file.exists()) {
            view.setTag(null);
            view.setImageDrawable(null);
            return;
        }
        final String key = file.getAbsolutePath() + "#" + reqSize + "#" + file.length();
        Bitmap cached = CACHE.get(key);
        if (cached != null) {
            view.setTag(key);
            view.setImageBitmap(cached);
            return;
        }
        view.setTag(key);
        view.setImageDrawable(null);
        POOL.execute(() -> {
            Bitmap bmp = decodeImage(file, reqSize);
            if (bmp == null) {
                return;
            }
            CACHE.put(key, bmp);
            MAIN.post(() -> {
                if (key.equals(view.getTag())) {
                    view.setImageBitmap(bmp);
                }
            });
        });
    }

    public static void loadVideoFrame(ImageView view, @Nullable File file, int reqSize) {
        if (file == null || !file.exists()) {
            view.setTag(null);
            view.setImageDrawable(null);
            return;
        }
        final String key = file.getAbsolutePath() + "#video#" + reqSize + "#" + file.length();
        Bitmap cached = CACHE.get(key);
        if (cached != null) {
            view.setTag(key);
            view.setImageBitmap(cached);
            return;
        }
        view.setTag(key);
        view.setImageDrawable(null);
        POOL.execute(() -> {
            Bitmap bmp = null;
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(file.getAbsolutePath());
                bmp = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            } catch (Exception ignored) {
            } finally {
                try {
                    retriever.release();
                } catch (Exception ignored) {
                }
            }
            if (bmp == null) {
                return;
            }
            Bitmap scaled = scale(bmp, reqSize);
            if (scaled != bmp) {
                bmp.recycle();
            }
            CACHE.put(key, scaled);
            MAIN.post(() -> {
                if (key.equals(view.getTag())) {
                    view.setImageBitmap(scaled);
                }
            });
        });
    }

    private static Bitmap decodeImage(File file, int reqSize) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = calcSampleSize(bounds.outWidth, bounds.outHeight, reqSize);
        Bitmap bmp = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        if (bmp == null) {
            return null;
        }
        int rotation = readRotation(file);
        if (rotation != 0) {
            Matrix m = new Matrix();
            m.postRotate(rotation);
            Bitmap rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
            if (rotated != bmp) {
                bmp.recycle();
                bmp = rotated;
            }
        }
        Bitmap scaled = scale(bmp, reqSize);
        if (scaled != bmp) {
            bmp.recycle();
        }
        return scaled;
    }

    private static int readRotation(File file) {
        try (InputStream in = new FileInputStream(file)) {
            ExifInterface exif = new ExifInterface(in);
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return 90;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return 180;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return 270;
                default:
                    return 0;
            }
        } catch (Exception e) {
            return 0;
        }
    }

    private static Bitmap scale(Bitmap src, int reqSize) {
        int max = Math.max(src.getWidth(), src.getHeight());
        if (max <= reqSize) {
            return src;
        }
        float ratio = reqSize / (float) max;
        return Bitmap.createScaledBitmap(src,
                Math.max(1, (int) (src.getWidth() * ratio)),
                Math.max(1, (int) (src.getHeight() * ratio)), true);
    }

    private static int calcSampleSize(int w, int h, int reqSize) {
        int sample = 1;
        if (w <= 0 || h <= 0) {
            return sample;
        }
        while (Math.max(w, h) / (sample * 2) >= reqSize) {
            sample *= 2;
        }
        return sample;
    }
}
