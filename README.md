# 定制温控

面向小米和 Redmi 设备的独立 Android 温控管理应用。通过 Root 读取设备原厂配置，生成本地模板、调整性能参数或恢复官方温控。**安装 APK 即可使用，不需要刷入模块。**

本项目基于 [Asphyxia-QAQ / Eclipse-Thermal](https://github.com/Asphyxia-QAQ/Eclipse-Thermal) 改编，非上游官方发行版。Android 界面使用 Kotlin 和 Jetpack Compose，配置处理由 Rust 完成。

> [!WARNING]
> 修改温控可能导致过热、异常关机、数据丢失或硬件损坏。请先备份重要数据并确认有可用的恢复手段。不要同时运行其他温控管理工具。卸载 APK 或清除数据不会还原系统配置。

## 适用范围

- ARM64、Android 9 及以上，已获得 Root 权限。需要小米温控服务 `mi_thermald` 和可用的原厂温控文件。最低 Android 版本是安装门槛，不代表所有机型或系统版本均已验证。
- 开发验证设备：Redmi K80 Ultra（`dali`），Android 16。不同机型、内核和系统的配置格式可能不同。
- 使用旧版 Eclipse 模块的用户，请先停用模块并重启。应用会检测原模块冲突。

## 功能

- **温控**：查看电池温度、服务状态及当前模式。支持夏日限定、深度定制、极致性能、丧心病狂和恢复官方温控。`danger` 模式有意使用空配置占位，可能削弱热保护，不建议日常使用。
- **性能**：夏日限定和深度定制支持分场景调整 CPU、GPU、Boost 及高温停用核心。修改后先预览再写入。
- **编辑**：浏览系统配置与本地模板，支持搜索、区域定位、语法高亮、撤销和重做。
- **工具**：模板管理、批量处理、配置锁定和可选的开机检查。开机检查默认关闭，需允许应用自启动并授予 Root。
- **界面**：MIUIX 与 MD3E 双主题。默认 MIUIX 和悬浮底栏。Monet 取色需 Android 12+，模糊与液态玻璃需 Android 13+ 及图形支持，均默认关闭。

## 数据与卸载

本地模板和锁定偏好位于应用私有目录 `no_backup/Eclipse-thermal/`。旧版主用户首次授权后会迁移 `/data/adb/eclipse-md3/`，校验一致后移除旧副本。批量导出默认写入 `/sdcard/Eclipse/`，卸载后保留。

**卸载前**，先备份需要保留的配置，再到「温控 → 恢复官方温控」。该操作会解除锁定、清空 `/data/vendor/thermal/config/` 并重启温控服务。额外文件可能被移到应用私有目录下的 `restore-*`，卸载前请另行保存。确认显示官方温控且服务正常后再卸载。如果还原失败，请保留应用并先排查错误。

## 开源仓库

本项目独立维护：[Asphyxia-QAQ / Eclipse-Thermal-Android](https://github.com/Asphyxia-QAQ/Eclipse-Thermal-Android)。原模块仓库为 [Asphyxia-QAQ / Eclipse-Thermal](https://github.com/Asphyxia-QAQ/Eclipse-Thermal)，两者的发布互不替代。

## 从源码构建

需要 JDK 25、Android SDK Platform 37.2、Build Tools 37.0.0，以及支持 `aarch64-unknown-linux-musl` 的 Rust 工具链。设置 `ANDROID_HOME` 或在本地 `local.properties` 配置 `sdk.dir`。仓库包含 Gradle Wrapper，不包含预编译的温控核心。

```sh
rustup target add aarch64-unknown-linux-musl
export CARGO="$(command -v cargo)"
./gradlew :app:assembleDebug
```

Gradle 会调用 Cargo，按 `core/Cargo.lock` 编译 ARM64 静态可执行文件，作为 `libeclipse.so` 打入 APK。跨架构构建若缺少目标链接器，请为 `CARGO_TARGET_AARCH64_UNKNOWN_LINUX_MUSL_LINKER` 指定可用的交叉链接器，例如 Rust 工具链提供的 `rust-lld`。APK 位于 `app/build/outputs/apk/`。

### 测试

```sh
(cd core && cargo test --locked && cargo clippy --locked --all-targets -- -D warnings)
./gradlew :app:lintRelease
```

可选的 `checks/regression.py` 在临时目录内运行，需要能运行 ARM64 Linux 可执行文件的环境，并自行提供包含 `cool`、`pro`、`extreme`、`danger` 的测试模板根目录。请勿将个人配置、设备备份或密钥提交到仓库。

### 发布签名

版本名取自 `core/Cargo.toml`，升级时同步更新 `core/Cargo.lock`，并递增 `app/build.gradle.kts` 的 `versionCode`。运行 `./gradlew :app:assembleRelease :app:lintRelease`，没有签名配置时生成**未签名**的 Release APK。

正式构建需通过本地环境或 CI Secrets 提供 `ECLIPSE_KEYSTORE`（密钥库绝对路径）、`ECLIPSE_STORE_PASSWORD`、`ECLIPSE_KEY_ALIAS`、`ECLIPSE_KEY_PASSWORD`（JKS 与密钥密码相同）。只在可信的发布环境使用这些凭据。首次发布前请备份签名密钥，后续更新保持签名一致。

旧测试版使用 Android 调试签名，与 1.1.0 的正式签名不同。已安装旧测试版的用户请备份后先「恢复官方温控」，卸载旧测试版，再安装正式版；之后正式版本可直接覆盖更新。`-PeclipseLocalSigning=true` 仅用于旧测试版的本机覆盖安装，不可用于公开发行。

旧测试版使用 Android 调试签名，与 1.1.0 的正式签名不同。已安装旧测试版的用户请备份后先「恢复官方温控」，卸载旧测试版，再安装正式版；之后正式版本可直接覆盖更新。

## 致谢与许可

- [Eclipse-Thermal](https://github.com/Asphyxia-QAQ/Eclipse-Thermal)：温控策略及项目基础。
- [MIUIX](https://github.com/compose-miuix-ui/miuix)：界面组件、图标与模糊效果。
- [KernelSU Manager](https://github.com/tiann/KernelSU/tree/aa2bf79f14b2ccb416f6e9cf5cc7ff3d76210e15/manager)：悬浮底栏交互和动效参考。

本项目采用 [GNU GPL v3](LICENSE)。发布二进制时，请同时提供该版本对应的完整源码与构建说明。第三方许可见 [THIRD_PARTY.md](THIRD_PARTY.md)。
