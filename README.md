# 桌面时钟（Desk Clock）

一个全屏的安卓桌面时钟，为三星 Galaxy Note 9 设计（Android 8.0+ 均可用）。

- 显示时、分、秒、日期、星期几
- 随手机方向自动切换横屏 / 竖屏布局（即使系统关闭了自动旋转也会跟随重力感应）
- 跟随系统设置的 12/24 小时制和语言（中文系统显示「2026年10月28日 / 星期三」）
- 屏幕上方显示日出、日落时间，背景里的太阳沿当天的轨迹移动
- 底栏并排显示气温和体感，还能查看天气、风速、UV（Ultraviolet，紫外线）指数和 AQI（Air Quality Index，空气质量指数）
- 全屏、常亮、黑色背景
- 点一下屏幕切换夜间暗光模式，再点一下恢复
- 每分钟把画面随机挪动几个像素，减轻 AMOLED 屏烧屏

## 查看天气

首次打开时，桌钟只申请大致位置权限。取得坐标后会保存到本机并停止定位，升级时沿用已有地点。换地点时长按底栏，点「手机定位」或手动输入经纬度。

竖屏底栏分两行显示，横屏空间足够时合为一行。轻点底栏可以查看数据来源、时间和站点距离。桌钟在前台时约每 5 分钟查询一次，断网时会标明同一地点的缓存数据。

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
