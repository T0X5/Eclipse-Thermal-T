<div align="center">

<img src="assets/icon.png" width="180" height="180" alt="定制温控图标">

<h1><b>定制温控</b></h1>

### 面向小米与 REDMI 设备的独立温控加解密修改编辑应用

[![Stars][stars-badge]][stars-url]
[![Release][release-badge]][release-url]
[![Downloads][download-badge]][download-url]
[![License][license-badge]][license-url]
[![Kotlin][kotlin-badge]][kotlin-url]
[![Rust][rust-badge]][rust-url]

</div>

[stars-badge]: https://img.shields.io/github/stars/Asphyxia-QAQ/Eclipse-Thermal-Android?style=for-the-badge&logo=github
[stars-url]: https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android
[release-badge]: https://img.shields.io/github/v/release/Asphyxia-QAQ/Eclipse-Thermal-Android?style=for-the-badge&logo=android&label=Release
[release-url]: https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android/releases/latest
[download-badge]: https://img.shields.io/github/downloads/Asphyxia-QAQ/Eclipse-Thermal-Android/total?style=for-the-badge&logo=download
[download-url]: https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android/releases
[license-badge]: https://img.shields.io/badge/License-GPL--3.0-blue?style=for-the-badge
[license-url]: LICENSE
[kotlin-badge]: https://img.shields.io/badge/UI-Kotlin%20%2B%20Compose-blue?style=for-the-badge&logo=kotlin
[kotlin-url]: app
[rust-badge]: https://img.shields.io/badge/Core-Rust-orange?style=for-the-badge&logo=rust
[rust-url]: core

## **简介**

> 面向小米与 REDMI 设备的独立 Root 温控工具：读取、解密、修改、编辑并应用配置，无需刷入模块。

`定制温控`基于 Kotlin、Jetpack Compose 与 Rust，提供原生界面和配置处理能力。

## **四种模式**

生成定制模板时，密文沿用各文件原有的密钥，明文（如部分机型的 `thermal-chg-only.conf`）使用同目录中最常用的密钥加密。

切换定制模式前会清空 `/data/vendor/thermal/config/`，包括隐藏文件和子目录。仅在写入期间临时保留旧内容用于失败回滚；切换成功后删除。请提前导出需要保留的数据。

- ### **夏日限定（cool）**

  保留频率限制，主要放宽温度触发点。

  - 非频率类监控段从 60℃ 起逐档递增。
  - CPU Boost 段调整为 15℃ 触发。
  - 使用 `thermal-normal.conf` 中的 SS-CPU 档位覆写其他配置。

- ### **深度定制（pro）**

  在夏日限定基础上放宽充电限制。

  - 充电电流档位放宽，降低充电触发限制。
  - 不限制 CPU Boost。
  - 其余策略与夏日限定一致。

- ### **极致性能（extreme）**

  移除 CPU、GPU、APU、NPU 等频率限制段，包括游戏场景中的频率段。

  - 保留温度监控与传感器配置。
  - 更激进地释放性能，发热和功耗可能明显增加。

- ### **丧心病狂（danger）**

  仅保留传感器相关配置，从 `[BAT_SOC]` 段截取至 `[VIRTUAL-SENSOR*]` 段结束。

  - 其余配置全部移除；没有 `BAT_SOC` 时使用空配置占位。
  - **风险最高，不建议日常使用。**

## **官方模板**

「恢复官方温控」解除锁定并清空覆盖目录；「使用官方模板」则从 `/odm/etc`（缺少主配置时回退至 `/vendor/etc`）直接复制原厂 `thermal*.conf`，不重新加工。系统目录另有 `files.ini` 标识当前模式。切换会替换现有配置，请先导出需要保留的修改。

## **其他功能**

- **温控管理**：查看电池温度、服务状态和模式；恢复官方温控时自动解除配置锁定。
- **禁止温控降亮度**（工具 → 配置管理）：从本机 `/product/etc/displayconfig/common_multi_factor_thermal_brightness_control.xml` 生成 `/data/system/displayconfig/cloud_multi_factor_thermal_brightness_control.xml`，仅将各 `<nit>` 数值改为 `10000`。开关表示文件状态，启用或关闭后需手动重启。开启时覆盖同名文件，不保留备份。关闭开关或恢复官方温控时移除匹配的亮度覆盖文件。锁定系统配置会同时锁定该文件，先锁定再开启也会自动加锁。
  - `10000` 是亮度上限参数，并非强制亮度。系统云控更新可能覆盖配置；电池、低电量和硬件保护仍可限制亮度。高温高亮使用可能增加发热、耗电及屏幕老化。
