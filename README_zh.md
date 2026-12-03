# FiveGTile

[English](README.md) | 简体中文

一个极简的 Android 快捷设置磁贴应用（`com.snowball.fivegtile`），借助 Root 权限在下拉通知栏 / 控制中心一键快速切换 **5G（NR）与 4G**，无需跳转系统设置页。

全程零 UI 框架、零后台常驻、开启 R8 代码与资源压缩，Release APK 体积约 60 KB。

## 特性

- **极致精简**：仅使用 Android 原生 `TileService` 与单张 24dp 矢量图标（`ic_5g.xml`）。无 `Activity`、无桌面图标、无 AndroidX / Material / Compose、无协程、无本地数据库。
- **零后台驻留**：Manifest 声明 `TOGGLEABLE_TILE=true` 且不启用 `ACTIVE_TILE`，仅在下拉控制中心时由 SystemUI 按需唤醒绑定。
- **保留运营商原有制式位**：读取当前允许网络制式掩码后仅通过异或翻转 bit 19（`NR`，`1 shl 19`），不硬编码覆盖其余低位制式。
- **双卡默认流量卡自动识别**：通过 `SubscriptionManager.getDefaultDataSubscriptionId()` 配合 `SubscriptionManager.getSlotIndex(subId)` 自动识别当前默认数据卡槽（异常时回退至卡槽 `0`）。
- **多格式输出解析**：兼容 `cmd phone` 返回的 `|` 分隔枚举文本（如 `LTE|LTE_CA|NR`）、20 位二进制串以及十进制整数掩码。
- **防抖与状态降级**：切换期间加锁防止重复点击，下发后延时 `1500 ms` 回读基带状态；无 Root 权限或基带查询失败时安全降级为 `STATE_UNAVAILABLE` 并提示 `No Root` 或 `SIM<n> · Error`。

## 实现原理

1. 根据系统默认数据订阅获取目标卡槽索引（`SIM1` 对应 slot `0`，`SIM2` 对应 slot `1`）。
2. 通过 [`libsu`](https://github.com/topjohnwu/libsu) 常驻 Root Shell 查询当前允许的网络制式：
   ```sh
   cmd phone get-allowed-network-types-for-users -s <slot>
   ```
3. 解析返回值并翻转 bit 19（`NR`）。
4. 将更新后的 20 位二进制掩码写回电话服务：
   ```sh
   cmd phone set-allowed-network-types-for-users -s <slot> <20位二进制掩码>
   ```
5. 刷新磁贴状态（`STATE_ACTIVE` / `STATE_INACTIVE`，副标题显示 `SIM<n> · 5G` 或 `SIM<n> · 4G`），并在 `1500 ms` 后回读基带确认最终状态。

## 运行环境要求

- **Android 13 及以上**（`minSdk = 33`，`targetSdk = 36`）
- **Root 权限**（Magisk / KernelSU / APatch）
- 系统固件支持 AOSP `cmd phone get-allowed-network-types-for-users` 与 `set-allowed-network-types-for-users` 接口

> 已在 **红米 Note 12T Pro（ColorOS 17 / Android 17 / SDK 37，KernelSU）** 实机验证通过。

## 安装与使用

1. 安装 APK（自行编译或通过 ADB 安装）：
   ```sh
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```
2. **授予 Root 权限**：
   - **KernelSU / APatch**：由于本应用没有桌面启动 `Activity`，请打开 Root 管理器的「超级用户」列表，找到 `com.snowball.fivegtile`（`5G Switch`）手动开启 Root 授权。
   - **Magisk**：在首次添加或点击磁贴弹出授权框时允许 Root 权限。
3. **添加到控制中心**：
   - 下拉控制中心 → 点击编辑磁贴 → 将 **5G** 开关拖入常用区域。
4. **防拦截设置（第三方 ROM / 墓碑用户注意）**：
   - 请确保未在系统电池优化或墓碑/冻结模块中对 `com.snowball.fivegtile` 启用「完全冻结」，以免 SystemUI 绑定 `TileService` 超时。

## 从源码构建

### 环境依赖

- JDK 17+
- Android SDK（Platform API 36 / Build-Tools 36.0.0）
- 项目自带 Gradle Wrapper（`./gradlew`）

### Release 签名配置（可选）

如需构建已签名的 Release APK：

1. 将 `keystore.properties.example` 复制为 `keystore.properties`。
2. 填入你自己的签名文件路径、alias 与密码（`keystore.properties` 与 `*.jks` 已被 `.gitignore` 忽略，不会提交到仓库）。

若不提供 `keystore.properties`，运行 `./gradlew assembleRelease` 将正常生成未签名 Release APK。

### 构建命令

```sh
# 构建 Debug APK
./gradlew assembleDebug

# 构建 Release APK（启用 R8 混淆与资源压缩）
./gradlew assembleRelease
```

构建产物位于 `app/build/outputs/apk/release/`。

## 目录结构

```text
FiveGTile/
├── app/
│   ├── src/main/
│   │   ├── AndroidManifest.xml                  # 仅注册 TileService，无 Activity
│   │   ├── java/com/snowball/fivegtile/
│   │   │   └── FiveGTileService.kt              # 磁贴生命周期与制式位掩码核心逻辑
│   │   └── res/drawable/
│   │       └── ic_5g.xml                        # 单张 24dp 矢量图标
│   ├── build.gradle.kts                         # 仅依赖 libsu:core:6.0.0
│   └── proguard-rules.pro                       # TileService 与 libsu 的 R8 保留规则
├── build.gradle.kts
├── gradle.properties
├── settings.gradle.kts                          # 配置 JitPack 仓库以拉取 libsu
├── keystore.properties.example
├── LICENSE
├── README.md
└── README_zh.md
```

## 开源协议

本项目基于 [MIT License](LICENSE) 开源。
