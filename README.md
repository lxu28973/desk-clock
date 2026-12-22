# 桌面时钟（Desk Clock）

为三星 Galaxy Note 9 设计的全屏桌面时钟，适用于 Android 8.0 及以上版本。纯黑背景上用暖白色显示时、分，暖金色标出秒数和太阳位置。

![横屏时钟，使用示例时间和天气](docs/landscape.png)

[竖屏示例](docs/portrait.png) · [日落后示例](docs/night.png) · [下载最新版](https://github.com/lxu28973/desk-clock/releases/latest/download/desk-clock.apk)

- 横屏并排显示时、分，竖屏上下排列。即使系统关闭了自动旋转，桌钟也会随手机方向切换布局。
- 秒数外的暖金色圆弧每分钟走一圈。语言和 12/24 小时制跟随系统设置，12 小时制下，上午或下午显示在秒数下方。
- 顶部显示日出、日落时间。光点每分钟沿太阳轨迹移动一次，暖金色的线表示今天已经过的白昼。
- 底栏并排显示气温和体感，还能查看天气、风速、UV（Ultraviolet，紫外线）指数和 AQI（Air Quality Index，空气质量指数）。
- 屏幕常亮时，表盘每分钟小幅移动，降低烧屏风险。轻点时间切换夜间暗光模式，再点一下恢复。重新打开时保留上次的亮度设置。

## 查看天气

首次打开时，桌钟只申请 Android 的 approximate location（大致位置）权限。升级时沿用已保存的地点。长按底栏或顶部的太阳轨迹，可以重新定位或手动输入经纬度。

- **手机定位**优先使用手机最近 2 分钟内的位置。若没有，桌钟会等待新位置，最多等 20 秒。如果只能取得最近 10 分钟内的位置，使用时会提示你。
- **卫星定位**使用 GPS（Global Positioning System，全球定位系统）。只有点「卫星定位」才会申请 precise location（精确位置）权限。可以直接点选，也可以在「手机定位」超时后选择。建议在室外开阔处使用，最多等 60 秒，轻点底栏可取消。

桌钟会先将手机返回的经纬度四舍五入到小数点后两位，再保存到本机并查询天气。定位成功、失败、取消或桌钟切到后台时，都会停止定位。失败或取消会保留原地点。

横屏空间足够时，底栏合为一行。竖屏时先显示天气、气温和体感，其余读数在下方换行显示。晴天和多云的图标随当地日出、日落切换。屏幕较窄时，桌钟会隐藏部分图标，优先显示读数。

轻点底栏可以查看数据来源、时间和站点距离。桌钟在前台时约每 5 分钟查询一次，断网时会标明同一地点的缓存数据。

- **体感**取自 [Open-Meteo](https://open-meteo.com/en/docs) 的 `apparent_temperature`（体感温度）。Open-Meteo 根据当地气温、湿度、风和太阳辐射等因素估算，缺少读数时桌钟会隐藏这一项。天气现象和 UV 指数也来自该服务。查询时发送的经纬度保留两位小数。
- 距[上海虹桥机场](https://aviationweather.gov/api/data/metar?ids=ZSSS&format=json) 50 公里以内时，**气温和风速**优先使用机场实测值。超出范围、观测超过两小时或无法取得数据时，使用 Open-Meteo 估算值。
- 上海附近优先显示[中国环境监测总站](https://air.cnemc.cn:18007/)发布的**国标 AQI**，选取 30 公里内有近期读数的最近站点。其他情况下显示 [Open-Meteo](https://open-meteo.com/en/docs/air-quality-api) 和[哥白尼大气监测服务](https://atmosphere.copernicus.eu/)提供的美标 AQI 估算值。

Open-Meteo 数据采用 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) 许可。桌钟以整数摄氏度显示温度，风速统一换算为米/秒。

## 获取 APK

[下载最新版 desk-clock.apk](https://github.com/lxu28973/desk-clock/releases/latest/download/desk-clock.apk)

每次往 `main` 分支 push，GitHub Actions 都会自动编译并发布一个新的 Release，上面的链接始终指向最新版。历史版本在仓库的 **Releases** 页。

## 安装到 Note 9

1. 把 APK 传到手机（数据线、微信文件传输、网盘都行）
2. 在「我的文件」里点开 desk-clock.apk，按提示允许「安装未知应用」
3. 打开「桌面时钟」

也可以用 `adb install -r desk-clock.apk` 覆盖安装。

## 本地编译

使用 JDK 17 和 Android SDK（API 35）执行测试并编译。

```bash
./gradlew testDebugUnitTest assembleDebug
```

输出在 `app/build/outputs/apk/debug/app-debug.apk`。
