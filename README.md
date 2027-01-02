<div align="center">

<img src="assets/icon.png" width="160" height="160" alt="定制温控T图标">

<h1>定制温控T</h1>

<p><b>小米 / REDMI Root 温控管理 × 飞智散热器控制 × 融合设备中心面板</b></p>
<p>基于 <a href="https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android">Eclipse-Thermal-Android</a> 独立二开 · 当前已同步上游 <code>v1.2.2</code></p>

[![Release](https://img.shields.io/github/v/release/T0X5/Eclipse-Thermal-T?style=for-the-badge&logo=android&label=Release&color=2074FF)][release-url]
[![Downloads](https://img.shields.io/github/downloads/T0X5/Eclipse-Thermal-T/total?style=for-the-badge&logo=github&label=%E4%B8%8B%E8%BD%BD)][download-url]
[![CI](https://img.shields.io/github/actions/workflow/status/T0X5/Eclipse-Thermal-T/ci.yml?branch=main&style=for-the-badge&label=CI)][ci-url]
[![License](https://img.shields.io/badge/License-GPL--3.0-blue?style=for-the-badge)](LICENSE)

[release-url]: https://github.com/T0X5/Eclipse-Thermal-T/releases
[download-url]: https://github.com/T0X5/Eclipse-Thermal-T/releases
[ci-url]: https://github.com/T0X5/Eclipse-Thermal-T/actions/workflows/ci.yml

</div>

---

## **简介**

**定制温控T** 是面向小米与 REDMI 设备的 Root 温控工具：读取、解密、修改、编辑并应用 `mi_thermald` 配置，**无需刷入温控模块**；同时内置飞智蓝牙散热器控制与 HyperOS 融合设备中心扩展。界面基于 Kotlin + Jetpack Compose（MIUIX / MD3E 双风格），底层核心由 Rust 编写。

> [!NOTE]
> 本仓库由 **T0X5** 二开维护，遵循 GPL-3.0 开源，原作者为 [Asphyxia（苏疫杆菌）](https://github.com/Asphyxia-QAQ)。包名 `com.t0x5.thermal`、独立签名，可与上游「定制温控」并存安装（同一时刻请只用一个应用管理温控）。

### 二开亮点速览

| 模块 | 说明 |
| --- | --- |
| **温控核心与防降亮度** | 完整同步上游 `v1.2.2`：新增「禁止温控降亮度」（工具 → 配置管理）、配置锁定联动亮度覆盖文件、`roxmltree` XML 结构校验与异常回滚；四种二开模式与安全切换拦截保留。 |
| **飞智散热器控制** | 工具与设置 → 飞智散热器：适配 **飞智 B8X**，支持模式/功率调节、30W 超频体验、RGB 灯效与亮度、定时关机、冷面/CPU/电池三合一温度曲线与实时活动通知。 |
| **融合设备中心面板** | 内置 LSPosed 模块，在 HyperOS 融合设备中心注入散热器卡片与原生毛玻璃控制弹窗（移植适配自 b9x-fusion 视觉风格），支持长按设为「常用的设备」。 |
| **首页与视觉打磨** | 首页电池水波卡片（电量渐变、充电动画、重力感应晃动）、温控模式分档配色与强度条、沉浸式玻璃底栏与顶部磨砂遮罩。 |
| **编辑器与生效策略** | 保存配置做幂等比对：内容未变不写入、不重启；实际写入系统温控配置后自动重启 `mi_thermald` 立即生效。 |
| **版本与更新检查** | 前缀跟随上游、后缀为二开序号；仅手动检查更新，统一跳转 Releases 下载页，不显示「领先上游」。 |

---

### **版本号与更新规则**

版本格式为 `v<上游版本>-t0x5.v<二开序号>`，当前版本 **`v1.2.2-t0x5.v0.24`**（`versionCode 261259`）：

- **前缀跟随上游**：例如上游发布 `v1.2.2`，前缀即为 `v1.2.2`；它只是上游标签镜像，不代表数值大小单调（上游曾从 `v1.2.12` 切到 `v1.2.2`）。
- **后缀是二开自己的版本**：小版本按 `v0.2 → v0.3` 递增，大版本升级用 `v1`（旧 `t0x5.N` 兼容视为 `v0.N`）。两个二开版本之间**优先比较后缀序号**判断新旧。
- **本仓更新检查**：关于页手动点击「检查更新」，优先读取本仓 GitHub Releases 最新发布并跳转对应下载页（附带签名 APK），没有 Release 时回退读取 `main` 分支版本号；按钮统一进入 Releases 页面，不再打开提交记录。
- **上游检查**：点击「检查上游更新」比较当前版本前缀是否与上游最新版本一致——一致提示「已同步上游最新版本」，不一致则展示上游最新版本并提供「前往上游下载」，**不显示「领先上游」**。

---

### **飞智散热器与融合设备中心**

**1. App 内控制（工具与设置 → 飞智散热器）**

- **连接与状态**：BLE 扫描附近飞智设备，显示名称 / MAC / 信号强度，手动选择后连接（GATT `FFE0`/`FFE1`/`FFE4`），不自动连接；支持自定义重命名（默认取广播名，如 `Flydigi B8X` → `B8X`）。
- **制冷与超频**：实时显示冷面 / 热面 / 手机 CPU / 电池温度、风扇转速与档位；支持智能变频（静音 / 标准 / 极寒）、固定功率（节能 / 强劲 / 极强）、专家模式（目标温度 1–20℃、风扇上限 4000–5500 RPM）与 30W 超频体验（B8X 不支持 B9X 的 9 点自由曲线）。
- **灯光与定时**：RGB 总开关与 8 种效果（智能灯效、流光、渐变、呼吸、切换、常亮、多色旋转、跳动），亮度 20–100%；定时关机支持 15 / 30 / 60 / 90 / 120 分钟、仅本次或重复、剩余时间显示。
- **温度曲线**：每 10 秒记录、保留 24 小时并持久化；提供 **近 15 分钟 / 近 10 小时 / 近 24 小时** 切换，冷面（蓝）、CPU（橙）、电池（绿）画在同一张共享时间轴与温度轴的图中，支持图例点选显隐、平滑曲线、渐变面积、取整刻度与断连段虚线提示。CPU 温度读取 `cpu-*` 核心热区并过滤跳变点，电池优先内核 battery 热区。
- **实时活动通知**：默认开启并记住开关——连接散热器后自动在通知栏/锁屏显示名称、温度、转速与快捷按钮（断开/模式/超频）及按转速比例平滑插值的进度条；未连接约 2 分钟后仅收起通知但保留开启状态，下次连接自动恢复（支持 Android 16 Live Updates，旧系统为普通前台通知）。

**2. 融合设备中心扩展（LSPosed）**

1. 安装本 APK 后，在 **LSPosed 管理器**中启用「定制温控T」模块。
2. 勾选作用域 **「小米互联通信服务」**（包名 `com.milink.service`），强制停止并重新打开「小米互联通信服务」或重启手机。
3. 首次使用前在本应用授予蓝牙权限并成功连接一次散热器。打开系统**融合设备中心**即可看到散热器卡片：点击打开控制弹窗，卡片按钮切换超频，长按可设为/取消「常用的设备」或打开本应用。

融合中心内的详情弹窗采用原生内嵌毛玻璃浮层（反射调用 HyperOS `MaterialUtils` / `BlurUtils` 与 Folme 动效，不可用环境自动降级），包含主开关胶囊、分段模式胶囊与滑移指示块、专家参数滑条、RGB 三态胶囊和「更多设置」折叠区（全部灯效、亮度、定时、连接管理）。切换指令采用乐观更新并短时保持，避免设备回读延迟导致的闪回。蓝牙连接始终由本应用单例持有，融合卡片通过 Binder 桥接服务收发指令。

> 系统「控制中心」的设备小组件由 SystemUI / 米家数据源渲染，本模块作用域仅为 `com.milink.service`，无法注入该小组件。

协议与融合面板实现参考开源项目 [Rainpomelo/b9x-fusion](https://github.com/Rainpomelo/b9x-fusion)（MITNC-1.1，见 `licenses/MITNC-1.1.txt`）与 [LAmireuxP/cooler-overclock](https://github.com/LAmireuxP/cooler-overclock)（MIT）。

---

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
