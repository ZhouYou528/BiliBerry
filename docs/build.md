# 构建和测试

使用 Python 3、JDK 8、BlackBerry Java SDK 7.1 和 ProGuard 6.2.2。将 `BILI_JDK` 指向 JDK 的 Home 目录，`BB_SDK` 指向包含 `rapc.jar`、`net_rim_api.jar`、`proguard-base.jar` 的目录。从仓库根目录执行以下命令。

```sh
python3 tools/build.py
python3 tools/test.py
python3 tools/release.py --zip
```

构建结果保存在 `build/`，手机安装目录在 `build/install/`。从 1.0.0 起，发行附件命名为 `BiliBerry-版本号.zip`，例如 `BiliBerry-1.0.0.zip`。0.x 版本保留 `-9900` 后缀。构建和打包时会核对应用标识、模块顺序、文件名、长度和 JAD 中的摘要。请使用默认 Python 模式，避免 `-O` 关闭断言。

标题栏共用 `assets/wordmark.png`，构建时无需安装字体。三行各 131 × 33 像素，字形贴左上角。按顺序为白底粉字（#EA4078）、粉底（#FB7299）深梅紫字（#3F1D30）、深灰底（#22212B）粉字（#FB7299）。三行均为 Avenir Next Heavy 29 px，字距 −1.1 px。

| 可选联网测试 | 验证内容 |
| --- | --- |
| `python3 tools/test.py --live` | 公共视频详情及 API 证书 |
| `python3 tools/test.py --media` | 360p MP4 文件头、HTTP 206 和非零偏移读取 |
| `python3 tools/test.py --covers` | 9 张网格小图和详情大图 |
| `python3 tools/test.py --catalog` | 热门、评论和中英文搜索分页 |
| `python3 tools/test.py --discovery` | 匿名只读验证分区、排行榜、热搜、搜索、UP 主资料、合集、系列、动态及投稿。服务可能限频，投稿接口失败后跳过后续排序请求 |
| `python3 tools/test.py --community` | 匿名获取站点访客标识并读取公开视频评论，检查头像路径、置顶和属地。有配图时验证大图和缩略图，不提交互动 |
| `python3 tools/test.py --social` | 匿名检查头像、视频统计、相关视频、楼中楼和两段弹幕 |
| `python3 tools/test.py --profile` | 匿名验证两页公开空间动态以及视频互动状态的登录要求。若接口返回 -352，需在真机登录后验证 |
| `python3 tools/test.py --account` | 生成二维码、查询未扫码状态、访客推荐、公开收藏、动态和观看历史的未登录响应 |
| `python3 tools/test.py --parts` | 多 P 视频的解析、重新定位及第 2 P 的 360p 播放地址 |
| `python3 tools/test.py --text-start` | 匿名验证详情、播放地址和弹幕共用一条 TLS 连接，不下载视频 |
| `python3 tools/test.py --startup` | 从详情到播放地址和 MP4 索引 |

桌面测试使用真实的应用解析器和 TLS 客户端，播放器事件与手机文件系统由测试替身提供。真机仍需检查按键、中文输入、显示和原生解码器。

## 发布无线更新

每次准备正式版或内测版时，同步更新 [README](../README.md) 的功能与操作说明，并将版本号、变更和发布状态写入 [CHANGELOG](../CHANGELOG.md)。对照安装包核实两份文档，汇报变更和测试结果。获得本版本的明确授权后再发布，并核对 GitHub 上的两份文档。

主分支存放源码，`ota` 分支存放安装文件和版本清单，Releases 提供 ZIP。正式发布前运行 `git fetch origin ota`，核对 `origin/ota:latest.txt` 与最新的正式 Release 版本一致。完成构建、测试和打包后运行 `python3 tools/ota.py --summary "面向用户的简短更新说明"`。工具读取上一次正式发布的版本号，给说明加上比较基准，写入 `build/ota/v版本号/changes.txt`。内容只写相对该正式版的累计变化，加上版本前缀不超过 48 个字符。说明独立存放，旧版的 `latest.txt` 格式不变。

检查新版本目录和 `latest.txt`，用上一个正式发布的客户端校验新清单和安装文件。将目录与清单一并提交到 `ota` 分支根目录，同步更新 `index.html` 的版本与安装链接。保留旧版本目录，确保已开始的下载仍可完成。

发布后在同版本的构建目录运行 `python3 tools/test.py --ota`。测试通过应用的 TLS 客户端匿名下载新清单、全部 COD 和 JAD，逐个验证长度与 SHA-256。安装界面和系统权限仍需用手机检查。自行派生项目时请同步调整 `Ota.ROOT` 和对应的地址测试。

## 加密内测频道

