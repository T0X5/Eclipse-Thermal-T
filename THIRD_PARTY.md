# 第三方组件

- 项目基于 [Asphyxia-QAQ/Eclipse-Thermal](https://github.com/Asphyxia-QAQ/Eclipse-Thermal) 与直接上游 [Asphyxia-QAQ/Eclipse-Thermal-Android](https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android)（v1.2.12）修改，保留 [GPL v3](LICENSE)。Kotlin / Compose 独立应用由原作者重写配置读写、状态管理及交互；本仓库（[T0X5/Eclipse-Thermal-T](https://github.com/T0X5/Eclipse-Thermal-T)）在其基础上独立二开维护。
- [MIUIX](https://github.com/compose-miuix-ui/miuix)、AndroidX、Jetpack Compose、Kotlin、kotlinx.coroutines、Gradle Wrapper：[Apache License 2.0](licenses/Apache-2.0.txt)。另见 [Gradle NOTICE](licenses/Gradle-NOTICE.txt)。
- Xposed API 82（`app/libs/xposed-api-82.jar`，仅编译期使用，不随 APK 打包）：[Apache License 2.0](licenses/Apache-2.0.txt)。
- 融合设备中心卡片 Hook、图标与弹窗代码移植并适配自 [Rainpomelo/b9x-fusion](https://github.com/Rainpomelo/b9x-fusion)：[MIT + No Capture License (MITNC-1.1)](licenses/MITNC-1.1.txt)（Source-Available，非 OSI 开源）。本应用仅取其融合中心接入与视觉绘制部分，BLE/协议改为复用本应用自己的 B8X 实现。
- 悬浮导航参考 KernelSU Manager 的 FloatingBottomBar 和 DampedDragAnimation，参见 README。

## Rust 目标依赖

以下列出 ARM64 目标所解析的依赖及随包提供的许可文本。

- [aes 0.8.4](licenses/aes.txt) — MIT OR Apache-2.0
- [block-padding 0.3.3](licenses/block-padding.txt) — MIT OR Apache-2.0
- [cbc 0.1.2](licenses/cbc.txt) — MIT OR Apache-2.0
- [cfg-if 1.0.5](licenses/cfg-if.txt) — MIT OR Apache-2.0
- [cipher 0.4.4](licenses/cipher.txt) — MIT OR Apache-2.0
- [cpufeatures 0.2.17](licenses/cpufeatures.txt) — MIT OR Apache-2.0
- [crypto-common 0.1.7](licenses/crypto-common.txt) — MIT OR Apache-2.0
- [generic-array 0.14.7](licenses/generic-array.txt) — MIT
- [inout 0.1.4](licenses/inout.txt) — MIT OR Apache-2.0
- [itoa 1.0.19](licenses/itoa.txt) — MIT OR Apache-2.0
- [libc 0.2.192](licenses/libc.txt) — MIT OR Apache-2.0
- [memchr 2.8.4](licenses/memchr.txt) — Unlicense OR MIT
- [roxmltree 0.21.3](licenses/roxmltree.txt) — MIT OR Apache-2.0
- [serde_core 1.0.230](licenses/serde_core.txt) — MIT OR Apache-2.0
- [serde_json 1.0.157](licenses/serde_json.txt) — MIT OR Apache-2.0
- [typenum 1.20.1](licenses/typenum.txt) — MIT OR Apache-2.0
- [version_check 0.9.5](licenses/version_check.txt) — MIT/Apache-2.0
- [zmij 1.0.23](licenses/zmij.txt) — MIT

关于页面改编自 [KernelSU Manager AboutMiuix](https://github.com/tiann/KernelSU/blob/aa2bf79f14b2ccb416f6e9cf5cc7ff3d76210e15/manager/app/src/main/java/me/weishu/kernelsu/ui/screen/about/AboutMiuix.kt)（GPL-3.0）。背景使用同一提交中的 `component/miuix/effect`（源自 compose-miuix-ui 示例），适配本应用的包名、主题、低版本回退、横屏布局及动画帧率。
