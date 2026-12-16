# 多业务 BI 平台重构实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在 `xh-bi` 项目内把单业务工时看板升级为多业务 BI 门户：后端包改名 `com.xh.bi`、接入动态多数据源与 MyBatis-Plus、新增基于 Sa-Token 的业务+操作级权限体系；前端改为门户布局、按权限展示业务看板；原工时看板逻辑与接口保持不变。

**Architecture:** 模块化单体：单 Spring Boot 应用 + 单 Vue SPA。后端按 `framework / system / workhours / {biz}` 分包，`middle` 数据源 `master`（ERP 只读）承载原 JdbcTemplate，`auth` 为新增可写权限库；新业务用 MyBatis-Plus + `@DS` 路由。前端 `PortalLayout` 左侧分组菜单由静态路由表 `meta.sidebar` + `meta.permission` 过滤生成，公共 BI 组件放 `components/bi/`，业务代码放 `business/{biz}/`。

**Tech Stack:** Spring Boot 4.1.3 / Java 17 / Sa-Token 1.46.0 / MyBatis-Plus 3.5.18 / dynamic-datasource-spring-boot4-starter 4.6.0 / MySQL 8；Vue 3.5 / TypeScript 5.9 / Vite 7 / Naive UI 2.45 / Pinia 3 / Vue Router 4 / ECharts 5 / xlsx / dayjs。

**Spec:** `docs/superpowers/specs/2026-12-14-multi-business-bi-design.md`

## Global Constraints

- 后端包名统一为 `com.xh.bi`；原 `com.xh.whanalysis` 不保留。
- 服务名 / 构件名保持 `wh-analysis`，jar 名与 systemd 路径不变。
- 原工时看板接口路径不变：`GET /analysis/overview`、`POST /notify/send`、`GET /auth/*`、`GET /system/ping`、`GET /system/db-check`；`AnalysisService/AnalysisRepository/OverviewResponse` 逻辑不改。
- 原 JdbcTemplate 代码保持 JdbcTemplate，不迁移到 MyBatis-Plus。
- 新业务 CRUD 用 MyBatis-Plus；复杂 SQL 用 XML，放 `backend/src/main/resources/mapper/{biz}/`。
- 多数据源统一用 `dynamic-datasource-spring-boot4-starter:4.6.0`；`primary: master`，`master` 只读，`auth` 可写。
- 权限体系只用 Sa-Token（`StpInterface` + `@SaCheckPermission`），不引入 Spring Security。
- 权限码固定：`workhours:view/export/notify`、`hr:view/export`、`attendance:view/export`、`sales:view/export`、`order:view/export`、`system:access:manage`、`system:admin`。
- 前端只用现有栈（Vue 3 + Naive UI + daisyUI），不引入 Element Plus、不新增 UI 框架。
- 所有数据库连接信息外置：仓库内 yml 只允许环境变量与本地占位默认值；不得写入真实 IP/账号/密码；回复与日志不得回显密码。
- `db/upgrade/*.sql` 由代理编写、**用户本人执行**；执行前不得假设表已存在。
- 新增依赖版本统一写在 `backend/pom.xml` 的 `<properties>`。
- 本期不做：行级权限、多语言、明暗主题、微服务、MQ/缓存中间件、后端 Excel 依赖。

---

## 目标文件结构

```
backend/src/main/java/com/xh/bi/
├── BiApplication.java
├── framework/{common,config,security,util}/
├── system/auth/{controller,service,dto}/
├── system/access/{controller,service,mapper,entity,dto}/
├── workhours/dashboard/...
├── workhours/notify/...
└── hr/{controller,service,dto}/          # 仅模板

backend/src/main/resources/mapper/{system,hr,attendance,sales,order}/

frontend/src/
├── api/{http,token,auth,system,access}.ts
├── layouts/{PortalLayout,PageHeader}.vue
├── components/bi/{ChartPanel,DataAsOfBadge,EChart,KpiCard}.vue
├── business/workhours/{views,api,types}/
├── business/hr/views/
├── views/{portal,system,auth,error}/
├── router/index.ts
└── stores/{auth,filters}.ts
```

> 说明：Spec 中 `@MapperScan("com.xh.bi.**.mapper")` 的通配写法在 MyBatis `MapperScan` 中不生效，本计划改为 `@MapperScan(basePackages = "com.xh.bi", annotationClass = Mapper.class)` 并要求每个 Mapper 标注 `@Mapper`（等价效果，且不会误扫未来业务接口）。

---

### Task 0: Git 基线（仓库当前不是 git 仓库）

**Files:**
- Create: `.git/`（仅初始化，无源码改动）

**Interfaces:**
- Consumes: 无
- Produces: 可回滚的基线提交，后续每个 Task 用 `git commit` 作为检查点

- [ ] **Step 1: 初始化仓库并提交基线**

```bash
cd /d/workSpace/qoderSpace2/xh-bi
git init
git add -A
git commit -m "chore: baseline before multi-business BI refactor"
```

- [ ] **Step 2: 确认工作区干净**

Run: `git status --short`
Expected: 无输出

---

### Task 1: P0 — 接入 dynamic-datasource 并改为多数据源配置

**Files:**
- Modify: `backend/pom.xml`
- Modify: `backend/src/main/resources/application.yml`
- Modify: `backend/src/main/resources/application-prod.yml`
- Modify: `backend/src/main/resources/application-test.yml`
- Test: `backend/src/test/java/com/xh/whanalysis/config/DynamicDataSourceSmokeTest.java`

**Interfaces:**
- Consumes: 现有 Spring Boot 4.1.3 工程
- Produces: 数据源名 `master`（primary，只读）与 `auth`（可写）；后续 Task 的 `@DS("auth")` / `@DS("master")` 直接可用

- [ ] **Step 1: 在 `pom.xml` 增加版本属性与依赖**

`<properties>` 内追加：

```xml
<dynamic-datasource.version>4.6.0</dynamic-datasource.version>
```

`<dependencies>` 内追加（放在 mybatis-plus 依赖之后）：

```xml
<dependency>
    <groupId>com.baomidou</groupId>
    <artifactId>dynamic-datasource-spring-boot4-starter</artifactId>
    <version>${dynamic-datasource.version}</version>
</dependency>
```

Run: `curl -s https://repo1.maven.org/maven2/com/baomidou/dynamic-datasource-spring-boot4-starter/maven-metadata.xml | grep -o '<release>[^<]*'`
Expected: 已确认 `<release>4.6.0`（2026-12-14 核实）。

- [ ] **Step 2: 改写 `application.yml` 的 `spring.datasource` 段**

删除原 `spring.datasource.hikari` 段，替换为：

```yaml
spring:
  application:
    name: wh-analysis
  profiles:
    active: ${SPRING_PROFILES_ACTIVE:dev}
  datasource:
    dynamic:
      primary: master
      strict: false
      datasource:
        master:
          url: ${DB_URL:jdbc:mysql://127.0.0.1:3306/wh_analysis?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true&connectTimeout=1000&socketTimeout=1000}
          username: ${DB_USER:}
          password: ${DB_PASSWORD:}
          hikari:
            read-only: true
            connection-timeout: 5000
            initialization-fail-timeout: -1
        auth:
          url: ${AUTH_DB_URL:jdbc:mysql://127.0.0.1:3306/auth_db?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true&connectTimeout=1000&socketTimeout=1000}
          username: ${AUTH_DB_USER:}
          password: ${AUTH_DB_PASSWORD:}
          hikari:
            connection-timeout: 5000
            initialization-fail-timeout: -1
  jackson:
    time-zone: Asia/Shanghai
  lifecycle:
    timeout-per-shutdown-phase: 20s
```

保留文件中 `mybatis-plus`、`management`、`notify`、`logging`、`sa-token` 各段不动。

- [ ] **Step 3: 改写 `application-prod.yml` 数据源段**

替换 `spring:` 下的 `datasource` 段（`server` 与 `logging/notify` 保留，logging 包名在 Task 2 改）：

```yaml
spring:
  datasource:
    dynamic:
      datasource:
        master:
          url: ${DB_URL}
          username: ${DB_USER}
          password: ${DB_PASSWORD:}
          hikari:
            pool-name: wh-analysis-prod-pool
            maximum-pool-size: 20
            minimum-idle: 5
            read-only: true
        auth:
          url: ${AUTH_DB_URL}
          username: ${AUTH_DB_USER}
          password: ${AUTH_DB_PASSWORD:}
          hikari:
            pool-name: wh-auth-prod-pool
            maximum-pool-size: 10
            minimum-idle: 2
```

- [ ] **Step 4: 改写 `application-test.yml`**

```yaml
spring:
  datasource:
    dynamic:
      datasource:
        master:
          url: ${DB_URL:jdbc:mysql://IP:3306/ai_db?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true}
          username: ${DB_USER:user}
          password: ${DB_PASSWORD:pwd}
          hikari:
            pool-name: wh-analysis-test-pool
            maximum-pool-size: 6
            minimum-idle: 1
            read-only: true
        auth:
          url: ${AUTH_DB_URL:jdbc:mysql://IP:3306/auth_db?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true}
          username: ${AUTH_DB_USER:user}
          password: ${AUTH_DB_PASSWORD:pwd}
          hikari:
            pool-name: wh-auth-test-pool
            maximum-pool-size: 4
            minimum-idle: 1

logging:
  level:
    com.xh.whanalysis: info
```

- [ ] **Step 5: 写冒烟测试**

```java
package com.xh.whanalysis.config;

import com.baomidou.dynamic.datasource.DynamicRoutingDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class DynamicDataSourceSmokeTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void registersMasterAndAuthDataSources() {
        DynamicRoutingDataSource routing = (DynamicRoutingDataSource) dataSource;
        assertTrue(routing.getDataSources().containsKey("master"));
        assertTrue(routing.getDataSources().containsKey("auth"));
    }
}
```

- [ ] **Step 6: 运行后端测试**

Run: `cd backend && mvn -q test`
Expected: BUILD SUCCESS；`DynamicDataSourceSmokeTest` 通过；无数据库连接也能完成上下文启动。

- [ ] **Step 7: 提交**

```bash
git add backend/pom.xml backend/src/main/resources backend/src/test/java/com/xh/whanalysis/config
git commit -m "feat: add dynamic datasource with master and auth routing"
```

---

### Task 2: P1 — 后端包重构为 `com.xh.bi`

**Files:**
- Rename/Move: `backend/src/main/java/com/xh/whanalysis/**` → `backend/src/main/java/com/xh/bi/**`
- Rename/Move: `backend/src/test/java/com/xh/whanalysis/**` → `backend/src/test/java/com/xh/bi/**`
- Modify: `backend/src/main/resources/application-prod.yml:30-32`
- Modify: `backend/src/main/resources/application-test.yml`（logging 包名）

**Interfaces:**
- Consumes: Task 1 的多数据源配置
- Produces: 包路径 `com.xh.bi.framework.common.ApiResponse` / `com.xh.bi.framework.common.BizException` / `com.xh.bi.system.auth.AuthService` / `com.xh.bi.workhours.dashboard.AnalysisService` / `com.xh.bi.workhours.notify.NotifyService` / `com.xh.bi.BiApplication`；后续所有新代码只依赖这些新路径

- [ ] **Step 1: 建目标目录并移动主代码**

```bash
cd backend/src/main/java
mkdir -p com/xh/bi/framework/common com/xh/bi/framework/config com/xh/bi/framework/security com/xh/bi/framework/util \
         com/xh/bi/system/auth/dto \
         com/xh/bi/workhours/dashboard/dto com/xh/bi/workhours/notify/dto
mv com/xh/whanalysis/common/*.java com/xh/bi/framework/common/
mv com/xh/whanalysis/config/*.java com/xh/bi/framework/config/
mv com/xh/whanalysis/auth/*.java com/xh/bi/system/auth/
mv com/xh/whanalysis/auth/dto/*.java com/xh/bi/system/auth/dto/
mv com/xh/whanalysis/analysis/dto/*.java com/xh/bi/workhours/dashboard/dto/
mv com/xh/whanalysis/analysis/*.java com/xh/bi/workhours/dashboard/
mv com/xh/whanalysis/notify/dto/*.java com/xh/bi/workhours/notify/dto/
mv com/xh/whanalysis/notify/*.java com/xh/bi/workhours/notify/
mv com/xh/whanalysis/system/SystemController.java com/xh/bi/system/
mv com/xh/whanalysis/WhAnalysisApplication.java com/xh/bi/BiApplication.java
rm -rf com/xh/whanalysis
```

