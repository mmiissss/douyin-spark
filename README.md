# 抖音续火花（独立安卓 App）

一个不需要 AutoX.js 的独立安卓程序，包含：

- **模式 1**：白名单里的人单独发来一个表情/贴纸，自动识别并回复预设表情或一句话。
- **模式 2**：每天在指定时间给指定的人发送预设消息；当天已自动回过表情则跳过。
- **多联系人、多时间点、随机延迟、每日上限、冷却去重**等拟人化保护。

> 重要：抖音没有开放个人私信 API。本程序只能通过安卓无障碍服务模拟点击实现，属于灰色用法。请先用小号测试，主号使用风险自负。

---

## GitHub 能做什么，不能做什么

GitHub **不能**在云端替你登录抖音、自动发私信。任何声称“云端挂机自动发抖音”的方案，要么需要你的账号密码/扫码登录，要么用模拟器批量操作，封号和盗号风险都很高。

GitHub 在这个项目里负责两件事：

1. **托管源码**
2. **用 GitHub Actions 免费自动打包 APK**

程序仍然运行在你的安卓手机上。

---

## 项目结构

```
douyin_spark_app/
├── settings.gradle
├── build.gradle
├── gradle.properties
├── .github/workflows/build-apk.yml   # 自动打包 APK
├── README.md
└── app/
    ├── build.gradle
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/spark/douyin/
        │   ├── MainActivity.java                  # 设置界面
        │   ├── Config.java                        # JSON 配置读写
        │   ├── Contact.java                       # 联系人模型
        │   ├── Options.java                       # 全局参数
        │   ├── Prefs.java                         # 本地记录
        │   ├── Util.java                          # 时间/随机/日志
        │   ├── BotEngine.java                     # 核心调度引擎
        │   ├── Job.java                           # 发送任务
        │   ├── Notifier.java                      # 给用户的提醒通知（声音+震动）
        │   ├── DouyinNotificationListener.java    # 通知监听
        │   ├── DouyinAccessibilityService.java    # 无障碍操作
        │   ├── SparkService.java                  # 前台常驻服务
        │   └── BootReceiver.java                  # 开机自启
        └── res/
            ├── raw/default_config.json            # 默认配置示例
            ├── values/strings.xml
            └── xml/accessibility_service_config.xml
```

---

## 一、上传到 GitHub 并自动打包

### 1. 新建仓库

在 GitHub 新建一个空仓库，例如 `douyin-spark`，不要勾选自动生成 README。

### 2. 上传本项目

把 **`douyin_spark_app` 文件夹里面的内容**（不是文件夹本身）上传到仓库根目录。上传后仓库根目录应该能看到：

```
settings.gradle
build.gradle
app/
.github/
```

### 3. 等待自动打包

推送后打开仓库的 **Actions** 页面：

1. 选择 `Build APK` 工作流；
2. 等待绿色勾；
3. 在本次运行的 **Artifacts** 里下载 `DouyinSpark-debug`；
4. 解压得到 `app-debug.apk`。

### 4. 生成正式 Release（可选）

给代码打一个版本标签：

```bash
git tag v1.0.0
git push origin v1.0.0
```

工作流会自动把 APK 上传到仓库的 **Releases** 页面，别人可以直接下载安装。

> 如果 Actions 构建失败，把红色报错日志发我，我按错误改代码。

---

## 二、手机安装与授权

1. 安装 `app-debug.apk`，允许“未知来源应用”。
2. 打开 App，按界面上的 1、2、3 依次操作：
   - **1. 开启无障碍服务**：设置 → 无障碍 → 已下载的服务 → 抖音续火花 → 开启
   - **2. 开启通知读取权限**：设置 → 通知 → 通知使用权 → 抖音续火花 → 允许
   - **3. 关闭电池优化**：允许后台常驻
3. 回到 App，点 **启动服务**。
4. 建议在最近任务里锁定本 App，防止被系统清理。

> 如果 Android 13+ 上“无障碍服务”开关是灰的：去 设置 → 应用 → 抖音续火花 → 右上角菜单 → **允许受限设置**，再回来开启。
>
> 小米/红米、华为/荣耀、OPPO、vivo 等还需要在“自启动/后台管理/电池优化”里允许本 App 后台运行。

> 程序只在**亮屏且已解锁**时执行点击。息屏/锁屏期间的任务会排队，亮屏后补发，超过 30 分钟丢弃。

---

## 三、配置说明

配置是一个 JSON，直接在 App 的多行输入框里改，点“保存配置”，再**停止并重新启动服务**。

### 最小示例

```json
{
  "enableEmojiReply": true,
  "enableSchedule": true,
  "contacts": [
    {
      "name": "小明",
      "aliases": ["小明同学"],
      "emojiEnabled": true,
      "replyMode": "emoji",
      "emojiList": ["🌹", "😊", "❤️"],
      "textList": ["在呢", "嗯嗯"],
      "scheduleEnabled": true,
      "times": ["21:30"],
      "messages": ["今天过得怎么样？"],
      "jitterMinutes": 10,
      "skipIfAutoReplied": true
    }
  ],
  "options": {
    "activeStartHour": 8,
    "activeEndHour": 23,
    "replyDelayMinSec": 8,
    "replyDelayMaxSec": 45,
    "maxAutoRepliesPerDay": 5,
    "maxScheduledPerDay": 1,
    "sameSenderCooldownMinutes": 10,
    "scheduledMinGapMinutes": 30,
    "catchUpMinutes": 180
  }
}
```

