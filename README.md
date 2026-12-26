# 随声提词 v3.0

随声提词是一款适用于 Android 10 及以上版本的悬浮提词器。把提词窗拖到前置摄像头附近，按自己的节奏朗读。应用在手机上识别语音并与台本逐字匹配。已确认的文字变灰，未读文字默认保持白色。读到窗口下方时，稿件平滑上移。

<table>
  <tr>
    <td><img src="https://github.com/dabai1127/suisheng/blob/main/Screenshot_20261226_143729.png?raw=true" alt="图1" width="50%"></td>
    <td><img src="https://github.com/dabai1127/suisheng/blob/main/Screenshot_20261226_143820.png?raw=true" alt="图2" width="50%"></td>
  </tr>
</table>

## 第一次使用

1. 在手机上安装 `随声提词.apk`（约 260 MB）。默认模型 X-ASR 已随应用安装。
2. 打开「提词」，粘贴稿件，确认「提词模式」选中「AI 跟读」，点「开启悬浮跟读」。
3. 允许使用麦克风。按提示进入系统无障碍设置，在「已下载的应用」或「已安装的服务」中开启「随声提词」，再返回应用。
4. 拖动悬浮窗顶部横条，将窗口移到镜头附近。等底部出现「等待朗读」后开始读稿。
5. 确认已读文字变灰后，再切换到拍摄或直播应用。结束时点悬浮窗右上角的「×」。

**试读一段**。把下面的文字粘贴到「提词」，读完第一句停两秒，再重复第一句，最后接着读第二句。观察灰色文字的边界是否在停顿和重复时保持原位。

> 大家好，欢迎来到直播间。今天我想和大家分享三个手机拍摄技巧。我们先从镜头的位置说起。

## 台本与悬浮窗

「台本」支持新建、粘贴和搜索标题或正文。点台本卡片打开编辑页，点「•••」可以复制或删除。标题和正文会自动保存在本机。首次从旧版升级时，应用会将原来保存的稿件放入台本列表。

| 要做的事 | 操作 |
| --- | --- |
| 跳到指定位置 | 滑动正文找到目标句，轻点该句，从句首继续。若工具栏已隐藏，先轻点一次唤回，再点目标句。 |
| 暂停或继续 | 点顶部暂停键释放麦克风，点播放键继续。读完后点播放键可从头再读。 |
| 调整位置和大小 | 拖动顶部横条移动窗口，点顶部对齐按钮移到屏幕上方中央。拖动右下角调整宽高，轻点可切换放大状态。 |
| 调整文字和背景 | 在正文上双指缩放字号，或点齿轮调整字号、行间距、字体颜色和背景透明度。 |
| 防止误触 | 点锁形按钮锁定窗口。需要解锁时，轻点正文唤出工具栏，再点锁形按钮。 |
| 按固定速度滚动 | 点齿轮选择「匀速模式」，设置每分钟 60～600 字，点「完成」。此模式按设定速度推进，停顿时可手动暂停。 |

在「设置 → 外观」中可选择浅色、深色或跟随系统。需要一直显示操作按钮时，关闭「朗读时自动隐藏工具栏」。

## 离线模型

在「设置 → 离线模型」中点「使用」选择模型。正在跟读时，也可打开悬浮窗齿轮，在「AI 跟读」下切换已安装的模型，点「完成」返回。

| 模型 | 获取方式 | 适用场景 |
| --- | --- | --- |
| X-ASR | 内置，默认选用 | 普通话和中英混读，按 480 毫秒音频块处理 |
| Zipformer Large | 另行下载或导入，压缩包约 133 MB | 以普通话为主的稿件，可用同一段台本与 X-ASR 对比 |
| WenetSpeech | 内置 | 普通话口播 |
| 轻量版 | 内置 | 设备资源有限，或希望降低运行负担时 |

「稿件热词增强」默认开启。应用会从稿件中提取引号内的词语、重复词组和短语。可把容易识别错的品牌或人名写成「随声提词」这样的形式。轻量版只使用文本匹配和同音字容错，其他三款模型还支持在识别时增强热词。

### 安装 Zipformer Large

先确认手机至少有 **335 MB 可用空间**，然后进入「设置 → 离线模型」，任选一种方式安装。

- **本地导入**。把 `Zipformer-Large-中文模型.tar.bz2` 原样复制到手机，点「从本地导入 Zipformer Large」，直接选择压缩包。
- **在线下载**。点 Zipformer Large 右侧的「下载 133 MB」，应用会从 sherpa-onnx 的 GitHub 发布页获取模型。

出现「已安装，点选即可使用」后，点 Zipformer Large 右侧的「使用」。确认该行显示「已选用」。

v3.0 的导入器只接受指定版本的完整压缩包。应用会先核对 SHA-256，再解压并检查模型文件。重新压缩会改变校验值。