- [ ] **Step 2: 批量改包名（注意先长后短）**

```bash
cd backend/src/main/java
find com/xh/bi -name '*.java' -print0 | xargs -0 perl -pi -e 's/com\.xh\.whanalysis\.analysis\.dto/com.xh.bi.workhours.dashboard.dto/g; s/com\.xh\.whanalysis\.analysis/com.xh.bi.workhours.dashboard/g; s/com\.xh\.whanalysis\.notify\.dto/com.xh.bi.workhours.notify.dto/g; s/com\.xh\.whanalysis\.notify/com.xh.bi.workhours.notify/g; s/com\.xh\.whanalysis\.auth/com.xh.bi.system.auth/g; s/com\.xh\.whanalysis\.common/com.xh.bi.framework.common/g; s/com\.xh\.whanalysis\.config/com.xh.bi.framework.config/g; s/com\.xh\.whanalysis/com.xh.bi/g'
perl -pi -e 's/class WhAnalysisApplication/class BiApplication/g' com/xh/bi/BiApplication.java
```

- [ ] **Step 3: 移动并改测试包**

```bash
cd backend/src/test/java
mkdir -p com/xh/bi/framework/config com/xh/bi/workhours/dashboard com/xh/bi/workhours/notify
mv com/xh/whanalysis/analysis/*.java com/xh/bi/workhours/dashboard/
mv com/xh/whanalysis/notify/*.java com/xh/bi/workhours/notify/
mv com/xh/whanalysis/config/*.java com/xh/bi/framework/config/
mv com/xh/whanalysis/WhAnalysisApplicationTests.java com/xh/bi/BiApplicationTests.java
rm -rf com/xh/whanalysis
find com/xh/bi -name '*.java' -print0 | xargs -0 perl -pi -e 's/com\.xh\.whanalysis\.analysis/com.xh.bi.workhours.dashboard/g; s/com\.xh\.whanalysis\.notify/com.xh.bi.workhours.notify/g; s/com\.xh\.whanalysis\.config/com.xh.bi.framework.config/g; s/com\.xh\.whanalysis/com.xh.bi/g'
perl -pi -e 's/class WhAnalysisApplicationTests/class BiApplicationTests/g' com/xh/bi/BiApplicationTests.java
```

- [ ] **Step 4: 更新 yml 中的日志包名**

```bash
cd backend/src/main/resources
perl -pi -e 's/com\.xh\.whanalysis/com.xh.bi/g' application-prod.yml application-test.yml
```

- [ ] **Step 5: 检查残留引用**

Run: `grep -rn "com.xh.whanalysis\|WhAnalysisApplication" backend/src backend/pom.xml`
Expected: 无输出（`pom.xml` 的 artifactId `wh-analysis` 不受影响）。

- [ ] **Step 6: 跑全量测试**

Run: `cd backend && mvn -q test`
Expected: BUILD SUCCESS；`AnalysisServiceTest`、`AnalysisRepositoryTest`、`NotifyServiceTest`、`BiApplicationTests`、`DynamicDataSourceSmokeTest` 全部通过。

- [ ] **Step 7: 提交**

```bash
git add -A backend/src
git commit -m "refactor: rename backend package to com.xh.bi with business layout"
```

---

### Task 3: P2 — auth_db 脚本、实体、Mapper 与 MyBatis-Plus 扫描

**Files:**
- Create: `db/upgrade/2026-12-14-bi-auth.sql`
- Create: `db/upgrade/2026-12-14-bi-auth-bootstrap-admin.sql.example`
- Create: `backend/src/main/java/com/xh/bi/system/access/entity/BiBusiness.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/entity/BiPermission.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/entity/BiUserPermission.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/mapper/BiBusinessMapper.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/mapper/BiPermissionMapper.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/mapper/BiUserPermissionMapper.java`
- Create: `backend/src/main/resources/mapper/{system,hr,attendance,sales,order}/.gitkeep`
- Modify: `backend/src/main/java/com/xh/bi/BiApplication.java`
- Modify: `backend/src/main/resources/application.yml`（`mybatis-plus.mapper-locations`）
- Test: `backend/src/test/java/com/xh/bi/system/access/MapperScanSmokeTest.java`

**Interfaces:**
- Consumes: `master`/`auth` 数据源
- Produces: 实体类 `BiBusiness/BiPermission/BiUserPermission`（含 getter/setter）；Mapper `BiBusinessMapper/BiPermissionMapper/BiUserPermissionMapper extends BaseMapper<T>`；`BiUserPermissionMapper` 后续在 Task 6 追加两个自定义方法

- [ ] **Step 1: 写 DDL + 种子脚本（用户执行）**

`db/upgrade/2026-12-14-bi-auth.sql`：

```sql
-- 多业务 BI 权限库初始化（MySQL 8）
-- 执行：mysql -h <host> -P <port> -u <user> -p <auth_db> < 2026-12-14-bi-auth.sql
-- 可重复执行：IF NOT EXISTS + ON DUPLICATE KEY UPDATE

CREATE TABLE IF NOT EXISTS bi_business (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  code        VARCHAR(50)  NOT NULL COMMENT '业务编码，如 workhours',
  name        VARCHAR(100) NOT NULL COMMENT '业务名称',
  icon        VARCHAR(50)  NULL,
  sort        INT          NOT NULL DEFAULT 0,
  status      TINYINT      NOT NULL DEFAULT 0 COMMENT '0启用 1停用',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_bi_business_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='BI 业务目录';

CREATE TABLE IF NOT EXISTS bi_permission (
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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='BI 权限目录';

CREATE TABLE IF NOT EXISTS bi_user_permission (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  emp_no          VARCHAR(50)  NOT NULL,
  emp_name        VARCHAR(100) NULL COMMENT '授权时的人员姓名，用于管理页展示',
  permission_code VARCHAR(100) NOT NULL,
  granted_by      VARCHAR(50)  NULL,
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_bi_user_permission (emp_no, permission_code),
  KEY idx_bi_user_permission_emp (emp_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人员 BI 权限授权';

INSERT INTO bi_business (code, name, icon, sort, status) VALUES
  ('workhours', '工时分析', 'clock', 10, 0),
  ('hr', '人事分析', 'users', 20, 0),
  ('attendance', '考勤分析', 'calendar', 30, 0),
  ('sales', '销售分析', 'chart', 40, 0),
  ('order', '订单分析', 'file', 50, 0),
  ('system', '系统管理', 'settings', 90, 0)
ON DUPLICATE KEY UPDATE name = VALUES(name), icon = VALUES(icon), sort = VALUES(sort), status = VALUES(status);

INSERT INTO bi_permission (biz_code, code, name, category, sort, status) VALUES
  ('workhours', 'workhours:view', '查看工时看板', 'menu', 10, 0),
  ('workhours', 'workhours:export', '导出工时数据', 'action', 20, 0),
  ('workhours', 'workhours:notify', '发送工时提醒', 'action', 30, 0),
  ('hr', 'hr:view', '查看人事看板', 'menu', 10, 0),
  ('hr', 'hr:export', '导出人事数据', 'action', 20, 0),
  ('attendance', 'attendance:view', '查看考勤看板', 'menu', 10, 0),
  ('attendance', 'attendance:export', '导出考勤数据', 'action', 20, 0),
  ('sales', 'sales:view', '查看销售看板', 'menu', 10, 0),
  ('sales', 'sales:export', '导出销售数据', 'action', 20, 0),
  ('order', 'order:view', '查看订单看板', 'menu', 10, 0),
  ('order', 'order:export', '导出订单数据', 'action', 20, 0),
  ('system', 'system:access:manage', '权限分配管理', 'menu', 10, 0),
  ('system', 'system:admin', '超级管理员', 'action', 99, 0)
ON DUPLICATE KEY UPDATE biz_code = VALUES(biz_code), name = VALUES(name), category = VALUES(category), sort = VALUES(sort), status = VALUES(status);
```

`db/upgrade/2026-12-14-bi-auth-bootstrap-admin.sql.example`（复制为 `.sql`、填写工号后由用户执行）：

```sql
-- 首个超级管理员授权。复制本文件为 2026-12-14-bi-auth-bootstrap-admin.sql，
-- 将 ADMIN_EMP_NO 与 ADMIN_NAME 替换为真实值后在 auth_db 执行。
INSERT INTO bi_user_permission (emp_no, emp_name, permission_code, granted_by)
VALUES ('ADMIN_EMP_NO', 'ADMIN_NAME', 'system:admin', 'bootstrap')
ON DUPLICATE KEY UPDATE emp_name = VALUES(emp_name);
```

> 原「工时填报数据分析管理员」角色人员不再自动映射；由 `system:admin` 管理员在权限分配页补授 `workhours:notify`。

- [ ] **Step 2: 写实体类**

`BiBusiness.java`：

```java
package com.xh.bi.system.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("bi_business")
public class BiBusiness {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String code;
    private String name;
    private String icon;
    private Integer sort;
    private Integer status;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getIcon() { return icon; }
    public void setIcon(String icon) { this.icon = icon; }
    public Integer getSort() { return sort; }
    public void setSort(Integer sort) { this.sort = sort; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
}
```

`BiPermission.java`：

```java
package com.xh.bi.system.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("bi_permission")
public class BiPermission {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String bizCode;
    private String code;
    private String name;
    private String category;
    private Integer sort;
    private Integer status;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getBizCode() { return bizCode; }
    public void setBizCode(String bizCode) { this.bizCode = bizCode; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public Integer getSort() { return sort; }
    public void setSort(Integer sort) { this.sort = sort; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
}
```

`BiUserPermission.java`：

```java
package com.xh.bi.system.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("bi_user_permission")
public class BiUserPermission {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String empNo;
    private String empName;
    private String permissionCode;
    private String grantedBy;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getEmpNo() { return empNo; }
    public void setEmpNo(String empNo) { this.empNo = empNo; }
    public String getEmpName() { return empName; }
    public void setEmpName(String empName) { this.empName = empName; }
    public String getPermissionCode() { return permissionCode; }
    public void setPermissionCode(String permissionCode) { this.permissionCode = permissionCode; }
    public String getGrantedBy() { return grantedBy; }
    public void setGrantedBy(String grantedBy) { this.grantedBy = grantedBy; }
}
```

- [ ] **Step 3: 写 Mapper 接口（先只有 BaseMapper 能力）**

```java
package com.xh.bi.system.access.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xh.bi.system.access.entity.BiBusiness;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface BiBusinessMapper extends BaseMapper<BiBusiness> {
}
```

```java
package com.xh.bi.system.access.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xh.bi.system.access.entity.BiPermission;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface BiPermissionMapper extends BaseMapper<BiPermission> {
}
```

```java
package com.xh.bi.system.access.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xh.bi.system.access.entity.BiUserPermission;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface BiUserPermissionMapper extends BaseMapper<BiUserPermission> {
}
```

- [ ] **Step 4: 注册 Mapper 扫描与 XML 位置**

`BiApplication.java` 改为：

```java
package com.xh.bi;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@MapperScan(basePackages = "com.xh.bi", annotationClass = Mapper.class)
@SpringBootApplication
public class BiApplication {

    public static void main(String[] args) {
        SpringApplication.run(BiApplication.class, args);
    }
}
```

`application.yml` 的 `mybatis-plus` 段改为：

```yaml
mybatis-plus:
  mapper-locations: classpath*:mapper/**/*.xml
  configuration:
    map-underscore-to-camel-case: true
  global-config:
    banner: false
```

创建 XML 目录占位：

```bash
mkdir -p backend/src/main/resources/mapper/{system,hr,attendance,sales,order}
touch backend/src/main/resources/mapper/{system,hr,attendance,sales,order}/.gitkeep
```

- [ ] **Step 5: 写 Mapper 注入冒烟测试**

