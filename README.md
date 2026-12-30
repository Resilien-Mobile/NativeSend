<h1 align="center">NativeSend</h1>

<div align="center">
  <a href="./asset/markdown/readme/README_zh-CN.md">本文中文版</a> ·
  <a href="./GUIDE.zh-CN.md">中文使用与开发指南</a>
</div>

<p align="center">
  An unofficial native Android app for sharing files with LocalSend
</p>

<p align="center">
  <strong>A more native, elegant, and efficient way to share files.</strong>
</p>

## What does NativeSend add?

Reference version · [LocalSend v1.19.1 for Android](https://github.com/localsend/localsend/releases/tag/v1.19.1)

- [x] **Modern native UI** · Built with Jetpack Compose and Navigation 3 (Nav3). Nightly adds a Material 3 Expressive app bar that collapses as you scroll.
- [x] **Background listening** · Enable the foreground service to keep receiving files while using other apps. In Nightly, you can accept or decline transfers from a notification or turn on automatic saving separately.
- [x] **Hide from Recents (Nightly)** · Hide NativeSend’s card in Recents without changing background receiving. Reopen the app from its icon or the service notification.
- [x] **Per-item notifications** · Get a separate notification for each received file, image, or text message, even with the foreground service off. Tap to open the item.
- [x] **Send confirmation** · Check the recipient’s IP address and port before sending. A warning appears if the transfer will use unencrypted HTTP.

## Acknowledgments

| Project | Contribution |
| --- | --- |
| [LocalSend](https://github.com/localsend/localsend) | Original app and [transfer protocol](https://github.com/localsend/protocol) |
| [LibChecker](https://github.com/LibChecker/LibChecker) | Inspiration for screen transitions |
| [Rootless Store](https://github.com/Resilien-Mobile/RootlessStore) | Reference for project structure and coding conventions |
| [SukiSU Nova](https://github.com/SukiSU-Nova/SukiSU-Nova) | Floating navigation bar adapted for Nightly |
| [Ktor](https://github.com/ktorio/ktor) | HTTP client and server in Nightly |
| [OkHttp](https://github.com/square/okhttp) and [NanoHTTPD](https://github.com/NanoHttpd/nanohttpd) | Original HTTP client and server |
| [Bouncy Castle](https://github.com/bcgit/bc-java) | Device certificate generation |
