# PC 硬件温度实时监控系统

## 目录结构

- `c-temp-monitor.c` — C 程序，用于读取 CPU 温度并输出 JSON。
- `backend/` — Java 后端服务项目。
  - `src/main/java/...` — Java 源代码。
  - `src/main/resources/static/` — 前端页面静态资源。

## 运行要求

- Windows 系统
- JDK 17 或更高版本
- 无需安装 Maven

## 编译 C 程序

### Windows
```powershell
cd c:\Users\m1370\Desktop\2
gcc -o backend\cpu_temp_reader.exe c-temp-monitor.c
```

### Linux
```bash
cd /path/to/2
gcc -o backend/cpu_temp_reader c-temp-monitor.c
chmod +x backend/cpu_temp_reader
```

## 运行 Java 后端（无需 Maven）

1. 编译后端 Java 源代码：

```powershell
cd c:\Users\m1370\Desktop\2\backend
javac -d out src\main\java\com\example\temperature\TemperatureApplication.java src\main\java\com\example\temperature\service\TemperatureService.java src\main\java\com\example\temperature\controller\TemperatureController.java
```

2. 启动后端服务：

```powershell
cd c:\Users\m1370\Desktop\2\backend
java -cp out com.example.temperature.TemperatureApplication
```

3. 打开浏览器访问：

- `http://localhost:8081/`

## 自动打开 OpenHardwareMonitor

如果你希望后端自动启动 OpenHardwareMonitor：

- 将 `OpenHardwareMonitor.exe` 放在 `backend` 文件夹中，或在环境变量中设置 `OPENHARDWAREMONITOR_PATH`。
- 如果 OpenHardwareMonitor 的 Remote Web Server 端口不是默认 `8085`，可以设置环境变量：

```powershell
$env:OPENHARDWAREMONITOR_PORT = '你的端口'
```

后端会在每次读取温度前检查 `http://127.0.0.1:8085/data.json` 是否可用；如果不可用，它会尝试自动启动 `OpenHardwareMonitor.exe`。

> 重要：OpenHardwareMonitor 需要启用 Remote Web Server 才能返回 `data.json`。如果你看到 `curl` 访问 `http://127.0.0.1:8085/data.json` 连接失败，说明 OHM 已打开但还没有启用远程 Web 服务器。
>
> 手动启用步骤：
> 1. 运行 `OpenHardwareMonitor.exe`。
> 2. 在菜单中选择 `Options`。
> 3. 启用 `Remote Web Server` 或 `Web Server` 选项。
> 4. 确保端口设置与 `OPENHARDWAREMONITOR_PORT` 相同（默认 `8085`）。
> 5. 刷新 `http://localhost:8081/`。

## 远程启用 OHM Remote Web Server

后端新增了一个远程接口，可以尝试自动打开 OHM 配置并启动 Web Server：

```powershell
Invoke-RestMethod -Method Post http://localhost:8081/api/enable-ohm
```

此接口会：

- 查找 `OpenHardwareMonitor.exe` 或 `LibreHardwareMonitor.exe`
- 查找并修改同目录下的 `OpenHardwareMonitor.config` 或 `LibreHardwareMonitor.config`
- 将 `runWebServerMenuItem` 设为 `true`
- 将 `listenerPort` 设为当前 `OPENHARDWAREMONITOR_PORT`（默认 `8085`）
- 启动 OHM 并检测 `http://127.0.0.1:8085/data.json`

如果你希望后端具备远程启用功能，确保 OHM 可执行文件与配置文件位于项目目录中，或者设置：

```powershell
$env:OPENHARDWAREMONITOR_PATH = 'C:\path\to\OpenHardwareMonitor.exe'
$env:OPENHARDWAREMONITOR_PORT = '8085'
```

## 前端页面

前端文件位于：

- `backend/src/main/resources/static/index.html`
- `backend/src/main/resources/static/styles.css`
- `backend/src/main/resources/static/script.js`

后端会自动从这个目录提供静态页面。

## 备注

- 后端会在 `http://localhost:8081/api/current-temp` 提供温度数据。
- 如果 `cpu_temp_reader.exe` 在 `backend` 目录外，请修改 `TemperatureService.java` 中 `determineCommand()` 方法，或者将可执行文件复制到 `backend` 目录。
- 你现在可以直接使用 JDK 运行后端，无需 Maven。
# pc-