```java
package com.xh.bi.system.access;

import com.xh.bi.system.access.mapper.BiBusinessMapper;
import com.xh.bi.system.access.mapper.BiPermissionMapper;
import com.xh.bi.system.access.mapper.BiUserPermissionMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class MapperScanSmokeTest {

    @Autowired
    private BiBusinessMapper businessMapper;
    @Autowired
    private BiPermissionMapper permissionMapper;
    @Autowired
    private BiUserPermissionMapper userPermissionMapper;

    @Test
    void mappersAreRegistered() {
        assertNotNull(businessMapper);
        assertNotNull(permissionMapper);
        assertNotNull(userPermissionMapper);
    }
}
```

- [ ] **Step 6: 运行测试**

Run: `cd backend && mvn -q test`
Expected: BUILD SUCCESS；`MapperScanSmokeTest` 通过（不需要真实数据库连接）。

- [ ] **Step 7: 提交**

```bash
git add db/upgrade backend/src/main/java/com/xh/bi backend/src/main/resources backend/src/test/java/com/xh/bi
git commit -m "feat: add BI auth schema, entities and mapper scanning"
```

---

### Task 4: P2 — 权限查询缓存与 Sa-Token `StpInterface`

**Files:**
- Create: `backend/src/main/java/com/xh/bi/framework/security/PermissionCodes.java`
- Create: `backend/src/main/java/com/xh/bi/framework/security/StpInterfaceImpl.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/service/PermissionQueryService.java`
- Test: `backend/src/test/java/com/xh/bi/system/access/service/PermissionQueryServiceTest.java`
- Test: `backend/src/test/java/com/xh/bi/framework/security/StpInterfaceImplTest.java`

**Interfaces:**
- Consumes: `BiUserPermissionMapper`（Task 3）
- Produces:
  - `PermissionCodes`：`SYSTEM_ADMIN / SYSTEM_ACCESS_MANAGE`、`WORKHOURS_VIEW/EXPORT/NOTIFY`、`HR_VIEW/EXPORT`、`ATTENDANCE_VIEW/EXPORT`、`SALES_VIEW/EXPORT`、`ORDER_VIEW/EXPORT`
  - `PermissionQueryService.permissionsOf(String empNo): List<String>`（60s 缓存）
  - `PermissionQueryService.invalidate(String empNo): void`
  - `StpInterfaceImpl`（`system:admin` → 返回 `["*"]`）

- [ ] **Step 1: 写权限码常量**

```java
package com.xh.bi.framework.security;

public final class PermissionCodes {

    public static final String SYSTEM_ADMIN = "system:admin";
    public static final String SYSTEM_ACCESS_MANAGE = "system:access:manage";

    public static final String WORKHOURS_VIEW = "workhours:view";
    public static final String WORKHOURS_EXPORT = "workhours:export";
    public static final String WORKHOURS_NOTIFY = "workhours:notify";

    public static final String HR_VIEW = "hr:view";
    public static final String HR_EXPORT = "hr:export";
    public static final String ATTENDANCE_VIEW = "attendance:view";
    public static final String ATTENDANCE_EXPORT = "attendance:export";
    public static final String SALES_VIEW = "sales:view";
    public static final String SALES_EXPORT = "sales:export";
    public static final String ORDER_VIEW = "order:view";
    public static final String ORDER_EXPORT = "order:export";

    private PermissionCodes() {
    }
}
```

- [ ] **Step 2: 写带 60s 缓存的查询服务**

```java
package com.xh.bi.system.access.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xh.bi.system.access.entity.BiUserPermission;
import com.xh.bi.system.access.mapper.BiUserPermissionMapper;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@DS("auth")
public class PermissionQueryService {

    private static final Duration CACHE_TTL = Duration.ofSeconds(60);

    private final BiUserPermissionMapper mapper;
    private final Map<String, CachedPermissions> cache = new ConcurrentHashMap<>();

    public PermissionQueryService(BiUserPermissionMapper mapper) {
        this.mapper = mapper;
    }

    public List<String> permissionsOf(String empNo) {
        if (empNo == null || empNo.isBlank()) {
            return List.of();
        }
        Instant now = Instant.now();
        CachedPermissions cached = cache.get(empNo);
        if (cached != null && cached.expiresAt().isAfter(now)) {
            return cached.codes();
        }
        List<String> codes = mapper.selectList(
                new LambdaQueryWrapper<BiUserPermission>().eq(BiUserPermission::getEmpNo, empNo))
            .stream()
            .map(BiUserPermission::getPermissionCode)
            .distinct()
            .sorted()
            .toList();
        cache.put(empNo, new CachedPermissions(now.plus(CACHE_TTL), codes));
        return codes;
    }

    public void invalidate(String empNo) {
        if (empNo != null && !empNo.isBlank()) {
            cache.remove(empNo);
        }
    }

    private record CachedPermissions(Instant expiresAt, List<String> codes) {
    }
}
```

- [ ] **Step 3: 写 `StpInterface` 实现**

```java
package com.xh.bi.framework.security;

import cn.dev33.satoken.stp.StpInterface;
import com.xh.bi.system.access.service.PermissionQueryService;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class StpInterfaceImpl implements StpInterface {

    private final PermissionQueryService permissionQueryService;

    public StpInterfaceImpl(PermissionQueryService permissionQueryService) {
        this.permissionQueryService = permissionQueryService;
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        List<String> codes = permissionQueryService.permissionsOf(String.valueOf(loginId));
        if (codes.contains(PermissionCodes.SYSTEM_ADMIN)) {
            return List.of("*");
        }
        return codes;
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        return List.of();
    }
}
```

- [ ] **Step 4: 写查询服务测试**

```java
package com.xh.bi.system.access.service;

import com.xh.bi.system.access.entity.BiUserPermission;
import com.xh.bi.system.access.mapper.BiUserPermissionMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PermissionQueryServiceTest {

    @Mock
    private BiUserPermissionMapper mapper;

    private PermissionQueryService service;

    @BeforeEach
    void setUp() {
        service = new PermissionQueryService(mapper);
    }

    @Test
    void cachesPermissionsWithinTtl() {
        when(mapper.selectList(any())).thenReturn(List.of(
            permission("workhours:view"), permission("workhours:export")));

        assertEquals(List.of("workhours:export", "workhours:view"), service.permissionsOf("E001"));
        assertEquals(2, service.permissionsOf("E001").size());
        verify(mapper, times(1)).selectList(any());
    }

    @Test
    void invalidateForcesReload() {
        when(mapper.selectList(any())).thenReturn(List.of(permission("workhours:view")));

        service.permissionsOf("E001");
        service.invalidate("E001");
        service.permissionsOf("E001");
        verify(mapper, times(2)).selectList(any());
    }

    @Test
    void blankEmpNoReturnsEmptyWithoutQuery() {
        assertEquals(List.of(), service.permissionsOf(" "));
        verify(mapper, times(0)).selectList(any());
    }

    private BiUserPermission permission(String code) {
        BiUserPermission row = new BiUserPermission();
        row.setPermissionCode(code);
        return row;
    }
}
```

- [ ] **Step 5: 写 `StpInterface` 测试**

```java
package com.xh.bi.framework.security;

import com.xh.bi.system.access.service.PermissionQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StpInterfaceImplTest {

    @Mock
    private PermissionQueryService permissionQueryService;

    private StpInterfaceImpl stpInterface;

    @BeforeEach
    void setUp() {
        stpInterface = new StpInterfaceImpl(permissionQueryService);
    }

    @Test
    void systemAdminGetsWildcard() {
        when(permissionQueryService.permissionsOf("E001"))
            .thenReturn(List.of("workhours:view", "system:admin"));

        assertEquals(List.of("*"), stpInterface.getPermissionList("E001", "login"));
    }

    @Test
    void normalUserGetsGrantedCodes() {
        when(permissionQueryService.permissionsOf("E002"))
            .thenReturn(List.of("workhours:view", "workhours:export"));

        assertEquals(List.of("workhours:view", "workhours:export"),
            stpInterface.getPermissionList("E002", "login"));
    }
}
```

- [ ] **Step 6: 运行测试**

Run: `cd backend && mvn -q test`
Expected: BUILD SUCCESS；两个新测试类全部通过。

- [ ] **Step 7: 提交**

```bash
git add backend/src/main/java/com/xh/bi/framework/security backend/src/main/java/com/xh/bi/system/access/service backend/src/test/java/com/xh/bi
git commit -m "feat: load Sa-Token permissions from auth database with cache"
```

---

### Task 5: P2 — `/auth/me` 返回权限、403 处理、通知权限并入新体系

**Files:**
- Modify: `backend/src/main/java/com/xh/bi/system/auth/dto/UserInfo.java`
- Modify: `backend/src/main/java/com/xh/bi/system/auth/AuthService.java:94-117`
- Modify: `backend/src/main/java/com/xh/bi/framework/common/GlobalExceptionHandler.java`
- Test: `backend/src/test/java/com/xh/bi/framework/common/GlobalExceptionHandlerTest.java`

**Interfaces:**
- Consumes: `PermissionCodes`、`StpInterfaceImpl`（Task 4）
- Produces:
  - `UserInfo(String empNo, String name, String workStatus, List<String> permissions)`
  - `AuthService.currentUser()` 返回 `StpUtil.getPermissionList()`
  - `AuthService.canNotify()` 改为 `StpUtil.hasPermission("workhours:notify")`（签名的 `boolean canNotify()` 不变）
  - 无权限异常统一 403 + 业务提示

- [ ] **Step 1: 扩展 `UserInfo`**

```java
package com.xh.bi.system.auth.dto;

import java.util.List;

public record UserInfo(String empNo, String name, String workStatus, List<String> permissions) {
}
```

- [ ] **Step 2: 改 `AuthService`**

`currentUser()` 改为：

```java
public UserInfo currentUser() {
    StpUtil.checkLogin();
    SaSession session = StpUtil.getSession();
    return new UserInfo(
        StpUtil.getLoginIdAsString(),
        StrUtil.nullToEmpty(session.getString("name")),
        StrUtil.nullToEmpty(session.getString("workStatus")),
        StpUtil.getPermissionList());
}
```

`canNotify()` 整体替换为：

```java
/** 通知发送权限：新权限体系中的 workhours:notify（system:admin 通配覆盖） */
public boolean canNotify() {
    StpUtil.checkLogin();
    return StpUtil.hasPermission(PermissionCodes.WORKHOURS_NOTIFY);
}
```

同时：
- 删除常量 `NOTIFY_ROLE`；
- 增加 import `com.xh.bi.framework.security.PermissionCodes`；
- `AuthService` 的构造函数仍只注入 `JdbcTemplate`（登录逻辑不变）。

- [ ] **Step 3: 增加 403 异常处理**

`GlobalExceptionHandler` 增加 import `cn.dev33.satoken.exception.NotPermissionException`，并追加：

```java
@ExceptionHandler(NotPermissionException.class)
public ResponseEntity<ApiResponse<Void>> handleNotPermission(NotPermissionException e) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
            .body(ApiResponse.error(403, "无访问权限，请联系管理员开通"));
}
```

- [ ] **Step 4: 写 403 处理测试**

```java
package com.xh.bi.framework.common;

import cn.dev33.satoken.exception.NotPermissionException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GlobalExceptionHandlerTest {

    @Test
    void notPermissionMapsTo403() {
        var response = new GlobalExceptionHandler()
            .handleNotPermission(new NotPermissionException("workhours:view", "login"));

        assertEquals(403, response.getStatusCode().value());
        assertEquals(403, response.getBody().code());
        assertEquals("无访问权限，请联系管理员开通", response.getBody().msg());
    }
}
```

> 若 Sa-Token 1.46.0 的 `NotPermissionException` 构造函数签名不同，按实际构造器调整测试，但断言（HTTP 403 + `code=403` + 文案）不得放宽。

- [ ] **Step 5: 运行测试**

Run: `cd backend && mvn -q test`
Expected: BUILD SUCCESS；`NotifyServiceTest` 仍通过（其 mock 的是 `AuthService.canNotify()`）。

- [ ] **Step 6: 提交**

```bash
git add backend/src/main/java/com/xh/bi/system/auth backend/src/main/java/com/xh/bi/framework/common backend/src/test/java/com/xh/bi
git commit -m "feat: expose permissions in auth me and merge notify permission"
```

---

### Task 6: P2 — 权限管理接口（目录 / 已授权人员 / 保存 / 人员搜索）

