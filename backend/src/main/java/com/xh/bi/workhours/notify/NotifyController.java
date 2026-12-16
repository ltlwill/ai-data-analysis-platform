package com.xh.bi.workhours.notify;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xh.bi.framework.common.ApiResponse;
import com.xh.bi.framework.security.PermissionCodes;
import com.xh.bi.workhours.notify.dto.NotifyRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/notify")
public class NotifyController {

    private final NotifyService service;

    public NotifyController(NotifyService service) {
        this.service = service;
    }

    @PostMapping("/send")
    @SaCheckPermission(PermissionCodes.WORKHOURS_NOTIFY)
    public ApiResponse<Integer> send(@RequestBody @Valid NotifyRequest request) {
        return ApiResponse.ok(service.send(request));
    }
}
