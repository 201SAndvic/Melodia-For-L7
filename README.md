# Melodia For L7

面向**吉利银河 L7 / FlymeAuto** 的 Melodia Android 车机适配版。它以 [rinchao0721/Melodia](https://github.com/rinchao0721/Melodia) 为基础，保留第三方网易云音乐客户端的播放、歌单和歌词功能，支持主驾竖屏与副驾宽屏异屏同显：两块屏幕可以同时显示同一首歌，各自使用适合本屏的布局。这是社区维护的 Fork。

**[下载 Melodia For L7 2027.01.02-r2](https://github.com/201SAndvic/Melodia-For-L7/releases/tag/l7-2027.01.02-r2)** · [全部版本](https://github.com/201SAndvic/Melodia-For-L7/releases)

## 主屏与副屏同显

<table>
  <tr><th>主屏 · 1440 × 1920</th><th>副屏 · 2880 × 1080</th></tr>
  <tr>
    <td><a href="docs/l7/fabulous-main.png"><img src="docs/l7/fabulous-main.png" width="220" alt="Melodia 主屏竖屏播放页：Fabulous，BLU-SWING"></a></td>
    <td><a href="docs/l7/fabulous-passenger.png"><img src="docs/l7/fabulous-passenger.png" width="620" alt="Melodia 副屏宽屏播放页：Fabulous，BLU-SWING 与歌词卡片"></a></td>
  </tr>
</table>

## 车机版功能

- **两屏适配。** 主屏 `1440 × 1920`、副屏 `2880 × 1080`，均按 `160 dpi` 适配。副屏通过 Android `Presentation` 显示。
- **横竖屏播放页。** 根据可用空间调整封面尺寸和播放控件布局；宽屏为封面与播放控制、歌词等卡片预留空间。
- **歌词卡片与推送。** 主副屏可分别设置卡片颜色，未保存过设置时默认深灰。头像侧栏的「歌词推送」可直达 LyricInfo 与 HUD 输出设置，和原歌词设置共用配置。接收端需要支持 LyricInfo。
- **主屏导航时的歌词刷新。** 主屏让给地图后，隐藏的播放页暂停歌词动画和卡片请求；副屏仍可独立显示歌词。长间奏和行尾停止逐字动画，仅开 HUD 时仍推送整首歌词。
- **播放与诊断。** 移植了私人漫游队列修复和大歌单后台补齐队列，削减切页的渲染开销。遇到偶发断音时，可在「诊断与日志」开启记录并手动标记；断音根因仍待确认。

<table>
  <tr><th>主屏：歌词推送</th><th>宽屏：副驾歌词卡片预览</th></tr>
  <tr><td><img src="docs/l7/lyric-push-portrait.png" width="220" alt="主屏歌词推送设置"></td><td><img src="docs/l7/passenger-lyrics-landscape.png" width="620" alt="副驾歌词卡片默认深灰"></td></tr>
</table>

上表的设置截图来自 Android 15 模拟器，两个尺寸在单显示器上分别验证。目标车机为 Android 11 / API 30；**本版实车双屏同步及 HUD 接收尚未验证**。其他车型能否开启副屏取决于系统是否向应用开放可用的副屏。

## 安装

从 Release 的 **Assets** 下载 `Melodia-For-L7-2027.01.02-r2.apk`。本版恢复使用原版 Melodia 的包名。Melodia For L7 212 用户可以直接覆盖安装，无需卸载。原版 Melodia 与本版不能同时安装，签名不同也无法直接覆盖。卸载会清除本地数据，请先备份。213、214 和 215 使用独立包名，这些版本的登录状态、队列和设置不会自动迁移。如果设备上还保留着 212，新版会沿用 212 的数据。

## 从源码构建

车机版源码在 `l7` 分支，`main` 保留 Fork 时的上游版本。本次源码对应标签 `l7-2027.01.02-r2`。项目使用 JDK 21、Gradle Wrapper 9.3.1 和 Android SDK 36.1。安装 Android SDK 后，用 `ANDROID_HOME` 或本地 `local.properties` 指定 SDK 目录。

```sh
./gradlew :app:testDebugUnitTest :app:assembleRelease -PreleaseVersionName=2027.01.02-r2 -PreleaseVersionCode=216
```

Windows 上用 `gradlew.bat`。APK 生成在 `app/build/outputs/apk/release/`。未配置发布密钥时使用本机调试签名，不能假定自建 APK 可以覆盖这里的发行包。版本采用日期命名，内部 `versionCode` 独立递增。

## 来源与许可

感谢 [rinchao0721/Melodia](https://github.com/rinchao0721/Melodia) 及原项目贡献者。本仓库保留上游提交关系与 [MIT 许可证和版权声明](LICENSE)。车机适配和发行由本 Fork 维护。

Media3 FFmpeg 解码器 Java 源码沿用 [Apache License 2.0](LICENSE-APACHE-2.0.txt)，原始版权声明见各文件。
