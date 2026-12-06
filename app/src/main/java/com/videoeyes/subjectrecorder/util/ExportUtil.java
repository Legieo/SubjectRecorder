package com.videoeyes.subjectrecorder.util;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;

import com.videoeyes.subjectrecorder.model.Subject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 导出：把被试表格（CSV）和各自的媒体文件夹打成一个 zip，放到公共 Download/SubjectRecorder/。
 */
public final class ExportUtil {

    public interface Callback {
        void onSuccess(String savedPath);

        void onFailure(Exception e);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ExportUtil() {
    }

    public static void export(Context context, List<Subject> subjects, Callback callback) {
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            File workDir = null;
            try {
                String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
                        .format(new Date());
                workDir = new File(app.getCacheDir(), "export_" + stamp);
                if (!workDir.mkdirs()) {
                    throw new IllegalStateException("无法创建临时导出目录");
                }

                File csv = new File(workDir, "subjects.csv");
                writeCsv(csv, subjects);

                for (Subject s : subjects) {
                    File srcDir = StorageUtil.subjectDir(app, s.code);
                    File dstDir = new File(workDir, StorageUtil.sanitize(s.code));
                    if (!dstDir.mkdirs()) {
                        throw new IllegalStateException("无法创建目录 " + dstDir.getName());
                    }
                    copyIfExists(new File(srcDir, StorageUtil.FILE_FACE), new File(dstDir, StorageUtil.FILE_FACE));
                    copyIfExists(new File(srcDir, StorageUtil.FILE_MATERIAL), new File(dstDir, StorageUtil.FILE_MATERIAL));
                    copyIfExists(new File(srcDir, StorageUtil.FILE_SCENE), new File(dstDir, StorageUtil.FILE_SCENE));
                    copyIfExists(new File(srcDir, StorageUtil.FILE_VIDEO), new File(dstDir, StorageUtil.FILE_VIDEO));
                }

                File zip = new File(app.getCacheDir(), "subjects_" + stamp + ".zip");
                zipDir(workDir, zip);

                String saved = saveToDownload(app, zip, zip.getName(), "application/zip");
                zip.delete();
                final File dirToClean = workDir;
                MAIN.post(() -> callback.onSuccess(saved));
                deleteDir(dirToClean);
            } catch (Exception e) {
                final File dirToClean = workDir;
                MAIN.post(() -> callback.onFailure(e));
                deleteDir(dirToClean);
            }
        }).start();
    }

    private static void writeCsv(File file, List<Subject> subjects) throws Exception {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        StringBuilder sb = new StringBuilder();
        sb.append("被试编号,姓名,性别,出生日期,年龄,学校,年级,学号,联系电话,视力情况,眼镜情况,备注,人脸照,资料照,现场照,录像,录入时间\r\n");
        for (Subject s : subjects) {
            sb.append(esc(s.code)).append(',')
                    .append(esc(s.name)).append(',')
                    .append(esc(s.gender)).append(',')
                    .append(esc(s.birthDate)).append(',')
                    .append(s.age).append(',')
                    .append(esc(s.school)).append(',')
                    .append(esc(s.grade)).append(',')
                    .append(esc(s.studentNo)).append(',')
                    .append(esc(s.phone)).append(',')
                    .append(esc(s.vision)).append(',')
                    .append(esc(s.glasses)).append(',')
                    .append(esc(s.notes)).append(',')
                    .append(s.hasFace ? StorageUtil.FILE_FACE : "").append(',')
                    .append(s.hasMaterial ? StorageUtil.FILE_MATERIAL : "").append(',')
                    .append(s.hasScene ? StorageUtil.FILE_SCENE : "").append(',')
                    .append(s.hasVideo ? StorageUtil.FILE_VIDEO : "").append(',')
                    .append(fmt.format(new Date(s.createdAt)))
                    .append("\r\n");
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            // UTF-8 BOM，Excel 打开中文不乱码
            out.write(0xEF);
            out.write(0xBB);
            out.write(0xBF);
            out.write(sb.toString().getBytes("UTF-8"));
        }
    }

    private static String esc(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String v = value.replace("\"", "\"\"");
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v + "\"";
        }
        return v;
    }

    private static void copyIfExists(File src, File dst) throws Exception {
        if (!src.exists() || src.length() == 0) {
            return;
        }
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buffer = new byte[8192];
            int len;
            while ((len = in.read(buffer)) > 0) {
                out.write(buffer, 0, len);
            }
        }
    }

    private static void zipDir(File dir, File zip) throws Exception {
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
            addToZip(dir, dir, zos);
        }
    }

    private static void addToZip(File root, File current, ZipOutputStream zos) throws Exception {
        File[] children = current.listFiles();
        if (children == null) {
            return;
        }
        for (File f : children) {
            if (f.isDirectory()) {
                addToZip(root, f, zos);
            } else {
                String entryName = root.toURI().relativize(f.toURI()).getPath();
                zos.putNextEntry(new ZipEntry(entryName));
                try (FileInputStream in = new FileInputStream(f)) {
                    byte[] buffer = new byte[8192];
                    int len;
                    while ((len = in.read(buffer)) > 0) {
                        zos.write(buffer, 0, len);
                    }
                }
                zos.closeEntry();
            }
        }
    }

    private static void deleteDir(File dir) {
        if (dir == null || !dir.exists()) {
            return;
        }
        File[] children = dir.listFiles();
        if (children != null) {
            for (File f : children) {
                deleteDir(f);
            }
        }
        dir.delete();
    }

    /**
     * 把文件写到公共 Download/SubjectRecorder/。
     * Android 10 及以上走 MediaStore，无需存储权限；以下版本直接写文件（需已授予存储权限）。
     */
    public static String saveToDownload(Context context, File source, String fileName, String mimeType)
            throws Exception {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
            values.put(MediaStore.Downloads.MIME_TYPE, mimeType);
            values.put(MediaStore.Downloads.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/SubjectRecorder");
            values.put(MediaStore.Downloads.IS_PENDING, 1);
            Uri uri = context.getContentResolver().insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) {
                throw new IllegalStateException("无法创建下载文件");
            }
            try (OutputStream out = context.getContentResolver().openOutputStream(uri);
                 FileInputStream in = new FileInputStream(source)) {
                if (out == null) {
                    throw new IllegalStateException("无法写入下载文件");
                }
                byte[] buffer = new byte[8192];
                int len;
                while ((len = in.read(buffer)) > 0) {
                    out.write(buffer, 0, len);
                }
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.Downloads.IS_PENDING, 0);
            context.getContentResolver().update(uri, done, null, null);
            return "Download/SubjectRecorder/" + fileName;
        } else {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), "SubjectRecorder");
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IllegalStateException("无法创建下载目录");
            }
            File target = new File(dir, fileName);
            try (FileInputStream in = new FileInputStream(source);
                 FileOutputStream out = new FileOutputStream(target)) {
                byte[] buffer = new byte[8192];
                int len;
                while ((len = in.read(buffer)) > 0) {
                    out.write(buffer, 0, len);
                }
            }
            return target.getAbsolutePath();
        }
    }
}