### 联系人字段

| 字段 | 说明 |
| --- | --- |
| `name` | 抖音通知标题/聊天列表里显示的昵称或备注，必须一致 |
| `aliases` | 其他可能的显示名，匹配任意一个即可 |
| `emojiEnabled` | 是否对这个人生效模式 1 |
| `replyMode` | `emoji` 回表情、`text` 回一句话、`random` 随机二选一 |
| `emojiList` / `textList` | 回复内容池，随机选一个 |
| `scheduleEnabled` | 是否启用法则 2 |
| `times` | 时间点数组，例如 `["09:00", "21:30"]`；也兼容单个 `time` |
| `messages` | 定时发送的文案池，随机选一个 |
| `jitterMinutes` | 定时时间前后随机浮动分钟数 |
| `skipIfAutoReplied` | 当天已自动回过表情，就跳过定时消息 |

### 全局参数

| 字段 | 说明 |
| --- | --- |
| `activeStartHour` / `activeEndHour` | 活跃时段，之外不执行（结束小时不包含） |
| `replyDelayMinSec` / `replyDelayMaxSec` | 识别到表情后的随机延迟 |
| `maxAutoRepliesPerDay` | 每人每天最多自动回几次 |
| `maxScheduledPerDay` | 每人每天最多定时发几条 |
| `sameSenderCooldownMinutes` | 同一人刚回过，冷却期内不再回 |
| `scheduledMinGapMinutes` | 同一人两次定时发送的最小间隔 |
| `catchUpMinutes` | 错过定时点后，亮屏仍可补发的时间窗口 |
| `notifyOnSuccess` | 自动回复/定时发送成功后，通知栏提醒你（带声音+震动），默认 `true` |
| `notifyOnFailure` | 打不开会话或发送失败时，通知栏提醒你手动处理，默认 `true` |

### 提醒通知（可选关闭）

程序干活时会主动通知你，方便你知道发生了什么：

- **自动回复成功**：通知栏弹出「已自动回复 · 给 XX 回复了：xxx」
- **定时消息发送成功**：弹出「定时消息已发送 · 给 XX 发送了：xxx」
- **发送失败**：弹出「发送失败，需手动处理 · XX：原因」

提醒走独立的高优先级通知渠道「续火花提醒」，带声音和震动，和常驻的「运行中」通知是两条。点通知可直接打开 App 看日志。

> Android 13+ 首次打开 App 时会弹「允许通知」，**请点允许**，否则收不到提醒。不想被打扰可以把配置里 `notifyOnSuccess` / `notifyOnFailure` 改成 `false`，或在系统设置里关掉「续火花提醒」渠道。

---

## 四、测试方法

1. **模式 1**：用另一个号给你的主号单独发一个表情，观察 8~45 秒内是否回复。
2. **模式 2**：把某个联系人的 `times` 改成“当前时间 +2 分钟”，保存并重启服务，亮屏等待。
3. App 底部有运行日志；也可以看文件：
   ```
   Android/data/com.spark.douyin/files/spark.log
   ```

---

## 五、常见问题

**Q1：通知收不到 / 不触发？**
- 检查通知读取权限是否开启；
- 检查抖音自身通知权限、勿扰模式；
- 检查 `name` 和通知标题是否完全一致（含备注、空格、符号）；
- 群聊通知会被过滤。

**Q2：能识别但打不开会话 / 发送失败？**
- 抖音版本更新可能改变控件文字；
- 确认手机上装的是标准版抖音（包名 `com.ss.android.ugc.aweme`），不是极速版；
- 把 App 日志发我，我按你的版本调关键字。

**Q3：锁屏时为什么不动？**
- 安卓锁屏下无法可靠点击。程序会在亮屏解锁后补发，超过 30 分钟丢弃。

**Q4：会不会发错人？**
- 打开会话后会校验页面顶部标题，不匹配宁可不发；
- 仍建议先用小号验证，观察日志里的“发送成功：昵称 -> 内容”。

**Q5：内置表情包识别不到？**
- 通知里显示 `[表情]` / `[贴纸]` 可以识别；
- 只显示“发来一条消息”时默认不回复，避免把文字误判成表情。

---

## 六、降低风控建议

1. 先用小号跑 3~7 天。
2. 每天自动回复总数控制在个位数。
3. 保留随机延迟、随机文案、活跃时段，不要改成固定整点/固定秒数。
4. 不要用于营销、骚扰、陌生人批量私信。
5. 抖音版本更新后先暂停，确认控件可用再恢复。

---

## 七、免责声明

本项目仅用于个人学习与自动化技术研究。使用自动化工具可能违反抖音用户协议，可能导致账号被限制私信、限流或封禁。请自行评估并承担全部风险，作者不承担任何责任。
