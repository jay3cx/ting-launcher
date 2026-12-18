<h1 align="center">汀桌面 · Ting Launcher</h1>

<p align="center">轻量的 Android 桌面。常用应用放一屏，偶尔用的下滑搜拼音。</p>

<p align="center">
  <strong><a href="https://github.com/jay3cx/ting-launcher/releases/download/v1.4.2/Ting-1.4.2-arm64.apk">下载 APK · 529 KiB</a></strong>
  &nbsp; · &nbsp; <a href="https://github.com/jay3cx/ting-launcher/releases/tag/v1.4.2">v1.4.2 发布说明</a>
  &nbsp; · &nbsp; <a href="docs/BUILD.md">从源码构建</a>
</p>

<p align="center">
  <img src="docs/screenshots/classic/relief.jpg" width="23%" alt="柔光主题，暖白纸面上是靠左的时间和日期">
  <img src="docs/screenshots/classic/white.jpg" width="23%" alt="素白主题，纯色背景和居中时钟">
  <img src="docs/screenshots/classic/dawn.jpg" width="23%" alt="晨光主题，日出山景下方显示应用名">
  <img src="docs/screenshots/classic/dusk.jpg" width="23%" alt="暮色主题，月夜山景和深色桌面">
</p>

<p align="center">柔光　·　素白　·　晨光　·　暮色</p>

<p align="center">上图使用个人定制图标，公开版不附带这套图标。<a href="docs/screenshots/README.md">查看公开版截图</a></p>

## 安装与切换

适用于 **Android 13 及以上的 ARM64 竖屏手机**。中文界面，无需 Root。

1. 用手机下载并安装 [Ting-1.4.2-arm64.apk](https://github.com/jay3cx/ting-launcher/releases/download/v1.4.2/Ting-1.4.2-arm64.apk)。
2. 打开系统设置，搜索「默认桌面」或「桌面应用」，选择 **汀桌面 · Ting**。
3. 回到主屏，长按空白处，点「桌面主题」试试四种风格。

想换回去？长按主屏空白处，点「系统默认桌面」，选回原来的桌面即可。部分厂商会限制第三方桌面。

## 一屏怎么用

**把常用的放在顺手的位置。** 主屏有 4 × 4 个位置，底栏还有 4 个。上滑或左滑查看全部应用，长按一个应用，选「放到主屏幕」再点目标位置。已经在主屏上的两个应用可以用「移动位置」互换。

**下滑，输入两个字母。** 试试 `sz`，可以同时找到「设置」和「时钟」。要直接打开时钟，输入 `shizhong`，只剩一个结果时按键盘上的搜索键即可。也可以搜中文名或包名。拼音匹配使用手机自带的转写规则，结果可能因系统而异。

**点时间打开时钟，点日期打开日历。** 部分系统时钟和日历的图标也会随时间更新。

## 常见问题

- **会联网吗？** 汀桌面没有申请网络权限。应用检索在手机上完成，主题和图标排列也只保存在本机。[查看权限声明](app/AndroidManifest.xml)
- **安装后会显示哪些图标？** 公开版为部分系统电话、短信、日历和时钟提供内置图标，其他应用沿用手机上的图标。主屏和底栏的应用位置都能自己调整。
- **能显示应用名吗？** 柔光和素白默认隐藏应用名，长按空白处，点「显示极简桌面的应用名」即可。全部应用列表始终显示名称。
- **支持小组件吗？** 当前版本只有一页主屏，暂不支持小组件、文件夹、通知角标或单独的工作资料分区。每个应用包只显示一个入口。

## 参与开发

界面用 Kotlin 编写，布局和手势由 Rust 处理。[构建指南](docs/BUILD.md) 包含编译步骤、签名说明和源码导览。遇到问题可以[提交 Issue](https://github.com/jay3cx/ting-launcher/issues/new)，请附上机型、Android 版本和复现步骤。

源码与原创背景采用 [MIT 许可证](LICENSE)。截图中的第三方图标和商标归各自权利人所有。
