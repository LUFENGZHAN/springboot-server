# springboot-server 项目说明

`springboot-server` 是 `practice-web` 管理后台与 `practice-android` App 的配套后端服务（Spring Boot 4 + Sa-Token + Redis + MySQL），提供账号密码登录、扫码登录、自助注册、在线会话管理、强制下线 WebSocket 以及 RBAC（用户 / 角色 / 菜单权限）等 REST 接口。

## 技术栈

- **Java 17** + **Gradle（Kotlin DSL）**
- **Spring Boot 4.2.1**：Web MVC、WebSocket、Data JPA、Data Redis、Actuator、DevTools
- **MySQL**：`mysql-connector-j`，`spring.jpa.hibernate.ddl-auto=update` 自动建表/补字段
- **Redis**：存储 Sa-Token 登录会话、刷新凭证与扫码登录 ticket
- **Sa-Token 1.46**：`sa-token-spring-boot4-starter` + `sa-token-redis-template`
- **spring-security-crypto**：仅使用 BCrypt 加密密码，不启用 Spring Security 过滤器链
- **Lombok**

## 目录结构

```text
springboot-server
├── src/main/java/com/practice/springbootserver
│   ├── common/      统一响应 R、BusinessException、全局异常处理 GlobalExceptionHandler
│   ├── config/      WebMvcConfig（登录拦截 + CORS + 上传文件静态映射）、StpInterfaceImpl（权限数据源）、
│   │                SecurityBeans（BCrypt）、DataInitializer（启动初始化）、WebSocketConfig
│   ├── controller/  AuthController、SystemUserController、SystemRoleController、SystemMenuController、FileController
│   ├── dto/         请求 / 响应对象（Java record）
│   ├── entity/      SysUser、SysRole、SysMenu、SysRoleMenu
│   ├── repository/  Spring Data JPA 仓库
│   ├── service/     AuthService、QrLoginService、OnlineSessionService、RbacService、FileStorageService、System*Service
│   └── websocket/   强制下线 WebSocket 端点
├── src/main/resources/application.yml   主配置（数据源、Redis、Sa-Token、初始化账号、上传目录）
├── application-local.yml                连接配置模板（可提交，不含真实密码）
├── application-secret.yml               本地真实连接配置（已被 .gitignore 忽略）
├── deploy/
│   ├── init-db.sql                      一键初始化数据库 SQL（建库建表 + 内置角色/菜单/默认管理员）
│   ├── app.sh                           Linux 启停脚本（start/stop/restart/status/logs）
│   └── app.service                      systemd 服务配置模板
├── docs/apifox-openapi.json             全部接口的 OpenAPI 3.0.3 描述，可直接导入 Apifox
└── build.gradle.kts                     依赖与构建配置，可执行包固定输出 build/libs/app.jar
```

## 环境准备与配置

需要本地安装并启动：**JDK 17**、**MySQL**、**Redis**。

连接信息由 `application.yml` 通过 `spring.config.import` 从进程工作目录下的两个文件加载：

1. `application-local.yml`：模板文件（可提交），仅包含占位值（`DB_HOST`、`DB_NAME`、`DB_USERNAME`、`DB_PASSWORD`、`REDIS_HOST`、`REDIS_PASSWORD`）。
2. `application-secret.yml`：本地真实配置（已 gitignore），复制模板后填入实际值即可（如不存在可自行创建）。

服务默认监听 **8080** 端口（未显式配置 `server.port`）。接口按客户端区分前缀：**后台管理端（practice-web）为 `/admin/**`，App 端（practice-android）为 `/app/**`**；经 Nginx 统一入口对外为 `/api/admin/**` 与 `/api/app/**`（Nginx 去掉 `/api` 后转发到后端），`/ws`（强制下线 WebSocket）与 `/uploads/**`（上传文件静态访问）不带该前缀。前端 `practice-web` 开发环境通过 `.env` 中的 `VITE_BASE_API` 指定服务地址（只填协议+域名/IP，不带 `/api`；接口完整路径 `/api/admin/**` 已写在 `src/api/*` 中）；生产环境同源部署，代码直接使用 `window.location.origin`，无需配置。