**Files:**
- Create: `backend/src/main/java/com/xh/bi/system/access/dto/BusinessNode.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/dto/PermissionNode.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/dto/AuthorizedUser.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/dto/AuthorizedUserPage.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/dto/AuthorizedUserUpdate.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/dto/AuthorizedUserRow.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/dto/EmployeeOption.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/dto/EmployeeRow.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/mapper/EmployeeSearchMapper.java`
- Create: `backend/src/main/resources/mapper/system/BiUserPermissionMapper.xml`
- Create: `backend/src/main/resources/mapper/system/EmployeeSearchMapper.xml`
- Modify: `backend/src/main/java/com/xh/bi/system/access/mapper/BiUserPermissionMapper.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/service/AccessService.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/service/EmployeeSearchService.java`
- Create: `backend/src/main/java/com/xh/bi/system/access/controller/AccessController.java`
- Test: `backend/src/test/java/com/xh/bi/system/access/service/AccessServiceTest.java`

**Interfaces:**
- Consumes: Task 3 实体/Mapper、Task 4 `PermissionQueryService`、Task 5 `PermissionCodes`
- Produces（前端契约，Task 11 按此实现）：
  - `GET /system/access/catalog` → `BusinessNode[]`
  - `GET /system/access/employees?keyword=` → `EmployeeOption[]`
  - `GET /system/access/users?keyword=&page=&size=` → `AuthorizedUserPage{items,total}`
  - `GET /system/access/users/{empNo}/permissions` → `string[]`
  - `PUT /system/access/users/{empNo}/permissions`（body `{empName, permissions}`）→ `string[]`
  - `AccessService.saveUserPermissions(String empNo, AuthorizedUserUpdate body, String operator)`

- [ ] **Step 1: 写 DTO**

`BusinessNode.java`：

```java
package com.xh.bi.system.access.dto;

import java.util.List;

public record BusinessNode(String code, String name, int sort, int status, List<PermissionNode> permissions) {
}
```

`PermissionNode.java`：

```java
package com.xh.bi.system.access.dto;

public record PermissionNode(String code, String name, String category, int sort, int status) {
}
```

`AuthorizedUser.java`：

```java
package com.xh.bi.system.access.dto;

import java.util.List;

public record AuthorizedUser(String empNo, String empName, List<String> permissions) {
}
```

`AuthorizedUserPage.java`：

```java
package com.xh.bi.system.access.dto;

import java.util.List;

public record AuthorizedUserPage(List<AuthorizedUser> items, long total) {
}
```

`AuthorizedUserUpdate.java`：

```java
package com.xh.bi.system.access.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public record AuthorizedUserUpdate(String empName, @NotNull List<String> permissions) {
}
```

`AuthorizedUserRow.java`（MyBatis XML 结果映射用 POJO）：

```java
package com.xh.bi.system.access.dto;

public class AuthorizedUserRow {

    private String empNo;
    private String empName;
    private String codes;

    public String getEmpNo() { return empNo; }
    public void setEmpNo(String empNo) { this.empNo = empNo; }
    public String getEmpName() { return empName; }
    public void setEmpName(String empName) { this.empName = empName; }
    public String getCodes() { return codes; }
    public void setCodes(String codes) { this.codes = codes; }
}
```

`EmployeeOption.java`：

```java
package com.xh.bi.system.access.dto;

public record EmployeeOption(String empNo, String empName) {
}
```

`EmployeeRow.java`：

```java
package com.xh.bi.system.access.dto;

public class EmployeeRow {

    private String empNo;
    private String empName;

    public String getEmpNo() { return empNo; }
    public void setEmpNo(String empNo) { this.empNo = empNo; }
    public String getEmpName() { return empName; }
    public void setEmpName(String empName) { this.empName = empName; }
}
```

- [ ] **Step 2: 扩展 Mapper 接口与 XML**

`BiUserPermissionMapper.java` 追加：

```java
package com.xh.bi.system.access.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xh.bi.system.access.dto.AuthorizedUserRow;
import com.xh.bi.system.access.entity.BiUserPermission;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface BiUserPermissionMapper extends BaseMapper<BiUserPermission> {

    List<AuthorizedUserRow> selectAuthorizedUsers(@Param("keyword") String keyword,
                                                  @Param("offset") int offset,
                                                  @Param("size") int size);

    long countAuthorizedUsers(@Param("keyword") String keyword);
}
```

`backend/src/main/resources/mapper/system/BiUserPermissionMapper.xml`：

```xml
<?xml version="1.0" encoding="UTF-8" ?>
<!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN"
        "https://mybatis.org/dtd/mybatis-3-mapper.dtd">
<mapper namespace="com.xh.bi.system.access.mapper.BiUserPermissionMapper">

    <select id="selectAuthorizedUsers" resultType="com.xh.bi.system.access.dto.AuthorizedUserRow">
        SELECT emp_no AS empNo,
               MAX(emp_name) AS empName,
               GROUP_CONCAT(permission_code ORDER BY permission_code) AS codes
        FROM bi_user_permission
        <where>
            <if test="keyword != null and keyword != ''">
                (emp_no LIKE CONCAT('%', #{keyword}, '%') OR emp_name LIKE CONCAT('%', #{keyword}, '%'))
            </if>
        </where>
        GROUP BY emp_no
        ORDER BY emp_no
        LIMIT #{size} OFFSET #{offset}
    </select>

    <select id="countAuthorizedUsers" resultType="long">
        SELECT COUNT(DISTINCT emp_no)
        FROM bi_user_permission
        <where>
            <if test="keyword != null and keyword != ''">
                (emp_no LIKE CONCAT('%', #{keyword}, '%') OR emp_name LIKE CONCAT('%', #{keyword}, '%'))
            </if>
        </where>
    </select>

</mapper>
```

`EmployeeSearchMapper.java`：

```java
package com.xh.bi.system.access.mapper;

import com.xh.bi.system.access.dto.EmployeeRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface EmployeeSearchMapper {

    List<EmployeeRow> searchEmployees(@Param("keyword") String keyword);
}
```

`backend/src/main/resources/mapper/system/EmployeeSearchMapper.xml`：

```xml
<?xml version="1.0" encoding="UTF-8" ?>
<!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN"
        "https://mybatis.org/dtd/mybatis-3-mapper.dtd">
<mapper namespace="com.xh.bi.system.access.mapper.EmployeeSearchMapper">

    <select id="searchEmployees" resultType="com.xh.bi.system.access.dto.EmployeeRow">
        SELECT emp_no AS empNo, MAX(emp_name) AS empName
        FROM erp_st_emp_base_info
        WHERE work_status = '在职'
          AND (emp_no LIKE CONCAT('%', #{keyword}, '%') OR emp_name LIKE CONCAT('%', #{keyword}, '%'))
        GROUP BY emp_no
        ORDER BY emp_no
        LIMIT 20
    </select>

</mapper>
```

- [ ] **Step 3: 写服务层**

`EmployeeSearchService.java`（走 `master` 只读库）：

```java
package com.xh.bi.system.access.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.xh.bi.system.access.dto.EmployeeOption;
import com.xh.bi.system.access.mapper.EmployeeSearchMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class EmployeeSearchService {

    private final EmployeeSearchMapper mapper;

    public EmployeeSearchService(EmployeeSearchMapper mapper) {
        this.mapper = mapper;
    }

    @DS("master")
    public List<EmployeeOption> search(String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            return List.of();
        }
        return mapper.searchEmployees(kw).stream()
            .map(row -> new EmployeeOption(row.getEmpNo(), row.getEmpName()))
            .toList();
    }
}
```

`AccessService.java`：

```java
package com.xh.bi.system.access.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xh.bi.system.access.dto.AuthorizedUser;
import com.xh.bi.system.access.dto.AuthorizedUserPage;
import com.xh.bi.system.access.dto.AuthorizedUserUpdate;
import com.xh.bi.system.access.dto.BusinessNode;
import com.xh.bi.system.access.dto.PermissionNode;
import com.xh.bi.system.access.entity.BiBusiness;
import com.xh.bi.system.access.entity.BiPermission;
import com.xh.bi.system.access.entity.BiUserPermission;
import com.xh.bi.system.access.mapper.BiBusinessMapper;
import com.xh.bi.system.access.mapper.BiPermissionMapper;
import com.xh.bi.system.access.mapper.BiUserPermissionMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@DS("auth")
public class AccessService {

    private final BiBusinessMapper businessMapper;
    private final BiPermissionMapper permissionMapper;
    private final BiUserPermissionMapper userPermissionMapper;
    private final PermissionQueryService permissionQueryService;

    public AccessService(BiBusinessMapper businessMapper,
                         BiPermissionMapper permissionMapper,
                         BiUserPermissionMapper userPermissionMapper,
                         PermissionQueryService permissionQueryService) {
        this.businessMapper = businessMapper;
        this.permissionMapper = permissionMapper;
        this.userPermissionMapper = userPermissionMapper;
        this.permissionQueryService = permissionQueryService;
    }

    public List<BusinessNode> catalog() {
        List<BiBusiness> businesses = businessMapper.selectList(new LambdaQueryWrapper<BiBusiness>()
            .orderByAsc(BiBusiness::getSort)
            .orderByAsc(BiBusiness::getId));
        List<BiPermission> permissions = permissionMapper.selectList(new LambdaQueryWrapper<BiPermission>()
            .orderByAsc(BiPermission::getBizCode)
            .orderByAsc(BiPermission::getSort));
        Map<String, List<BiPermission>> byBiz = permissions.stream()
            .collect(Collectors.groupingBy(BiPermission::getBizCode));
        return businesses.stream()
            .map(biz -> new BusinessNode(
                biz.getCode(),
                biz.getName(),
                biz.getSort() == null ? 0 : biz.getSort(),
                biz.getStatus() == null ? 0 : biz.getStatus(),
                byBiz.getOrDefault(biz.getCode(), List.of()).stream()
                    .map(p -> new PermissionNode(
                        p.getCode(),
                        p.getName(),
                        p.getCategory(),
                        p.getSort() == null ? 0 : p.getSort(),
                        p.getStatus() == null ? 0 : p.getStatus()))
                    .toList()))
            .toList();
    }

    public AuthorizedUserPage authorizedUsers(String keyword, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String kw = keyword == null ? "" : keyword.trim();
        long total = userPermissionMapper.countAuthorizedUsers(kw);
        List<AuthorizedUser> items = userPermissionMapper
            .selectAuthorizedUsers(kw, (safePage - 1) * safeSize, safeSize)
            .stream()
            .map(row -> new AuthorizedUser(
                row.getEmpNo(),
                row.getEmpName(),
                Arrays.stream(row.getCodes().split(","))
                    .filter(code -> !code.isBlank())
                    .sorted()
                    .toList()))
            .toList();
        return new AuthorizedUserPage(items, total);
    }

    public List<String> permissionsOf(String empNo) {
        return permissionQueryService.permissionsOf(empNo);
    }

    @Transactional(rollbackFor = Exception.class)
    public List<String> saveUserPermissions(String empNo, AuthorizedUserUpdate body, String operator) {
        List<String> requested = body.permissions() == null ? List.of() : body.permissions();
        Set<String> enabledCodes = permissionMapper.selectList(new LambdaQueryWrapper<BiPermission>()
                .eq(BiPermission::getStatus, 0)
                .in(!requested.isEmpty(), BiPermission::getCode, requested))
            .stream()
            .map(BiPermission::getCode)
            .collect(Collectors.toSet());
        List<String> codes = requested.stream()
            .filter(enabledCodes::contains)
            .distinct()
            .sorted()
            .toList();

        userPermissionMapper.delete(new LambdaQueryWrapper<BiUserPermission>()
            .eq(BiUserPermission::getEmpNo, empNo));
        for (String code : codes) {
            BiUserPermission row = new BiUserPermission();
            row.setEmpNo(empNo);
            row.setEmpName(body.empName());
            row.setPermissionCode(code);
            row.setGrantedBy(operator);
            userPermissionMapper.insert(row);
        }
        permissionQueryService.invalidate(empNo);
        return codes;
    }
}
```

- [ ] **Step 4: 写 Controller**

