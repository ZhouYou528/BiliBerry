# 构建和测试

使用 Python 3、JDK 8、BlackBerry Java SDK 7.1 和 ProGuard 6.2.2。将 `BILI_JDK` 指向 JDK 的 Home 目录，`BB_SDK` 指向包含 `rapc.jar`、`net_rim_api.jar`、`proguard-base.jar` 的目录。从仓库根目录执行以下命令。

```sh
python3 tools/build.py
python3 tools/test.py
python3 tools/release.py --zip
```

构建结果保存在 `build/`，手机安装目录在 `build/install/`。从 1.0.0 起，发行附件命名为 `BiliBerry-版本号.zip`，例如 `BiliBerry-1.0.0.zip`。0.x 版本保留 `-9900` 后缀。构建和打包时会核对应用标识、模块顺序、文件名、长度和 JAD 中的摘要。请使用默认 Python 模式，避免 `-O` 关闭断言。

| 可选联网测试 | 验证内容 |
| --- | --- |
| `python3 tools/test.py --live` | 公共视频详情及 API 证书 |
| `python3 tools/test.py --media` | 360p MP4 文件头、HTTP 206 和非零偏移读取 |
| `python3 tools/test.py --covers` | 9 张网格小图和详情大图 |
| `python3 tools/test.py --catalog` | 热门、评论和中英文搜索分页 |
| `python3 tools/test.py --social` | 匿名检查头像、视频统计、相关视频、楼中楼和两段弹幕 |
| `python3 tools/test.py --account` | 生成二维码、查询未扫码状态、访客推荐、公开收藏、动态和观看历史的未登录响应 |
| `python3 tools/test.py --parts` | 多 P 视频的解析、重新定位及第 2 P 的 360p 播放地址 |
| `python3 tools/test.py --text-start` | 匿名验证详情、播放地址和弹幕共用一条 TLS 连接，不下载视频 |
| `python3 tools/test.py --startup` | 从详情到播放地址和 MP4 索引 |

桌面测试使用真实的应用解析器和 TLS 客户端，播放器事件与手机文件系统由测试替身提供。真机仍需检查按键、中文输入、显示和原生解码器。

## 发布无线更新

主分支存放源码，`ota` 分支存放安装文件和版本清单，Releases 提供 ZIP。完成构建、测试和打包后运行 `python3 tools/ota.py`，检查 `build/ota/` 下的新版本目录和 `latest.txt`。用上一个正式发布的客户端校验新清单和安装文件。将目录与清单一并提交到 `ota` 分支根目录，同步更新 `index.html` 的版本与安装链接。保留旧版本目录，确保已开始的下载仍可完成。

发布后在同版本的构建目录运行 `python3 tools/test.py --ota`。测试通过应用的 TLS 客户端匿名下载新清单、全部 COD 和 JAD，逐个验证长度与 SHA-256。安装界面和系统权限仍需用手机检查。自行派生项目时请同步调整 `Ota.ROOT` 和对应的地址测试。

## 账号测试

扫码使用 OS 7.1 的 `net_rim_barcodelib` 模块。离线测试用模拟会话检查取消、确认、过期、账号首页切换、分页和退出。可选设置 `ZXING_17_JAR` 指向 Maven Central 的 `com.google.zxing:core:1.7`，再运行测试以解码 640 × 480 登录面板绘制的模拟二维码。桌面库不会进入安装包。

账号操作的离线测试使用模拟会话和假网络连接，不会发布评论或投币。真机可以先将一个未保存的视频加入稍后再看，从 O 打开列表核对，再按 X 移出。验证投币和评论预览时按 Back 取消即可。

真机测试时，按 I 扫码并确认，查看 G 推荐、D 关注动态，按 F 打开自己的收藏夹并播放一个公开视频。按 I 后按 X 退出，检查首页切回热门。不要上传二维码、登录链接或 Cookie。

观看历史测试用模拟会话检查分 P 匹配、续播、进度提交和失败处理。真机登录后实际播放会更新 B 站历史。播放 30 秒后暂停并返回，等同步完成，再从首页按 Y、R 核对云端记录和续播位置。

## 诊断代码

首页按 M → A 进入高级选项，按 L 打开日志，T 离线自检，W 联网测试，I 检测系统安装程序。安装检测不会下载或调用安装程序。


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
