package com.videoeyes.subjectrecorder;

import android.Manifest;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.PendingRecording;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.videoeyes.subjectrecorder.databinding.ActivityCaptureBinding;
import com.videoeyes.subjectrecorder.util.StorageUtil;

import java.io.File;
import java.util.Locale;

/**
 * 现场采集页：可以拍照，也可以录像。
 * 照片按进入时的类型保存为 face.jpg / material.jpg / scene.jpg，录像固定为 record.mp4。
 */
public class CaptureActivity extends AppCompatActivity {

    public static final String EXTRA_SUBJECT_CODE = "subject_code";
    public static final String EXTRA_SUBJECT_NAME = "subject_name";
    public static final String EXTRA_CAPTURE_TYPE = "capture_type";

    private static final int REQ_PERMISSION = 2001;

    private ActivityCaptureBinding binding;
    private ProcessCameraProvider cameraProvider;
    private ImageCapture imageCapture;
    private VideoCapture<Recorder> videoCapture;

    private String subjectCode;
    private String subjectName;
    private String captureType;

    private boolean frontCamera = false;
    private boolean videoMode = false;
    private boolean busy = false;
    private Recording recording;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable timerTask;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCaptureBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        subjectCode = getIntent().getStringExtra(EXTRA_SUBJECT_CODE);
        subjectName = getIntent().getStringExtra(EXTRA_SUBJECT_NAME);
        captureType = getIntent().getStringExtra(EXTRA_CAPTURE_TYPE);
        if (subjectCode == null) {
            finish();
            return;
        }
        binding.txtTitle.setText(subjectName + " · " + typeLabel());