```java
package com.xh.bi.system.access.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.xh.bi.framework.common.ApiResponse;
import com.xh.bi.framework.security.PermissionCodes;
import com.xh.bi.system.access.dto.AuthorizedUserPage;
import com.xh.bi.system.access.dto.AuthorizedUserUpdate;
import com.xh.bi.system.access.dto.BusinessNode;
import com.xh.bi.system.access.dto.EmployeeOption;
import com.xh.bi.system.access.service.AccessService;
import com.xh.bi.system.access.service.EmployeeSearchService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/system/access")
public class AccessController {

    private final AccessService accessService;
    private final EmployeeSearchService employeeSearchService;

    public AccessController(AccessService accessService, EmployeeSearchService employeeSearchService) {
        this.accessService = accessService;
        this.employeeSearchService = employeeSearchService;
    }

    @GetMapping("/catalog")
    @SaCheckPermission(PermissionCodes.SYSTEM_ACCESS_MANAGE)
    public ApiResponse<List<BusinessNode>> catalog() {
        return ApiResponse.ok(accessService.catalog());
    }

    @GetMapping("/employees")
    @SaCheckPermission(PermissionCodes.SYSTEM_ACCESS_MANAGE)
    public ApiResponse<List<EmployeeOption>> employees(@RequestParam(defaultValue = "") String keyword) {
        return ApiResponse.ok(employeeSearchService.search(keyword));
    }

    @GetMapping("/users")
    @SaCheckPermission(PermissionCodes.SYSTEM_ACCESS_MANAGE)
    public ApiResponse<AuthorizedUserPage> users(
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(accessService.authorizedUsers(keyword, page, size));
    }

    @GetMapping("/users/{empNo}/permissions")
    @SaCheckPermission(PermissionCodes.SYSTEM_ACCESS_MANAGE)
    public ApiResponse<List<String>> permissionsOf(@PathVariable String empNo) {
        return ApiResponse.ok(accessService.permissionsOf(empNo));
    }

    @PutMapping("/users/{empNo}/permissions")
    @SaCheckPermission(PermissionCodes.SYSTEM_ACCESS_MANAGE)
    public ApiResponse<List<String>> savePermissions(
            @PathVariable String empNo,
            @RequestBody @Valid AuthorizedUserUpdate body) {
        return ApiResponse.ok(accessService.saveUserPermissions(empNo, body, StpUtil.getLoginIdAsString()));
    }
}
```

- [ ] **Step 5: 写服务测试（不连数据库）**

```java
package com.xh.bi.system.access.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.xh.bi.system.access.dto.AuthorizedUserUpdate;
import com.xh.bi.system.access.entity.BiPermission;
import com.xh.bi.system.access.entity.BiUserPermission;
import com.xh.bi.system.access.mapper.BiBusinessMapper;
import com.xh.bi.system.access.mapper.BiPermissionMapper;
import com.xh.bi.system.access.mapper.BiUserPermissionMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccessServiceTest {

    @Mock
    private BiBusinessMapper businessMapper;
    @Mock
    private BiPermissionMapper permissionMapper;
    @Mock
    private BiUserPermissionMapper userPermissionMapper;
    @Mock
    private PermissionQueryService permissionQueryService;

    private AccessService service;

    @BeforeEach
    void setUp() {
        service = new AccessService(businessMapper, permissionMapper, userPermissionMapper, permissionQueryService);
    }

    @Test
    void saveFiltersUnknownCodesAndInvalidatesCache() {
        when(permissionMapper.selectList(any(Wrapper.class))).thenReturn(List.of(permission("workhours:view")));

        List<String> saved = service.saveUserPermissions(
            "E001",
            new AuthorizedUserUpdate("张三", List.of("workhours:view", "not:exists")),
            "admin");

        assertEquals(List.of("workhours:view"), saved);
        verify(userPermissionMapper).delete(any(Wrapper.class));
        ArgumentCaptor<BiUserPermission> captor = ArgumentCaptor.forClass(BiUserPermission.class);
        verify(userPermissionMapper).insert(captor.capture());
        assertEquals("workhours:view", captor.getValue().getPermissionCode());
        assertEquals("E001", captor.getValue().getEmpNo());
        assertEquals("张三", captor.getValue().getEmpName());
        assertEquals("admin", captor.getValue().getGrantedBy());
        verify(permissionQueryService).invalidate("E001");
    }

    @Test
    void saveEmptyPermissionListDeletesAll() {
        when(permissionMapper.selectList(any(Wrapper.class))).thenReturn(List.of());

        List<String> saved = service.saveUserPermissions("E001", new AuthorizedUserUpdate(null, List.of()), "admin");

        assertEquals(List.of(), saved);
        verify(userPermissionMapper).delete(any(Wrapper.class));
        verify(userPermissionMapper, times(0)).insert(any(BiUserPermission.class));
        verify(permissionQueryService).invalidate("E001");
    }

    private BiPermission permission(String code) {
        BiPermission row = new BiPermission();
        row.setCode(code);
        return row;
    }
}
```

- [ ] **Step 6: 运行测试**

Run: `cd backend && mvn -q test`
Expected: BUILD SUCCESS；`AccessServiceTest` 通过。

- [ ] **Step 7: 提交**

```bash
git add backend/src/main/java/com/xh/bi/system/access backend/src/main/resources/mapper/system backend/src/test/java/com/xh/bi/system/access
git commit -m "feat: add permission management APIs and employee search"
```

---

### Task 7: P3 — 前端文件迁移（只改路径，不改工时逻辑）

**Files:**
- Move: `frontend/src/views/DashboardView.vue` → `frontend/src/business/workhours/views/DashboardView.vue`
- Move: `frontend/src/api/analysis.ts`、`api/notify.ts` → `frontend/src/business/workhours/api/`
- Move: `frontend/src/types/analysis.ts` → `frontend/src/business/workhours/types/`
- Move: `frontend/src/views/LoginView.vue` → `frontend/src/views/auth/LoginView.vue`
- Move: `frontend/src/components/{ChartPanel,DataAsOfBadge,EChart,KpiCard}.vue` → `frontend/src/components/bi/`
- Modify: `frontend/src/business/workhours/views/DashboardView.vue:1-47`（import 路径）
- Modify: `frontend/src/views/auth/LoginView.vue:1-7`（import 路径）
- Modify: `frontend/src/router/index.ts:2-3`（临时指向新路径，Task 9 再重写）

**Interfaces:**
- Consumes: 现有组件 API 不变
- Produces: `business/workhours/views/DashboardView.vue`、`components/bi/*`、`views/auth/LoginView.vue`；`stores/filters.ts` 保持共享不动

- [ ] **Step 1: 移动文件**

```bash
cd frontend/src
mkdir -p business/workhours/views business/workhours/api business/workhours/types components/bi views/auth
git mv views/DashboardView.vue business/workhours/views/DashboardView.vue
git mv api/analysis.ts business/workhours/api/analysis.ts
git mv api/notify.ts business/workhours/api/notify.ts
git mv types/analysis.ts business/workhours/types/analysis.ts
git mv views/LoginView.vue views/auth/LoginView.vue
git mv components/ChartPanel.vue components/bi/ChartPanel.vue
git mv components/DataAsOfBadge.vue components/bi/DataAsOfBadge.vue
git mv components/EChart.vue components/bi/EChart.vue
git mv components/KpiCard.vue components/bi/KpiCard.vue
```

- [ ] **Step 2: 改 DashboardView 的 import 路径**

把 `DashboardView.vue` 中第 29-47 行改为：

```ts
import ChartPanel from '../../components/bi/ChartPanel.vue'
import DataAsOfBadge from '../../components/bi/DataAsOfBadge.vue'
import EChart from '../../components/bi/EChart.vue'
import KpiCard from '../../components/bi/KpiCard.vue'
import { analysisApi } from '../api/analysis'
import { authApi } from '../../api/auth'
import { notifyApi } from '../api/notify'
import { systemApi } from '../../api/system'
import { clearAuth, getStoredUser } from '../../api/token'
import { useFilterStore } from '../../stores/filters'
import type {
  NeverReporter,
  OverviewResponse,
  PersonDay,
  PersonRow,
  ProjectAnomaly,
  ProjectAnomalyPerson,
  ProjectSummary,
} from '../types/analysis'
```

其余脚本、模板、样式一律不动。

- [ ] **Step 3: 修正迁移后的业务 API 文件 import**

`business/workhours/api/analysis.ts` 第 1-2 行改为：

```ts
import type { OverviewResponse } from '../types/analysis'
import { request } from '../../api/http'
```

`business/workhours/api/notify.ts` 第 1 行改为：

```ts
import { request } from '../../api/http'
```

- [ ] **Step 4: 改 LoginView 的 import 路径**

第 5-7 行改为：

```ts
import { authApi } from '../../api/auth'
import { setAuth } from '../../api/token'
import { useFilterStore } from '../../stores/filters'
```

- [ ] **Step 5: 更新 router 临时引用（保持可构建）**

`frontend/src/router/index.ts` 第 2-3 行改为：

```ts
import DashboardView from '../business/workhours/views/DashboardView.vue'
import LoginView from '../views/auth/LoginView.vue'
```

- [ ] **Step 6: 构建验证**

Run: `cd frontend && npm run build`
Expected: 构建成功，无 unresolved import。

- [ ] **Step 7: 提交**

```bash
git add -A frontend/src
git commit -m "refactor: move frontend files into business-oriented folders"
```

---

### Task 8: P3 — 前端权限 Store 与 `LoginUser.permissions`

**Files:**
- Modify: `frontend/src/api/auth.ts:14-18`
- Create: `frontend/src/stores/auth.ts`
- Test: `frontend/tests/auth-store.browser.js`

**Interfaces:**
- Consumes: `GET /auth/me`（Task 5 返回 `permissions`）
- Produces:
  - `LoginUser { empNo, name, workStatus, permissions: string[] }`
  - `useAuthStore()`：`user`、`permissions`、`hasPermission(code: string): boolean`、`loadUser(force?: boolean)`、`applyLogin(result, permissions?)`、`logout()`

- [ ] **Step 1: 扩展 `LoginUser`**

```ts
export interface LoginUser {
  empNo: string
  name: string
  workStatus: string
  permissions: string[]
}
```

- [ ] **Step 2: 写 auth store**

```ts
import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { authApi, type LoginUser } from '../api/auth'
import { clearAuth, getToken, setAuth } from '../api/token'

export const useAuthStore = defineStore('auth', () => {
  const user = ref<LoginUser | null>(null)
  const loaded = ref(false)

  const permissions = computed(() => user.value?.permissions ?? [])

  function hasPermission(code: string): boolean {
    const list = permissions.value
    return list.includes('*') || list.includes(code)
  }

  async function loadUser(force = false): Promise<LoginUser | null> {
    if (!getToken()) {
      user.value = null
      loaded.value = true
      return null
    }
    if (loaded.value && !force) {
      return user.value
    }
    const me = await authApi.me()
    user.value = me
    loaded.value = true
    return me
  }

  function applyLogin(result: { token: string; empNo: string; name: string }, permissions: string[] = []) {
    setAuth(result.token, { empNo: result.empNo, name: result.name })
    user.value = { empNo: result.empNo, name: result.name, workStatus: '', permissions }
    loaded.value = true
  }

  function logout() {
    clearAuth()
    user.value = null
    loaded.value = false
  }

  return { user, loaded, permissions, hasPermission, loadUser, applyLogin, logout }
})
```

- [ ] **Step 3: 写浏览器手动测试脚本**

`frontend/tests/auth-store.browser.js`：

```js
// 用法：登录后在浏览器控制台执行。预期输出 true / false。
// 需要页面已挂载 Pinia（本应用 main.ts 已挂载）。
const app = document.querySelector('#app').__vue_app__
const pinia = app.config.globalProperties.$pinia
const { useAuthStore } = await import('/src/stores/auth.ts')
const store = useAuthStore(pinia)
await store.loadUser(true)
console.log('has workhours:view =', store.hasPermission('workhours:view'))
console.log('has system:admin =', store.hasPermission('system:admin'))
console.log('permissions =', store.permissions)
```

Run: `cd frontend && npm run dev`，登录后在浏览器控制台执行该脚本。
Expected: `permissions` 与后端 `/auth/me` 返回一致；`system:admin` 用户两项都为 `true`。

- [ ] **Step 4: 构建验证**

Run: `cd frontend && npm run build`
Expected: 构建成功。

- [ ] **Step 5: 提交**

