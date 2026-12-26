# 桌面时钟（Desk Clock）

为三星 Galaxy Note 9 设计的全屏桌钟，适用于 Android 8.0 及以上版本。六款表盘都以黑色为底，跟随手机方向、语言和 12/24 小时制。

[下载最新版](https://github.com/lxu28973/desk-clock/releases/latest/download/desk-clock.apk) · [竖屏](docs/portrait.png) · [夜景](docs/night.png) · [表盘设置](docs/settings.png) · [省电保护](docs/power.png)

| 数字 | 翻页 | 琥珀 |
| :---: | :---: | :---: |
| [![暖白大字和金色圆形秒盘](docs/landscape.png)](docs/landscape.png) | [![炭黑翻页面板和细中缝](docs/flip.png)](docs/flip.png) | [![琥珀色圆角灯段和秒数刻度](docs/amber.png)](docs/amber.png) |
| **指针** | **星月** | **松石** |
| [![暖金刻度和细长指针](docs/analog.png)](docs/analog.png) | [![深蓝表盘和银蓝数字](docs/star.png)](docs/star.png) | [![松石色刻度和珊瑚色秒针](docs/mint.png)](docs/mint.png) |

## 选择表盘

**轻点日期或长按时间**打开「表盘设置」，点任意一张预览图即可切换。金色对勾标出当前表盘。切换秒数、秒针或「省电保护」时，预览图会同步变化。设置立即保存，重新打开桌钟或升级时仍会保留。

![六款表盘的选择界面](docs/settings.png)

第一排是数字表盘，竖屏时小时在上、分钟在下。「数字」用暖白大字显示时间，圆形秒盘的刻度随秒数依次点亮。「翻页」在两块炭黑面板上显示小时和分钟，时间变化时直接换字。「琥珀」用圆角灯段拼出数字，横屏显示秒数时，下方每 5 秒点亮一个小圆点。

第二排是指针表盘，横屏时右侧还会显示数字时间。「指针」配有暖金刻度和完整的十二个时标数字。「星月」上方的小窗显示当前的 moon phase（月相），按已保存的观测地点调整亮面方向。未设置地点时按北半球显示，无需额外定位。星点和圆弧仅作装饰。「松石」用宽短的松石色时针、细长的白色分针和珊瑚色秒针区分时、分、秒。

| 想做什么 | 操作 |
| --- | --- |
| 只看时间 | 开启「只显示时间」。长按时间可以再次打开设置。 |
| 隐藏秒数或秒针 | 关闭「显示秒数」或「显示秒针」，时钟改为每分钟刷新。 |
| 长时间常亮 | 手动开启「省电保护」。表盘会调暗、缩小并扩大每分钟的移动范围，暂时隐藏秒数或秒针。关闭后恢复原来的显示设置。 |
| 临时调暗 | 轻点时间，再点一下恢复。开启「省电保护」时也可以继续调暗。 |
| 晚上自动调暗 | 开启「定时调暗」，点开始和结束时间修改时段。默认从 22:00 到次日 07:00。手动切换明暗会持续到下一个定时点。 |

**省电保护默认关闭**，静置多久都不会自动开启。开启后，时钟改为每分钟刷新，保留你选的表盘和信息。「数字」会收起秒盘，「翻页」和「琥珀」会减细数字笔画，「指针」和「松石」会隐藏外圈，「星月」会隐藏星点并缩小月亮。

表盘保持常亮，打开设置、天气、日月或定位弹窗时，屏幕会按系统设置自动熄灭。关闭弹窗回到表盘后恢复常亮。

普通模式下，表盘每分钟也会轻微移动。调暗和移动能降低烧屏风险，无法完全避免烧屏。长时间不用时，建议按电源键熄屏。

## 查看日月

![日月详情示例](docs/celestial.png)

轻点顶部太阳轨迹，可查看下一次日出或日落倒计时、白昼时长、solar noon（太阳正午）和月亮升落时间。这些数据根据观测地点在手机上计算，按手机时区显示，断网也能查看。

轨迹上的圆点每分钟移动一次，金色线段表示今天已经过的白昼。山景会随昼夜变化，白天的湖面倒影跟随太阳标记移动。空间不足或开启「省电保护」时，山景和倒影会隐藏，仍可查看太阳轨迹和日出日落时间。夜空中的月亮显示 moon phase，按南北半球调整亮面方向，图标位置不代表月亮在天空中的方位。

## 查看天气

首次打开时，桌钟只申请 Android 的 approximate location（大致位置）权限。升级时沿用已保存的地点。长按底栏或顶部的太阳轨迹，可以重新定位或手动输入经纬度。

- **手机定位**优先使用手机最近 2 分钟内的位置。若没有，桌钟会等待新位置，最多等 20 秒。如果只能取得最近 10 分钟内的位置，使用时会提示你。
- **卫星定位**使用 GPS（Global Positioning System，全球定位系统）。只有点「卫星定位」才会申请 precise location（精确位置）权限。可以直接点选，也可以在「手机定位」超时后选择。建议在室外开阔处使用，最多等 60 秒，轻点底栏可取消。

桌钟会先将手机返回的经纬度四舍五入到小数点后两位，再保存到本机并查询天气。定位成功、失败、取消或桌钟切到后台时，都会停止定位。失败或取消会保留原地点。

![天气与空气质量详情，图中为示例数据](docs/forecast.png)

底栏用暖白色显示气温，用金色标出「体感」读数。旁边还能查看天气、风速、UV（Ultraviolet，紫外线）指数和 AQI（Air Quality Index，空气质量指数）。空间不足时，会收起部分图标或将读数分行显示。

**轻点底栏**，可以查看从下一个整点开始的 6 小时预报，包括气温曲线、天气图标和 probability of precipitation（降水概率）。逐小时预报取自 Open-Meteo，仅在详情可见时查询，半小时内可复用同一地点的数据。若更新失败，桌钟会显示仍能覆盖未来 6 小时的旧预报并标明缓存时间。

「当前实况」列出数据来源、观测时间和站点距离。天气和空气质量通常约每 5 分钟更新一次，开启「省电保护」后约每 15 分钟更新一次。「只显示时间」模式暂停查询。

更新失败时，桌钟会标明同一地点的缓存数据。连续失败后，自动重试间隔逐步延长，最长 1 小时。距上次失败满 30 秒后，轻点底栏打开详情即可提前重试。

- **体感**取自 [Open-Meteo](https://open-meteo.com/en/docs) 的 `apparent_temperature`（体感温度）。Open-Meteo 根据当地气温、湿度、风和太阳辐射等因素估算，缺少读数时桌钟会隐藏这一项。天气现象和 UV 指数也来自该服务。查询时发送的经纬度保留两位小数。
- 距[上海虹桥机场](https://aviationweather.gov/api/data/metar?ids=ZSSS&format=json) 50 公里以内时，**气温和风速**优先使用机场实测值。超出范围、观测超过两小时或无法取得数据时，使用 Open-Meteo 估算值。
- 上海附近优先显示[中国环境监测总站](https://air.cnemc.cn:18007/)发布的**国标 AQI**，选取 30 公里内有近期读数的最近站点。其他情况下显示 [Open-Meteo](https://open-meteo.com/en/docs/air-quality-api) 和[哥白尼大气监测服务](https://atmosphere.copernicus.eu/)提供的美标 AQI 估算值。

Open-Meteo 数据采用 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) 许可。桌钟以整数摄氏度显示温度，风速统一换算为米/秒。

## 获取 APK（Android Package，安卓安装包）

[下载最新版 desk-clock.apk](https://github.com/lxu28973/desk-clock/releases/latest/download/desk-clock.apk)

每次往 `main` 分支 push，GitHub Actions 都会自动编译并发布一个新的 Release，上面的链接始终指向最新版。历史版本在仓库的 **Releases** 页。

## 安装到 Note 9

1. 把 APK 传到手机（数据线、微信文件传输、网盘都行）
2. 在「我的文件」里点开 desk-clock.apk，按提示允许「安装未知应用」
3. 打开「桌面时钟」

也可以用 `adb install -r desk-clock.apk` 覆盖安装。

## 本地编译

使用 JDK（Java Development Kit，Java 开发工具包）17 和 Android SDK（Software Development Kit，软件开发工具包）的 API 35 平台执行测试并编译。

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

输出在 `app/build/outputs/apk/debug/app-debug.apk`。

数字表盘的数字和冒号取自 [Manrope](https://github.com/google/fonts/tree/main/ofl/manrope)，选用了等宽数字，并调整了字形的粗细和行高。应用内附有 [SIL Open Font License 1.1](app/src/main/assets/Manrope-OFL.txt) 和版权声明。
