# 多业务 BI 平台重构设计

> 日期：2026-12-14
> 状态：已确认（用户批准推荐方案）
> 适用范围：`xh-bi` 项目（由 `work-hours-analysis` 复制而来）

## 1. 背景与目标

现有系统只面向「工时填报」一种数据的分析统计（单 Spring Boot 后端 + 单 Vue 看板）。为支持人事、考勤、销售、订单等多业务 BI 数据分析，需要在不影响原工时看板运行的前提下完成升级改造：

1. 复用现有技术栈（Spring Boot 4.1.3 + Vue 3 + Naive UI + Sa-Token）与登录授权逻辑。
2. 前后端代码按业务分文件夹/分包存放，后端包名 `com.xh.whanalysis` → `com.xh.bi`。
3. 原工时看板模块完整保留，接口路径与业务逻辑不变，仅做包/目录迁移。
4. 后端支持多数据源（MySQL、SQL Server、PostgreSQL 等），按业务路由。
5. 新业务使用 MyBatis-Plus 实现 CRUD；原 JdbcTemplate 代码保持不动；Mapper XML 按业务放在 `resources/mapper/{biz}/` 下。
6. 前后端实现优先使用成熟开源库，减少自研代码。
7. 前端扩展为多业务门户：左侧菜单按业务分组，每个业务独立看板与路由，公共 BI 组件复用；并按人员分配功能权限（业务看板 + 操作级），当前「登录即可看全部」的模式必须改变。
8. 先设计、确认后实施。

## 2. 已确认决策

| 决策点 | 结论 |
| --- | --- |
| 后端包名 | `com.xh.bi` |
| 多数据源 | Baomidou dynamic-datasource，`@DS` 注解路由 |
| 入口形态 | 新增业务门户首页（`/`）；工时看板迁到 `/work-hours`；旧根地址仍可访问（不 404） |
| 前端形态 | 左侧菜单按业务分组；业务独立路由/看板；公共 BI 组件复用；工时看板逻辑尽量不动 |
| 权限粒度 | 业务 + 操作级（view / export / notify / manage） |
| 权限管理 | 平台内管理页面，管理员按人员分配业务功能 |
| 权限存储 | 新增 MySQL 数据源 `auth_db`（可写）；业务源库保持只读 |
| 通知权限 | 原「工时填报数据分析管理员」并入新权限体系（`workhours:notify`） |
| 服务名/构件名 | 本期保持 `wh-analysis` 不变（jar 名、systemd 路径不变） |
| 人事业务示例 | 本期只搭结构模板与接入文档，不实现具体人事指标 |
| 多语言/明暗主题 | 本期不纳入 |

## 3. 整体架构方案

| 方案 | 说明 | 优点 | 缺点 |
| --- | --- | --- | --- |
| **A. 模块化单体（采用）** | 单个 Spring Boot 应用 + 单个 Vue SPA；按业务分包/分目录；多数据源路由 | 改造量最小；部署方式不变（jar + nginx）；最大化复用现有代码；包边界即未来模块边界 | 业务变多后需靠规范约束包间依赖 |
| B. Maven 多模块 | 拆 `bi-framework`/`bi-workhours`/`bi-hr` 等子模块 | 边界强制、可独立测试 | 构建与依赖管理成本高，当前规模收益低 |
| C. 微服务拆分 | 每业务独立服务 + 统一网关 | 隔离性、独立扩容 | 认证/权限/部署复杂度大幅上升 |

选择 A，并为后续演进到 B 预留包边界（`framework` / `system` / 各业务包之间不交叉引用）。

## 4. 后端设计

### 4.1 目标包结构

```
backend/src/main/java/com/xh/bi/
├── BiApplication.java                 # 原 WhAnalysisApplication 迁入
├── framework/
│   ├── common/                        # ApiResponse、BizException、GlobalExceptionHandler
│   ├── config/                        # SaTokenConfig、WebConfig、MybatisPlusConfig、数据源健康检查
│   ├── security/                      # StpInterfaceImpl、权限码常量
│   └── util/                          # 通用工具（优先复用 Hutool）
├── system/
│   ├── auth/                          # 登录、当前用户（原逻辑迁入，不改）
│   └── access/                        # 业务注册、权限分配管理（MyBatis-Plus）
├── workhours/
│   ├── dashboard/                     # 原 analysis 包整体迁入（JdbcTemplate，不改逻辑）
│   └── notify/                        # 原 notify 包整体迁入
├── hr/                                # 人事业务（新业务模板）
├── attendance/                        # 考勤业务
├── sales/                             # 销售业务
└── order/                             # 订单业务
```

