package io.github.coco.admin.interfaces.rest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 系统状态接口。
 *
 * @author patton174
 * @since 0.1.0
 */
@RestController
@RequestMapping("/api/admin/system")
public class SystemStatusController {

    private final SystemStatusResponse status;

    public SystemStatusController(
            @Value("${coco.admin.product:Coco Admin}") String product,
            @Value("${coco.admin.status:FOUNDATION}") String status,
            @Value("${coco.admin.version:0.1.0-SNAPSHOT}") String version) {
        this.status = new SystemStatusResponse(product, status, version);
    }

    @GetMapping("/status")
    public SystemStatusResponse status() {
        return this.status;
    }
}
