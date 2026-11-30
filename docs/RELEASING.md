# 发布新版本

1. 在 `app/build.gradle.kts` 同时递增 `versionCode` 和 `versionName`。
2. 运行单元测试、相关设备测试及 `scripts/validate-i18n.py`。
3. 使用维护者原有发布密钥构建 `:app:exportReleaseApk`；检查包名、版本和签名一致。签名配置与密钥只能保存在本机，不能进入 Git。
4. 将必要源码、文档提交至 main，创建并推送 `vX.Y.Z` 标签。
5. 创建正式 GitHub Release，上传 `dist/qianzong-X.Y.Z.apk`。不要修改文件名、标记为 draft 或 prerelease。
6. 用 SHA-256 计算安装包摘要，作为 `SHA256SUMS.txt` 一并上传。
7. 检查 `/repos/GGBond-xxg/QianZong/releases/latest` 返回正确标签，APK 的 `digest` 为 `sha256:...`，大小与本地一致。
8. 在上一版本应用中检查更新、下载并覆盖安装，确认本地数据保留。

应用内更新读取 GitHub 官方 Releases API，不需要用户登录，也不携带 GitHub 令牌。下载只接受 GitHub 官方 HTTPS 资产域名。校验失败时不会调用安装器。