普通用户从 `latest.txt` 检查正式版。已经激活的 1.0.2 可沿用原来的私有记录。首次配对时，将管理员提供的 `BiliBerry.pair` 单独放在存储卡根目录或手机文档目录。首页按 `U`，用英文键盘输入 `ADMIN`，输入 8 个字母并按回车。配对码不区分大小写，首次验证可能需要等待。成功后可以移除手机上的配对文件。再次进入后，`B` 切换到内测，`S` 切回正式，`X` 清除手机上的激活密钥。启动后只检查选中的频道。更新页为管理员依次检查两个频道，普通用户只请求正式清单。可点卡片、滑动触控板或按 S 正式、B 内测选择，选择会保存到本机。下载与安装分别按 `D` 和 `I` 确认。切换不会降级或重装同版本。

安装文件在公开分支上用 AES-128-GCM 加密，每个文件单独使用随机 12 字节 nonce、16 字节标签和绑定相对路径的附加数据。密钥保存在手机应用私有 RMS，安装包只包含随机密钥的 SHA-256 指纹。解密并核对 SHA-256 后，系统安装程序需要读取明文 JAD 和 COD。安装成功后可删除手机上的对应 `BiliBerry-Beta-版本号` 文件夹。请勿分享主密钥、配对文件、配对码或解密后的内测包。退出管理只删除应用保存的密钥，不会清理文件。

本地工具需要 Node.js 18 或更高版本。主密钥文件路径用环境变量 `BETA_KEY_FILE` 指定，请放在仓库外。已有指纹时不要重新初始化。派生项目首次配置独立频道时，先修改 OTA 地址，移除派生仓库中的原指纹文件，再执行 `node tools/beta.mjs init "$BETA_KEY_FILE"` 生成新密钥和指纹，然后重新构建。密钥文件仅限本人读取（0600）。

在仓库根目录执行 `node tools/beta.mjs pair "$BETA_KEY_FILE"`，会在密钥旁生成 `BiliBerry.pair` 和 `BiliBerry-PIN.txt`，不会覆盖已有文件。只将前者复制到手机，后者留在电脑上。配对文件使用随机盐、PBKDF2-HMAC-SHA256 和 AES-GCM 封装已有密钥。8 位码仅用于首次配对，不是 OTA 密钥。两项均不得提交到仓库、打入公开安装包或上传至 OTA 分支。

1. 按正常流程构建，每轮测试使用更高的三段数字版本。执行 `python3 tools/test.py --beta`，用一次性测试密钥在本地验证频道、账号隔离、解密、损坏文件和版本检查。
2. 执行 `python3 tools/release.py` 和 `python3 tools/ota.py` 生成本地安装目录和标准清单。执行 `node tools/beta.mjs pack "$BETA_KEY_FILE" "较 上一正式版号 简短更新说明"`，说明限一行 48 个字符，必要时另注明与上次实际推送的内测版差异。保留该次构建及清单摘要。
3. 内测需单独确认版本。获准后只将 `build/beta-ota/版本号/` 下的 `beta/v版本号/` 与 `beta.bin` 同步到 OTA 分支根目录。此时不修改正式清单或创建 Release。
4. 实机通过后，用 `node tools/beta.mjs verify "$BETA_KEY_FILE" 版本号` 对比已测试的密文、原始安装目录和正式清单，核对清单摘要。经该版本正式发布确认后再用这些原文件发布，不重新编译。以上命令均只操作本地文件。

## 视频连接测试

主程序在构建时从 `vendor/BC-GCM-1.87.zip` 提取独立的 GCM 组件，仅用于视频主备 CDN。该归档保留了上游 `bcprov-jdk14-1.87-sources.jar` 的 15 个原始源码文件，包含许可文本。上游源码包 SHA-256 为 `78da93aadb922f3a8314d20c7040fdbb02d032b5877a771047f4a1ef8b5308a8`。构建脚本 [media_tls.py](../tools/media_tls.py) 校验子集摘要，在独立命名空间编译，并按 CLDC 需要提取辅助方法。SocketTLS 的默认实现继续服务于账号、更新及其他接口。

常规测试检查主备视频域名与其他域名使用的组件。可选运行 `python3 tools/test.py --media-head`，匿名请求公开视频信息并验证视频服务器的 TLS 连接和 HEAD 响应，不读取媒体正文。较大预计算表及接收缓冲会增加活跃连接的内存使用，真机需同时关注长时间播放、拖动、下载暂停与续传。

## 账号测试

扫码使用 OS 7.1 的 `net_rim_barcodelib` 模块。离线测试用模拟会话检查取消、确认、过期、账号首页切换、分页和退出。可选设置 `ZXING_17_JAR` 指向 Maven Central 的 `com.google.zxing:core:1.7`，再运行测试以解码 640 × 480 登录面板绘制的模拟二维码。桌面库不会进入安装包。

账号操作的离线测试使用模拟会话和假网络连接，不会发布评论或投币。真机可以先将一个未保存的视频加入稍后再看，从 O 打开列表核对，再按 X 移出。验证投币和评论预览时按 Back 取消即可。