每个业务包内统一分层：`controller / service / mapper / entity / dto`。

### 4.2 Mapper XML 目录

```
backend/src/main/resources/mapper/
├── system/    # 权限管理复杂查询（简单 CRUD 用 BaseMapper，不写 XML）
├── hr/
├── attendance/
├── sales/
└── order/
```

配置：

```yaml
mybatis-plus:
  mapper-locations: classpath*:mapper/**/*.xml
```

`@MapperScan(basePackages = "com.xh.bi", annotationClass = Mapper.class)`，每个 Mapper 标注 `@Mapper`（`MapperScan` 不支持 `**` 通配）。

### 4.3 多数据源

依赖：`com.baomidou:dynamic-datasource-spring-boot4-starter`（官方支持 Spring Boot 4.x，4.5.0 起；实施前在 P0 验证并锁定最新版本）。

```yaml
spring:
  datasource:
    dynamic:
      primary: master          # 原 ERP 只读库；JdbcTemplate 默认走这里，旧代码无感知
      strict: false
      datasource:
        master:
          url: ${DB_URL}
          username: ${DB_USER}
          password: ${DB_PASSWORD}
          hikari:
            read-only: true
        auth:
          url: ${AUTH_DB_URL}
          username: ${AUTH_DB_USER}
          password: ${AUTH_DB_PASSWORD}
        # 后续业务源库按需追加：biz_hr / biz_sales / biz_order（建议只读账号）
```

约束：

- 原 `spring.datasource.hikari`（全局 `read-only: true`）改为按数据源配置，避免 `auth` 库被只读限制；`master` 保持只读。
- 旧代码（JdbcTemplate）不加 `@DS`，默认路由 `master`。
- 新业务在 Service 入口加 `@DS("auth")` / `@DS("biz_hr")`；`@DS` 不放在同类自调用方法上。
- 不支持跨数据源事务；权限管理只写 `auth`，业务分析只读源库。
- 所有连接信息外置（环境变量或服务器外置 yml），仓库仅保留占位符。

### 4.4 原工时看板不变项

- 接口路径不变：`GET /analysis/overview`、`POST /notify/send`、`GET /auth/*`、`GET /system/ping`、`GET /system/db-check`。
- `AnalysisService` / `AnalysisRepository` / `OverviewResponse` 逻辑不变。
- 60s 内存缓存机制不变。
- 前端看板交互、导出、通知按钮行为不变。

## 5. 权限体系设计

### 5.1 鉴权方式

复用 Sa-Token：

- 实现 `StpInterface#getPermissionList(loginId)`，从 `auth_db` 读取该工号已授权权限码，按用户 60s 缓存，授权变更时主动失效。
- 接口使用 `@SaCheckPermission("业务:操作")`；无权限返回 403 与业务化提示（`GlobalExceptionHandler` 增加处理）。现有 `SaInterceptor` 已覆盖全部请求，P2 验证注解鉴权生效。
- 超管拥有 `system:admin` 权限时返回通配 `*`。
- 登录逻辑（`erp_st_emp_base_info` / `erp_st_employee_pwd` 校验）保持不动。

### 5.2 权限码

| 业务 | 权限码 |
| --- | --- |
| 工时 | `workhours:view`、`workhours:export`、`workhours:notify` |
| 人事 | `hr:view`、`hr:export` |
| 考勤 | `attendance:view`、`attendance:export` |
| 销售 | `sales:view`、`sales:export` |
| 订单 | `order:view`、`order:export` |
| 系统 | `system:access:manage`、`system:admin` |

### 5.3 auth_db 表结构（DDL 草案）

```sql
CREATE TABLE bi_business (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  code        VARCHAR(50)  NOT NULL COMMENT '业务编码，如 workhours',
  name        VARCHAR(100) NOT NULL COMMENT '业务名称',
  icon        VARCHAR(50)  NULL,
  sort        INT          NOT NULL DEFAULT 0,
  status      TINYINT      NOT NULL DEFAULT 0 COMMENT '0启用 1停用',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_bi_business_code (code)
);

CREATE TABLE bi_permission (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  biz_code    VARCHAR(50)  NOT NULL,
  code        VARCHAR(100) NOT NULL COMMENT '权限码，如 workhours:view',
  name        VARCHAR(100) NOT NULL,
  category    VARCHAR(20)  NOT NULL DEFAULT 'action' COMMENT 'menu/action',
  sort        INT          NOT NULL DEFAULT 0,
  status      TINYINT      NOT NULL DEFAULT 0,
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_bi_permission_code (code),
  KEY idx_bi_permission_biz (biz_code)
);

CREATE TABLE bi_user_permission (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  emp_no          VARCHAR(50)  NOT NULL,
  emp_name        VARCHAR(100) NULL COMMENT '授权时的人员姓名，用于管理页展示',
  permission_code VARCHAR(100) NOT NULL,
  granted_by      VARCHAR(50)  NULL,
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_bi_user_permission (emp_no, permission_code),
  KEY idx_bi_user_permission_emp (emp_no)
);
```