```bash
git add frontend/src/api/auth.ts frontend/src/stores/auth.ts frontend/tests/auth-store.browser.js
git commit -m "feat: add frontend auth store with permission helpers"
```

---

### Task 9: P3 — 门户布局、路由守卫、门户首页、403 页

**Files:**
- Create: `frontend/src/layouts/PortalLayout.vue`
- Create: `frontend/src/layouts/PageHeader.vue`
- Create: `frontend/src/views/portal/PortalHomeView.vue`
- Create: `frontend/src/views/error/ForbiddenView.vue`
- Modify: `frontend/src/router/index.ts`（整体重写）
- Modify: `frontend/src/views/auth/LoginView.vue:42-67`（登录后加载权限）
- Modify: `frontend/src/main.ts`（无需改动，仅确认 Pinia 在 router 之前安装）

**Interfaces:**
- Consumes: `useAuthStore`（Task 8）、`business/workhours/views/DashboardView.vue`（Task 7）
- Produces:
  - 路由：`/`（门户首页）、`/work-hours`（工时看板，`meta.permission = workhours:view`）、`/login`、`/403`
  - `PortalLayout` 菜单由路由 `meta.sidebar = { group, title, desc }` 过滤生成
  - `PageHeader` 供门户首页与权限页复用

- [ ] **Step 1: 写 `PageHeader.vue`**

```vue
<script setup lang="ts">
import { computed } from 'vue'
import { NAvatar, NButton, NPopconfirm, useMessage } from 'naive-ui'
import { useRouter } from 'vue-router'
import { authApi } from '../api/auth'
import { useAuthStore } from '../stores/auth'

defineProps<{ title: string; subtitle?: string }>()

const router = useRouter()
const auth = useAuthStore()
const message = useMessage()

const initial = computed(() => (auth.user?.name || auth.user?.empNo || '?').slice(0, 1))

async function logout() {
  try {
    await authApi.logout()
  } catch {
    // 退出接口失败不影响本地会话清理
  }
  auth.logout()
  message.success('已退出登录')
  await router.replace({ name: 'login' })
}
</script>

<template>
  <header class="page-header">
    <div>
      <h1>{{ title }}</h1>
      <p v-if="subtitle">{{ subtitle }}</p>
    </div>
    <div class="page-header-user">
      <n-avatar round size="small">{{ initial }}</n-avatar>
      <span>{{ auth.user?.name || auth.user?.empNo }}</span>
      <n-popconfirm @positive-click="logout">
        <template #trigger>
          <n-button size="small" quaternary>退出登录</n-button>
        </template>
        确认退出登录？
      </n-popconfirm>
    </div>
  </header>
</template>

<style scoped>
.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 20px 28px;
  border-bottom: 1px solid var(--line);
  background: var(--card);
}

.page-header h1 {
  margin: 0;
  font-size: 20px;
}

.page-header p {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--muted);
}

.page-header-user {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
}
</style>
```

- [ ] **Step 2: 写 `PortalLayout.vue`**

```vue
<script setup lang="ts">
import { computed, ref } from 'vue'
import { NLayout, NLayoutContent, NLayoutSider, NMenu, type MenuOption } from 'naive-ui'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'

interface SidebarMeta {
  group: string
  title: string
  desc?: string
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const collapsed = ref(false)

const menuOptions = computed<MenuOption[]>(() => {
  const groups = new Map<string, MenuOption[]>()
  for (const item of router.getRoutes()) {
    const sidebar = item.meta.sidebar as SidebarMeta | undefined
    const permission = item.meta.permission as string | undefined
    if (!sidebar || !item.name) continue
    if (permission && !auth.hasPermission(permission)) continue
    const entries = groups.get(sidebar.group) ?? []
    entries.push({ label: sidebar.title, key: String(item.name) })
    groups.set(sidebar.group, entries)
  }
  return [...groups.entries()].map(([group, children]): MenuOption => ({
    type: 'group',
    label: group,
    key: `group:${group}`,
    children,
  }))
})

const activeKey = computed(() => (typeof route.name === 'string' ? route.name : null))

function onSelect(key: string) {
  void router.push({ name: key })
}
</script>

<template>
  <n-layout has-sider class="portal-shell">
    <n-layout-sider
      v-model:collapsed="collapsed"
      bordered
      show-trigger
      collapse-mode="width"
      :width="232"
      :collapsed-width="64"
    >
      <div class="portal-brand">
        <span class="brand-mark">BI</span>
        <span class="brand-name">数据分析平台</span>
      </div>
      <n-menu :value="activeKey" :options="menuOptions" @update:value="onSelect" />
    </n-layout-sider>
    <n-layout>
      <n-layout-content class="portal-content" content-style="min-height: 100vh;">
        <router-view />
      </n-layout-content>
    </n-layout>
  </n-layout>
</template>

<style scoped>
.portal-shell {
  min-height: 100vh;
  background: var(--bg);
}

.portal-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 64px;
  padding: 0 20px;
  font-weight: 700;
}

.brand-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: 9px;
  color: #fff;
  font-size: 13px;
  background: linear-gradient(135deg, #2f6feb, #1b4a9e);
}

.brand-name {
  white-space: nowrap;
}

.portal-content {
  background: var(--bg);
}
</style>
```

- [ ] **Step 3: 写门户首页**

```vue
<script setup lang="ts">
import { computed } from 'vue'
import { NCard, NEmpty, NGrid, NGridItem } from 'naive-ui'
import { useRouter } from 'vue-router'
import PageHeader from '../../layouts/PageHeader.vue'
import { useAuthStore } from '../../stores/auth'

interface SidebarMeta {
  group: string
  title: string
  desc?: string
}

interface BusinessCard {
  name: string
  title: string
  desc: string
}

const router = useRouter()
const auth = useAuthStore()

const cards = computed<BusinessCard[]>(() => {
  const result: BusinessCard[] = []
  for (const item of router.getRoutes()) {
    const sidebar = item.meta.sidebar as SidebarMeta | undefined
    const permission = item.meta.permission as string | undefined
    if (!sidebar || sidebar.group !== '业务看板' || !item.name) continue
    if (permission && !auth.hasPermission(permission)) continue
    result.push({
      name: String(item.name),
      title: sidebar.title,
      desc: sidebar.desc ?? '',
    })
  }
  return result.sort((a, b) => a.title.localeCompare(b.title, 'zh-CN'))
})

function open(name: string) {
  void router.push({ name })
}
</script>

<template>
  <div class="portal-home">
    <PageHeader title="业务门户" subtitle="选择已开通的业务看板开始分析" />
    <main class="portal-body">
      <n-grid v-if="cards.length" :cols="3" responsive="screen" :x-gap="16" :y-gap="16">
        <n-grid-item v-for="card in cards" :key="card.name">
          <n-card hoverable class="biz-card" @click="open(card.name)">
            <h3>{{ card.title }}</h3>
            <p>{{ card.desc }}</p>
            <span class="biz-card-link">进入看板 →</span>
          </n-card>
        </n-grid-item>
      </n-grid>
      <n-empty v-else description="当前账号还没有业务看板权限，请联系管理员开通" />
    </main>
  </div>
</template>

<style scoped>
.portal-home {
  min-height: 100vh;
}

.portal-body {
  padding: 28px;
}

.biz-card {
  cursor: pointer;
}

.biz-card h3 {
  margin: 0 0 8px;
  font-size: 17px;
}

.biz-card p {
  min-height: 40px;
  margin: 0 0 14px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--muted);
}

.biz-card-link {
  font-size: 13px;
  color: var(--accent, #2f6feb);
}
</style>
```

- [ ] **Step 4: 写 403 页**

```vue
<script setup lang="ts">
import { NButton, NResult } from 'naive-ui'
import { useRouter } from 'vue-router'

const router = useRouter()

function backToPortal() {
  void router.replace({ name: 'portal' })
}
</script>

<template>
  <div class="forbidden-page">
    <n-result status="403" title="无访问权限" description="当前账号未开通该功能，请联系管理员分配权限。">
      <template #footer>
        <n-button type="primary" @click="backToPortal">返回门户首页</n-button>
      </template>
    </n-result>
  </div>
</template>

<style scoped>
.forbidden-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
  background: var(--bg);
}
</style>
```

- [ ] **Step 5: 重写路由**

```ts
import { createRouter, createWebHistory } from 'vue-router'
import PortalLayout from '../layouts/PortalLayout.vue'
import PortalHomeView from '../views/portal/PortalHomeView.vue'
import DashboardView from '../business/workhours/views/DashboardView.vue'
import LoginView from '../views/auth/LoginView.vue'
import ForbiddenView from '../views/error/ForbiddenView.vue'
import { getToken } from '../api/token'
import { useAuthStore } from '../stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      component: PortalLayout,
      children: [
        {
          path: '',
          name: 'portal',
          component: PortalHomeView,
          meta: { sidebar: { group: '业务门户', title: '门户首页' } },
        },
        {
          path: 'work-hours',
          name: 'work-hours',
          component: DashboardView,
          meta: {
            permission: 'workhours:view',
            sidebar: {
              group: '业务看板',
              title: '工时分析',
              desc: '缺填、错填与人员填报动态',
            },
          },
        },
      ],
    },
    { path: '/login', name: 'login', component: LoginView },
    { path: '/403', name: 'forbidden', component: ForbiddenView },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach(async (to) => {
  const authed = Boolean(getToken())
  if (to.name === 'login') {
    return authed ? { name: 'portal' } : true
  }
  if (!authed) {
    return { name: 'login', query: to.fullPath === '/' ? {} : { redirect: to.fullPath } }
  }
  const auth = useAuthStore()
  try {
    await auth.loadUser()
  } catch {
    // 权限接口异常时保持会话；页面级守卫按无权限处理，避免登录循环
  }
  const permission = to.meta.permission as string | undefined
  if (permission && !auth.hasPermission(permission)) {
    return { name: 'forbidden' }
  }
  return true
})

export default router
```

- [ ] **Step 6: 登录成功后加载权限并跳转门户**

把 `LoginView.vue` 的 `submit()` 成功分支改为：

```ts
const result = await authApi.login({ empNo: account, password: password.value })
const authStore = useAuthStore()
authStore.applyLogin(result)
filtersStore.reset()
if (remember.value) {
  localStorage.setItem(REMEMBER_KEY, JSON.stringify({ empNo: account, password: password.value }))
} else {
  localStorage.removeItem(REMEMBER_KEY)
}
try {
  await authStore.loadUser(true)
} catch {
  // 权限加载失败不阻断登录，门户与路由守卫会按无权限处理
}
const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
await router.replace(redirect.startsWith('/') ? redirect : '/')
```

并在 script 顶部增加 import：

```ts
import { useAuthStore } from '../../stores/auth'
```

删除不再需要的 `import { setAuth } from '../../api/token'`。

- [ ] **Step 7: 构建与手动验证**

Run: `cd frontend && npm run dev`
Expected:
- 未登录访问 `/` → `/login`；
- 登录后进入 `/`，门户首页显示「工时分析」卡片；
- 左侧菜单显示「业务门户 / 业务看板」分组；
- 直接访问 `/work-hours` 正常渲染原看板；
- 无 `workhours:view` 的账号访问 `/work-hours` → `/403`。

- [ ] **Step 8: 提交**

```bash
git add frontend/src
git commit -m "feat: add portal layout, permission guard and portal home"
```

---

### Task 10: P3 — 工时看板导出按钮按权限显示

**Files:**
- Modify: `frontend/src/business/workhours/views/DashboardView.vue`（script + 5 个导出按钮）

**Interfaces:**
- Consumes: `useAuthStore().hasPermission('workhours:export')`
- Produces: 无导出权限时不渲染导出按钮（通知按钮仍由 `notifyAllowed` 控制，后端已强校验）

- [ ] **Step 1: 在 script 中引入 auth store 与计算属性**

在 `DashboardView.vue` 的 import 区追加：

```ts
import { useAuthStore } from '../../stores/auth'
```

在 `const notifyAllowed = ref(false)` 附近追加：

```ts
const authStore = useAuthStore()
const canExport = computed(() => authStore.hasPermission('workhours:export'))
```

（`computed` 已在第 2 行导入，无需重复。）

- [ ] **Step 2: 给 5 个导出按钮加 `v-if`**