真机测试时，按 I 扫码并确认，查看 G 推荐、D 关注动态，按 F 打开自己的收藏夹并播放一个公开视频。按 I 后按 X 退出，检查首页切回热门。不要上传二维码、登录链接或 Cookie。

观看历史测试用模拟会话检查分 P 匹配、续播、进度提交和失败处理。真机登录后实际播放会更新 B 站历史。播放 30 秒后暂停并返回，等同步完成，再从首页按 Y、R 核对云端记录和续播位置。

## 诊断代码

首页按 M → A 进入高级选项，按 L 打开运行日志，T 离线自检，W 联网测试。安装程序通过更新页校验并打开 JAD，结果记录在运行日志。

播放期间用 F 或「全屏」切换原生视频窗口的大小。按 F、Back 或点画面可还原控制栏。横向、纵向和 4∶3 片源都应按比例居中，画面弹幕应与实际画面边缘对齐。桌面测试使用模拟播放器，需在手机上确认解码和触控效果。`assets/probe.mp4` 仅用于桌面回归测试，不打包到手机。

| 步骤 | 含义 |
| --- | --- |
| T01–T03 | 初始化 TLS 客户端、扩展和本地证书资源 |
| T04–T06 | 解析内置 X.509 样本、检查编码和读取公钥 |
| E00–E01 | 选择 P-256 或 P-384，进入本地参数加载方法 |
| E02–E03 | 初始化库常量，读取标准 SEC 参数 |
| E04–E05 | 加载 FiniteFields 和 ECCurve.Fp |
| E06–E07 | 读取库内置的点编码，交给原库解析 |
| E08–E09 | 生成库的参数对象，核对 TLS 实际使用的对象 |
| D01–D03 | 本地证书解析及 P-256、P-384 参数 |
| D04–D07 | 字节队列、无压缩接口、摘要输出、记录流 |
| D08–D10 | 摘要缓存、握手消息、会话参数 |
| D11–D12 | 创建实际协议对象，在内存里生成并检查 ClientHello |
| T08.0 base | 正在加载协议基础类 BBBase |
| T08.v version | 正在加载版本设置类 BBVersions |
| T08.s session | 正在加载会话读取类 BBResume |
| T08.o offers | 正在加载协商选项类 BBOffers |
| T08.x extension | 正在加载扩展编号类 BBExtKey |
| T08.1 client | 基础类和四项加载检查已响应，正在加载 BBClient |
| T08.2 new | 两类都已响应，开始创建实例 |
| T08.3 ctor | 已进入基础类构造函数 |
| T08a–T08e | 队列、记录流、缓冲区、摘要输出、无压缩接口 |
| T08f flow | 创建握手消息处理对象 BBClientFlow |
| T08g server | 创建服务端问候处理对象 BBServerHello |
| T09–T13 | 设置会话参数和上下文、初始化记录流、发送客户端握手并等待响应 |
| H2、H11、H12、H14、H20 | 正在处理相应类型的服务端握手消息，后缀 ok 表示处理完成 |
| C01–C04 | 检查实际服务端证书、指纹和有效期 |
| K01、K02、T20 | 发起和完成客户端密钥交换、完成 TLS 连接 |
| API | 请求和解析公开信息 |
| PLAYURL | 请求第一 P 的播放地址，检查画质及格式 |
| BUFFER | 建立视频连接，校验 HTTP 响应和 MP4 文件头，预读数据 |
| CREATE、REALIZE、VIDEO、DISPLAY | 系统播放器创建、媒体识别、视频控件和画面显示 |
| PREFETCH、START、PLAY | 系统预取、启动、播放过程 |
| MEDIA START、MEDIA END、MEDIA STOP | 启动、播完、用户退出，附已读字节数、请求数、读取数及定位次数 |

## 工具来源

第三方编译工具需要单独准备。本次使用 Azul Zulu OpenJDK 8u514、[bb-rpac 保存的黑莓工具](https://github.com/HanikLZ/bb-rpac/tree/e4db775a1ecfe84f89f8b4b821346ab02e4eaa24/buildSrc)、[Maven Central 的 ProGuard](https://repo.maven.apache.org/maven2/net/sf/proguard/proguard-base/6.2.2/) 和 [imageio-ffmpeg 0.6.0](https://pypi.org/project/imageio-ffmpeg/0.6.0/)。黑莓工具使用社区存档，未获得厂商签名背书。

| 文件 | SHA-256 |
| --- | --- |
| libs/rapc.jar | 617107f0ca2b3710544fc12bd63f6da147abfd33d77e87cef1f473bdbf279d0a |
| src/main/resources/net_rim_api.jar | b36d23121983e1115bbfa638eaf969c208d673ffb217b5ffc8e3cc90c045bb49 |
| proguard-base.jar | 7587a3a415d6aea1946f597f4babe710a245f085bac4dc5e7cda653acfc39b03 |
