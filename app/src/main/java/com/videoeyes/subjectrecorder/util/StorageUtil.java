package com.videoeyes.subjectrecorder.util;

import android.content.Context;

import java.io.File;

/**
 * 被试媒体文件的存放约定：
 *   getExternalFilesDir()/subjects/<被试编号>/face.jpg
 *                                        /material.jpg
 *                                        /scene.jpg
 *                                        /record.mp4
 * 放在应用私有外部目录，其他 App 读不到，避免人脸数据外泄；需要交付时再导出到 Download。
 */
public final class StorageUtil {

    public static final String FILE_FACE = "face.jpg";
    public static final String FILE_MATERIAL = "material.jpg";
    public static final String FILE_SCENE = "scene.jpg";
    public static final String FILE_VIDEO = "record.mp4";

    private StorageUtil() {
    }

    public static File subjectsRoot(Context context) {
        File root = new File(context.getExternalFilesDir(null), "subjects");
        if (!root.exists()) {
            root.mkdirs();
        }
        return root;
    }

    public static File subjectDir(Context context, String code) {
        File dir = new File(subjectsRoot(context), sanitize(code));
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static File mediaFile(Context context, String code, String fileName) {
        return new File(subjectDir(context, code), fileName);
    }

    /** 导出时把编号里不适合做文件名的字符换掉 */
    public static String sanitize(String code) {
        if (code == null) {
            return "unknown";
        }
        return code.replaceAll("[\\\\/:*?\"<>|\\s]", "_");
    }
}
