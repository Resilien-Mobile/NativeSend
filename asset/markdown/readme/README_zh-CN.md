<h1 align="center">NativeSend</h1>

<div align="center">
  <a href="../../../README.md">English</a>
</div>

<p align="center">
  一款能与 LocalSend 互传文件的 Android 原生应用（非官方）
</p>

<p align="center">
  <strong>更原生，更优雅，也更高效。</strong>
</p>

## 相比 LocalSend 多了什么？

对照版本 · [LocalSend v1.19.1 for Android](https://github.com/localsend/localsend/releases/tag/v1.19.1)

- [x] **原生开发，现代界面** · 采用 Jetpack Compose 和 Navigation 3（Nav3）开发。Nightly 版使用 Material 3 Expressive 顶部应用栏，大标题随滚动折叠。
- [x] **后台监听** · 开启「前台接收服务」后，切换到其他应用也能接收文件。Nightly 版支持在通知中直接接收或拒绝传输，也可单独开启自动保存。
- [x] **隐藏最近任务卡片（Nightly）** · 开启「隐藏后台任务」即可隐藏 NativeSend 的任务卡片，不影响后台接收。点按桌面图标或服务通知即可返回应用。
- [x] **逐项接收通知** · 即使不开启前台服务，也能为收到的每份文件、图片或文本单独显示通知，点按即可打开。
- [x] **发送前确认** · 发送前可核对接收设备的 IP 地址和端口。如果对方使用 HTTP，确认框会提示传输内容未加密。

## 鸣谢

| 项目 | 用途与设计参考 |
| --- | --- |
| [LocalSend](https://github.com/localsend/localsend) | 原版应用与[传输协议](https://github.com/localsend/protocol) |
| [LibChecker](https://github.com/LibChecker/LibChecker) | 页面转场动画的设计灵感 |
| [Rootless Store](https://github.com/Resilien-Mobile/RootlessStore) | 模块划分与代码风格参考 |
| [SukiSU Nova](https://github.com/SukiSU-Nova/SukiSU-Nova) | Nightly 版悬浮导航栏的实现参考 |
| [Ktor](https://github.com/ktorio/ktor) | Nightly 版的 HTTP 客户端与服务端 |
| [OkHttp](https://github.com/square/okhttp) 和 [NanoHTTPD](https://github.com/NanoHttpd/nanohttpd) | 初版 HTTP 客户端与服务端 |
| [Bouncy Castle](https://github.com/bcgit/bc-java) | 生成本机证书 |
