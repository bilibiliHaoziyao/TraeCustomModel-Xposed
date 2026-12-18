# TRAE Custom Model Xposed

为 TRAE CN 安卓端（`com.bytedance.trae.cn`）解锁自定义模型的 LSPosed/Xposed 模块。

- 当前版本：**v2.0.0**（versionCode 2）
- 适用版本：TRAE CN Android **0.0.27**（其他版本未验证，类名/签名变化可能导致失效）
- 最低系统：Android 7.0（minSdk 24），targetSdk 34

> **版权所有 © 2026 慕寒_Official**
>
> 本项目**仅供学习与技术交流使用**，请勿用于商业用途。使用本模块产生的一切风险与后果（账号限制、数据异常、服务中断等）由使用者自行承担，作者不承担任何责任。本项目为非官方第三方工具，与 TRAE 及其权利人无任何关联、授权或背书关系。

## 功能

1. **同步电脑端自定义模型（推荐）**
   Hook 模型列表请求，自动补上桌面端使用的 `show_custom_model=true` 参数，使账号在电脑端添加的自定义模型返回并显示在手机端「自定义模型」分组。

2. **本机注入模型（实验性）**
   在模块内直接填写 OpenAI 兼容 / Anthropic 兼容 / OpenAI Responses 接口配置，注入模型列表。该方式没有服务端注册记录，若服务端校验 `custom_model_id` 可能发送失败，此时请使用方式一。

## 工作原理

安卓端本身已包含完整的自定义模型解析、UI 分组与发消息逻辑（`IRemoteModelsApi.parseModels`、`ModelSelectBottomSheet`、`ConversationViewModel.toCreateTaskCustomModel`），只是拉取模型列表时没有携带 `show_custom_model`。

- Hook `com.bytedance.retrofit2.client.Request$Builder.build()`，对 `api/remote/v1/models` 请求追加 `show_custom_model=true`。
- Hook `IRemoteModelsApi$Companion.parseModels(String)` 与 `normalizeModels(List)`，把本机配置构造成 `RemoteModelItem`（`configSource=3`、`isPreset=false`）合并进列表。
- 模块配置通过独立 `ContentProvider` 跨进程读取，不写入 TRAE 数据目录。

## 安装

1. 安装 Release 中的 APK。
2. 在 LSPosed 中启用模块，作用域勾选 **TRAE**（模块已声明推荐作用域）。
3. 强制停止 TRAE 后重新打开，在模型选择弹窗下拉刷新。

### 方式一：电脑端模型同步

先在电脑端 TRAE「设置 → 模型」中添加自定义模型，并保证 Base URL 是手机可访问的公网/局域网地址（不要对手机使用 `localhost`；Ollama 等需监听 `0.0.0.0` 并填写电脑局域网 IP）。

### 方式二：本机注入

打开模块 App → 添加本机模型（显示名、模型 ID、协议、Base URL、API Key 等）→ 强制停止 TRAE 后重开。

## 自行构建

需要 JDK 17、Android SDK Build-Tools 与 android-34 platform，然后：

```bash
bash build.sh
```

产物为 `TraeCustomModel-Xposed-v2.0.0.apk`。签名密钥位于 `build/`（不会提交），可通过环境变量 `TRAE_KEYSTORE_PASS` 指定口令。

## 目录结构

```
src/com/muhan/traecustom/   模块源码
  MainHook.java            Xposed 入口与 Hook 逻辑
  MainActivity.java        配置界面
  ConfigProvider.java      跨进程配置 Provider
  ConfigStore.java         配置存储
stubs/                     编译期 Xposed API 桩（不打包进 APK）
res/ assets/               资源与 xposed_init
```

## 更新日志

### v2.0.0

- 新增版权与免责声明（源码头部、应用内「关于」、仓库 LICENSE）。
- 独立 `parseModels` / `normalizeModels` Hook 回调，避免复用同一回调实例。
- 构建脚本支持 `TRAE_KEYSTORE_PASS` 环境变量，版本升级至 2.0.0。

### v1.0.0

- 首个可用版本：请求参数补全 + 本机模型注入 + 原生配置界面。

## License

见 [LICENSE](./LICENSE)。本项目采用「仅供学习交流」的源码可见许可，并非标准 OSI 开源许可证；未经授权不得商用或二次发布去除版权信息的版本。