`application.yml` 中另外还包含：

- `sa-token.*`：Token 名称、前缀、有效期、多端在线等鉴权配置。
- `app.init.*`：首次启动自动创建的内置管理员账号（默认 `admin / 320332369`）。
- `spring.servlet.multipart.*`：上传大小限制（单个文件 10MB，单次请求 20MB）。
- `app.upload.*`：上传文件保存目录（默认 `./uploads`，相对进程工作目录）与对外访问前缀（默认 `/uploads`）；上传后可通过 `GET /uploads/yyyy/MM/文件名` 直接访问；接口返回的 `url` / `avatar` 已按当前请求地址补全为完整 URL，前端无需拼接服务地址。

## 本地启动与初始化

```powershell
cd E:\a_java_demo\springboot-server
.\gradlew.bat bootRun
```

也可以在 IDEA 中直接运行 `SpringbootServerApplication`。

首次启动时 `DataInitializer` 会增量补齐缺失数据（不会覆盖已有数据）：

- 内置角色：`admin`（超级管理员）、`user`（普通用户）
- 基础菜单：工作台 `/home`、系统管理 `/system`、菜单管理 `/system/menu`（`system:menu`）、角色管理 `/system/role`（`system:role`）、用户管理 `/system/user`（`system:user`）、个人中心 `/profile`、文件上传 `/files`（`files`）
- 默认管理员账号：`admin / 320332369`（可在 `app.init` 中修改，登录后请尽快修改密码）

## 部署

单机部署推荐结构：

- **数据库**：MySQL 8，执行 `deploy/init-db.sql` 一键建库建表并写入初始数据
- **Redis**：存储登录会话、刷新凭证与扫码 ticket（重启会丢会话，需重新登录）
- **后端**：`java -jar app.jar` 运行，监听 8080；jar 同目录放 `application-secret.yml`
- **前端**：`npm run build` 产物 `dist/` 交给 Nginx 静态托管

### 1. 一键初始化数据库

`deploy/init-db.sql` 已包含全部初始化内容（4 张业务表、内置角色 `admin`/`user`、基础菜单（页面权限存于 `permissions`）、默认管理员 `admin / 320332369`），脚本幂等，可重复执行。

**Windows / Linux / macOS（使用 mysql 客户端）**

```bash
# 默认创建并使用 practice_web 库
mysql --default-character-set=utf8mb4 -h 127.0.0.1 -u root -p < deploy/init-db.sql
# 换库名：替换 SQL 中的 practice_web 后执行
sed 's/`practice_web`/你的库名/g' deploy/init-db.sql | mysql --default-character-set=utf8mb4 -h 127.0.0.1 -u root -p
```

说明：

- 直接执行 `init-db.sql` 时默认创建 `practice_web` 库；若要换库名，请同步修改 SQL 顶部的 `CREATE DATABASE` / `USE` 与后端配置的 `DB_NAME`。
- 初始化后启动后端，`DataInitializer` 仍会增量补齐缺失数据（不覆盖已有数据）。
- 所有业务表主键均为 UUID（`varchar(36)`）：`sys_user` / `sys_role` / `sys_menu` / `sys_role_menu`，外键引用（`role_id` / `menu_id` / `parent_id`）同样为 UUID；从旧版升级（主键原为自增 `bigint`）时无需手工改表，启动时 `PrimaryKeyUuidMigration` 会自动把各表主键及相关外键引用迁移为 UUID（旧登录会话与刷新凭证需重新登录后生效）。
- 菜单权限结构升级：旧版挂在页面下的操作按钮子节点会在启动时由 `MenuPermissionMigration` 合并到页面 `permissions` 字段，并把角色对按钮的授权合并到 `sys_role_menu.actions`，随后清理按钮节点，已升级的库不会重复执行。

### 2. 后端打包与部署

打包：

```powershell
cd E:\a_java_demo\springboot-server
.\gradlew.bat clean bootJar
# Linux / macOS：./gradlew clean bootJar
# 产物固定为：build/libs/app.jar
```