        binding.btnBack.setOnClickListener(v -> {
            stopRecordingIfNeeded();
            finish();
        });
        binding.btnSwitchCamera.setOnClickListener(v -> {
            if (recording != null) {
                Toast.makeText(this, "录制中不能切换镜头", Toast.LENGTH_SHORT).show();
                return;
            }
            frontCamera = !frontCamera;
            bindUseCases();
        });
        binding.fabShutter.setOnClickListener(v -> {
            if (videoMode) {
                if (recording == null) {
                    startRecording();
                } else {
                    stopRecordingIfNeeded();
                }
            } else {
                takePhoto();
            }
        });
        binding.toggleMode.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) {
                return;
            }
            setVideoMode(checkedId == R.id.btnModeVideo);
        });

        if ("VIDEO".equals(captureType)) {
            binding.toggleMode.check(R.id.btnModeVideo);
        } else {
            setVideoMode(false);
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, REQ_PERMISSION);
        }
    }

    private String typeLabel() {
        if (captureType == null) {
            return "拍照";
        }
        switch (captureType) {
            case "FACE":
                return "人脸照";
            case "MATERIAL":
                return "资料照";
            case "SCENE":
                return "现场照";
            case "VIDEO":
                return "现场录像";
            default:
                return "拍照";
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_PERMISSION) {
            return;
        }
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            Toast.makeText(this, R.string.toast_camera_denied, Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                bindUseCases();
            } catch (Exception e) {
                Toast.makeText(this, "相机启动失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                finish();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindUseCases() {
        if (cameraProvider == null) {
            return;
        }
        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(binding.previewView.getSurfaceProvider());

        imageCapture = new ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build();

        Recorder recorder = new Recorder.Builder()
                .setQualitySelector(QualitySelector.from(Quality.HD))
                .build();
        videoCapture = VideoCapture.withOutput(recorder);

        CameraSelector selector = frontCamera
                ? CameraSelector.DEFAULT_FRONT_CAMERA
                : CameraSelector.DEFAULT_BACK_CAMERA;
        try {
            cameraProvider.unbindAll();
            cameraProvider.bindToLifecycle(this, selector, preview, imageCapture, videoCapture);
        } catch (Exception e) {
            // 前置 / 后置不存在时回退到另一个
            try {
                frontCamera = !frontCamera;
                selector = frontCamera
                        ? CameraSelector.DEFAULT_FRONT_CAMERA
                        : CameraSelector.DEFAULT_BACK_CAMERA;
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, selector, preview, imageCapture, videoCapture);
            } catch (Exception e2) {
                Toast.makeText(this, "找不到可用摄像头", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void setVideoMode(boolean video) {
        videoMode = video;
        if (video) {
            binding.fabShutter.setImageResource(R.drawable.ic_videocam);
        } else {
            binding.fabShutter.setImageResource(R.drawable.ic_camera);
        }
        binding.fabShutter.setBackgroundTintList(
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.white)));
        binding.fabShutter.setImageTintList(
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.primary)));
    }

    private File photoTarget() {
        String fileName;
        switch (captureType == null ? "" : captureType) {
            case "FACE":
                fileName = StorageUtil.FILE_FACE;
                break;
            case "MATERIAL":
                fileName = StorageUtil.FILE_MATERIAL;
                break;
            default:
                fileName = StorageUtil.FILE_SCENE;
                break;
        }
        return StorageUtil.mediaFile(this, subjectCode, fileName);
    }

    private void takePhoto() {
        if (busy || imageCapture == null) {
            return;
        }
        busy = true;
        final File target = photoTarget();
        if (target.exists() && !target.delete()) {
            busy = false;
            Toast.makeText(this, "无法覆盖旧照片", Toast.LENGTH_SHORT).show();
            return;
        }
        imageCapture.setTargetRotation(getWindowManager().getDefaultDisplay().getRotation());

        ImageCapture.OutputFileOptions options =
                new ImageCapture.OutputFileOptions.Builder(target).build();
        imageCapture.takePicture(options, ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                        busy = false;
                        Toast.makeText(CaptureActivity.this, "已保存：" + target.getName(),
                                Toast.LENGTH_SHORT).show();
                        setResult(RESULT_OK);
                        finish();
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        busy = false;
                        Toast.makeText(CaptureActivity.this,
                                getString(R.string.toast_capture_failed) + "：" + exception.getMessage(),
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void startRecording() {
        if (busy || videoCapture == null) {
            return;
        }
        final File target = StorageUtil.mediaFile(this, subjectCode, StorageUtil.FILE_VIDEO);
        if (target.exists() && !target.delete()) {
            Toast.makeText(this, "无法覆盖旧录像", Toast.LENGTH_SHORT).show();
            return;
        }
        busy = true;

        FileOutputOptions options = new FileOutputOptions.Builder(target).build();
        PendingRecording pending = videoCapture.getOutput().prepareRecording(this, options);
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            pending = pending.withAudioEnabled();
        } else {
            Toast.makeText(this, R.string.toast_audio_denied, Toast.LENGTH_SHORT).show();
        }

        recording = pending.start(ContextCompat.getMainExecutor(this), event -> {
            if (event instanceof VideoRecordEvent.Start) {
                startTimer();
            } else if (event instanceof VideoRecordEvent.Finalize) {
                VideoRecordEvent.Finalize fin = (VideoRecordEvent.Finalize) event;
                stopTimer();
                recording = null;
                busy = false;
                resetShutter();
                if (fin.hasError()) {
                    Toast.makeText(CaptureActivity.this,
                            getString(R.string.toast_capture_failed) + "：" + fin.getError(),
                            Toast.LENGTH_LONG).show();
                } else if (!isFinishing()) {
                    Toast.makeText(CaptureActivity.this, "录像已保存：" + target.getName(),
                            Toast.LENGTH_SHORT).show();
                    setResult(RESULT_OK);
                    finish();
                }
            }
        });

        binding.fabShutter.setImageResource(R.drawable.ic_stop);
        binding.fabShutter.setBackgroundTintList(
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.danger)));
        binding.fabShutter.setImageTintList(
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.white)));
        binding.btnSwitchCamera.setEnabled(false);
        binding.btnModePhoto.setEnabled(false);
        binding.btnModeVideo.setEnabled(false);
    }

    private void stopRecordingIfNeeded() {
        if (recording != null) {
            recording.stop();
        }
    }

    private void resetShutter() {
        binding.txtTimer.setVisibility(android.view.View.GONE);
        binding.btnSwitchCamera.setEnabled(true);
        binding.btnModePhoto.setEnabled(true);
        binding.btnModeVideo.setEnabled(true);
        setVideoMode(videoMode);
    }

    private void startTimer() {
        binding.txtTimer.setVisibility(android.view.View.VISIBLE);
        final long startAt = System.currentTimeMillis();
        timerTask = new Runnable() {
            @Override
            public void run() {
                long seconds = (System.currentTimeMillis() - startAt) / 1000;
                binding.txtTimer.setText(String.format(Locale.getDefault(),
                        "● %02d:%02d", seconds / 60, seconds % 60));
                handler.postDelayed(this, 500);
            }
        };
        handler.post(timerTask);
    }

    private void stopTimer() {
        if (timerTask != null) {
            handler.removeCallbacks(timerTask);
            timerTask = null;
        }
        binding.txtTimer.setVisibility(android.view.View.GONE);
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopRecordingIfNeeded();
        stopTimer();
    }
}
