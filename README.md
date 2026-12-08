<div align="center">
  <img src="androidApp/src/main/res/mipmap-xxxhdpi/ic_launcher.webp" width="96" alt="TeishuCan 图标" />
  <h1>TeishuCan</h1>
  <p>一款<s>由 <a href="https://github.com/Illustar0/ZZU.Py">ZZU.Py</a> 原班人马震撼打造的</s>开源、免费、面向郑州大学学生的 Android 校园客户端。</p>

[![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)](https://www.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue)](LICENSE)
[![CI](https://github.com/Illustar0/TeishuCan/actions/workflows/ci.yml/badge.svg)](https://github.com/Illustar0/TeishuCan/actions/workflows/ci.yml)

[下载应用](https://github.com/Illustar0/TeishuCan/releases) · [开发构建](https://github.com/Illustar0/TeishuCan/actions) · [问题反馈](https://github.com/Illustar0/TeishuCan/issues)
</div>

## 简介

借助 [libzzu](https://github.com/Illustar0/libzzu)，TeishuCan 将分散在不同校园平台中的日常功能集中到同一个应用中，让你更方便地查看课程安排、校园卡余额和宿舍剩余电量，并快速访问教务、图书馆等校园服务。

应用采用 Kotlin 和 Jetpack Compose 开发，使用 Miuix 构建界面，并支持多种个性化主题与交互效果。

## 截图

![首页与课表](docs/screenshots/01_home_and_schedule.png)

![服务、教务与空闲教室](docs/screenshots/02_services_and_classrooms.png)

![校园生活与设置](docs/screenshots/03_campus_and_settings.png)

## 下载与使用

### 安装

TeishuCan 最低支持 **Android 10（API 29）**。

正式版本发布后，可以在 [GitHub Releases](https://github.com/Illustar0/TeishuCan/releases) 中下载 APK；如果暂时没有正式版本，可从 [GitHub Actions](https://github.com/Illustar0/TeishuCan/actions) 中获取开发版本，或自行编译。

| APK 类型 | 适用设备 |
| --- | --- |
| `arm64-v8a` | 大多数现代 Android 手机和平板 |
| `armeabi-v7a` | 32 位 ARM 设备 |
| `x86_64` / `x86` | 对应架构的设备或模拟器 |
| `universal` | 不确定设备架构时使用 |

## 本地开发

### 环境要求

额外需要
- [`git-cliff`](https://git-cliff.org/)
- [.NET 11 SDK](https://dotnet.microsoft.com/)

## 隐私与说明

- TeishuCan 是独立开发的**非官方**校园客户端，按原样提供且不做任何保证。
- 登录会话保存在由 Android Keystore 保护的本地加密文件中，并排除在系统备份之外。退出登录会清除相应的本地凭据。
- 应用集成 Firebase Analytics 和 Crashlytics，用于使用统计与崩溃诊断；广告 ID 收集及广告相关权限已禁用。
- 校园账户、教务数据、支付等事项请以学校官方平台为准。

## 贡献与反馈

欢迎通过 [Issues](https://github.com/Illustar0/TeishuCan/issues) 提交 Bug、功能建议或使用反馈，也欢迎提交 Pull Request。

报告问题时，建议携带应用版本、Android 系统版本、设备型号、复现步骤及预期结果，并在可能的情况下携带 logcat 日志。

## 开源协议

本项目使用 [GNU General Public License v3.0](LICENSE)（GPL-3.0）开源许可证。
