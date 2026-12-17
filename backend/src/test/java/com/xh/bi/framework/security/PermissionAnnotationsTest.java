package com.xh.bi.framework.security;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xh.bi.hr.controller.HrDashboardController;
import com.xh.bi.hr.salary.controller.SalaryAnalysisController;
import com.xh.bi.system.access.controller.AccessController;
import com.xh.bi.system.menu.controller.MenuManageController;
import com.xh.bi.workhours.dashboard.AnalysisController;
import com.xh.bi.workhours.notify.NotifyController;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class PermissionAnnotationsTest {

    @Test
    void analysisOverviewRequiresWorkhoursView() {
        assertPermission(AnalysisController.class, "overview", PermissionCodes.WORKHOURS_VIEW);
    }

    @Test
    void notifySendRequiresWorkhoursNotify() {
        assertPermission(NotifyController.class, "send", PermissionCodes.WORKHOURS_NOTIFY);
    }

    @Test
    void hrOverviewRequiresHrView() {
        assertPermission(HrDashboardController.class, "overview", PermissionCodes.HR_VIEW);
    }

    @Test
    void salaryOverviewRequiresHrSalaryView() {
        assertPermission(SalaryAnalysisController.class, "overview", PermissionCodes.HR_SALARY_VIEW);
    }

    @Test
    void everyAccessControllerPublicMethodRequiresAccessManage() {
        List<Method> publicMethods = Arrays.stream(AccessController.class.getDeclaredMethods())
            .filter(method -> Modifier.isPublic(method.getModifiers()) && !method.isSynthetic())
            .toList();

        assertFalse(publicMethods.isEmpty());
        for (Method method : publicMethods) {
            assertPermissionValue(method, PermissionCodes.SYSTEM_ACCESS_MANAGE);
        }
    }

    @Test
    void everyMenuManageControllerPublicMethodRequiresMenuManage() {
        List<Method> publicMethods = Arrays.stream(MenuManageController.class.getDeclaredMethods())
            .filter(method -> Modifier.isPublic(method.getModifiers()) && !method.isSynthetic())
            .toList();

        assertFalse(publicMethods.isEmpty());
        for (Method method : publicMethods) {
            assertPermissionValue(method, PermissionCodes.SYSTEM_MENU_MANAGE);
        }
    }

    private void assertPermission(Class<?> type, String methodName, String expected) {
        Method method = Arrays.stream(type.getDeclaredMethods())
            .filter(candidate -> candidate.getName().equals(methodName)
                && Modifier.isPublic(candidate.getModifiers()))
            .findFirst()
            .orElseThrow(() -> new AssertionError(type.getSimpleName() + " 缺少方法 " + methodName));
        assertPermissionValue(method, expected);
    }

    private void assertPermissionValue(Method method, String expected) {
        SaCheckPermission annotation = method.getAnnotation(SaCheckPermission.class);
        String label = method.getDeclaringClass().getSimpleName() + "." + method.getName();
        assertNotNull(annotation, label + " 缺少 @SaCheckPermission");
        assertArrayEquals(new String[]{expected}, annotation.value(), label);
    }
}
