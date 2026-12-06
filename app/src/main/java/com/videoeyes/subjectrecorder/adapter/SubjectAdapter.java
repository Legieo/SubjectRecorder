package com.videoeyes.subjectrecorder.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.videoeyes.subjectrecorder.databinding.ItemSubjectBinding;
import com.videoeyes.subjectrecorder.model.Subject;
import com.videoeyes.subjectrecorder.util.StorageUtil;
import com.videoeyes.subjectrecorder.util.ThumbnailLoader;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class SubjectAdapter extends RecyclerView.Adapter<SubjectAdapter.Holder> {

    public interface OnItemClick {
        void onClick(Subject subject);
    }

    private final List<Subject> items = new ArrayList<>();
    private final OnItemClick listener;

    public SubjectAdapter(OnItemClick listener) {
        this.listener = listener;
    }

    public void submit(List<Subject> list) {
        items.clear();
        if (list != null) {
            items.addAll(list);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemSubjectBinding binding = ItemSubjectBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new Holder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Subject s = items.get(position);
        holder.binding.txtName.setText(s.displayName());
        holder.binding.txtCode.setText(s.code);
        holder.binding.txtBasic.setText(buildBasic(s));
        holder.binding.txtMedia.setText(buildMedia(s));
        holder.binding.getRoot().setOnClickListener(v -> listener.onClick(s));

        File thumb = pickThumb(holder.binding.getRoot().getContext(), s);
        ThumbnailLoader.load(holder.binding.imgThumb, thumb, 200);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private String buildBasic(Subject s) {
        StringBuilder sb = new StringBuilder();
        if (!s.gender.isEmpty()) {
            sb.append(s.gender);
        }
        if (s.age > 0) {
            if (sb.length() > 0) {
                sb.append(" · ");
            }
            sb.append(s.age).append("岁");
        }
        String school = (s.school + " " + s.grade).trim();
        if (!school.isEmpty()) {
            if (sb.length() > 0) {
                sb.append(" · ");
            }
            sb.append(school);
        }
        return sb.toString();
    }

    private String buildMedia(Subject s) {
        StringBuilder sb = new StringBuilder();
        appendIf(sb, s.hasFace, "人脸");
        appendIf(sb, s.hasMaterial, "资料");
        appendIf(sb, s.hasScene, "现场");
        appendIf(sb, s.hasVideo, "录像");
        if (sb.length() == 0) {
            return "未采集任何资料";
        }
        return "已采集：" + sb;
    }

    private void appendIf(StringBuilder sb, boolean has, String label) {
        if (!has) {
            return;
        }
        if (sb.length() > 0) {
            sb.append(" / ");
        }
        sb.append(label);
    }

    /** 列表缩略图优先用人脸照，其次现场照、资料照 */
    private File pickThumb(android.content.Context context, Subject s) {
        if (s.hasFace) {
            return StorageUtil.mediaFile(context, s.code, StorageUtil.FILE_FACE);
        }
        if (s.hasScene) {
            return StorageUtil.mediaFile(context, s.code, StorageUtil.FILE_SCENE);
        }
        if (s.hasMaterial) {
            return StorageUtil.mediaFile(context, s.code, StorageUtil.FILE_MATERIAL);
        }
        return null;
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemSubjectBinding binding;

        Holder(ItemSubjectBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
