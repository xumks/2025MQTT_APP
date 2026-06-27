# 视力保护仪 Android App

一款基于 Android 原生开发的视力保护监测应用，通过 MQTT 与下位机设备通信，实时展示光线强度、坐姿距离和用眼时长，并根据阈值触发状态提醒、声音报警和历史统计。

## 应用截图

![视力保护仪截图](./ScreenShot_2026-06-27_161722_370.png)

## 功能特性

- 实时监测光线强度、坐姿距离、用眼时长。
- 通过 MQTT 接收下位机传感器数据。
- 支持光线、坐姿距离、用眼时长阈值配置。
- 双击数据卡片可快速修改对应阈值。
- 阈值变更后自动通过 MQTT 下发到设备端。
- 异常状态触发界面提醒、Toast 提示和本地报警音。
- 支持在线/离线连接状态显示。
- 支持历史记录列表和当日统计数据展示。
- 使用 `SharedPreferences` 本地保存阈值和历史数据。

## 技术栈

- 开发语言：Java
- 构建工具：Gradle Kotlin DSL
- Android Gradle Plugin：8.7.2
- 最低系统版本：Android 7.0，API 24
- 目标 SDK：Android 14，API 34
- UI 组件：AppCompat、Material Components、ConstraintLayout、CardView、RecyclerView
- MQTT 客户端：Eclipse Paho MQTT Client
- JSON 处理：Gson、org.json

## MQTT 配置

应用默认连接公共 EMQX Broker：

| 配置项 | 默认值 |
| --- | --- |
| Broker | `tcp://broker.emqx.io:1883` |
| 用户名 | `emqx28APP` |
| 密码 | `public` |
| 订阅主题 | `znhyy/from_esp` |
| 发布主题 | `znhyy/to_esp` |

### 设备上报数据

下位机向 `znhyy/from_esp` 发布 JSON 数据：

```json
{
  "light": 80,
  "csb_val": 20,
  "elapsed_seconds": 120
}
```

字段说明：

| 字段 | 说明 | 单位 |
| --- | --- | --- |
| `light` | 光线强度 | lux |
| `csb_val` | 坐姿距离 | cm |
| `elapsed_seconds` | 用眼时长 | 秒 |

### App 下发阈值

App 修改阈值后向 `znhyy/to_esp` 发布 JSON 数据：

```json
{
  "light_yuzi": 50,
  "csb_yuzi": 5,
  "eye_yuzi": 60
}
```

字段说明：

| 字段 | 说明 | 单位 |
| --- | --- | --- |
| `light_yuzi` | 光线强度阈值 | lux |
| `csb_yuzi` | 坐姿距离阈值 | cm |
| `eye_yuzi` | 用眼时长阈值 | 秒 |

## 运行项目

### 环境要求

- Android Studio Ladybug 或更新版本
- JDK 11 或更新版本
- Android SDK 34
- 可访问 MQTT Broker 的网络环境

### 使用 Android Studio

1. 使用 Android Studio 打开项目根目录。
2. 等待 Gradle 同步完成。
3. 连接 Android 设备或启动模拟器。
4. 点击 Run 运行 `app` 模块。

### 使用命令行

Windows：

```powershell
.\gradlew.bat assembleDebug
```

macOS / Linux：

```bash
./gradlew assembleDebug
```

构建完成后，Debug APK 位于：

```text
app/build/outputs/apk/debug/app-debug.apk
```

## 权限说明

应用在 `AndroidManifest.xml` 中声明了以下权限：

| 权限 | 用途 |
| --- | --- |
| `INTERNET` | 连接 MQTT Broker |
| `WAKE_LOCK` | 保持必要的运行状态 |
| `SEND_SMS` | 预留短信提醒能力 |
| `CALL_PHONE` | 预留电话提醒能力 |

## 目录结构

```text
.
├── app
│   ├── libs
│   │   ├── MPAndroidChart-V3.0.3.jar
│   │   └── org.eclipse.paho.client.mqttv3-1.2.5.jar
│   └── src/main
│       ├── java/com/example/a2025_guaizhang/MainActivity.java
│       ├── res/drawable
│       ├── res/layout
│       ├── res/menu
│       ├── res/raw
│       └── AndroidManifest.xml
├── gradle
├── ScreenShot_2026-06-27_161722_370.png
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```

## 主要交互

- 首页展示实时状态，包括光线强度、坐姿距离、用眼时长和总警告状态。
- 双击光线、坐姿距离或用眼时长卡片，可弹出阈值设置框。
- 底部导航可在首页和历史记录页面之间切换。
- 设备数据超过阈值时，页面显示异常状态并播放对应报警音。

## 注意事项

- MQTT Broker、用户名、密码和主题当前写在 `MainActivity.java` 中，部署前可按实际设备配置修改。
- 公共 Broker 适合测试，正式使用建议改为自建 Broker 并启用认证与 TLS。
- 若 Android 版本较高，涉及短信或电话能力时需要在运行时申请并处理对应权限。
