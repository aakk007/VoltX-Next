# PROVENANCE / 来源与许可边界

本仓库是「芝麻粒（Sesame）生态」的个人维护分支。下面逐项写清：代码从哪来、哪些只是对照参考、哪些根本不在仓库里。

## 1. 代码来源

| # | 来源 | 本地快照 | 进入方式 | 许可证 |
| --- | --- | --- | --- | --- |
| 1 | [Loveskyfullmoon/Sesame-Lovesky](https://github.com/Loveskyfullmoon/Sesame-Lovesky) | `e373aec` | **代码骨架**：`app/src/main/java/voltx/next/**` 由其派生（原 `applicationId io.github.lovesky.sesame`，本分支改为 `voltx.xposed.quickenergy.next`，包路径改为 `voltx.next`） | GPL-3.0 |
| 2 | [Dragon813/Sesame-GR](https://github.com/Dragon813/Sesame-GR) | GR 2.0–2.0.4 | 功能移植：小程序全通道抓包 `MiniProgramCaptureHook`、跳转任务引擎、金豆回访、高级饲料 | GPL-3.0 |
| 3 | [SenOffical/Sesame-TK](https://github.com/SenOffical/Sesame-TK) | — | 芝麻粒系早期分支，功能与 RPC 语义对照（经 Sesame-Lovesky 上游链间接引入） | GPL-3.0 |
| 4 | [constanline/XQuickEnergy](https://github.com/constanline/XQuickEnergy) | — | 早期 XQuickEnergy 分支，RPC 语义对照 | Apache-2.0 |
| 5 | [pansong291/XQuickEnergy](https://github.com/pansong291/XQuickEnergy) | `7de3134` | 仅作 **API 语义参照**，不参与编译：其 `AntForestRpcCall` 等记录了 2019 年支付宝 RPC 的方法名与参数结构 | Apache-2.0 |
| 6 | [yongjun925/autocollectenergy](https://github.com/yongjun925/autocollectenergy) | — | 第 4、5 项 XQuickEnergy 的上游原地址 | — |
| 7 | VoltX 1.3.3 APK（闭源、`np.protect` 加固） | 1.3.3 | 仅作**功能需求表**：提取 494 条 `strings.xml` 功能项；反编译产物只作「某功能调了哪些 RPC」的证据库 | 无 |

早期同源分支（交接记录中记为 Xu、Sesame-AG、XRadiant）只做过功能与行为对照，未直接引入代码；仓库地址未在交接记录中保留。

## 2. 没有进入仓库的内容

- 原版 VoltX 1.3.3 的反编译产物（268 类 / 97.5MB smali）没有任何片段进入本仓库；本工程不从静态还原出发，业务实现来自第 1 项骨架。
- `upstream/` 下的三份上游源码快照、`_raw/`、`decoded/`、`_analysis/` 等分析目录不随仓库发布。
- 签名材料：`keystore/voltx-next.jks`、`keystore/keystore.properties` 及任何口令都不入库（`.gitignore` 已屏蔽 `keystore/`、`*.jks`、`*.keystore`）。
- 构建产物 `dist/`、`build/`、`*.apk`、日志目录、`local.properties` 不入库。
- 真实运行日志、账号昵称、手机号、设备序列号、本机绝对路径均已脱敏或不收录。

## 3. 框架与第三方库

| 组件 | 版本 | 许可证 | 许可证原文 |
| --- | --- | --- | --- |
| [libxposed/api](https://github.com/libxposed/api) | 102.0.0（`compileOnly`） | Apache-2.0 | `licenses/LICENSE-libxposed-api.txt` |
| libxposed/service | 102.0.0 | Apache-2.0 | 同上 |
| [LSPosed](https://github.com/LSPosed/LSPosed) | 运行时框架 | GPL-3.0 | `licenses/LICENSE-lsposed.txt` |
| [compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix)（miuix-ui / miuix-preference） | 0.9.4 | Apache-2.0 | `licenses/LICENSE-miuix.txt` |
| OkHttp | 4.12.0 | Apache-2.0 | Maven 依赖，随包分发的 NOTICE 保留 |
| NanoHTTPD | 2.3.1 | BSD-3-Clause | 同上 |
| Jackson（core / databind / annotations） | 2.22.3 / 2.22 | Apache-2.0 | 同上 |
| XLog | 1.11.1 | Apache-2.0 | 同上 |
| Lombok | 1.18.48 | MIT | 编译期注解，不进产物 |
| AndroidX（appcompat / activity-compose / material-icons-extended） | 1.8.0 / 1.13.0 / 1.7.8 | Apache-2.0 | 同上 |

## 4. 许可证

- 本仓库整体：**GPL-3.0**，全文见 `LICENSE`。
- 上游 GPL-3.0 与 Apache-2.0 代码在同一仓库内分发，遵循各自条款：GPL-3.0 部分保持同许可，Apache-2.0 部分保留版权与 NOTICE。
- 再分发须保留版权声明与许可证、提供对应源码；作者不接受闭源二次发布。

## 5. 免责

本项目与支付宝、蚂蚁集团及其关联公司无任何关系，未获其授权或认可。商标与接口名称归各自权利人所有。使用后果由使用者自行承担，详见 `DISCLAIMER.md`。