服务器目录示例（如 `/opt/app`）：

```text
/opt/app
├── app.jar                  # 后端可执行 jar
├── app.sh                   # 启停脚本（使用脚本方式时需要）
├── application-secret.yml   # 数据源与 Redis 连接配置（字段同 application-local.yml 模板）
└── uploads/                 # 上传文件目录（首次上传/启动自动创建，需持久化与备份）
```

启动（必须在 jar 同目录执行，`application.yml` 通过 `optional:file:./` 加载配置）：

```bash
cd /opt/app
java -jar app.jar
```

#### 启停方式一：脚本

```bash
chmod +x app.sh   # 首次
./app.sh start    # 启动
./app.sh stop     # 停止
./app.sh restart  # 重启
./app.sh status   # 状态
./app.sh logs     # 实时日志（app.log）
```

#### 启停方式二：systemd（推荐线上）

```bash
sudo cp deploy/app.service /etc/systemd/system/app.service   # 按实际修改 WorkingDirectory 与 java 路径
sudo systemctl daemon-reload
sudo systemctl enable --now app
```

日常：`sudo systemctl restart app`、`sudo systemctl status app`、`sudo journalctl -u app -f`。

两种方式二选一，不要同时对同一个 jar 使用。`deploy/app.service` 默认 `WorkingDirectory=/opt/app`、`ExecStart=/usr/bin/java -Xms256m -Xmx512m -jar /opt/app/app.jar`（`WorkingDirectory` 必须是 jar 与配置文件所在目录，java 路径按服务器实际调整）。

注意：

- MySQL 端口在 `application.yml` 中固定为 3306，Redis 端口固定为 6379，如不同需修改 `application.yml`；
- Redis 必须可连接，密码写在 `application-secret.yml` 的 `REDIS_PASSWORD`；
- 上传文件保存在 `WorkingDirectory` 下的 `uploads/` 目录，替换 jar 升级时不要删除该目录；如需改到其他路径可修改 `app.upload.dir`；
- 防火墙需放行 8080（前端直连方案）或 80/443（Nginx 反代方案）。

### 3. 前端部署

```powershell
cd E:\a_java_demo\practice-web
npm install
npm run build      # 产物在 dist/
```

前端为 hash 路由且 `vite.config.ts` 中 `base: './'`，`dist/` 可放到任意静态目录。生产环境同源部署，接口与 WebSocket 直接使用 `window.location.origin`（接口完整路径 `/api/admin/**` 已写在 `src/api/*` 中），通过 Nginx 反向代理对接后端：

| 方案 | 前端配置 | Nginx | 需开放端口 |
| --- | --- | --- | --- |
| Nginx 反向代理（推荐） | 无需配置，`npm run build` 后部署 `dist/` 即可 | 静态托管 + 将 `/api/`、`/uploads/`、`/ws` 转发到 `127.0.0.1:8080`（见下方示例） | 80/443 |

后端已允许跨域（CORS `*`，不使用 Cookie）。Nginx 反向代理可用如下站点配置（保存为 `/etc/nginx/conf.d/practice-web.conf`，`dist/` 上传到 `/opt/practice/web`）：

```nginx
server {
    listen 80;
    server_name _;
    root /opt/practice/web;
    index index.html;

    location / {
        try_files $uri $uri/ /index.html;
    }

    # 接口：/api/admin/** -> 后端 /admin/**（后台管理端），/api/app/** -> 后端 /app/**（App 端）
    location /api/ {
        proxy_pass http://127.0.0.1:8080/;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        client_max_body_size 20m;
    }

    # 上传文件静态访问（后端 /uploads/** 映射）
    location /uploads/ {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
    }

    # 强制下线 WebSocket（/ws?token=xxx）
    location /ws {
        proxy_pass http://127.0.0.1:8080;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_set_header Host $host;
        proxy_read_timeout 3600s;
    }
}
```

```bash
sudo nginx -t && sudo systemctl reload nginx
```

### 4. 部署验证与更新