种子数据包含：业务目录（workhours/hr/attendance/sales/order）、权限目录、首个管理员 `system:admin` 授权。脚本放在 `db/upgrade/`，由用户本人执行。

### 5.4 后端接口

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/auth/me` | 登录 | 扩展返回 `permissions[]`，保留原字段 |
| GET | `/auth/notify-permission` | 登录 | 保留，实现改为 `StpUtil.hasPermission("workhours:notify")` |
| GET | `/system/access/catalog` | `system:access:manage` | 业务 + 权限目录树（auth 库） |
| GET | `/system/access/employees?keyword=` | `system:access:manage` | 按工号/姓名搜人员（master 只读） |
| GET | `/system/access/users?keyword=&page=&size=` | `system:access:manage` | 已授权人员列表（auth 库，分页） |
| GET | `/system/access/users/{empNo}/permissions` | `system:access:manage` | 查询某人授权 |
| PUT | `/system/access/users/{empNo}/permissions` | `system:access:manage` | 整包保存某人授权 |

`/system/access/*` 的 Service/Mapper 使用 `@DS("auth")` + MyBatis-Plus。

### 5.5 权限管理页面

- 路由 `/system/access`，入口「系统管理 > 权限分配」，仅 `system:access:manage` 可见。
- 人员搜索（工号/姓名）→ 右侧按业务分组的权限树：全选/半选、已选计数、名称搜索、停用项置灰。
- 已授权人员列表可进入详情调整；保存后立即失效该用户权限缓存。

## 6. 前端设计

### 6.1 目标结构

```
frontend/src/
├── api/                    # 共享：http.ts、token.ts、auth.ts、system.ts
├── layouts/
│   ├── PortalLayout.vue    # NLayoutSider + NMenu（业务分组）
│   └── PageHeader.vue      # 门户/系统页共用标题 + 用户区（工时看板保留自身头部）
├── components/
│   └── bi/                 # EChart、ChartPanel、KpiCard、DataAsOfBadge、导出工具
├── business/
│   ├── workhours/
│   │   ├── views/DashboardView.vue
│   │   ├── api/ analysis.ts、notify.ts
│   │   ├── types/analysis.ts
│   │   └── stores/filters.ts
│   ├── hr/
│   ├── attendance/
│   ├── sales/
│   └── order/
├── views/
│   ├── portal/PortalHomeView.vue
│   ├── system/AccessManageView.vue
│   ├── auth/LoginView.vue
│   └── error/ForbiddenView.vue
├── router/index.ts
└── stores/
    └── auth.ts             # 用户 + permissions + hasPermission(code)
```

### 6.2 路由与菜单

- 路由表静态定义，`meta.permission` 标注权限码；菜单由路由表过滤生成，避免维护两套配置。
- `/` 渲染门户首页（业务导航）；`/work-hours` 工时看板；新增 `/system/access`、`/403`、`/login`。旧根地址 `/` 仍可访问，不再直接进入工时看板。
- 路由守卫：未登录 → `/login`；已登录但无 `meta.permission` → `/403`。
- `NMenu` 按业务分组：工时 / 人事 / 考勤 / 销售 / 订单，外加系统管理（仅展示有权限的菜单）。
- 门户首页展示已授权业务卡片；无权限业务不出现。

### 6.3 工时看板迁移映射（逻辑不动）

| 原位置 | 新位置 |
| --- | --- |
| `views/DashboardView.vue` | `business/workhours/views/DashboardView.vue` |
| `api/analysis.ts`、`api/notify.ts` | `business/workhours/api/` |
| `types/analysis.ts` | `business/workhours/types/` |
| `stores/filters.ts` | 保留在 `stores/` 共享（登录页需重置筛选状态，避免系统页依赖业务包） |
| `components/EChart.vue`、`ChartPanel.vue`、`KpiCard.vue`、`DataAsOfBadge.vue` | `components/bi/`（调整 import 路径） |
| `views/LoginView.vue` | `views/auth/LoginView.vue` |

`DashboardView.vue` 内部逻辑本期不拆分、不重写；导出继续使用前端 `xlsx`。公共导出能力后续抽到 `components/bi/export.ts` 供新业务复用。

### 6.4 新业务接入方式

1. 前端建 `business/{biz}/`（views/api/types），注册路由与 `meta.permission`。
2. 后端建 `com.xh.bi.{biz}`（controller/service/mapper/entity/dto），Service 标注 `@DS("biz_{biz}")`，Mapper XML 放 `resources/mapper/{biz}/`。
3. 复用公共 BI 组件（KPI、图表、筛选、导出、日期范围）。

## 7. 技术选型

| 能力 | 选型 | 说明 |
| --- | --- | --- |
| 多数据源 | `dynamic-datasource-spring-boot4-starter` | 官方 Boot 4 产线，`@DS` 注解路由 |
| 权限 | Sa-Token + `StpInterface` | 复用现有登录与拦截器，不引入重框架 |
| CRUD | MyBatis-Plus（已有） | 新业务 BaseMapper + 分业务 XML |
| Excel | 前端 `xlsx`；后端按需 EasyExcel 4.x | 本期不新增后端导出依赖 |
| HTTP | Spring `RestClient`（现有） | 不新增 OkHttp |
| 工具 | Hutool（现有） | 不重复引入同类工具库 |
| 前端 | axios / echarts / xlsx / dayjs / naive-ui / pinia | 全部保留，不新增框架 |

新增依赖版本统一写在 `pom.xml` 的 `<properties>` 中。

## 8. 分阶段实施计划

| 阶段 | 内容 | 验收 |
| --- | --- | --- |
| P0 验证 | 接入 dynamic-datasource Boot4 starter；连通 auth_db；验证旧 JdbcTemplate 不受影响 | 原看板接口正常、`@DS` 切换生效、锁定版本 |
| P1 后端包重构 | `com.xh.whanalysis` → `com.xh.bi`；按 framework/system/workhours 迁入 | 单测通过、接口路径与响应不变 |
| P2 多数据源+权限后端 | 数据源配置、auth_db 表与种子、`StpInterface`、`/auth/me` 扩展、access 接口、通知权限并入 | 权限注解生效、403 业务化、通知权限来自新体系 |
| P3 前端门户壳 | PortalLayout + 路由 + 分组菜单 + 权限守卫 + 403 + 工时看板迁移 + 门户首页 | 原看板功能一致；无权限菜单/路由不可达 |
| P4 权限管理页 | `/system/access`：人员搜索 + 权限树 + 保存 | 授权保存后立即生效 |
| P5 业务模板 | 人事业务结构模板 + 接入文档（不实现具体指标） | 新业务按模板可编译、可路由 |
| P6 回归与部署 | 回归测试、环境变量与部署说明、SQL 脚本交付 | 生产配置外置、脚本可执行 |

## 9. 风险与对策

1. `@DS` 失效：规范要求放在 Service 入口；跨库操作拆方法；不做分布式事务。
2. 版本兼容：P0 验证 dynamic-datasource / MyBatis-Plus / Sa-Token 与 Boot 4.1.3 组合并锁定版本。
3. 权限缓存一致性：授权保存后主动失效对应用户缓存。
4. 旧看板稳定性：只搬逻辑不改行为；P1、P3 做接口响应与页面走查对比。
5. 凭据安全：连接信息只走外置配置；仓库仅保留占位符；SQL 脚本不含生产密码。

## 10. 验收标准

- 工时看板：迁移前后接口响应一致、页面功能（筛选、图表、导出、通知）一致。
- 访问控制：无 `workhours:view` 的用户看不到工时菜单，直接访问 `/work-hours` 返回 403；其余业务同理。
- 权限管理：管理员可给人员分配业务+操作权限，保存后无需重新登录即生效（缓存失效）。
- 通知权限：仅拥有 `workhours:notify` 的用户可发送通知。
- 多数据源：旧 JdbcTemplate 走 `master`；权限管理走 `auth`；`@DS` 可在新业务中切换。
- 新业务接入：按模板新增业务无需改动框架层代码。

## 11. 非目标（本期不做）

- 不把工时看板迁移到 MyBatis-Plus。
- 不拆分 `DashboardView.vue` 内部逻辑。
- 不做数据行级权限（部门/人员范围），作为二期候选。
- 不做微服务拆分、不做 MQ/缓存中间件引入。
- 不引入 Spring Security、不引入新的前端 UI 框架。
- 不实现多语言与明暗主题。
