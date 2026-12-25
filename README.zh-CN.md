# WeatherBridge

[English](README.md) · **简体中文** · [下载 APK](https://github.com/Angle084/WeatherBridge/releases/latest) · [反馈问题](https://github.com/Angle084/WeatherBridge/issues)

在小米**国行 ROM** 上，把系统语言从简体中文切换成其他语言后，可能会遇到两个问题：点「降水预报」打不开雷达图；「空气质量」能打开，却没有地图。WeatherBridge 是一个 LSPosed 模块，让你保留喜欢的系统语言，同时继续使用天气原有的两张地图。

**先核对 ROM 和应用版本。** 国行 ROM 使用英文，不等于国际版 ROM。模块保留小米原有的 ROM 版本判断、地区覆盖和数据有效性检查，不提供新天气数据、不翻译地图，也不为国际版 ROM 开启地图服务。

## 兼容范围

首个公开版本 **0.3.1** 针对以下组合适配：

| 组件 | 已验证环境 |
| --- | --- |
| 手机与系统 | REDMI K90 Pro Max，国行 HyperOS 4 `OS4.0.8.0.XPMCNXM`，Android 17，ARM64 |
| 天气 | `com.miui.weather2` · `18.0.1.4-R`（`180001040`） |
| System SDK（系统服务组件） | `com.miui.core` · `1.20.2.6-18`（`1202618`） |
| 框架 | LSPosed `2.2.3 (7982)` · libxposed API 102 · Zygisk Next `1.5.3` |

模块本身需要 Android 13 及以上、ARM64。**能安装不代表一定能适配。** 模块会检查目标构建，遇到未识别的代码会跳过。降水雷达还需要框架支持在 HyperOS Runtime 应用中加载原生模块。其他机型和构建尚未验证。

地图适配没有语言白名单。繁体中文环境已验证两张地图；英文环境也已验证空气质量地图。模块设置页提供简体中文、繁体中文和英文。

## 安装与使用

1. 确认 LSPosed 已正常工作并支持 API 102，从 [Releases](https://github.com/Angle084/WeatherBridge/releases/latest) 下载并安装正式签名 APK。
2. 在 LSPosed 中启用 **WeatherBridge**，确认两个静态作用域：**System SDK**（`com.miui.core`）和**天气**（`com.miui.weather2`）。无需勾选系统框架或系统界面。
3. 打开模块，按需开启「空气质量地图」和「降水雷达」。两个开关相互独立，默认关闭。
4. 先重启 **System SDK**，再重启**天气**。主页右上角提供快捷重启，打开面板会检查 Root 授权。也可以手动重启目标应用，不必为快捷操作授权。重启 System SDK 可能短暂影响其他小米服务。
5. 打开天气，点击「降水预报」查看雷达，或进入「空气质量」查看地图。请选用小米原本就有相应数据的城市和时段测试。

要恢复原状，关闭开关或在 LSPosed 中停用模块，再重启两个目标应用。模块不修改小米原始 APK 或系统分区。

## 常见问题

- **地图仍未出现：** 对照上表核实两个应用的版本号，确认作用域并重启目标进程。模块已加载不代表当前城市一定有雷达覆盖或有效的降水数据。
- **模块更新后：** LSPosed 可尝试热重载 System SDK 内的 Java 模块。天气原生代码更新仍需重启天气。若热重载失败，请重启两个目标进程。
- **气泡显示「%d 公里外正在下雨」：** 地图直接展示收到的降水描述。模块不会猜测或填入一个距离。
- **安装时提示签名冲突：** 内测版与公开版使用不同证书。请先记下开关设置，卸载内测版 WeatherBridge 后再安装公开版，重新检查模块作用域和开关。不要卸载小米天气或 System SDK。

[反馈问题](https://github.com/Angle084/WeatherBridge/issues)时，请附上机型、系统版本、系统语言、两个目标应用的版本、LSPosed 版本和出问题的地图。提交截图或日志前，请遮挡位置、账号和无关信息。

## 校验安装包

每个 Release 提供 APK 和配套的 `.sha256` 文件。使用 Android SDK Build Tools 执行 `apksigner verify --print-certs WeatherBridge-0.3.1.apk`，核对正式签名证书的 SHA-256 指纹：

```text
FB:D2:FF:18:31:C8:E5:A8:15:8A:6A:51:F4:07:87:34:EE:99:E6:47:AC:62:68:C3:F4:4F:CF:5C:BA:32:25:35
```

## 从源码构建

使用 JDK 21、Android SDK Platform `37.2`、NDK `28.2.13676358` 和 CMake `3.22.1`。配置 `ANDROID_HOME`，或在不提交到仓库的 `local.properties` 中设置 `sdk.dir`。编译不需要小米原始安装包或发布密钥。

```sh
./gradlew :app:test :app:lintRelease :app:assembleDebug :app:assembleRelease
```

Windows 请使用 `gradlew.bat`。默认 Release 产物未签名。完成两种构建后，可运行 `uv run --with unicorn==2.1.4 --with pyelftools==0.32 python app/src/test/rain_gate_test.py` 进行可选的 ARM64 离线测试。测试使用合成调用帧，不依赖天气 APK。

## 致谢与许可

项目使用 [libxposed](https://github.com/libxposed/api) 与 [Miuix](https://github.com/compose-miuix-ui/miuix)，界面与实现思路参考了 [HyperLight](https://github.com/KiminonawaResa/HyperLight) 和 [KeiHome](https://github.com/hosizoraru/KeiHome)。

WeatherBridge 由 [Angle084](https://github.com/Angle084) 独立开发，与小米无隶属关系。原创源码采用 [Apache-2.0](LICENSE) 许可，相关声明见 [NOTICE](NOTICE)。项目不包含小米应用、天气数据或地图资源。