| 校验项 | 值 |
| --- | --- |
| 官方文件名 | `sherpa-onnx-streaming-zipformer-zh-int8-2025-06-30.tar.bz2` |
| 文件大小 | 132,634,597 字节 |
| SHA-256 | `5a2832047ea1f97dd0dc595b816c230c4bafad65cfc0341fa57517cadc50afd0` |

## 常见问题

| 现象 | 处理方法 |
| --- | --- |
| 系统无障碍开关已打开，应用仍提示尚未连接 | 返回应用后等待约 8 秒。出现「无障碍已开启，服务尚未连接」时点「重试」。若仍未连接，在系统设置里关闭再开启「随声提词」，然后返回。 |
| 说话后文字没有变灰 | 确认当前模式为「AI 跟读」，在「设置」打开「显示识别字幕」。若字幕有文字，点正在读的句子重新定位。若提示「未收到声音」，检查麦克风权限和系统麦克风开关。 |
| 切换到直播应用后提示「系统已静音 · 麦克风占用」 | 先单独运行提词器试读。如果只在直播时出现，说明系统限制了同时录音。可在悬浮窗中切换到「匀速模式」继续提词。 |
| 跳读后进度停在上一句 | 轻点目标句手动定位。自动跳读需要足够长且能唯一匹配的片段，重复内容可能需要手动指定。 |
| 提示模型校验失败 | 核对压缩包大小和 SHA-256。若文件损坏或下载中断，重新下载后再导入。 |

## 权限与数据

- **麦克风和前台服务**用于在切换应用后继续采集和处理朗读声音。语音识别通过 sherpa-onnx 在本机运行。
- **无障碍服务**用于显示悬浮提词窗。服务仅订阅随声提词自身的窗口状态事件，读取窗口内容的能力已关闭。
- **网络**用于用户主动下载 Zipformer Large。内置模型和已安装的模型均可离线使用。
- **台本和设置**保存在应用私有存储中。清除应用数据或卸载前，请先把需要保留的稿件复制到其他位置。

## 从源码构建

应用包名为 `cn.suisheng.prompt`，版本号为 `3.0`（`versionCode 5`）。构建脚本生成包含 `arm64-v8a`、`armeabi-v7a`、`x86` 和 `x86_64` 的 APK。

### 构建环境

- Python 3 和 JDK 17
- Android SDK Platform 34 和 Android SDK Build-Tools 34 系列
- Android NDK `29.0.14206865`，安装在 Android SDK 的 `ndk` 目录下

解压 `随声提词-源码.zip`，在含有 `build.py` 的目录打开 PowerShell。将下面的路径改为本机实际安装位置。

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-17'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
python build.py
```

脚本会编译 JNI 桥接库，运行 [跟读匹配测试](tests/ScriptTest.java)，编译资源和 Java 代码，最后签名并校验 APK。构建成功后，安装包位于项目根目录的 `随声提词.apk`。

首次构建时，脚本会在缺少密钥的情况下生成 `build/debug.keystore`。源码包不含原安装包的签名密钥。若要覆盖安装自己构建的版本，后续构建需沿用同一份密钥。

### 代码导览

| 位置 | 作用 |
| --- | --- |
| [MainActivity.java](app/src/main/java/cn/suisheng/prompt/MainActivity.java) 和 [Drafts.java](app/src/main/java/cn/suisheng/prompt/Drafts.java) | 台本管理、编辑预览、设置和启动流程 |
| [FloatingService.java](app/src/main/java/cn/suisheng/prompt/FloatingService.java) 和 [PromptWindow.java](app/src/main/java/cn/suisheng/prompt/PromptWindow.java) | 无障碍服务连接、悬浮窗手势、已读变灰和平滑滚动 |
| [ReadingService.java](app/src/main/java/cn/suisheng/prompt/ReadingService.java) 和 [Speech.java](app/src/main/java/cn/suisheng/prompt/Speech.java) | 前台服务、麦克风采集、模型加载和流式识别 |
| [Script.java](app/src/main/java/cn/suisheng/prompt/Script.java) 和 [Hotwords.java](app/src/main/java/cn/suisheng/prompt/Hotwords.java) | 文本匹配、同音字容错、重复与跳读处理、热词提取 |
| [Models.java](app/src/main/java/cn/suisheng/prompt/Models.java) 和 [ModelPack.java](app/src/main/java/cn/suisheng/prompt/ModelPack.java) | 模型选择、下载、校验和安装 |
| [prompt.c](app/src/main/cpp/prompt.c) | 通过 JNI 调用 sherpa-onnx C API |
| [NOTICE.txt](app/src/main/assets/licenses/NOTICE.txt) | 第三方组件、模型来源与许可说明 |