1. 后端健康检查：`curl http://服务器IP:8080/actuator/health` 返回 `{"status":"UP"}`。
2. 浏览器打开前端地址，用 `admin / 320332369` 登录；登录后请尽快在「用户管理」中重置默认密码。
3. 更新版本：替换 `app.jar` 后 `systemctl restart app`（或 `./app.sh restart`）；前端重新上传 `dist/` 即可。

## 鉴权与权限约定

- **纯 Token 鉴权**，不使用 Cookie。登录成功后请求头统一携带 `Authorization: Bearer <tokenValue>`，token 存于 Redis，有效期 7 天（`timeout: 604800`，`active-timeout: -1` 关闭活跃超时）。
- **多端在线**（`is-concurrent: true`，`is-share: false`）：同一账号可在 PC、App 等多端同时登录，互不顶下线；每次登录生成独立会话（token），可在个人中心「登录设备」（后台 `GET /api/admin/auth/sessions`，App `GET /api/app/auth/sessions`）查看并踢指定会话下线。被踢下线、过期、账号禁用/重置密码、口径错误统一返回 **HTTP 401 + `code=401`**，前端响应拦截器据此清理登录态并跳转登录页。
- **免登录接口**：后台 `POST /api/admin/auth/login`、`POST /api/admin/auth/register`、`POST /api/admin/auth/qr/create`、`GET /api/admin/auth/qr/status`；App `POST /api/app/auth/login`、`POST /api/app/auth/register`、`POST /api/app/auth/refresh`；以及 `/error`、`/actuator/**`、静态文件访问 `/uploads/**` 和 CORS 预检 `OPTIONS`；其余接口均需登录。
- **权限模型**：`sys_user.role_id` → `sys_role(code)` → `sys_role_menu(role_id, menu_id, actions)` → `sys_menu.permission`。`sys_menu.permissions` 保存页面全部权限（查 + 增/改/删，如 `system:user,system:user:add,...`）；角色在某个页面上的授权记录表示拥有「查」，`actions` 中记录额外授予的增/改/删。`admin` 角色权限固定为 `["*"]`，`user` 角色默认绑定工作台与个人中心。
- 权限校验在 Service 方法内通过 `StpUtil.checkPermission(...)` / `checkPermissionOr(...)` 完成，权限数据由 `StpInterfaceImpl` 实时查库，因此修改角色授权后无需用户重新登录即刻生效；前端按钮显隐使用登录用户信息中的 `permissions` 列表（`system:user:add` 等）判断。
- 接口权限标识：页面权限由访问路径自动生成（如 `/system/user` → `system:user`），页面操作权限（add / edit / delete）以完整权限标识存放在页面 `permissions` 数组中（如 `system:user:add`）：
  - 用户管理：查看 `system:user`，新增 `system:user:add`，编辑与重置密码 `system:user:edit`，删除 `system:user:delete`
  - 角色管理：查看 `system:role`，角色下拉选项允许 `system:role` 或 `system:user`，新增 / 编辑 / 删除 `system:role:add` / `system:role:edit` / `system:role:delete`
  - 菜单管理：菜单树允许 `system:menu` 或 `system:role`，新增 / 编辑 / 删除 `system:menu:add` / `system:menu:edit` / `system:menu:delete`
- 文件上传：通用上传 `POST /api/admin/files/upload`（需登录且具备 `files` 权限，≤10MB）+ 头像上传 `POST /api/admin/auth/profile/avatar`（仅需登录，仅图片 ≤5MB）；`/uploads/**` 静态访问免登录。前端「文件上传」页面（`/files`，路由权限 `files`）支持拖拽/多选上传图片、文档、压缩包，并可复制链接、打开、下载。

## 统一响应与错误码

所有接口统一返回 `R<T>` 结构：

```json
{ "code": 200, "msg": "success", "data": { } }
```

