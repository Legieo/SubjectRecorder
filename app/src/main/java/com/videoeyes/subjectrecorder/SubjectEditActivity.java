package com.videoeyes.subjectrecorder;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.videoeyes.subjectrecorder.databinding.ActivitySubjectEditBinding;
import com.videoeyes.subjectrecorder.db.SubjectDbHelper;
import com.videoeyes.subjectrecorder.model.Subject;
import com.videoeyes.subjectrecorder.util.StorageUtil;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class SubjectEditActivity extends AppCompatActivity {

    public static final String EXTRA_SUBJECT_ID = "subject_id";

    private static final String[] VISIONS = {"正常", "近视", "远视", "散光", "弱视", "其他"};
    private static final String[] GLASSES = {"不戴", "框架眼镜", "隐形眼镜"};

    private ActivitySubjectEditBinding binding;
    private SubjectDbHelper db;

    /** 0 表示新增 */
    private long editingId = 0;
    private Subject editing;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = SubjectDbHelper.get(this);
        binding = ActivitySubjectEditBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.toolbar.setNavigationOnClickListener(v -> finish());

        binding.ddVision.setSimpleItems(VISIONS);
        binding.ddGlasses.setSimpleItems(GLASSES);

        binding.edtBirth.setOnClickListener(v -> showDatePicker());

        editingId = getIntent().getLongExtra(EXTRA_SUBJECT_ID, 0);
        if (editingId > 0) {
            editing = db.findById(editingId);
        }
        if (editing != null) {
            binding.toolbar.setTitle(R.string.title_edit);
            fillForm(editing);
        } else {
            binding.toolbar.setTitle(R.string.title_edit_new);
            binding.edtCode.setText(db.nextCode());
        }

        binding.btnSave.setOnClickListener(v -> save());
    }

    private void fillForm(Subject s) {
        binding.edtCode.setText(s.code);
        binding.edtName.setText(s.name);
        binding.edtBirth.setText(s.birthDate);
        if (s.age > 0) {
            binding.edtAge.setText(String.valueOf(s.age));
        }
        binding.edtSchool.setText(s.school);
        binding.edtGrade.setText(s.grade);
        binding.edtStudentNo.setText(s.studentNo);
        binding.edtPhone.setText(s.phone);
        binding.ddVision.setText(s.vision, false);
        binding.ddGlasses.setText(s.glasses, false);
        binding.edtNotes.setText(s.notes);

        if ("男".equals(s.gender)) {
            binding.toggleGender.check(R.id.btnMale);
        } else if ("女".equals(s.gender)) {
            binding.toggleGender.check(R.id.btnFemale);
        } else if ("其他".equals(s.gender)) {
            binding.toggleGender.check(R.id.btnOtherGender);
        }
    }

    private void showDatePicker() {
        Calendar calendar = Calendar.getInstance();
        String current = text(binding.edtBirth);
        if (!current.isEmpty()) {
            try {
                calendar.setTime(new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        .parse(current));
            } catch (Exception ignored) {
            }
        }
        DatePickerDialog dialog = new DatePickerDialog(this, (view, year, month, day) -> {
            Calendar picked = Calendar.getInstance();
            picked.set(year, month, day);
            String date = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                    .format(picked.getTime());
            binding.edtBirth.setText(date);
            binding.edtAge.setText(String.valueOf(calcAge(picked)));
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialog.show();
    }

    private int calcAge(Calendar birth) {
        Calendar today = Calendar.getInstance();
        int age = today.get(Calendar.YEAR) - birth.get(Calendar.YEAR);
        if (today.get(Calendar.MONTH) < birth.get(Calendar.MONTH)
                || (today.get(Calendar.MONTH) == birth.get(Calendar.MONTH)
                && today.get(Calendar.DAY_OF_MONTH) < birth.get(Calendar.DAY_OF_MONTH))) {
            age--;
        }
        return Math.max(age, 0);
    }

    private void save() {
        String name = text(binding.edtName);
        String code = text(binding.edtCode);
        if (name.isEmpty()) {
            Toast.makeText(this, R.string.toast_name_required, Toast.LENGTH_SHORT).show();
            binding.edtName.requestFocus();
            return;
        }
        if (code.isEmpty()) {
            Toast.makeText(this, "请填写被试编号", Toast.LENGTH_SHORT).show();
            binding.edtCode.requestFocus();
            return;
        }
        if (db.codeExists(code, editingId)) {
            Toast.makeText(this, R.string.toast_code_duplicated, Toast.LENGTH_SHORT).show();
            binding.edtCode.requestFocus();
            return;
        }

        Subject s = editing != null ? editing : new Subject();
        String oldCode = s.code;
        s.code = code;
        s.name = name;
        s.gender = selectedGender();
        s.birthDate = text(binding.edtBirth);
        s.age = parseInt(text(binding.edtAge));
        s.school = text(binding.edtSchool);
        s.grade = text(binding.edtGrade);
        s.studentNo = text(binding.edtStudentNo);
        s.phone = text(binding.edtPhone);
        s.vision = text(binding.ddVision);
        s.glasses = text(binding.ddGlasses);
        s.notes = text(binding.edtNotes);

        if (editing != null) {
            db.update(s);
            // 编号被改过时，把旧的媒体目录改名，避免资料丢失
            if (!oldCode.isEmpty() && !oldCode.equals(code)) {
                StorageUtil.subjectDir(this, oldCode)
                        .renameTo(StorageUtil.subjectDir(this, code));
            }
            Toast.makeText(this, R.string.toast_saved, Toast.LENGTH_SHORT).show();
            finish();
        } else {
            long id = db.insert(s);
            StorageUtil.subjectDir(this, s.code);
            Toast.makeText(this, R.string.toast_saved_next, Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(this, SubjectDetailActivity.class);
            intent.putExtra(SubjectDetailActivity.EXTRA_SUBJECT_ID, id);
            startActivity(intent);
            finish();
        }
    }

    private String selectedGender() {
        int checked = binding.toggleGender.getCheckedButtonId();
        if (checked == R.id.btnMale) {
            return "男";
        }
        if (checked == R.id.btnFemale) {
            return "女";
        }
        if (checked == R.id.btnOtherGender) {
            return "其他";
        }
        return "";
    }

    private String text(android.widget.TextView view) {
        return view.getText() == null ? "" : view.getText().toString().trim();
    }

    private int parseInt(String value) {
        if (TextUtils.isEmpty(value)) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