- **性能调节**：夏日限定和深度定制支持按场景调整 CPU、GPU、Boost 及高温停用核心；修改前先预览。
- **原生编辑器**：支持配置解密、搜索、区域定位、语法高亮、撤销与重做，增量处理长文档。
- **主题与工具**：MIUIX / MD3E、深色模式、Monet 自定义强调色、液态玻璃悬浮底栏、模板生成、配置锁定和批量处理。

## **适用范围**

- ARM64、Android 10 及以上、内核 **5.10 及以上**，已获得 Root 权限。
- 需要小米温控服务 `mi_thermald`、原厂温控文件，以及 `/data/vendor/thermal/config` 目录；原厂配置位于 `/odm/etc` 或 `/vendor/etc`。
- Monet 取色需 Android 12+；模糊和液态玻璃需 Android 13+ 及图形支持，均默认关闭。
- 最低 Android 版本是安装门槛，不代表所有机型与系统均已验证。

旧版 Eclipse 模块请先停用并重启。不要与其他温控管理器同时使用。

> [!WARNING]
> 修改温控可能导致过热、异常关机、数据丢失或硬件损坏。请备份重要数据并确认有恢复手段。卸载 APK 或清除数据**不会还原系统温控配置**。

## **安装与升级**

前往 [Releases](https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android/releases) 下载 APK，安装后授予 Root 权限。

旧测试版使用 Android 调试签名，与 1.1.0 的正式签名不同：请先备份并恢复官方温控，卸载旧测试版，再安装正式版。之后正式版本可直接覆盖更新。

**卸载前**：先备份需要保留的配置，到「温控 → 恢复官方温控」，确认服务正常后再卸载。此操作会自动解锁并清空 `/data/vendor/thermal/config/`，包括隐藏文件、子目录和第三方文件，不另做备份。随后重启温控服务，系统可能重新生成原厂文件。

## **数据目录**

| 内容 | 位置 |
|---|---|
| 本地模板、锁定偏好 | 应用私有 `no_backup/Eclipse-thermal/` |
| 旧版数据迁移来源 | `/data/adb/eclipse-md3/` |
| 批量导出目录 | `/sdcard/Eclipse/` |

## **从源码构建**

需要 JDK 25、Android SDK Platform 37.2、Build Tools 37.0.0，以及支持 `aarch64-unknown-linux-musl` 的 Rust 工具链。仓库包含 Gradle Wrapper，不包含预编译温控核心。

```bash
# Clone
git clone https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android.git
cd Eclipse-Thermal-Android

# Rust target
rustup target add aarch64-unknown-linux-musl
export CARGO="$(command -v cargo)"

# Build
./gradlew :app:assembleDebug
```

`ANDROID_HOME` 需指向 Android SDK。Gradle 会调用 Cargo 编译 ARM64 静态可执行文件，并作为 `libeclipse.so` 打入 APK。跨架构构建若缺少链接器，可通过 `CARGO_TARGET_AARCH64_UNKNOWN_LINUX_MUSL_LINKER` 指定交叉链接器，例如 Rust 工具链提供的 `rust-lld`。

### 测试

```bash
(cd core && cargo test --locked && cargo clippy --locked --all-targets -- -D warnings)
./gradlew :app:lintRelease
```

### 发布签名

版本名读取 `core/Cargo.toml`，升级时同步更新 `core/Cargo.lock` 并递增 `app/build.gradle.kts` 的 `versionCode`。

未配置签名时生成未签名 Release APK。正式构建通过环境变量提供：`ECLIPSE_KEYSTORE`、`ECLIPSE_STORE_PASSWORD`、`ECLIPSE_KEY_ALIAS`、`ECLIPSE_KEY_PASSWORD`。请在可信的本地或 CI 环境中使用 Secrets，不要提交签名密钥。

## **致谢**

- [MIUIX](https://github.com/compose-miuix-ui/miuix)：界面组件、图标与模糊效果。

## **许可**

本项目基于 [Asphyxia-QAQ / Eclipse-Thermal](https://github.com/Asphyxia-QAQ/Eclipse-Thermal) 改编，非上游官方发行版，独立维护于 **Eclipse-Thermal-Android**。

采用 [GNU GPL v3](LICENSE)。发布二进制时，请同时提供该版本对应的完整源码与构建说明。第三方许可见 [THIRD_PARTY.md](THIRD_PARTY.md)。
