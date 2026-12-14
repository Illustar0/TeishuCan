<div align="center">
  <img src="androidApp/src/main/res/mipmap-xxxhdpi/ic_launcher.webp" width="96" alt="再见郑大图标" />
  <h1>再见郑大（TeishuCan）</h1>
  <p>一款<s>由 <a href="https://github.com/Illustar0/ZZU.Py">ZZU.Py</a> 原班人马震撼打造的</s>开源、免费、面向郑州大学学生的跨平台校园客户端，支持 Android、iOS 与 macOS。</p>

[![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)](https://www.android.com/)
[![iOS](https://img.shields.io/badge/iOS-16%2B-000000?logo=apple&logoColor=white)](https://www.apple.com/ios/)
[![macOS](https://img.shields.io/badge/macOS-14%2B%20%28Apple%20Silicon%29-000000?logo=apple&logoColor=white)](https://www.apple.com/macos/)
[![Kotlin](https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue)](LICENSE)
[![CI](https://github.com/Illustar0/TeishuCan/actions/workflows/ci.yml/badge.svg)](https://github.com/Illustar0/TeishuCan/actions/workflows/ci.yml)

[下载应用](https://github.com/Illustar0/TeishuCan/releases) · [开发构建](https://github.com/Illustar0/TeishuCan/actions) · [问题反馈](https://github.com/Illustar0/TeishuCan/issues)
</div>

## 简介

借助 [libzzu](https://github.com/Illustar0/libzzu)，再见郑大将分散在不同校园平台中的日常功能集中到同一个应用中，方便查看课程安排、校园卡余额和宿舍剩余电量，并快速访问教务、图书馆等校园服务。

应用采用 Kotlin Multiplatform 与 Compose Multiplatform 开发，使用 Miuix 构建界面（桌面端基于 Nucleus 打包），支持桌面小组件、上课提醒、日历同步与多种个性化主题效果。

## 截图

![首页与课表](docs/screenshots/01_home_and_schedule.png)

![服务、教务与空闲教室](docs/screenshots/02_services_and_classrooms.png)

![校园生活与设置](docs/screenshots/03_campus_and_settings.png)

## 下载与安装

正式版本发布在 [GitHub Releases](https://github.com/Illustar0/TeishuCan/releases)；如需体验最新开发构建，可从 [GitHub Actions](https://github.com/Illustar0/TeishuCan/actions) 获取，或自行编译。

| 平台 | 系统要求 | 安装包 | 说明 |
| --- | --- | --- | --- |
| Android | Android 10（API 29）及以上 | `TeishuCan-<版本>-<架构>.apk` | 支持应用内更新 |
| iOS | iOS 16 及以上 | `TeishuCan-<版本>-unsigned.ipa` | 未签名包，需通过 TrollStore 或重签工具安装 |
| macOS | macOS 14 及以上（Apple 芯片） | `TeishuCan-<版本>-macos-arm64.dmg` | ad-hoc 签名、未公证；支持应用内自更新 |

### Android

| APK 架构 | 适用设备 |
| --- | --- |
| `arm64-v8a` | 大多数现代 Android 手机和平板 |
| `armeabi-v7a` | 32 位 ARM 设备 |
| `x86_64` / `x86` | 对应架构的设备或模拟器 |
| `universal` | 不确定设备架构时使用 |

### iOS

由于维护者没有 iOS 设备且不屑给 Apple 上供，发布的 `*-unsigned.ipa` 采用免证书签名并已写入 App Group 等权限，供 TrollStore 与重签工具使用。

个人推荐使用 [iloader](https://iloader.app/) 和 [SideStore](https://sidestore.io/)。

### macOS

下载 `*-macos-arm64.dmg` 并将应用拖入「应用程序」文件夹即可。发布页中的 `*-macos-arm64.zip`、`*.blockmap` 与 `latest-mac.yml` 用于应用内自更新，普通安装无需单独下载。

由于未配置 Apple Developer ID 证书，安装包仅做 ad-hoc 签名且未经公证；首次打开若系统提示无法验证开发者或文件已损坏，请在系统设置中允许运行或移除隔离属性。

## 本地开发

### 环境要求

- JDK 25
- [`git-cliff`](https://git-cliff.org/)
- [.NET 11 SDK](https://dotnet.microsoft.com/)
- Xcode（仅构建 iOS 或 macOS 目标时需要，且需在 macOS 上运行）

## 隐私与说明

- 再见郑大是独立开发的**非官方**校园客户端，按原样提供且不做任何保证。
- 登录会话仅保存在本机安全存储中：Android 使用受 Android Keystore 保护的本地加密文件（已排除系统备份），iOS 与 macOS 使用系统钥匙串（iOS 限制仅当前设备可访问，不同步备份）。退出登录会清除相应的本地凭据。
- Android 与 iOS 的官方构建集成 Firebase Analytics 和 Crashlytics，macOS 官方构建集成 Sentry，用于使用统计与崩溃诊断，均可在设置中关闭（本地自行编译的构建默认停用；Android 已禁用广告 ID 收集及相关权限）。
- 校园账户、教务数据、支付等事项请以学校官方平台为准。

## 贡献与反馈

欢迎通过 [Issues](https://github.com/Illustar0/TeishuCan/issues) 提交 Bug、功能建议或使用反馈，也欢迎提交 Pull Request；提交前请先阅读[贡献指南](CONTRIBUTING.md)。

报告问题时，建议携带应用版本、系统与版本（Android / iOS / macOS）、设备型号、复现步骤及预期结果，并在可能的情况下附上应用内导出的日志或系统日志。

## 开源协议

本项目使用 [GNU General Public License v3.0](LICENSE)（GPL-3.0）开源许可证。
