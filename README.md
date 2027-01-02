<div align="center">

<img src="assets/icon.png" width="180" height="180" alt="定制温控图标">

<h1><b>定制温控T</b></h1>

### 面向小米与 REDMI 设备的独立温控加解密修改编辑应用

[![Stars][stars-badge]][stars-url]
[![Release][release-badge]][release-url]
[![Downloads][download-badge]][download-url]
[![License][license-badge]][license-url]
[![Kotlin][kotlin-badge]][kotlin-url]
[![Rust][rust-badge]][rust-url]

</div>

[stars-badge]: https://img.shields.io/github/stars/T0X5/Eclipse-Thermal-T?style=for-the-badge&logo=github
[stars-url]: https://github.com/T0X5/Eclipse-Thermal-T
[release-badge]: https://img.shields.io/github/v/release/T0X5/Eclipse-Thermal-T?style=for-the-badge&logo=android&label=Release
[release-url]: https://github.com/T0X5/Eclipse-Thermal-T/releases
[download-badge]: https://img.shields.io/github/downloads/T0X5/Eclipse-Thermal-T/total?style=for-the-badge&logo=download
[download-url]: https://github.com/T0X5/Eclipse-Thermal-T/releases
[license-badge]: https://img.shields.io/badge/License-GPL--3.0-blue?style=for-the-badge
[license-url]: LICENSE
[kotlin-badge]: https://img.shields.io/badge/UI-Kotlin%20%2B%20Compose-blue?style=for-the-badge&logo=kotlin
[kotlin-url]: app
[rust-badge]: https://img.shields.io/badge/Core-Rust-orange?style=for-the-badge&logo=rust
[rust-url]: core

## **简介**

> 面向小米与 REDMI 设备的独立 Root 温控工具：读取、解密、修改、编辑并应用配置，无需刷入模块。

`定制温控T`基于 Kotlin、Jetpack Compose 与 Rust，提供原生界面和配置处理能力。

