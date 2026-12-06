package com.videoeyes.subjectrecorder;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.videoeyes.subjectrecorder.databinding.ActivitySubjectDetailBinding;
import com.videoeyes.subjectrecorder.db.SubjectDbHelper;
import com.videoeyes.subjectrecorder.model.Subject;
import com.videoeyes.subjectrecorder.util.ExportUtil;
import com.videoeyes.subjectrecorder.util.StorageUtil;
import com.videoeyes.subjectrecorder.util.ThumbnailLoader;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

public class SubjectDetailActivity extends AppCompatActivity {

    public static final String EXTRA_SUBJECT_ID = "subject_id";

    private ActivitySubjectDetailBinding binding;
    private SubjectDbHelper db;
    private long subjectId;
    private Subject subject;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = SubjectDbHelper.get(this);
        binding = ActivitySubjectDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.toolbar.setNavigationOnClickListener(v -> finish());
        subjectId = getIntent().getLongExtra(EXTRA_SUBJECT_ID, 0);
        if (subjectId <= 0) {
            finish();
            return;
        }

        binding.cardFace.setOnClickListener(v -> openCapture("FACE"));
        binding.cardMaterial.setOnClickListener(v -> openCapture("MATERIAL"));
        binding.cardScene.setOnClickListener(v -> openCapture("SCENE"));
        binding.cardVideo.setOnClickListener(v -> openCapture("VIDEO"));
        binding.btnFace.setOnClickListener(v -> openCapture("FACE"));
        binding.btnMaterial.setOnClickListener(v -> openCapture("MATERIAL"));
        binding.btnScene.setOnClickListener(v -> openCapture("SCENE"));
        binding.btnVideo.setOnClickListener(v -> openCapture("VIDEO"));

        binding.btnEdit.setOnClickListener(v -> {
            Intent intent = new Intent(this, SubjectEditActivity.class);
            intent.putExtra(SubjectEditActivity.EXTRA_SUBJECT_ID, subjectId);
            startActivity(intent);
        });
        binding.btnExport.setOnClickListener(v -> exportOne());
        binding.btnDelete.setOnClickListener(v -> confirmDelete());
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        subject = db.findById(subjectId);
        if (subject == null) {
            finish();
            return;
        }
        binding.txtName.setText(subject.displayName());
        binding.txtCode.setText(subject.code);

        StringBuilder subtitle = new StringBuilder();
        if (!subject.gender.isEmpty()) {
            subtitle.append(subject.gender);
        }
        if (subject.age > 0) {
            if (subtitle.length() > 0) {
                subtitle.append(" · ");
            }
            subtitle.append(subject.age).append("岁");
        }
        if (!subject.school.isEmpty()) {
            if (subtitle.length() > 0) {
                subtitle.append(" · ");
            }
            subtitle.append(subject.school);
        }
        if (!subject.grade.isEmpty()) {
            if (subtitle.length() > 0) {
                subtitle.append(" · ");
            }
            subtitle.append(subject.grade);
        }
        binding.txtSubtitle.setText(subtitle.toString());

