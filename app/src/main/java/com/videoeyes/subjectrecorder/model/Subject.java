package com.videoeyes.subjectrecorder.model;

/**
 * 一名被试的全部文字信息。
 * 媒体文件（人脸照 / 资料照 / 现场照 / 录像）不入库，按被试编号放在同名文件夹里。
 */
public class Subject {

    public long id;
    /** 被试编号，例如 S261205-01 */
    public String code = "";
    public String name = "";
    public String gender = "";
    /** 出生日期 yyyy-MM-dd，可为空 */
    public String birthDate = "";
    public int age;
    public String school = "";
    public String grade = "";
    public String studentNo = "";
    public String phone = "";
    public String vision = "";
    public String glasses = "";
    public String notes = "";

    /** 四个媒体文件是否已存在，由列表查询时回填，仅用于显示 */
    public boolean hasFace;
    public boolean hasMaterial;
    public boolean hasScene;
    public boolean hasVideo;

    public long createdAt;
    public long updatedAt;

    public String displayName() {
        if (name != null && !name.isEmpty()) {
            return name;
        }
        return code == null ? "" : code;
    }
}