分别在以下位置给 `<n-button>` 增加 `v-if="canExport"`：

1. 筛选区导出（约 1854 行）：

```vue
      <n-button
        v-if="canExport"
        secondary
        :disabled="!visiblePersons.length && !misfillRows.length && !projectAnomalyRows.length"
        @click="exportExcel"
      >
```

2. 人员缺填明细导出（约 1948 行）：

```vue
          <n-button
            v-if="canExport"
            size="small"
            secondary
            :disabled="!missingRows.length"
            @click="exportMissingExcel"
          >
```

3. 人员错填明细导出（约 2014 行）：

```vue
          <n-button
            v-if="canExport"
            size="small"
            secondary
            :disabled="!misfillRows.length"
            @click="exportMisfillExcel"
          >
```

4. 项目异常明细导出（约 2084 行）：

```vue
          <n-button v-if="canExport" size="small" secondary :disabled="!projectAnomalyRows.length" @click="exportProjectAnomalyExcel">
```

5. 项目汇总导出（约 2177 行）：

```vue
          <n-button v-if="canExport" size="small" secondary :disabled="!projectSummaryRows.length" @click="exportProjectSummaryExcel">
```

- [ ] **Step 3: 构建 + 手动验证**

Run: `cd frontend && npm run build`
Expected: 构建成功。

浏览器验证：
- 有 `workhours:export` → 5 个导出按钮均显示；
- 无 `workhours:export` → 5 个导出按钮均隐藏，其余看板功能正常。

- [ ] **Step 4: 提交**

```bash
git add frontend/src/business/workhours/views/DashboardView.vue
git commit -m "feat: gate workhours export buttons behind permission"
```

---

### Task 11: P4 — 权限管理页面 `/system/access`

**Files:**
- Create: `frontend/src/api/access.ts`
- Create: `frontend/src/views/system/AccessManageView.vue`
- Modify: `frontend/src/router/index.ts`（在 PortalLayout children 中新增路由）

**Interfaces:**
- Consumes: Task 6 的 5 个接口；`PageHeader`、`useAuthStore`
- Produces: 路由 `system-access`，`meta.permission = system:access:manage`，菜单分组「系统管理」

- [ ] **Step 1: 写 `api/access.ts`**

```ts
import { request } from './http'

export interface PermissionNode {
  code: string
  name: string
  category: string
  sort: number
  status: number
}

export interface BusinessNode {
  code: string
  name: string
  sort: number
  status: number
  permissions: PermissionNode[]
}

export interface AuthorizedUser {
  empNo: string
  empName: string | null
  permissions: string[]
}

export interface AuthorizedUserPage {
  items: AuthorizedUser[]
  total: number
}

export interface EmployeeOption {
  empNo: string
  empName: string
}

export interface SavePermissionsPayload {
  empName: string | null
  permissions: string[]
}

export const accessApi = {
  catalog: () => request<BusinessNode[]>({ url: '/system/access/catalog' }),
  employees: (keyword: string) =>
    request<EmployeeOption[]>({ url: '/system/access/employees', params: { keyword } }),
  users: (params: { keyword?: string; page?: number; size?: number }) =>
    request<AuthorizedUserPage>({ url: '/system/access/users', params }),
  permissions: (empNo: string) =>
    request<string[]>({ url: `/system/access/users/${encodeURIComponent(empNo)}/permissions` }),
  savePermissions: (empNo: string, payload: SavePermissionsPayload) =>
    request<string[]>({
      url: `/system/access/users/${encodeURIComponent(empNo)}/permissions`,
      method: 'put',
      data: payload,
    }),
}
```

- [ ] **Step 2: 写权限管理页**

```vue
<script setup lang="ts">
import { computed, h, onMounted, ref } from 'vue'
import {
  NButton,
  NCard,
  NDataTable,
  NEmpty,
  NInput,
  NPagination,
  NSelect,
  NSpin,
  NTag,
  NTree,
  useMessage,
  type DataTableColumns,
  type TreeOption,
} from 'naive-ui'
import PageHeader from '../../layouts/PageHeader.vue'
import {
  accessApi,
  type AuthorizedUser,
  type BusinessNode,
  type EmployeeOption,
} from '../../api/access'
import { useAuthStore } from '../../stores/auth'

const message = useMessage()
const auth = useAuthStore()

const users = ref<AuthorizedUser[]>([])
const total = ref(0)
const listKeyword = ref('')
const listLoading = ref(false)
const page = ref(1)
const pageSize = 20

const catalog = ref<BusinessNode[]>([])
const catalogLoading = ref(false)

const empNo = ref('')
const empName = ref<string | null>(null)
const employeeOptions = ref<EmployeeOption[]>([])
const employeeLoading = ref(false)
const checkedKeys = ref<string[]>([])
const saving = ref(false)
const editorLoading = ref(false)

const employeeSelectOptions = computed(() =>
  employeeOptions.value.map(item => ({
    label: `${item.empNo} ${item.empName}`,
    value: item.empNo,
  })),
)

const allPermissionCodes = computed(
  () => new Set(catalog.value.flatMap(biz => biz.permissions.map(item => item.code))),
)

const selectedPermissionCodes = computed(() =>
  checkedKeys.value.filter(key => allPermissionCodes.value.has(key)),
)

const treeData = computed<TreeOption[]>(() =>
  catalog.value.map(biz => ({
    key: `biz:${biz.code}`,
    label: biz.name,
    disabled: biz.status !== 0,
    children: biz.permissions.map(permission => ({
      key: permission.code,
      label: permission.name,
      disabled: permission.status !== 0,
    })),
  })),
)

const columns: DataTableColumns<AuthorizedUser> = [
  { title: '工号', key: 'empNo', width: 110 },
  { title: '姓名', key: 'empName', width: 110, render: row => row.empName || '-' },
  {
    title: '权限数',
    key: 'permissions',
    width: 90,
    render: row => h(NTag, { size: 'small', type: 'info' }, { default: () => row.permissions.length }),
  },
  {
    title: '操作',
    key: 'actions',
    width: 90,
    render: row =>
      h(NButton, { size: 'tiny', secondary: true, onClick: () => editUser(row) }, { default: () => '调整' }),
  },
]

async function loadCatalog() {
  catalogLoading.value = true
  try {
    catalog.value = await accessApi.catalog()
  } catch (error) {
    message.error(error instanceof Error ? error.message : '权限目录加载失败')
  } finally {
    catalogLoading.value = false
  }
}

async function loadUsers() {
  listLoading.value = true
  try {
    const result = await accessApi.users({
      keyword: listKeyword.value.trim(),
      page: page.value,
      size: pageSize,
    })
    users.value = result.items
    total.value = result.total
  } catch (error) {
    message.error(error instanceof Error ? error.message : '已授权人员加载失败')
  } finally {
    listLoading.value = false
  }
}

async function onEmployeeSearch(keyword: string) {
  if (!keyword.trim()) {
    employeeOptions.value = []
    return
  }
  employeeLoading.value = true
  try {
    employeeOptions.value = await accessApi.employees(keyword.trim())
  } catch (error) {
    message.error(error instanceof Error ? error.message : '人员搜索失败')
  } finally {
    employeeLoading.value = false
  }
}

async function loadPermissions(targetEmpNo: string) {
  if (!targetEmpNo) {
    checkedKeys.value = []
    return
  }
  editorLoading.value = true
  try {
    checkedKeys.value = await accessApi.permissions(targetEmpNo)
  } catch (error) {
    message.error(error instanceof Error ? error.message : '权限加载失败')
  } finally {
    editorLoading.value = false
  }
}

function onEmployeeSelect(value: string | null) {
  empNo.value = value ?? ''
  const option = employeeOptions.value.find(item => item.empNo === value)
  empName.value = option?.empName ?? null
  void loadPermissions(empNo.value)
}

function editUser(row: AuthorizedUser) {
  empNo.value = row.empNo
  empName.value = row.empName
  checkedKeys.value = [...row.permissions]
}

function onCheckedChange(keys: Array<string | number>) {
  checkedKeys.value = keys.map(String)
}

async function save() {
  if (!empNo.value) {
    message.warning('请先选择人员')
    return
  }
  saving.value = true
  try {
    await accessApi.savePermissions(empNo.value, {
      empName: empName.value,
      permissions: selectedPermissionCodes.value,
    })
    message.success('授权已保存，对该用户立即生效')
    await loadUsers()
    if (empNo.value === auth.user?.empNo) {
      await auth.loadUser(true)
    }
  } catch (error) {
    message.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    saving.value = false
  }
}

function onPageChange(next: number) {
  page.value = next
  void loadUsers()
}

onMounted(() => {
  void Promise.all([loadCatalog(), loadUsers()])
})
</script>

<template>
  <div class="access-page">
    <PageHeader title="权限分配" subtitle="按人员分配业务看板与操作权限，保存后立即生效" />
    <main class="access-body">
      <n-card title="已授权人员" class="access-list">
        <div class="access-toolbar">
          <n-input
            v-model:value="listKeyword"
            clearable
            placeholder="工号 / 姓名"
            @keyup.enter="loadUsers"
            @clear="loadUsers"
          />
          <n-button type="primary" secondary :loading="listLoading" @click="loadUsers">查询</n-button>
        </div>
        <n-data-table
          :columns="columns"
          :data="users"
          :loading="listLoading"
          :bordered="false"
          size="small"
          :scroll-x="420"
        />
        <n-empty v-if="!listLoading && !users.length" description="还没有已授权人员" class="access-empty" />
        <n-pagination
          v-if="total > pageSize"
          class="access-pagination"
          :page="page"
          :page-size="pageSize"
          :item-count="total"
          @update:page="onPageChange"
        />
      </n-card>

      <n-card title="授权编辑" class="access-editor">
        <div class="access-toolbar">
          <n-select
            :value="empNo || null"
            filterable
            remote
            clearable
            placeholder="搜索并选择人员"
            :options="employeeSelectOptions"
            :loading="employeeLoading"
            @search="onEmployeeSearch"
            @update:value="onEmployeeSelect"
          />
          <n-button type="primary" :loading="saving" :disabled="!empNo" @click="save">保存授权</n-button>
        </div>
        <div v-if="empNo" class="access-target">
          当前人员：<strong>{{ empName || '-' }}</strong>（{{ empNo }}），已选 {{ selectedPermissionCodes.length }} 项
        </div>
        <n-spin :show="catalogLoading || editorLoading">
          <n-tree
            v-if="treeData.length"
            block-line
            cascade
            checkable
            default-expand-all
            :selectable="false"
            :data="treeData"
            :checked-keys="checkedKeys"
            @update:checked-keys="onCheckedChange"
          />
          <n-empty v-else description="权限目录为空，请先执行权限库初始化脚本" />
        </n-spin>
      </n-card>
    </main>
  </div>
</template>

<style scoped>
.access-page {
  min-height: 100vh;
}

.access-body {
  display: grid;
  grid-template-columns: minmax(360px, 0.9fr) minmax(420px, 1.1fr);
  gap: 16px;
  padding: 28px;
}

.access-toolbar {
  display: flex;
  gap: 10px;
  margin-bottom: 14px;
}

.access-toolbar > :first-child {
  flex: 1;
}

.access-empty {
  margin-top: 18px;
}

.access-pagination {
  margin-top: 14px;
  justify-content: flex-end;
}

.access-target {
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--muted);
}

@media (max-width: 1100px) {
  .access-body {
    grid-template-columns: 1fr;
  }
}
</style>
```

- [ ] **Step 3: 注册路由**

在 `router/index.ts` 导入：

```ts
import AccessManageView from '../views/system/AccessManageView.vue'
```

在 `PortalLayout` children 中追加：

```ts
        {
          path: 'system/access',
          name: 'system-access',
          component: AccessManageView,
          meta: {
            permission: 'system:access:manage',
            sidebar: {
              group: '系统管理',
              title: '权限分配',
              desc: '按人员分配业务与操作权限',
            },
          },
        },
```

- [ ] **Step 4: 构建 + 手动验证**

Run: `cd frontend && npm run build`
Expected: 构建成功。

浏览器验证（需先执行 Task 3 的 SQL 并用管理员登录）：
- 有 `system:access:manage`（或 `system:admin`）→ 左侧出现「系统管理 > 权限分配」；
- 搜索人员 → 勾选业务权限 → 保存 → 列表刷新；
- 被授权用户重新请求 `/auth/me`（或刷新页面）后获得新权限，无需重新登录。

