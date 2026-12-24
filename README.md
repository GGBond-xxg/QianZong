# 钱踪 · QianZong

一款本地优先的 Android 多币种记账与资产管理应用。当前版本为 **v1.0.10**，首个公开版本为 v1.0.0。

[下载安装包](https://github.com/GGBond-xxg/QianZong/releases/latest) · [反馈问题](https://github.com/GGBond-xxg/QianZong/issues)

## 功能

- 收入、支出、分类管理、图片凭证、筛选与收支统计。
- 首页与统计独立的日／周／月／年日历筛选，有账单的日期、月份和年份显示圆点提示。
- 现金账户、理财持仓、账户划转、理财买卖和借贷记录。
- 新借贷、追加、还款和结清支持备注、图片凭证及同币种现金账户联动，显示操作后的余额。
- 理财买卖支持数量 × 成交单价、账户实际扣款／到账金额；报价和结算估算均可手动修改，也兼容只按金额记录的持仓。
- 多币种记账、汇率缓存、切换本位币时按当前汇率重算历史账单与资产。
- 自建行情服务连接测试、持仓报价刷新和前台定时刷新。
- Material 3（壁纸动态取色或自选主题色）、MIUIX、Liquid Glass 三种界面。
- 收支、划转、借贷及资产编辑使用紧凑表单：相关字段并排、说明可展开，窄屏与大字号自动改为纵排。
- 简体中文、繁体中文和英文，明暗外观。
- 关于页面、离线开源许可、隐私说明，以及 GitHub Releases 检查更新、下载和安装入口。

## 安装与更新

Android 8.0（API 26）及以上；APK 包含 arm64-v8a 和 x86_64。

从 Releases 下载 `qianzong-1.0.10.apk`。安装时按 Android 提示允许此来源安装应用。应用内从 **设置 → 关于 → 软件版本** 检查后续版本，下载完成后交给系统安装器确认安装。

应用只接受本仓库正式 Release 中命名匹配的 APK，并核对 GitHub 提供的 SHA-256、包名、版本和当前安装的签名。GitHub 无法访问时可稍后重试。升级请覆盖安装，勿先卸载；卸载会删除本地账本。

## 行情服务与数据

账本保存在应用私有存储，不提供云端账本同步。公开源码和安装包不包含行情服务密钥，需要在设置中填写自己的服务配置。行情服务协议与实现见 [ledger-quote-api](https://github.com/GGBond-xxg/ledger-quote-api)。

启用行情会向所配置的服务器发送行情代码、币种、计价单位等请求参数。自动报价仅在前台运行，受服务连接测试、缓存及限流控制；服务的额度与可用市场取决于你的服务配置。手动输入的数据可离线使用。

## 构建（Windows）

当前原生构建脚本使用 PowerShell 和 Windows NDK 工具链。

准备 JDK 17（编译）和 JDK 21（测试）、Android SDK 37.2、Android NDK，以及 Rust 的 `aarch64-linux-android` 和 `x86_64-linux-android` 目标。设置 `ANDROID_HOME`，或使用默认 `%LOCALAPPDATA%\Android\Sdk`。Rust 可自行安装，或运行：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/setup-rust.ps1
.\gradlew.bat :app:exportDebugApk
.\gradlew.bat :app:testDebugUnitTest
python scripts/validate-i18n.py
```

调试包输出至 `dist/`。原生 Rust 计算库会在 Gradle 构建前编译。

`scripts/test-device.ps1` 完成后会将测试截图归档到电脑的 `build/device-test-artifacts/`，再清理手机上的测试截图、临时账本及 instrumentation 测试包；真实账本与凭证保留。手动验证后也可运行 `scripts/cleanup-device-tests.ps1 -RemoveTestPackage`。

正式签名：复制 `signing.properties.example` 为本机 `signing.properties`，填写自己的签名文件和凭据，再执行：

```powershell
.\gradlew.bat :app:exportReleaseApk
```

签名文件与配置不提交 Git。请妥善备份发布密钥，后续版本必须沿用相同签名，并同时递增 `versionCode` 与 `versionName`。自行构建使用自己的签名，不能覆盖官方签名安装包。

## 发布

正式版本使用 `vX.Y.Z` 标签，Release 上传 `qianzong-X.Y.Z.apk` 和 `SHA256SUMS.txt`，不要设为预发布。安装包放在 Releases，不放进源码仓库。发布步骤见 [发布说明](docs/RELEASING.md)。

## 许可

项目采用 [MIT License](LICENSE)。第三方代码、库和素材保留各自许可，见 [第三方声明](THIRD_PARTY_NOTICES.md) 和 `licenses/`。关于页参考同作者 BondMail 模板；Liquid Glass 相关代码的来源与修改说明见第三方声明。