> 本仓库是 [Asphyxia-QAQ/Eclipse-Thermal-Android](https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android)（基线已同步至 `v1.2.2`）的独立二开分支，由 **T0X5** 维护，采用 GPL-3.0 开源。
>
> 二开基线改动：
> - 独立包名 `com.t0x5.thermal`、应用名「定制温控T」，与上游签名互不冲突（可并存安装，但请勿同时用两个应用管理温控；Root 权限需单独授权给「定制温控T」）。
> - 更新检查**仅手动触发**（不再在启动时自动检查）：本仓库优先读取 Releases，尚无 Release 时回退读取 `main` 分支的版本号；发现更新时统一前往 GitHub Releases 下载页（已发布走对应 Release 页面并附带 APK，未发布回退 Releases 列表页，不再打开提交历史）；另提供「检查上游更新」读取 [Asphyxia-QAQ/Eclipse-Thermal-Android](https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android) 的 Release/主分支版本并与当前版本比较；移除上游 QQ 群入口；关于页保留原作者署名并新增二开维护者信息。
> - 版本号跟随上游基线，二开后缀标在尾部：`v<上游版本>-t0x5.v<二开版本>`（当前 `v1.2.2-t0x5.v0.24`）。二开版本区分大小版本：小版本递增 `v0.2 → v0.3`，大版本用 `v1`、`v1.1` 这种；旧 `t0x5.N` 按 `v0.N` 兼容比较，`t0x5.vN` 视为 `vN` 大版本。上游发布新版本时同步基线并递增二开版本；本仓更新检查在两个二开版本间按后缀二开序号（`v0.x`/`v1`）优先比较（前缀仅跟随上游标签，上游从 `v1.2.12` 切到 `v1.2.2` 也不影响升级判断）；上游检查只比较版本前缀是否与上游最新版本一致，一致时提示「已同步上游」，不一致时提示上游最新版本并跳转上游 Release 页面，不显示「领先上游」。已同步上游 `v1.2.2`（新增「禁止温控降亮度」、系统配置锁定联动亮度覆盖文件、`roxmltree` 校验与回滚保护等）。
> - 编辑器保存写入系统目录时，若内容确有变化会自动重启 `mi_thermald` 立即生效；内容未变化时幂等跳过写入和重启（仅写本地模板仍不重启）。
> - 回归脚本对齐当前模式切换安全拦截规则，并内置合成测试数据生成器与 GitHub Actions CI。
> - 首页电池卡片加入随电量变化的流动水波背景：液位随充放电缓慢升降；配色按电量从红→橙→黄→黄绿→绿连续渐变，充电时仍沿电量色带并叠加加速波浪、约 8 秒一圈的清晰斜向扫光、上升气泡与电池闪电胶囊脉动，充满后停止充电动画，显示电量/充电状态；水面随重力感应上下左右晃动（左右倾斜液面、前后倾斜液位与波幅、晃动时波浪加速）并让图标带视差；卡片加顶部玻璃高光、渐变描边与浪尖柔光，状态与电量胶囊统一描边并内置电量电池图形，温度单位降级显示，当前模式以模式色标签呈现。四个温控模式块按档位使用不同配色、图标徽章与强度条，其中「丧心病狂」使用大红色配色与原版火箭图标。
> - 新增飞智蓝牙散热器（工具与设置 → 飞智散热器，当前协议适配 B8X）：扫描附近飞智设备并列出名称/MAC/信号强度，手动选择后连接（GATT FFE0/FFE1/FFE4），不自动连接；实时显示冷面/热面/CPU/电池温度、转速与制冷/风扇档位，支持智能变频（静音/标准/极寒）、固定功率（节能/强劲/极强）、专家模式与 30W 超频体验；新增灯光（总开关、流光/渐变/呼吸/切换/常亮/多色旋转/跳动/智能灯效、亮度）、定时关机（15–120 分钟、仅本次/重复、剩余倒计时）与近 15 分钟/10/24 小时冷面/CPU/电池温度历史曲线（每 10 秒记录、保留 24 小时并持久化，三条曲线合并为一张共享时间轴与温度轴的综合图，带平滑曲线、分段降采样、断连段虚线桥接、取整温度刻度、横轴时间刻度、渐变面积与可点选显隐的图例；CPU 温度读取 cpu-* 核心区并排除 trip 跳变点，电池优先 kernel battery 热区；B8X 不支持 B9X 的 9 点自由曲线）；名称取自设备广播（`Flydigi B8X` → `B8X`），支持自定义重命名，便于后续适配其他型号。可开启「实时活动」前台通知：通知栏/锁屏显示名称、温度、转速与模式，断开时提供「连接」按钮，连接时提供断开/模式/超频按钮与按转速百分比显示的真实进度条（在 1 Hz 状态帧间平滑插值）；实时活动开关默认开启并持久化：连接后自动启动/恢复前台通知，未连接约 2 分钟后仅停止通知但保留开启状态，下次连接自动恢复（Android 16 Live Updates，旧系统降级为普通常驻通知），并在需要时引导申请通知权限。本应用同时内置 LSPosed 模块：在 LSPosed 启用「定制温控T」并勾选作用域「小米互联通信服务」（`com.milink.service`）后，融合设备中心会显示飞智散热器卡片与原生控制弹窗（智能变频/固定功率/专家模式/超频体验/灯光/定时关机/连接管理），卡片按钮切换超频，长按卡片可设为/取消常用显示（显示在融合中心「常用的设备」区）或打开本应用，详情弹窗按 b9x-fusion 样式重做为融合中心内嵌毛玻璃浮层：HyperOS MaterialUtils/BlurUtils 玻璃材质（不可用时降级为半透明渐变圆角卡片）、背景视图树淡出、Folme 弹簧动效（降级为属性动画）、散热器主视觉与冰蓝光晕、主开关胶囊、带图标的分段散热模式胶囊、智能/固定子胶囊、专家模式胶囊滑条、RGB 三态胶囊与「更多设置」折叠区（全部灯效/亮度滑条/定时关机/连接管理），并适配状态栏与导航栏高度；操作采用乐观更新与命令后立即回读状态，并保留约 2.5 秒乐观状态覆盖滞后的 BLE 状态帧/旧 queryLed 回包以避免模式/灯效切换闪现回弹（同样修复专家模式偶发退出），分段胶囊使用滑移指示块、主开关徽标颜色/图标过渡、胶囊滑条填充动画与按压缩放反馈；BLE 仍由本应用单例持有，融合卡片通过 Binder 桥接服务读取状态并下发命令。融合卡片 Hook/图标代码移植并适配自 Rainpomelo/b9x-fusion（MITNC-1.1，见 `licenses/MITNC-1.1.txt`）。系统控制中心的设备小组件由 SystemUI/米家数据源渲染，当前模块作用域仅 `com.milink.service`，无法把 B8X 注入该小组件。协议实现参考开源项目 LAmireuxP/cooler-overclock（MIT）与 Rainpomelo/b9x-fusion。

## **四种模式**

生成定制模板时，密文沿用各文件原有的密钥，明文（如部分机型的 `thermal-chg-only.conf`）使用同目录中最常用的密钥加密。

切换定制模式会替换 `/data/vendor/thermal/config/` 中的受管温控配置；若目录中存在未管理的文件、子目录或符号链接，切换会被安全拦截并提示，不会强行删除。「恢复官方温控」才会解锁并清理目录（保留 `map` 配置）。请提前导出需要保留的数据。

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
- **原生编辑器**：支持配置解密、搜索、区域定位、语法高亮、撤销与重做；保存到系统配置且有实际改动时自动重启温控服务生效。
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

