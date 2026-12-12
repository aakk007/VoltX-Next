# BUILDING.md

## 工具链（已随工作区放在 `tools/`）

```text
JDK 17：     tools/jdk-17.0.20.1+1
Android SDK： tools/android-sdk（build-tools 37.0.0）
Gradle：     tools/gradle-9.4.1
Gradle 缓存： tools/gradle-home（依赖已缓存，建议复用）
MinGit：     tools/mingit
jadx：       tools/jadx
```

版本：Gradle 9.4.1 / JDK 17 / compileSdk 37 / minSdk 26 / targetSdk 34。

公开仓库不再使用 GitHub Actions 自动构建/发布；Release 由本机脚本构建后手工上传，避免 CI 覆盖已整理的 Release 说明与资产。

## local.properties

工作区根目录已有：

```properties
sdk.dir=D\:\\path\\to\\VoltX-Next\\tools\\android-sdk
```

换机器时按实际路径修改。不要提交 `local.properties`。

## 一键构建（本机）

```powershell
$env:GRADLE_USER_HOME = "D:\path\to\VoltX-Next\tools\gradle-home"
$env:SESAME_KS_PASS = "<本地签名口令>"
$env:SESAME_KEY_PASS = "<本地密钥口令>"
cd "D:\path\to\VoltX-Next"
pwsh -File scripts\build-release.ps1 `
  -Version 1.5.37 `
  -VersionCode 2026120606
```

脚本会自动解析：

```text
tools\jdk-17.0.20.1+1
tools\android-sdk
tools\gradle-9.4.1\bin\gradle.bat
本地签名材料（路径、文件名与 alias 按本机配置，不入库）
```

输出：

```text
dist/VoltX-Next-<version>-arm64-v8a.apk
dist/VoltX-Next-<version>-armeabi-v7a.apk
dist/VoltX-Next-<version>-universal.apk
dist/VoltX-Next-<version>-SHA256.txt
```

## 只编译检查

```powershell
$env:GRADLE_USER_HOME = "...\tools\gradle-home"
& "...\tools\gradle-9.4.1\bin\gradle.bat" --no-daemon --console=plain `
  ":app:compileNormalReleaseKotlin" `
  ":app:compileNormalReleaseJavaWithJavac"
```

## 签名

```text
本地签名材料目录
alias: 本地配置
store 口令：仅从本地环境变量 SESAME_KS_PASS 读取
key 口令：仅从本地环境变量 SESAME_KEY_PASS 读取
```

仓库不保存签名口令；本地构建前设置环境变量，或在命令行传 `-KsPass` / `-KeyPass`。

## 常见构建错误

### 1. `Unexpected character: '?' @ line 1`

`build.gradle` / `build-release.ps1` 被加了 UTF-8 BOM。用 Edit 工具改文件，避免 PowerShell `Set-Content -Encoding UTF8`。

### 2. `SDK location not found`

补 `local.properties`，或传 `-AndroidHome`。

### 3. `Unsupported class file major version`

JDK 版本不对，必须 JDK 17。

### 4. `Your project path contains non-ASCII characters`

工作区路径含中文（`VoltX-Next`），`gradle.properties` 已加：

```properties
android.overridePathCheck=true
```

不要删这一行。

### 5. 构建成功但安装失败

签名不一致。使用本地签名材料，或卸载旧版本（会丢配置，不推荐）。

## 产物归档

发版后在本机仓库外的归档目录按版本归档，至少包含：

```text
VoltX-Next-<版本>.apk
VoltX-Next-<版本>-src.zip
VoltX-Next-<版本>.patch
<版本>-优化与修复说明.md
<版本>-模块功能与实现.md
SHA256.txt
```