| HTTP 状态 | code | 含义 |
| --- | --- | --- |
| 200 | 200 | 业务成功，数据在 `data` 中（无数据时为 `null`） |
| 400 | 400 | 参数或业务校验失败，`msg` 为具体原因；请求体 JSON 无法解析、上传文件过大/格式不支持/缺少 `file` 字段也返回 400 |
| 401 | 401 | 未登录 / 登录过期 / 会话被踢下线 / 账号被禁用或重置密码 |
| 403 | 403 | 没有操作权限，或账号已被禁用 |
| 500 | 500 | 服务器内部错误 |

## 接口清单

完整字段、示例与错误说明见 `docs/apifox-openapi.json`。以下路径均为经 Nginx 的对外路径（去掉 `/api` 即为后端直连路径）。

### 后台管理端（前缀 `/api/admin`）

#### 认证与会话（`/api/admin/auth`）

| 方法 | 路径 | 说明 | 登录 / 权限 |
| --- | --- | --- | --- |
| POST | `/api/admin/auth/login` | 账号密码登录，返回 `tokenName`、`tokenValue`、`expiresIn`、`user` | 免登录 |
| POST | `/api/admin/auth/register` | 自助注册，默认分配普通用户角色，不自动登录 | 免登录 |
| POST | `/api/admin/auth/qr/create` | 生成扫码登录二维码，返回 `ticket`、`content`、`expiresIn`（120 秒） | 免登录 |
| GET | `/api/admin/auth/qr/status?ticket=` | Web 端轮询二维码状态：`WAITING` / `SCANNED` / `CONFIRMED` / `CANCELED` / `EXPIRED`；`CONFIRMED` 时一次性签发 token 并作废二维码 | 免登录 |
| GET | `/api/admin/auth/profile` | 当前登录用户信息（含角色编码、角色名、权限标识列表） | 需登录 |
| POST | `/api/admin/auth/profile/avatar` | 上传并更新当前用户头像（`multipart/form-data`，字段 `file`，仅图片 ≤5MB），返回更新后的用户信息 | 需登录 |
| GET | `/api/admin/auth/menus` | 当前登录用户可见菜单树（远程路由排序用） | 需登录 |
| POST | `/api/admin/auth/logout` | 退出登录，注销当前 token | 需登录 |
| GET | `/api/admin/auth/heartbeat` | 心跳/登录态检测，token 失效时返回 401 | 需登录 |
| GET | `/api/admin/auth/sessions` | 当前账号设备列表：`online` 按 WebSocket 长连接判断真实在线；`offline` 包含已下线/已退出历史会话及 token 仍有效但未连接的会话（`active` 标识 token 是否仍有效，离线记录保留 30 天）；界面仅在线设备显示下线按钮 | 需登录 |
| POST | `/api/admin/auth/sessions/kick` | 踢指定会话下线（不能踢当前会话、只能操作本人账号的会话） | 需登录 |

#### 用户管理（`/api/admin/system/users`）

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/api/admin/system/users?keyword=&page=1&size=10&paged=true` | 用户列表：默认分页返回 `PageVO`（`total` + `list`），`paged=false` 返回全部匹配项；`keyword` 模糊匹配账号/昵称，`size` 最大 100 | `system:user` |
| POST | `/api/admin/system/users` | 新增用户（账号 3-32 位字母数字下划线、密码 6-32 位，未传 `roleId` 默认普通用户） | `system:user:add` |
| PUT | `/api/admin/system/users/{id}` | 编辑用户（`id` 为 UUID）；不能修改当前登录账号或内置管理员账号的角色/状态；禁用后立即踢下线 | `system:user:edit` |
| PUT | `/api/admin/system/users/{id}/password` | 管理员重置密码（6-32 位）；重置他人密码后立即踢其下线 | `system:user:edit` |
| DELETE | `/api/admin/system/users/{id}` | 删除用户（`id` 为 UUID）；不能删除当前登录账号和内置管理员账号，删除前先踢下线 | `system:user:delete` |

#### 角色管理（`/api/admin/system/roles`）

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/api/admin/system/roles?keyword=&page=1&size=10&paged=true` | 角色列表：默认分页返回 `PageVO`（含每个角色已授权的 `menus`：`menuId` + `actions`），`paged=false` 返回全部匹配项；`keyword` 模糊匹配编码/名称/描述，`size` 最大 100 | `system:role` |
| GET | `/api/admin/system/roles/options` | 启用状态的角色下拉选项（`id/code/name`） | `system:role` 或 `system:user` |
| POST | `/api/admin/system/roles` | 新增角色（编码 2-32 位字母开头，可含字母/数字/下划线/冒号/横线） | `system:role:add` |
| PUT | `/api/admin/system/roles/{id}` | 编辑角色名称、描述、状态与页面权限（`menus` 中每项为页面 `menuId` 及授予的 `actions`） | `system:role:edit` |
| DELETE | `/api/admin/system/roles/{id}` | 删除角色（`id` 为 UUID）；内置角色或仍有用户使用的角色不可删除 | `system:role:delete` |