        renderInfo();
        renderMedia();
    }

    private void renderInfo() {
        binding.infoContainer.removeAllViews();
        int count = 0;
        count += addInfoRow("学号", subject.studentNo);
        count += addInfoRow("联系电话", subject.phone);
        count += addInfoRow("出生日期", subject.birthDate);
        count += addInfoRow("视力情况", subject.vision);
        count += addInfoRow("眼镜情况", subject.glasses);
        count += addInfoRow("备注", subject.notes);
        count += addInfoRow("录入时间", new SimpleDateFormat("yyyy-MM-dd HH:mm",
                Locale.getDefault()).format(new Date(subject.createdAt)));
        if (count == 0) {
            addInfoRow("提示", "暂无更多信息");
        }
    }

    private int addInfoRow(String label, String value) {
        if (value == null || value.trim().isEmpty()) {
            return 0;
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int padding = dp(8);
        row.setPadding(0, padding, 0, padding);

        TextView labelView = new TextView(this);
        labelView.setText(label);
        labelView.setTextColor(getColor(R.color.text_secondary));
        labelView.setTextSize(13);
        LinearLayout.LayoutParams labelParams =
                new LinearLayout.LayoutParams(dp(72), LinearLayout.LayoutParams.WRAP_CONTENT);
        row.addView(labelView, labelParams);

        TextView valueView = new TextView(this);
        valueView.setText(value);
        valueView.setTextColor(getColor(R.color.text_primary));
        valueView.setTextSize(14);
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(valueView, valueParams);

        binding.infoContainer.addView(row);
        return 1;
    }

    private void renderMedia() {
        File face = StorageUtil.mediaFile(this, subject.code, StorageUtil.FILE_FACE);
        File material = StorageUtil.mediaFile(this, subject.code, StorageUtil.FILE_MATERIAL);
        File scene = StorageUtil.mediaFile(this, subject.code, StorageUtil.FILE_SCENE);
        File video = StorageUtil.mediaFile(this, subject.code, StorageUtil.FILE_VIDEO);

        ThumbnailLoader.load(binding.imgFace, face.exists() ? face : null, 300);
        ThumbnailLoader.load(binding.imgMaterial, material.exists() ? material : null, 300);
        ThumbnailLoader.load(binding.imgScene, scene.exists() ? scene : null, 300);
        ThumbnailLoader.loadVideoFrame(binding.imgVideo, video.exists() ? video : null, 300);

        binding.txtFaceState.setText(photoState(face));
        binding.txtMaterialState.setText(photoState(material));
        binding.txtSceneState.setText(photoState(scene));
        binding.txtVideoState.setText(videoState(video));
        binding.btnFace.setText(face.exists() ? "重拍" : "采集");
        binding.btnMaterial.setText(material.exists() ? "重拍" : "采集");
        binding.btnScene.setText(scene.exists() ? "重拍" : "采集");
        binding.btnVideo.setText(video.exists() ? "重录" : "采集");
        binding.icVideoBadge.setVisibility(video.exists() ? View.GONE : View.VISIBLE);
    }

    private String photoState(File file) {
        if (!file.exists() || file.length() == 0) {
            return getString(R.string.not_captured);
        }
        return "已采集 · " + new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                .format(new Date(file.lastModified()));
    }

    private String videoState(File file) {
        if (!file.exists() || file.length() == 0) {
            return getString(R.string.not_captured);
        }
        long kb = file.length() / 1024;
        String size = kb > 1024 ? String.format(Locale.getDefault(), "%.1f MB", kb / 1024f)
                : kb + " KB";
        return "已录制 · " + size + " · "
                + new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                .format(new Date(file.lastModified()));
    }

    private void openCapture(String type) {
        Intent intent = new Intent(this, CaptureActivity.class);
        intent.putExtra(CaptureActivity.EXTRA_SUBJECT_CODE, subject.code);
        intent.putExtra(CaptureActivity.EXTRA_SUBJECT_NAME, subject.displayName());
        intent.putExtra(CaptureActivity.EXTRA_CAPTURE_TYPE, type);
        startActivity(intent);
    }

    private void exportOne() {
        ExportUtil.export(this, Collections.singletonList(subject), new ExportUtil.Callback() {
            @Override
            public void onSuccess(String savedPath) {
                if (isFinishing()) {
                    return;
                }
                new MaterialAlertDialogBuilder(SubjectDetailActivity.this)
                        .setTitle("导出完成")
                        .setMessage("已保存到：\n" + savedPath)
                        .setPositiveButton("知道了", null)
                        .show();
            }

            @Override
            public void onFailure(Exception e) {
                if (isFinishing()) {
                    return;
                }
                Toast.makeText(SubjectDetailActivity.this,
                        "导出失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void confirmDelete() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("删除被试")
                .setMessage("将删除 " + subject.displayName() + " 的全部信息、照片和录像，且无法恢复。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (dialog, which) -> {
                    db.delete(subjectId);
                    deleteDir(StorageUtil.subjectDir(this, subject.code));
                    Toast.makeText(this, R.string.toast_deleted, Toast.LENGTH_SHORT).show();
                    finish();
                })
                .show();
    }

    private void deleteDir(File dir) {
        if (dir == null || !dir.exists()) {
            return;
        }
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteDir(child);
            }
        }
        dir.delete();
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }
}