- [ ] **Step 5: 提交**

```bash
git add frontend/src/api/access.ts frontend/src/views/system frontend/src/router/index.ts
git commit -m "feat: add permission management page"
```

---

### Task 12: P5 — 人事业务模板与接入文档

**Files:**
- Create: `backend/src/main/java/com/xh/bi/hr/controller/HrDashboardController.java`
- Create: `backend/src/main/java/com/xh/bi/hr/service/HrDashboardService.java`
- Create: `backend/src/main/java/com/xh/bi/hr/dto/HrOverviewResponse.java`
- Create: `backend/src/main/java/com/xh/bi/hr/dto/HrMetric.java`
- Create: `frontend/src/business/hr/views/HrPlaceholderView.vue`
- Modify: `frontend/src/router/index.ts`（新增 `/hr` 路由）
- Create: `docs/多业务接入指南.md`

**Interfaces:**
- Consumes: `PermissionCodes`、`ApiResponse`、`PortalLayout` 路由 meta 机制
- Produces: `GET /hr/overview`（`hr:view`，返回空指标列表的模板结构）；前端 `/hr` 路由与占位看板；接入文档

- [ ] **Step 1: 写人事模板后端**

`HrMetric.java`：

```java
package com.xh.bi.hr.dto;

public record HrMetric(String code, String name, String value) {
}
```

`HrOverviewResponse.java`：

```java
package com.xh.bi.hr.dto;

import java.time.LocalDate;
import java.util.List;

public record HrOverviewResponse(String asOf, List<HrMetric> metrics) {

    public static HrOverviewResponse empty() {
        return new HrOverviewResponse(LocalDate.now().toString(), List.of());
    }
}
```

`HrDashboardService.java`：

```java
package com.xh.bi.hr.service;

import com.xh.bi.hr.dto.HrOverviewResponse;
import org.springframework.stereotype.Service;

@Service
public class HrDashboardService {

    public HrOverviewResponse overview() {
        return HrOverviewResponse.empty();
    }
}
```

`HrDashboardController.java`：

```java
package com.xh.bi.hr.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xh.bi.framework.common.ApiResponse;
import com.xh.bi.framework.security.PermissionCodes;
import com.xh.bi.hr.dto.HrOverviewResponse;
import com.xh.bi.hr.service.HrDashboardService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/hr")
public class HrDashboardController {

    private final HrDashboardService service;

    public HrDashboardController(HrDashboardService service) {
        this.service = service;
    }

    @GetMapping("/overview")
    @SaCheckPermission(PermissionCodes.HR_VIEW)
    public ApiResponse<HrOverviewResponse> overview() {
        return ApiResponse.ok(service.overview());
    }
}
```

- [ ] **Step 2: 写人事占位看板**

```vue
<script setup lang="ts">
import { NCard, NResult, NTag } from 'naive-ui'
import PageHeader from '../../../layouts/PageHeader.vue'
</script>

<template>
  <div class="hr-page">
    <PageHeader title="人事分析" subtitle="组织、编制与人员结构分析" />
    <main class="hr-body">
      <n-result status="info" title="人事看板建设中" description="本页为业务模板占位，指标口径确定后接入具体数据。">
        <template #footer>
          <n-tag type="info">接入方式见 docs/多业务接入指南.md</n-tag>
        </template>
      </n-result>
      <n-card title="待接入指标" class="hr-card">
        <ul class="hr-list">
          <li>在职人数与编制对比</li>
          <li>部门人员结构</li>
          <li>入离职趋势</li>
        </ul>
      </n-card>
    </main>
  </div>
</template>

<style scoped>
.hr-page {
  min-height: 100vh;
}

.hr-body {
  padding: 28px;
}

.hr-card {
  max-width: 520px;
  margin: 0 auto;
}

.hr-list {
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
  line-height: 2;
  color: var(--muted);
}
</style>
```

- [ ] **Step 3: 注册 `/hr` 路由**

在 `router/index.ts` 导入：

```ts
import HrPlaceholderView from '../business/hr/views/HrPlaceholderView.vue'
```

在 `PortalLayout` children 中追加：

```ts
        {
          path: 'hr',
          name: 'hr',
          component: HrPlaceholderView,
          meta: {
            permission: 'hr:view',
            sidebar: {
              group: '业务看板',
              title: '人事分析',
              desc: '组织、编制与人员结构分析（建设中）',
            },
          },
        },
```

- [ ] **Step 4: 写接入指南**

`docs/多业务接入指南.md`：

```markdown
# 多业务接入指南

新增业务时按以下步骤接入，不需要改动框架层代码。

## 1. 权限目录

在 `auth_db` 的 `bi_business` 增加业务行，在 `bi_permission` 增加菜单与操作权限码（如 `sales:view`、`sales:export`），脚本追加到 `db/upgrade/` 并交用户执行。

## 2. 后端

1. 建包 `com.xh.bi.{biz}`，按 `controller / service / mapper / entity / dto` 分层。
2. Service 入口标注 `@DS("biz_{biz}")`（或复用 `master`/`auth`）；`@DS` 不要放在同类自调用方法上。
3. Mapper 继承 `BaseMapper<T>` 并标注 `@Mapper`；复杂 SQL 放 `backend/src/main/resources/mapper/{biz}/`，namespace 写 Mapper 全限定名。
4. 接口加 `@SaCheckPermission("{biz}:view")` 等注解；无权限由 `GlobalExceptionHandler` 统一返回 403。
5. 多数据源连接信息只放环境变量（`BIZ_{BIZ}_DB_URL/USER/PASSWORD`），不写入仓库。

## 3. 前端

1. 建 `frontend/src/business/{biz}/{views,api,types}`。
2. 路由加到 `PortalLayout` children，`meta.permission` 写权限码，`meta.sidebar` 写分组/标题/描述；菜单与门户卡片自动出现。
3. 复用 `components/bi/` 的 KPI、图表、日期与导出能力（导出用 `xlsx`）。
4. 操作级权限用 `useAuthStore().hasPermission('{biz}:export')` 控制按钮显示。

## 4. 验收

- 未授权账号看不到菜单与门户卡片，直接访问路由返回 403；
- 授权保存后无需重新登录生效；
- 原工时看板接口与页面行为不变。
```

- [ ] **Step 5: 构建 + 手动验证**

Run: `cd backend && mvn -q test`
Expected: BUILD SUCCESS。

Run: `cd frontend && npm run build`
Expected: 构建成功。

浏览器：给测试账号授予 `hr:view` 后，门户出现「人事分析」卡片，`/hr` 显示建设中页面；未授权时访问 `/hr` → `/403`。

- [ ] **Step 6: 提交**

```bash
git add backend/src/main/java/com/xh/bi/hr frontend/src/business/hr frontend/src/router/index.ts docs/多业务接入指南.md
git commit -m "feat: add HR business template and integration guide"
```

---

### Task 13: P6 — 部署环境变量、回归与交付

**Files:**
- Modify: `deploy/env.example`
- Create: `docs/升级部署说明.md`

**Interfaces:**
- Consumes: 前 13 个 Task 的产物
- Produces: 可交付的部署配置模板与升级步骤文档

- [ ] **Step 1: 更新 `deploy/env.example`**

```bash
# 后端运行环境变量（复制到 /etc/wh-analysis/env 后修改）

# 运行环境：dev / test / prod
SPRING_PROFILES_ACTIVE=prod
SERVER_PORT=8080

# 业务库（原 ERP 只读库）：按实际同步库填写；MySQL 示例
DB_URL=jdbc:mysql://127.0.0.1:3306/wh_analysis?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true
DB_USER=readonly_user
DB_PASSWORD=change_me

# 权限库（可写）：存放 bi_business / bi_permission / bi_user_permission
AUTH_DB_URL=jdbc:mysql://127.0.0.1:3306/auth_db?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true
AUTH_DB_USER=auth_user
AUTH_DB_PASSWORD=change_me

# 企业微信通知（可选）
NOTIFY_ENDPOINT=
NOTIFY_AUTHORIZATION=
```

- [ ] **Step 2: 写升级部署说明**

`docs/升级部署说明.md`：

```markdown
# 多业务 BI 升级部署说明

## 1. 执行数据库脚本

在 `auth_db` 依次执行（由 DBA/运维本人执行）：

1. `db/upgrade/2026-12-14-bi-auth.sql`：建表 + 业务/权限种子数据。
2. 复制 `db/upgrade/2026-12-14-bi-auth-bootstrap-admin.sql.example` 为 `.sql`，填写首个管理员工号与姓名后执行，授予 `system:admin`。

原工时看板业务库无需变更。

## 2. 配置环境变量

按 `deploy/env.example` 在 `/etc/wh-analysis/env` 增加 `AUTH_DB_URL / AUTH_DB_USER / AUTH_DB_PASSWORD`；`DB_*` 保持原值。权限库使用可写账号，业务库继续使用只读账号。

## 3. 发布

1. `cd backend && mvn -q package`
2. 替换 `/opt/wh-analysis/wh-analysis.jar`（服务名与路径不变）
3. `systemctl restart wh-analysis`
4. `cd frontend && npm ci && npm run build`，将 `dist/` 同步到 nginx 静态目录（nginx 配置不变）

## 4. 上线后检查

- `GET /api/system/ping` 正常；
- 管理员登录后 `/api/auth/me` 返回 `permissions` 数组；
- 门户首页出现「工时分析」卡片，`/work-hours` 功能与升级前一致；
- 无 `workhours:view` 的账号访问 `/work-hours` 返回 403；
- 无 `workhours:export` 的账号看不到导出按钮；
- 权限分配页保存后，被授权人刷新页面即生效；
- 仅 `workhours:notify`（或 `system:admin`）账号可发送通知。

## 5. 回滚

保留升级前 jar 与前端 `dist` 备份；回滚时恢复 jar/dist 并重启。`auth_db` 新增表不影响原业务库，可保留。
```

- [ ] **Step 3: 全量回归**

Run: `cd backend && mvn -q test`
Expected: BUILD SUCCESS，全部测试通过。

Run: `cd frontend && npm run build`
Expected: 构建成功。

接口走查（需已执行 SQL 并配置好两个数据源）：

```bash
curl -s -X POST http://127.0.0.1:18080/api/auth/login -H "Content-Type: application/json" -d '{"empNo":"<测试工号>","password":"<测试密码>"}'
```

Expected: `code=0` 且返回 token。随后：

```bash
curl -s http://127.0.0.1:18080/api/auth/me -H "Authorization: Bearer <token>"
```

Expected: 返回 `permissions` 数组。

- [ ] **Step 4: 提交**

```bash
git add deploy/env.example docs/升级部署说明.md
git commit -m "docs: add deployment env template and upgrade guide"
```

---

## 验收对照（Spec §10）

| 验收项 | 对应 Task |
| --- | --- |
| 工时看板接口与页面行为不变 | 2（包迁移）、7（前端迁移）、9（路由）、10（仅按钮显隐） |
| 多数据源：JdbcTemplate 走 master、权限走 auth、`@DS` 可切换 | 1、6、12 |
| 无权限菜单/路由不可达，403 业务化 | 5、9、11、12 |
| 权限管理页保存后立即生效（缓存失效） | 4、6、11 |
| 通知权限来自新体系 | 5 |
| 新业务按模板接入不改框架层 | 12 |

## 风险与执行注意

1. `dynamic-datasource` 版本已核实为 4.6.0；若执行时 Maven 中央仓库出现更高 4.x，仅更新 `<dynamic-datasource.version>`，不改结构。
2. 无数据库时应用仍应能启动（`initialization-fail-timeout: -1`）；若 Hikari 对空账号报错，仅将 dev 默认 `DB_USER/DB_PASSWORD` 置为空字符串保持现状，不写入真实凭据。
3. `@SaCheckPermission` 依赖 `SaInterceptor` 注解校验；Task 6 完成后需在 Task 13 走查中确认无权限请求返回 403，而不是仅校验登录。
4. `@DS` 不放在同类自调用方法上；`auth` 与 `master` 不做跨库事务。
5. SQL 脚本、管理员工号由用户本人填写并执行；不得把真实凭据写入仓库或回复。