前往本仓库 [Releases](https://github.com/T0X5/Eclipse-Thermal-T/releases) 下载 APK（或使用自行构建的 Release 包），安装后单独授予 Root 权限。

包名 `com.t0x5.thermal` 与上游不同、签名独立，可与上游安装包并存；同一设备同一时间请只用一个应用管理温控。本分支后续版本之间使用同一签名可直接覆盖升级。

**卸载前**：先备份需要保留的配置，到「温控 → 恢复官方温控」，确认服务正常后再卸载。此操作会自动解锁并清空 `/data/vendor/thermal/config/` 中的隐藏文件、子目录和第三方文件（保留 `thermal-map.conf` 等 `map` 文件），不另做备份。随后重启温控服务，系统可能重新生成原厂文件。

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
git clone https://github.com/T0X5/Eclipse-Thermal-T.git
cd Eclipse-Thermal-T

# Rust target
rustup target add aarch64-unknown-linux-musl
export CARGO="$(command -v cargo)"

# Build
./gradlew :app:assembleDebug
```

`ANDROID_HOME` 需指向 Android SDK。Gradle 会调用 Cargo 编译 ARM64 静态可执行文件，并作为 `libeclipse.so` 打入 APK。跨架构构建若缺少链接器，可通过 `CARGO_TARGET_AARCH64_UNKNOWN_LINUX_MUSL_LINKER` 指定链接器完整路径。推荐使用 Rust 工具链自带的 `rust-lld`（musl target 自带静态 libc，无需额外交叉 gcc），例如 `export CARGO_TARGET_AARCH64_UNKNOWN_LINUX_MUSL_LINKER="$(find "$(rustc --print sysroot)" -name rust-lld -type f | head -n 1)"`。

### 测试

```bash
(cd core && cargo test --locked && cargo clippy --locked --all-targets -- -D warnings)

# 编译 musl release 核心（脚本会自动在 core/target 下查找），或用 ECLIPSE_TEST_BINARY 指定路径
cd core && CARGO_TARGET_AARCH64_UNKNOWN_LINUX_MUSL_LINKER="$(find "$(rustc --print sysroot)" -name rust-lld -type f | head -n 1)" cargo build --locked --release --target aarch64-unknown-linux-musl && cd ..

# 无参数时自动生成合成四模式夹具，全程在临时目录运行，不写真实系统目录
python3 checks/regression.py

# 纯 Kotlin 逻辑检查（需本机有 kotlinc）
kotlinc app/src/main/java/com/t0x5/thermal/ModeGate.kt checks/ModeCheck.kt -include-runtime -d /tmp/mode-check.jar && java -jar /tmp/mode-check.jar
kotlinc app/src/main/java/com/t0x5/thermal/DockMotion.kt checks/DockCheck.kt -include-runtime -d /tmp/dock-check.jar && java -jar /tmp/dock-check.jar
kotlinc app/src/main/java/com/t0x5/thermal/UpdateVersion.kt checks/UpdateCheck.kt -include-runtime -d /tmp/update-check.jar && java -jar /tmp/update-check.jar
kotlinc app/src/main/java/com/t0x5/thermal/HomeStyles.kt checks/HomeStyleCheck.kt -include-runtime -d /tmp/home-style-check.jar && java -jar /tmp/home-style-check.jar

./gradlew :app:lintRelease
```

如已有自己的四模式模板目录，也可传给脚本：`python3 checks/regression.py <fixture目录>`（目录结构为 `<fixture目录>/<mode>/thermal-*.conf`）。
### 发布签名

版本名读取 `core/Cargo.toml`，格式为 `<上游基线>-t0x5.v<二开版本>`（如 `1.2.12-t0x5.v0.2`，`versionName` 自动加 `v` 前缀）：跟随上游 Release 更新基线；小版本二开改动递增次版本（`v0.2` → `v0.3`），大版本改动升至 `v1` 这种。升级时同步更新 `core/Cargo.lock` 并递增 `app/build.gradle.kts` 的 `versionCode`。

未配置签名时生成未签名 Release APK。正式构建通过环境变量提供：`ECLIPSE_KEYSTORE`、`ECLIPSE_STORE_PASSWORD`、`ECLIPSE_KEY_ALIAS`、`ECLIPSE_KEY_PASSWORD`。请在可信的本地或 CI 环境中使用 Secrets，不要提交签名密钥。

## **致谢**

- [MIUIX](https://github.com/compose-miuix-ui/miuix)：界面组件、图标与模糊效果。

## **许可**

本项目基于 [Asphyxia-QAQ / Eclipse-Thermal](https://github.com/Asphyxia-QAQ/Eclipse-Thermal) 与 [Asphyxia-QAQ / Eclipse-Thermal-Android](https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android)（原作者：苏疫杆菌 / @Asphyxia）二次开发，非上游官方发行版，由 **T0X5** 独立维护于 **Eclipse-Thermal-T**。

采用 [GNU GPL v3](LICENSE)。发布二进制时，请同时提供该版本对应的完整源码与构建说明。第三方许可见 [THIRD_PARTY.md](THIRD_PARTY.md)。
