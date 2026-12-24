# BiliBerry 0.4.1 · Bold 9900

面向 BlackBerry OS 7.1 的非官方哔哩哔哩客户端。支持 Wi-Fi 直连、匿名浏览、关键词搜索、公开评论、本机收藏和 360p MP4 在线播放。

[下载安装包](https://github.com/ZhouYou528/BiliBerry/releases/latest) · [历史版本](https://github.com/ZhouYou528/BiliBerry/releases) · [构建及验证](#构建及验证) · [初始设计稿](docs/initial-design.md) · [CDN 线路实测](docs/cdn.md)

请下载 Release 附件中以 `-9900.zip` 结尾的安装包。解压后复制整个安装目录到手机，保留 1 个 JAD 和 6 个 COD，在文件管理器打开 BiliBerry.jad。请先校准系统时间并连接 Wi-Fi。本版已通过桌面离线测试，仍需在 Bold 9900 上验证原生显示和内存表现。

## Change Log · 0.4.1

- 修复首选图片服务器连接超时后整批封面无法加载的问题。热门、搜索、收藏和详情共享 6 张缩略图。支持直接输入 BV 号查看封面，图片加载不会阻塞播放操作。
- 快速滚动时只等待最新一批封面。切到后台会清空图片缓存，播放时最多保留当前封面，退出播放时立即断开对视频缓冲区的引用。
- 本机收藏仍限 30 条，另存公开封面路径。旧版收藏没有封面路径，查看一次相应视频详情后会补齐。
- 日志页按 M 查看 Java 可用内存、封面数和日志长度。按 E 导出到固定文件，4 秒内按两次 X 可清空应用内日志。
- 主分支只保存项目代码、依赖、文档及测试资源。普通版手机安装包在 Releases 下载。详见[内存和存储检查](docs/resources.md)。

## Change Log · 0.4.0

- 打开应用后通过 Wi-Fi 请求公开热门视频。每页最多 10 条，640 × 480 屏幕同时显示 3 行。触控板选择，回车查看详情，返回后保留焦点。按 M 打开工具菜单。
- S 输入中文或英文关键词，支持输入完整 BV 号。H 返回热门，V 单独输入 BV 号。空格下一页，P 上一页，R 刷新。
- 详情页按回车或 P 播放，C 打开公开评论，回车展开，触控板滚动，Back 收起。评论最多读取 1024 个 UTF-16 单元，暂不展开楼中楼，不发评论。部分视频只返回少量评论或没有公开评论。
- 详情页按 F 收藏或取消收藏，首页按 F 查看。最多保存 30 条到本机 RMS，内容仅包含 BV 号、标题、UP 主和时长，不关联账号。满额时先取消一条再添加。
- 按需请求当前屏幕的 JPEG 缩略图。每张压缩文件最多 32 KiB，解码前检查尺寸。缓存最多 6 张 128 × 72 位图，按每像素 4 字节折算约 216 KiB，此数不包含解码临时分配、图形对象和系统开销。加载异常时保留文字、编号和时长。进入详情后取消未完成的封面请求。

## 技术架构

原生 BlackBerry Java 应用由 RAPC 编译为 COD。UI 线程处理自绘列表、触控板、键盘和页面栈。FeedTask 在后台通过 FeedWire 发起 HTTP/1.1 请求，Fields 只保留所需字段，当前任务标识用于丢弃过期回调。热门、搜索和评论分别请求 /x/web-interface/popular、/x/web-interface/search/type、/x/v2/reply。封面按受限路径请求 i1.hdslb.com，在连接超时等错误时改用 i2.hdslb.com。两个域名各有独立的 10 秒计时器，证书校验失败时停止。证书固定值由 tests/cover-checked.der 验证。应用不把搜索词、评论正文或临时播放地址写入日志。

查询详情使用 BV 号，读取第一 P 的 cid 和评论所用的 aid。播放时通过 playurl 获得临时 HTTPS 地址，MediaConnection 负责 HTTP Range，MediaBuffer 实现 SourceStream，RemoteSource 实现 DataSource，MMAPI Player 负责系统解码和显示。无需代理服务器和转码。播放仍限 360p 单文件 MP4。

[参考项目 BiliTV](https://github.com/sarogar559/BiliTV) 提供了搜索、收藏等交互思路。当前版本不接收密码、Cookie 或登录凭证。后续接入[开放平台账号授权](https://bilibili.apifox.cn/doc-7492454)需要已注册的应用和[已登记回调地址](https://share.apifox.cn/apidoc/docs-site/1106400/doc-885676)，还需独立的凭证保护方案，应用密钥不可放入手机安装包。

## 已验证的播放基线

0.3.1 在 Bold 9900 上已确认起播提速。一次示例记录中，按播放到 start 返回 5728 ms，再过 1395 ms 观察到媒体时钟推进，使用一次视频请求。这一时间不是首帧测量值。0.4.1 仍需在设备上验证界面、输入法和连续播放。

## Change Log · 0.3.1

- 在服务器允许时，使用同一条 HTTPS 连接获取详情与第一 P 的播放地址。详情先显示，点击播放后才读取视频。预取失败、连接关闭或地址过期时仍可按原路径重新请求。
- 握手使用所附 Bouncy Castle 的 P-256 和 P-384 专用实现，保留通用实现作为兼容路径。复用公开参数，保留每次握手的实际服务器证书指纹和有效期检查。
- 首次预读从 128 KiB 降至 32 KiB。扩大回读范围。播放器跳过一小段数据时可以继续用当前下载，远距离定位在真正读取时才发请求。
- 在线播放时优先在加载页完成系统预取，设备要求先创建显示控件时再按旧顺序重试。新增 SPEED 启动耗时摘要。

## Change Log · 0.3.0

- 首页按 W 打开示例视频，按 V 用黑莓键盘输入完整 BV 号。详情页按回车或 P 播放第一 P，也可点击粉色播放按钮。
- 新增 360p 单文件 MP4 数据源。启动页展示播放信息、连接、缓冲和播放器四个阶段，显示已缓冲的字节数。播放器使用固定大小的内存缓冲，不保存视频文件。
- 新增主备视频服务器校验、分段读取和部分断流后的续读。日志保留请求偏移量、读取量、启动耗时和故障阶段，不保存临时播放地址。
- 保留本地播放、粉色菜单及 0.2.10 的 TLS 修复和自检。新增播放器交接、循环缓冲、网络响应和取消测试。

## 安装和测试

1. 退出旧版，把 BiliBerry-0.4.1 文件夹整体复制到存储卡，打开 BiliBerry.jad。请保留同目录的 6 个 COD，不要与旧版文件混放。若设备策略拒绝未签名应用，无需降低安全设置。
2. 确认菜单中的版本 0.4.1 和手机时间正确。连上 Wi-Fi 后按 W 打开示例 BV1ZDgD6iEyF，标题显示后按回车播放。
3. 播放后检查是否有连续画面和声音。按空格暂停和继续，按 Back 退出并返回详情。播放结束后可按回车重播。若想换视频，回首页按 V，键入区分大小写的 12 位 BV 号并按回车。
4. 如有异常，在详情或首页按 L 看最新的 ERROR、PLAYER 和 MEDIA 记录。加载中按 Back 可以取消。出现故障时只需保留最近一屏，无需反复重装。
5. T 运行离线自检，R 重试当前检查。基础 12/12、分段 10/10 和类复查 60/60 都通过时显示“全部通过”。这三组检查覆盖本地 TLS 样本，无法判断线上视频是否可播放。

## 0.2.10 真机基线

0.2.9 的 T08.1 曾在加载 BBClient 和 BBServerHello 时抛出 NoClassDefFoundError。0.2.10 通过声明方法的父接口调用 shouldUseGMTUnixTime 和 notifySecureRenegotiation，并修正同类接口调用。RAPC 调试信息里这两个符号的计数均由 0 恢复到 2，原警告消失。用户已在 9900 确认自检及联网通过。后续版本继续检查接口归属和 RAPC 符号。

## 运行日志

播放几秒后按 Back 返回详情，再按 L，最上方的 SPEED 行会汇总本次起播数据，单位为毫秒。详情 TLS 时间单列，total 从按播放开始算到播放器 start 返回，buffer 已包含视频服务器的 TLS 时间。clock+ 是 start 返回后首次观察到播放时钟为正的额外等待时间，可能包括暂停或采样延迟，不能精确代表首帧。read wait 是读取线程等数据的累计时间，与其他阶段有重叠。GET 是成功打开的视频响应次数，near 和 far 分别统计继续顺序读取的近距离前跳与实际重新定位的次数。


- 首页和联网结果页都可以按 L，粉色菜单也有“运行日志”。最新记录在最上面。触控板上下翻页，空格向后翻页，P 向前翻页，R 刷新，返回键退出日志页。
- 默认将最近 12,288 个字符保存在应用本地的一条 RMS 记录里。超出后按整行移除较早记录，每条最多 1,024 个字符。若手机拒绝 RMS 读写，日志页会提示“仅存内存”，请在退出应用前导出或拍照。
- 按 E 手动导出。先尝试存储卡根目录，遇到路径或写入错误再尝试手机文档目录和手机用户目录。系统明确拒绝权限时停止。界面显示成功写入的位置，失败详情保留在本机日志。可直接拍照反馈，无需授权文件访问。
- 普通版导出到 `BiliBerry-latest.txt`，只更新带有应用日志标记的文件。旧版的时间戳文件会保留。清空应用内日志不会删除导出文件。
- 记录本机时间、版本、网络阶段、耗时、播放状态和应用捕获的异常。日志不会自动上传，不记录请求正文、响应正文或握手数据，也不主动读取设备标识。系统报错可能自带文字，分享前可以检查内容。遇到系统强制终止、掉电或应用启动前的加载错误时，日志可能来不及保存。
- 遇到 NoClassDefFoundError，请发回最新的 ERROR 记录和相邻的 TLS 记录。系统如果提供缺失的类名，会一起记录。没有详情时会标注 (no detail)，仍保留最后的步骤编号。若日志中有多次记录，选择 LOCAL BiliBerry 0.4.1 或 NET BiliBerry 0.4.1 对应的最新一次。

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

### 单次离线诊断

前 12 项执行完毕后，先运行八个独立步骤，再运行两条组合路径。每个步骤都先用 Class.forName 检查目标类，再调用实际的处理代码。每项使用独立的客户端、上下文和内存数据流，随机源在同一次自检中复用。分段检查不使用 Wi-Fi、账号或真实响应。

| 编号 | 目标类 | 检查内容 |
| --- | --- | --- |
| C0 | BBClient | 用正式协议客户端发出 ClientHello，在内存中读取样本 ServerHello，检查 H2 ok 和预期的流结束告警 |
| C1 | BBSetup | 初始化安全参数、上下文和记录流 |
| C2 | BBGreeting | 构建客户端问候头和客户端扩展 |
| C3 | BBOptions | 写入协商选项和内存记录 |
| S0 | BBServerHello | 独立于 BBClient 解析完整样本问候 |
| S1 | BBHeader | 版本、随机字段和会话标识 |
| S2 | BBChoice | 协商选项检查 |
| S3 | BBExtensions | 扩展检查和安全重协商通知 |
| S4 | BBSessionChoice | 会话参数和最终赋值 |
| S5 | BBSettings | 应用已经检查的扩展设置 |

“+” 表示本项通过。“L” 表示按名加载目标类报错。“E” 表示目标类已能按名加载，准备样本或执行时出错，仍可能是依赖类加载失败。“?” 表示未完成。取消、超时、内存耗尽或 VM 强制终止可能中断自检。LOCAL STEP 在每项执行前保存进度，之后记录阶段、耗时和错误信息。LOCAL REPORT 为此次摘要。

最后依次加载构建时从实际协议类引用提取的 60 个类。LOCAL LINK 列出失败的类和异常类型。异常时结果页额外显示 15 位十六进制编码。以预验证 JAR 中 protocol.txt 的行序为准，每四个类对应一位十六进制数，从高位到低位依次为 8、4、2、1，置位即加载失败。一个类的失败可能连带影响其他类。复查覆盖这份清单中的名字，不能穷举固件内部的故障原因。

## 离线回归

A 用 InputStream，B 用 DataSource 播放同一段 10 秒的粉色计时片。空格暂停或恢复，返回键终止。N 对当前或最近的本地选项尝试原生窗口。默认显示模式为 STD，原生模式为 NATIVE。系统不支持时可能显示 N/A。END 只表示系统报告播放结束，需人工确认是否有画面或短暂闪黑。样片为 640 × 360 H.264，AAC 音轨数字静音。

## 网络设计与限制

应用经 Wi-Fi 直接访问 api.bilibili.com 的 /x/web-interface/view 和 /x/player/playurl。两次请求都使用 TLS 1.2，不带登录信息，单次 JSON 响应限制为 256 KiB。请求选项为 qn=16、fnval=1、fnver=0、fourk=0，参见[社区播放接口说明](https://wuziqian211.github.io/bilibili-API-collect/docs/video/videostream_url.html)。仅处理匿名可访问的第一 P、360p、H.264、单文件 MP4，文件上限 512 MiB。暂不支持分 P 选择、登录、试看、DASH 音视频分离、搜索及收藏。不同视频、地区和系统解码器可能给出不同结果。

视频只允许使用已配置的 HTTPS 视频主机。主连接在读取正文前遇到部分连接错误时可改用备用地址。证书校验失败、HTTP 4xx 或开始读取后不会切换服务器。收到 206 时核对长度和 [Content-Range](https://www.rfc-editor.org/rfc/rfc9110.html#section-14.4)，已有 ETag 时再核对 ETag。200 仅限从头顺序读取。拒绝重定向及不支持的传输编码。连接阶段超时 40 秒，等待视频数据时单次读取超时 15 秒，系统打开连接或关闭套接字可能延迟。

当详情响应满足 HTTP/1.1 持久连接条件时，应用用同一条连接在后台预取播放地址，等待上限 7 秒。立即按播放时至多等 3.5 秒后改走独立请求。地址仅供本次详情首播使用，超过 90 秒不再采用。刷新或离开详情页会取消预取，日志中不记录临时地址。退出后重新打开会重新请求。

MediaBuffer 的循环缓冲上限为 832 KiB，常规长视频保留 384 KiB 历史数据和 448 KiB 预读空间。首次交给系统播放器前读取 32 KiB 或更短的文件内容。系统播放器可能继续等待索引和媒体数据。分段读取支持两次读流中断后的续读。暂停期间缓冲填满后停止预读。按 Back 取消并释放连接。

TLS 沿用 [SocketTLS 项目](https://github.com/wumbomumbo/SocketTLS/tree/52b31c2359edcec2c1b594bb9981fc393fb7dd2b) 的 Java ME Bouncy Castle 及其线程种子生成器。此实验版仅用于匿名公开信息，不用于登录或敏感通信。手机按主机检查事先核验的叶证书 SHA-256 指纹和有效期，不做通用 CA 链构建。API、upos- 前缀的 bilivideo.com 一级子域、指定的 upos-hz-mirrorakam.akamaized.net 分开验证。公开证书样本保存在 tests 下，API 样本同时作为 api.der 打包供离线自检使用。实际握手仍会校验服务器证书。CERT DATE 时先检查设备时间，CERT PIN 可能说明服务器已经换证或地区分发证书不同，需重新核验。不会降级到明文。

## 参数加载方式

tools/profiles.py 从固定版本 Bouncy Castle 的 SECNamedCurves 源码选取 P-256 和 P-384 标准参数。为避免启动原有的匿名内部类与 X9.62 包装类，构建时生成两个直接方法，调用库中的 decodePoint 和 ECDomainParameters。原始源码归档保持不变。设备仍通过原库执行 TLS 1.2 握手，客户端保留原来的两套 ECDHE_RSA 和 AES-GCM 配置。对服务器的证书指纹和有效期检查保持不变。0.3.1 使用内置 SecP256R1Curve 和 SecP384R1Curve，无法加载时可回退至 ECCurve.Fp。日志中的 SEC named 和 SEC generic 分别标记专用和通用实现。

## 协议适配

tools/transport.py 只在临时构建目录中适配已核对摘要的库源码。摘要输出每次写入都从记录流取当前对象，不缓存可能已经更换的摘要实例。握手消息显式保存所属协议对象。D12 使用同一个阻塞式客户端构造方法，在内存输出流接收 ClientHello。内存输入流在首次读取时立即结束，只有已经到达 T13、尝试接收回复并且首条记录类型、长度和版本通过校验才计为成功。自检只记录检查结果，不保存握手内容。

tools/transport.py 在固定源码的临时副本里调整接口方法调用的声明类型，tools/hello_steps.py 把客户端初始化和双向问候拆分为可分别加载的步骤。构建检查分段类之间没有直接引用，并检查预验证信息。tools/interface_audit.py 使用 javap 检查 JAR 内的 invokeinterface 指令。平台提供的外部接口不在这项检查内。

tools/client_layout.py 在构建期间提取原库的十个消息处理分支，保留处理顺序和每个分支内部的状态检查。BBClientFlow 保存客户端引用，BBServerHello 保存协议基础类引用。0.2.6 缩减后的 JAR 里，TlsClientProtocol 最长方法从 1,387 字节缩短到 229 字节，新提取的两个类最长方法分别为 245 和 243 字节。构建测试核对方法规模和分支表，使用的是本项目的回归标准，尚未确认固件存在具体的字节数限制。

tools/hello_layout.py 将服务端问候解析中所需的会话标识移至协议基础类，并使用原 getPeer() 访问同一个客户端。四个辅助类分别调用原版库的方法，构建时核对反向引用已消失。T08 的子步骤检查这些类能否加载。只有线上握手才能验证实际服务端消息，不应根据加载检查推断已联网。

## COD 分包验证

tools/vendor.py 在临时编译目录统一调整类名。TlsProtocol、TlsClientProtocol、RecordStream、TlsSession、TlsSessionImpl、TlsUtils 分别编译为 BBBase、BBClient、BBRecord、BBSession、BBSessionImpl、BBTlsUtils。类名变化会影响本项目的 RAPC 分包结果。0.2.6 中只调整 JAR 文件顺序或只使用 -nooptimize，都未能合并两个模块里的相关代码。

tools/build.py 检查 10 个代表性符号的定义各出现一次，检查协议入口和主要分派逻辑的 5 个符号在同一模块。RAPC 根据程序大小自动决定各分包，允许 BBOptions、BBHeader 和三个记录流、会话及扩展辅助方法位于其他分包。另检查两个 TLS 父接口方法的调试符号。构建产物中的 *-symbols.zip 保留 JAD 与调试信息，供定位系统栈地址使用，手机无须安装该文件。

## 构建及验证

python3 tools/test.py 默认包含列表解析、中文编码、错误响应、封面边界、证书隔离、本机收藏读写和原有播放回归。可选的 python3 tools/test.py --catalog 将设备套接字替换为桌面套接字，调用已构建的 Java 实现获取热门的前两页、中文搜索、缩略图、详情和评论。此项依赖公共接口的实时结果。在仓库根目录运行 python3 tools/release.py 可将构建结果整理到 build/install/，其中只包含普通版安装文件夹。


src/app/biliberry 包含原生 UI、播放器、数据源及独立的网络查询逻辑。tools/vendor.py 从已固定摘要的源码归档编译依赖，只读取 Java 源码，不运行其中的脚本。使用条款见 assets/NOTICES.txt 和归档中的 LICENSE。构建注入许可文本、原生图标和测试片，使用 ProGuard 裁剪依赖并做 Java ME 预校验，再运行 RAPC。构建时将网络依赖隔离到 bbl21.bc 和 bbl21.me 包，核对裁剪后 JAR 中是否包含清单要求的 274 个依赖类，并确认17 个协议相关类的字节码都没有静态初始化方法。程序检查必需签名清单、各个 COD 的文件头、长度、SHA-1 及描述文件映射。

需要 Python 3、JDK 8、RAPC 7.1.0.137、net_rim_api.jar 和 ProGuard 6.2.2。BILI_JDK 指向 JDK Home，BB_SDK 指向包含 rapc.jar、net_rim_api.jar 和 proguard-base.jar 的目录。源码包中已含测试片和图标。构建命令如下。

```sh
python3 tools/build.py
python3 tools/test.py
python3 tools/release.py
```

发布时可执行 `python3 tools/release.py --zip` 生成一份仅包含 JAD 和 COD 的 ZIP，上传到对应标签的 GitHub Release。

运行 python3 tools/lab.py 可另外生成 Lab 独立安装包。该脚本在临时目录隔离应用和库的命名空间，重新执行构建和测试，检查两个构建之间是否存在同名的应用类。

默认离线测试覆盖替身播放器、字节读取、证书样本、日志持久化、导出、存储路径回退及文件权限拒绝。测试逐项比较两组公开参数与两个原始注册表的结果，检查离线模式无网络调用、时钟与证书时间边界，在临时副本中检查 15 种单类缺失场景，再测试两种成对失败。第一种移除 BBClient 和 BBServerHello，第二种保留两个模拟类但移除它们的测试父类。在桌面 JVM 上，按名查找时前者报 ClassNotFoundException，后者报 NoClassDefFoundError。第二种场景复现了真机的错误形态，不能据此断定真机缺少父类。测试还验证了移除 X9 包装时的自检与首条握手消息。所有缺类测试均不改动发布包。三个多类缺失的临时副本另外检查 10 段执行结果、类复查编码和后续步骤能否继续。ClientLayoutTest 以 17 组离线输入检查客户端首条消息、服务端问候解析、消息顺序和终止时的告警。所有输入在证书交换之前结束，不能产生实际连接。

可选的 python3 tools/test.py --startup 用电脑套接字替代设备接口，直接运行应用中的详情和播放连接逻辑，检查同一条 API 连接和一条视频连接能否取回示例索引。另有移除专用实现的离线回退测试。

StreamTest 使用内存数据检验媒体解析、证书分组、响应字段、缓冲区边界、400 次随机跳读、文件末尾探测、读流时回退、断流和取消。PlaybackTest 用录制事件的播放器替身检查 12 个场景和 50 次暂停。python3 tools/test.py --media 可额外访问示例视频信息和主备视频服务器，仅核对 MP4 开头及跳读后的少量字节。

可选的 python3 tools/test.py --live 会在桌面 JVM 上使用裁剪后的 TLS 和 HTTP 实现发起一次匿名查询。桌面测试不模拟黑莓的固件、Wi-Fi 驱动或解码器。安装时仅复制 build/modules.txt 中列出的 COD 和 build/BiliBerry.jad。保留外层构建目录中的 jar、bin 等文件供桌面测试。

## 本次工具来源

第三方编译工具需要单独准备。本次使用 Azul Zulu OpenJDK 8u514、[bb-rpac 保存的黑莓工具](https://github.com/HanikLZ/bb-rpac/tree/e4db775a1ecfe84f89f8b4b821346ab02e4eaa24/buildSrc)、[Maven Central 的 ProGuard](https://repo.maven.apache.org/maven2/net/sf/proguard/proguard-base/6.2.2/) 和 [imageio-ffmpeg 0.6.0](https://pypi.org/project/imageio-ffmpeg/0.6.0/)。黑莓工具使用社区存档，未获得厂商签名背书。

| 文件 | SHA-256 |
| --- | --- |
| libs/rapc.jar | 617107f0ca2b3710544fc12bd63f6da147abfd33d77e87cef1f473bdbf279d0a |
| src/main/resources/net_rim_api.jar | b36d23121983e1115bbfa638eaf969c208d673ffb217b5ffc8e3cc90c045bb49 |
| proguard-base.jar | 7587a3a415d6aea1946f597f4babe710a245f085bac4dc5e7cda653acfc39b03 |