#### 菜单管理（`/api/admin/system/menus`）

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/api/admin/system/menus` | 菜单树（仅目录与页面，按 `sort`、创建时间升序组装 `children`；页面节点返回 `permissions` 数组；供路由、角色授权树、菜单表单上级选择与导出使用） | `system:menu` 或 `system:role` |
| GET | `/api/admin/system/menus/list?keyword=&page=1&size=10&paged=true` | 菜单管理平铺列表：默认分页返回 `PageVO`（行内含 `parentTitle`），`paged=false` 返回全部匹配项；`keyword` 模糊匹配名称/路由名称/路径/权限标识，`size` 最大 100 | `system:menu` 或 `system:role` |
| GET | `/api/admin/system/menus/export` | 导出完整菜单树 JSON（页面含 `permissions`，供另一环境导入） | `system:menu` 或 `system:role` |
| POST | `/api/admin/system/menus/import` | 导入菜单 JSON：按 UUID 优先、其次按路由名称匹配，已存在则更新、不存在则新增（不删除现有菜单）；页面权限按 `permissions` 导入并兼容旧版按钮节点 | `system:menu:add` 或 `system:menu:edit` |
| POST | `/api/admin/system/menus` | 新增菜单：`page=true`（默认）为页面（权限标识由访问路径自动生成，`permissions` 为勾选的页面权限列表）；`page=false` 为目录 | `system:menu:add` |
| PUT | `/api/admin/system/menus/{id}` | 编辑菜单（`id` 为 UUID），校验上级菜单不能选自身或子孙菜单；页面权限通过 `permissions` 更新 | `system:menu:edit` |
| DELETE | `/api/admin/system/menus/{id}` | 删除菜单（`id` 为 UUID）；存在子菜单时不可删除，删除后一并清理角色关联 | `system:menu:delete` |

#### 文件上传（`/api/admin/files`、`/uploads`）

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/uploads/**` | 已上传文件静态访问（如 `/uploads/2026/12/xxx.png`），由 `app.upload.dir` 映射 | 免登录 |
| POST | `/api/admin/files/upload` | 通用文件上传（`multipart/form-data`，字段 `file`）；白名单：图片与常见文档/压缩包，单个 ≤10MB；返回 `url`、`name`、`size`、`contentType` | 需登录且具备 `files` |
| POST | `/api/admin/auth/profile/avatar` | 上传并更新当前用户头像；仅图片（jpg/jpeg/png/gif/webp/bmp）且 ≤5MB；返回更新后的用户信息 | 需登录 |

### App 端（前缀 `/api/app`）

