# 0.4.0 CDN 线路对照

本次只测量线路，0.4.0 保留原有顺序。测试使用桌面 JDK 8 和应用的 Java TLS 客户端。一次网络环境下的样本不能代表其他地区、时段或 9900 的解码耗时。

## 测试方法

视频使用公开视频 BV1ZDgD6iEyF 的第一 P，清晰度 360p。仅使用播放接口返回的主、备完整地址。每轮交换先后顺序，每次新建连接，确认校验证书、HTTP 206、文件长度和索引一致。请求从文件头开始，应用只读取 ftyp 和 moov 共 304,668 字节。封面使用同一张 128 × 72 JPEG。每条线路测 5 次，连接超时 6 秒。时间从连接前起算，含域名解析、TCP 和 TLS。单位为毫秒。

| 主机 | 成功次数 | 读完前 32 KiB 中位数 | 读完索引或封面中位数 |
| --- | ---: | ---: | ---: |
| upos-sz-mirrorcosov.bilivideo.com | 5/5 | 466 | 634 |
| upos-hz-mirrorakam.akamaized.net | 5/5 | 65 | 106 |
| i2.hdslb.com | 0/5 | — | 连接超时 |
| i1.hdslb.com | 5/5 | — | 397 |

## 适用范围

本次网络下可优先考虑 Akamai 视频线路和 i1 封面线路。不同网络下的实际表现仍需观察。视频只从当前接口返回且通过证书和响应校验的地址中选择。建议根据近期成功率和延迟决定下一次首选，不在已开始的下载中混用不同源的字节，也无需让手机在每次播放时并发测速。

[BiliTV 的播放地址解析](https://github.com/sarogar559/BiliTV/blob/5fefc887ef717c99be22a6f0906a2bdeb697ffb1/lib/services/api/playback_api.dart#L198-L227)读取接口提供的地址。[MPD 生成逻辑](https://github.com/sarogar559/BiliTV/blob/5fefc887ef717c99be22a6f0906a2bdeb697ffb1/lib/services/mpd_generator.dart#L72-L94)将 baseUrl 或 base_url 写入播放清单。这两处没有独立的 CDN 节点池。该项目仅用于设计参考。

## 手动复测

完成普通构建后，在仓库根目录使用 JDK 8 执行以下命令。测试会联网，不保存带签名的播放路径。服务端可能随时间更换线路、视频封装或证书。

```sh
mkdir -p build/route
javac -encoding UTF-8 -cp build/client.jar -d build/route tests/RouteCheck.java
java -Xverify:all -cp build/route:build/client.jar app.biliberry.RouteCheck
```

## 0.4.1 封面复测

同一桌面网络下，0.4.0 的热门列表首张图片耗时 12,673 毫秒。0.4.1 优先使用 i1，首次复测为 529 毫秒，另一次为 718 毫秒。三张均成功解码为 128 × 72。详情与列表使用同一路径，缓存命中时无需另发请求。本次没有调整视频 CDN 的选择顺序。
