# springboot-server

`practice-web` 管理后台服务端（Spring Boot 4 + MySQL + Redis + Sa-Token）。

## 目录结构

```
springboot-server
├── build.gradle.kts            # 依赖与打包配置，产物 build/libs/app.jar
├── settings.gradle.kts
├── application-local.yml       # 连接配置模板（可提交，勿填真实密码）
├── application-secret.yml      # 本地真实连接配置（已 gitignore）
├── deploy/
│   ├── init-db.sql             # 建库 / 建表 / 初始数据
│   ├── app.sh                  # 服务器启停脚本
│   └── app.service             # systemd 配置模板
├── docs/apifox-openapi.json    # 接口文档（导入 Apifox）
└── src/main/java/...           # common / config / controller / service / repository / entity / dto
```

## 部署

1. 本地打包：

```powershell
.\gradlew.bat bootJar
```

2. 服务器应用目录（如 `/opt/app`）只需要这些文件：

```
/opt/app
├── app.jar
├── app.sh                    # 用脚本启停时
├── application-local.yml     # 填服务器上真实的 DB / Redis 连接信息
└── application-secret.yml    # 若密码单独放此文件
```

3. 上传并重启（一键）：

```powershell
.\gradlew.bat bootJar; scp .\build\libs\app.jar 用户名@服务器IP:/opt/app/app.jar; ssh 用户名@服务器IP "cd /opt/app && ./app.sh restart"
```

### 启停方式一：脚本

```bash
chmod +x app.sh   # 首次
./app.sh start    # 启动
./app.sh stop     # 停止
./app.sh restart  # 重启
./app.sh status   # 状态
./app.sh logs     # 实时日志（app.log）
```

### 启停方式二：systemd（推荐线上）

```bash
sudo cp deploy/app.service /etc/systemd/system/app.service   # 按实际修改 WorkingDirectory 与 java 路径
sudo systemctl daemon-reload
sudo systemctl enable --now app
```

日常：`sudo systemctl restart app`、`sudo systemctl status app`、`sudo journalctl -u app -f`。
两种方式二选一，不要同时对同一个 jar 使用。
