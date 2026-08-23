# Coco Admin

[English](README.md) | 简体中文

Coco Admin 是基于
[Coco Framework](https://github.com/patton174/coco-framework) 构建的开源 ERP
产品基座。当前仓库只提供可运行的 Spring Boot 基线和系统状态接口，并不宣称采购、销售、
库存、财务、主数据、组织或权限等 ERP 功能已经完成。

## 当前范围

- 单模块、模块化单体优先的 Spring Boot 应用。
- 使用 JDK 21 开发与构建，目标字节码为 Java 17。
- 使用 `2.0.1` 版本的 Coco Framework parent 和 starter。
- 提供 `GET /api/admin/system/status`，明确返回当前基座状态。
- 在业务模块真正拥有模型、迁移、事务与 API 前，关闭数据库相关 Coco 功能。
- 在独立的 `framework-acceptance/` 测试夹具项目中承接已发布 Framework 的 Web 与数据能力
  集成验证，并由根目录 `mvn verify` 自动执行。夹具不是 ERP 模型、模块、API，也不会初始化
  生产数据库；根目录 `mvn test` 仍使用生产 FOUNDATION 功能计划。

产品阶段与边界见
[产品边界规格](docs/specs/2026-07-11-coco-admin-product-boundary.md)。

## 相关项目

- [Coco Framework](https://github.com/patton174/coco-framework) 提供可复用的 Web
  服务基础设施。
- [coco-generate](https://github.com/patton174/coco-generate) 可在开发期生成源码基架。
  生成代码进入本仓库后即归 Coco Admin 所有，并由本仓库负责评审、测试和维护。

两个关联项目都不拥有 ERP 领域逻辑。业务模型、事务、API 和数据库迁移必须留在 Coco
Admin。

## 运行

需要 JDK 21 和 Maven：

```bash
mvn -B -ntp verify
mvn -B -ntp spring-boot:run
```

启动后访问：

```bash
curl http://localhost:8080/api/admin/system/status
```

应用载荷包含：

```json
{
  "product": "Coco Admin",
  "status": "FOUNDATION",
  "version": "0.1.0-SNAPSHOT"
}
```

Coco Framework 可能在该载荷外使用统一 HTTP 响应结构。

## 许可证

本项目使用 [Apache License 2.0](LICENSE)。
