package com.videoeyes.subjectrecorder;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.videoeyes.subjectrecorder.adapter.SubjectAdapter;
import com.videoeyes.subjectrecorder.databinding.ActivityMainBinding;
import com.videoeyes.subjectrecorder.db.SubjectDbHelper;
import com.videoeyes.subjectrecorder.model.Subject;
import com.videoeyes.subjectrecorder.util.ExportUtil;

import java.util.List;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private SubjectAdapter adapter;
    private SubjectDbHelper db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = SubjectDbHelper.get(this);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setSupportActionBar(binding.toolbar);

        adapter = new SubjectAdapter(subject -> {
            Intent intent = new Intent(this, SubjectDetailActivity.class);
            intent.putExtra(SubjectDetailActivity.EXTRA_SUBJECT_ID, subject.id);
            startActivity(intent);
        });
        binding.recyclerSubjects.setLayoutManager(new LinearLayoutManager(this));
        binding.recyclerSubjects.setAdapter(adapter);

        binding.fabAdd.setOnClickListener(v ->
                startActivity(new Intent(this, SubjectEditActivity.class)));

        binding.edtSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                reload(s.toString());
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload(binding.edtSearch.getText() == null ? "" : binding.edtSearch.getText().toString());
    }

    private void reload(String keyword) {
        List<Subject> list = db.query(keyword);
        adapter.submit(list);
        boolean empty = list.isEmpty();
        binding.txtEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.recyclerSubjects.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_export_all) {
            exportAll();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void exportAll() {
        List<Subject> all = db.query(null);
        if (all.isEmpty()) {
            Toast.makeText(this, "没有被试数据可导出", Toast.LENGTH_SHORT).show();
            return;
        }
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q
                && ContextCompat.checkSelfPermission(this,
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQ_EXPORT_STORAGE);
            return;
        }
        doExport(all);
    }

    private static final int REQ_EXPORT_STORAGE = 1001;

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_EXPORT_STORAGE) {
            if (grantResults.length > 0 && grantResults[0] == 0) {
                doExport(db.query(null));
            } else {
                Toast.makeText(this, "没有存储权限，无法导出到 Download", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void doExport(List<Subject> subjects) {
        Toast.makeText(this, "正在打包导出…", Toast.LENGTH_SHORT).show();
        ExportUtil.export(this, subjects, new ExportUtil.Callback() {
            @Override
            public void onSuccess(String savedPath) {
                if (isFinishing()) {
                    return;
                }
                new MaterialAlertDialogBuilder(MainActivity.this)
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
                Toast.makeText(MainActivity.this, "导出失败：" + e.getMessage(),
                        Toast.LENGTH_LONG).show();
            }
        });
    }
}
