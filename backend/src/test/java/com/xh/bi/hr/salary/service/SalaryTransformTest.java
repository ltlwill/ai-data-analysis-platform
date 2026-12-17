package com.xh.bi.hr.salary.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SalaryTransformTest {

    @Test
    void transformsPositionAndSalaryTypes() {
        assertEquals("IDL", SalaryTransform.transformPositionType(" IDL "));
        assertEquals("DL", SalaryTransform.transformPositionType("dl"));
        assertEquals("其他", SalaryTransform.transformPositionType(null));
        assertEquals("其他", SalaryTransform.transformPositionType(" "));
        assertEquals("其他", SalaryTransform.transformPositionType("研发"));

        assertEquals("时薪", SalaryTransform.transformSalaryType("1"));
        assertEquals("月薪", SalaryTransform.transformSalaryType("2"));
        assertEquals("时薪", SalaryTransform.transformSalaryType("计时"));
        assertEquals("其他", SalaryTransform.transformSalaryType("月薪"));
        assertEquals("其他", SalaryTransform.transformSalaryType(null));
    }

    @Test
    void transformsSeniorityBandsWithOtherForUnknownValues() {
        assertEquals("一年以下", SalaryTransform.transformSeniorityBand("0.01"));
        assertEquals("一年以下", SalaryTransform.transformSeniorityBand("0.99"));
        assertEquals("1-2年", SalaryTransform.transformSeniorityBand("1"));
        assertEquals("1-2年", SalaryTransform.transformSeniorityBand("2.99"));
        assertEquals("3-4年", SalaryTransform.transformSeniorityBand("3"));
        assertEquals("3-4年", SalaryTransform.transformSeniorityBand("4.99"));
        assertEquals("5-10年", SalaryTransform.transformSeniorityBand("5"));
        assertEquals("5-10年", SalaryTransform.transformSeniorityBand("9.99"));
        assertEquals("10年以上", SalaryTransform.transformSeniorityBand("10"));
        assertEquals("其他", SalaryTransform.transformSeniorityBand(null));
        assertEquals("其他", SalaryTransform.transformSeniorityBand(" "));
        assertEquals("其他", SalaryTransform.transformSeniorityBand("abc"));
        assertEquals("其他", SalaryTransform.transformSeniorityBand("-1"));
    }

    @Test
    void transformsEducationByHighestMatchedLevel() {
        assertEquals("博士", SalaryTransform.transformEducation("博士研究生"));
        assertEquals("硕士", SalaryTransform.transformEducation("硕士研究生"));
        assertEquals("本科", SalaryTransform.transformEducation("本科（专升本）"));
        assertEquals("本科", SalaryTransform.transformEducation("专升本"));
        assertEquals("大专", SalaryTransform.transformEducation("大专（职高）"));
        assertEquals("大专", SalaryTransform.transformEducation("专科"));
        assertEquals("中专及以下", SalaryTransform.transformEducation("高中"));
        assertEquals("中专及以下", SalaryTransform.transformEducation("职中"));
        assertEquals("中专及以下", SalaryTransform.transformEducation("中技"));
        assertEquals("其他", SalaryTransform.transformEducation(null));
        assertEquals("其他", SalaryTransform.transformEducation("未知"));
    }

    @Test
    void transformsEmploymentLocationDepartmentJobLevelAndStatus() {
        for (String raw : new String[] {null, "", " ", "办公室人员", "XX普工", "后勤", "技师", "领班", "保安"}) {
            assertEquals("正式", SalaryTransform.transformEmploymentType(raw), String.valueOf(raw));
        }
        assertEquals("派遣", SalaryTransform.transformEmploymentType("深圳XX劳务派遣有限公司"));
        assertEquals("派遣", SalaryTransform.transformEmploymentType("外部人员"));

        assertEquals("东莞", SalaryTransform.transformLocation("东莞基地"));
        assertEquals("深圳", SalaryTransform.transformLocation("深圳基地"));
        assertEquals("深圳", SalaryTransform.transformLocation("驻外人员"));
        assertEquals("深圳", SalaryTransform.transformLocation(null));

        assertEquals("生产部", SalaryTransform.transformDepartment(" 生产部 "));
        assertEquals("其他", SalaryTransform.transformDepartment(null));
        assertEquals("其他", SalaryTransform.transformDepartment(" "));

        assertEquals("7.1", SalaryTransform.transformJobLevel(" 7.1 "));
        assertEquals("其他", SalaryTransform.transformJobLevel(null));
        assertEquals("其他", SalaryTransform.transformJobLevel(""));

        assertEquals("在职", SalaryTransform.transformEmploymentStatus("在职"));
        assertEquals("离职", SalaryTransform.transformEmploymentStatus("离职"));
        assertEquals("离职", SalaryTransform.transformEmploymentStatus("待离职"));
        assertEquals("离职", SalaryTransform.transformEmploymentStatus(null));
    }

    @Test
    void fallsBackEmployeeNameAndSortsJobLevelsNaturally() {
        assertEquals("工资条姓名", SalaryTransform.transformName(" 工资条姓名 ", "人员表姓名"));
        assertEquals("人员表姓名", SalaryTransform.transformName(" ", " 人员表姓名 "));
        assertEquals("", SalaryTransform.transformName(null, null));

        List<String> levels = new ArrayList<>(List.of("其他", "11", "7.1", "0", "P1", "3", "12"));
        levels.sort(SalaryTransform::compareJobLevel);
        assertEquals(List.of("0", "3", "7.1", "11", "12", "P1", "其他"), levels);
        assertTrue(SalaryTransform.compareJobLevel("2", "10") < 0);

        levels.sort(SalaryTransform::compareJobLevelDesc);
        assertEquals(List.of("12", "11", "7.1", "3", "0", "P1", "其他"), levels);
        assertTrue(SalaryTransform.compareJobLevelDesc("10", "2") < 0);
    }

    @Test
    void sortsEducationByHighestLevelWithOtherLast() {
        List<String> levels = new ArrayList<>(List.of("其他", "大专", "博士", "中专及以下", "本科", "硕士"));
        levels.sort(SalaryTransform::compareEducation);
        assertEquals(List.of("博士", "硕士", "本科", "大专", "中专及以下", "其他"), levels);
    }
}