| 方法 | 路径 | 说明 | 登录 / 权限 |
| --- | --- | --- | --- |
| POST | `/api/app/auth/login` | 账号密码登录，返回 `tokenName`、`tokenValue`、`expiresIn`、`refreshToken`、`user` | 免登录 |
| POST | `/api/app/auth/refresh` | 无感刷新：用一次性 `refreshToken` 换新 token 与 refreshToken | 免登录 |
| POST | `/api/app/auth/register` | 自助注册，默认分配普通用户角色，不自动登录 | 免登录 |
| POST | `/api/app/auth/qr/scan` | App 端扫码上报（状态变为 `SCANNED`），`ticket` 取自二维码内容 `practice://qr-login?ticket=xxx` | 需登录（App 当前账号） |
| POST | `/api/app/auth/qr/confirm` | App 端确认登录（需先 `scan`），仅本人扫描的二维码可确认 | 需登录（App 当前账号） |
| POST | `/api/app/auth/qr/cancel` | App 端取消登录（仅本人扫描且未确认的二维码可取消） | 需登录（App 当前账号） |
| GET | `/api/app/auth/profile` | 当前登录用户信息（含角色编码、角色名、权限标识列表） | 需登录 |
| POST | `/api/app/auth/logout` | 退出登录，注销当前 token 并吊销 App 端 refreshToken | 需登录 |
| GET | `/api/app/auth/heartbeat` | 心跳/登录态检测，token 失效时返回 401 | 需登录 |
| GET | `/api/app/auth/sessions` | 当前账号设备列表：`online` 按 WebSocket 长连接判断真实在线，含 `active` 标识 token 是否仍有效；离线记录保留 30 天 | 需登录 |
| POST | `/api/app/auth/sessions/kick` | 踢指定会话下线 | 需登录 |

说明：返回的 `url` / `avatar` 为完整访问地址（由后端按当前请求的协议、域名、端口补全，如 `http://localhost:8080/uploads/2026/12/xxx.png`），前端无需拼接服务地址；数据库保存相对路径 `/uploads/...`，文件按 `yyyy/MM` 分目录、UUID 重命名存储在 `app.upload.dir`（默认 `./uploads`）。

## 导入 Apifox

1. 打开 Apifox → 左侧「项目设置」→「导入数据」→ 选择「OpenAPI/Swagger」。
2. 选择本仓库的 `docs/apifox-openapi.json`（OpenAPI 3.0.3），导入后按标签生成「后台-认证与会话」「后台-用户管理」「后台-角色管理」「后台-菜单管理」「后台-文件上传」「App-认证与会话」「App-扫码登录」七个目录，共 31 个路径、37 个接口及全部数据模型。
3. 文档中的 `servers` 为生产环境 `http://47.117.109.213`，接口路径已带 `/api/admin`、`/api/app` 前缀；本地直连后端（`http://localhost:8080`）调试时去掉 `/api` 前缀（即 `/admin/**`、`/app/**`）。
4. 文档已配置全局 Bearer 鉴权（`bearerAuth`）：登录接口返回 `data.tokenValue` 后，将其写入 Apifox 环境变量（如 `token`），并在「环境 → 全局 Header」中添加 `Authorization: Bearer {{token}}` 即可调试需登录接口。
5. 扫码登录联调顺序：`/api/admin/auth/qr/create` 获取 `ticket` → App 端（需已登录）调用 `/api/app/auth/qr/scan` 上报扫码 → 再调用 `/api/app/auth/qr/confirm` 确认（或 `/api/app/auth/qr/cancel` 取消）→ Web 端轮询 `/api/admin/auth/qr/status` 至 `CONFIRMED` 获取 token。服务支持多端在线，扫码确认只会新增一个 Web 端会话，App 端登录态保持在线。
6. 文件上传调试：`POST /api/admin/files/upload`、`POST /api/admin/auth/profile/avatar` 的 Body 选择 `form-data`，添加字段 `file` 并将类型改为 File 选择文件；`/api/admin/files/upload` 还需当前账号具备 `files` 权限（admin 自动拥有，普通角色需在角色管理中勾选「文件上传」菜单）；返回的 `url` 为完整访问地址（如 `http://localhost:8080/uploads/2026/12/xxx.png`），可直接访问。

## 参考文档

- [Spring Boot 4.2.1 官方文档](https://docs.spring.io/spring-boot/4.2.1/reference/)
- [Spring Data JPA](https://docs.spring.io/spring-boot/4.2.1/reference/data/sql.html#data.sql.jpa-and-spring-data)
- [Spring Data Redis](https://docs.spring.io/spring-boot/4.2.1/reference/data/nosql.html#data.nosql.redis)
- [Gradle 构建文档](https://docs.gradle.org)
