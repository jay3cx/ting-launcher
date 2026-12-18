# 构建汀桌面

[返回项目首页](../README.md)

## 从源码构建

使用 macOS 或 Linux 的命令行环境，准备 JDK 17、Rust stable（通过 rustup 安装）、Android SDK 命令行工具，以及 `curl`、`openssl`、`zip`、`unzip` 和 `sha256sum` 或 `shasum`。将 `JAVA_HOME` 和 `ANDROID_HOME` 设为对应的绝对路径。

```sh
git clone https://github.com/jay3cx/ting-launcher.git
cd ting-launcher
sdkmanager --sdk_root="$ANDROID_HOME" "platforms;android-34" "build-tools;35.0.0" "platform-tools"
rustup target add aarch64-linux-android
./build.sh
./scripts/check-apk.sh
```

首次构建会下载 [固定版本的编译工具](../scripts/dependencies.txt) 并校验 SHA-256。Rust 图形生成器的依赖由 [Cargo.lock](../art/Cargo.lock) 锁定。脚本先运行布局、手势和位置分配测试，随后生成 `build/Ting.apk`。检查脚本验证签名、对齐、包名、权限、主题资源和 JNI 符号。

本地签名密钥保存在 `${XDG_CONFIG_HOME:-$HOME/.config}/ting-launcher/`。请妥善保管，用同一把密钥签名才能覆盖更新。不要将这个目录提交到仓库。

## 在设备上测试

自行构建的 APK 通常与 GitHub 发布版签名不同，无法直接覆盖安装。建议用单独的测试设备，避免丢失已保存的排列和主题。

将 APK 传到手机安装，或在已授权调试的设备上执行以下命令。

```sh
"$ANDROID_HOME/platform-tools/adb" install -r build/Ting.apk
```

在系统设置中找到「默认应用 → 桌面应用」，选择「汀桌面 · Ting」。应用包名为 `io.github.jay3cx.ting`。部分设备会限制第三方桌面。需要切回原桌面时，长按主屏空白处，点「系统默认桌面」。

## 源码导览

- [Home.kt](../app/Home.kt) 管理 Android 生命周期、界面绘制、手势和本地设置。
- [Catalog.kt](../app/Catalog.kt) 处理动态磁贴和应用搜索。
- [core.rs](../native/core.rs) 计算布局、位置和手势。手机端通过 JNI 调用这个无需标准库的 Rust 模块。
- [art](../art/) 在构建时生成背景和矢量图标，手机仅加载当前主题所需资源。

背景预览见 [柔光](relief.jpg)、[素白](white.svg)、[晨光](dawn.jpg) 和 [暮色](night.jpg)。

项目源码和原创背景使用 [MIT 许可证](../LICENSE)。第三方依赖沿用各自的许可证。
