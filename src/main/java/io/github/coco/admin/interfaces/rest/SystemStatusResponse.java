package io.github.coco.admin.interfaces.rest;

/**
 * Coco Admin 产品状态。
 *
 * @param product 产品名称
 * @param status 当前产品阶段
 * @param version 产品版本
 * @author patton174
 * @since 0.1.0
 */
public record SystemStatusResponse(String product, String status, String version) {
}
