# 新增一个 QQ 等级任务

以现有 `syncSignIn1117`（0x9e99 查询 + 0x9e9a 签到）为样板，新增等级任务一共四步。
哪一步可以跳过取决于你拿到的是什么。

## 0. 前置：抓包

等级任务走 QQ 的 SSO/OIDB，不是 HTTP，所以 Charles 抓不到。常见做法：

- Frida hook `com.tencent.mobileqq.service.MobileQQServiceBase.send`（或 `sendToService`），打印 `ToServiceMsg` 的 `serviceCmd` 和 `wupBuffer`
- 或者在 `LevelTaskManager.syncRequest` 里临时 `LogUtil.d` 打印 `toServiceMsg.serviceCmd` + `wupBuffer`，跑一次现有任务对照格式

拿到三样东西：**cmd**（如 `0x9e99`）、**请求体 pb tag**、**响应体 pb tag**。

## 1. 写 proto 类（复用现有 cmd 可跳过）

文件：`app/src/main/java/me/teble/xposed/autodaily/hook/oidb/cmd/oidb_0xXXXX.java`

项目里没有 `.proto` 源文件，现有的都是按 QQ 的 `MessageMicro` 运行时手写的。
照抄 `oidb_0x9e99.java` 的结构即可：

```java
public final class oidb_0x9e99 {
    public static final class ReqBody extends MessageMicro<ReqBody> {
        static final MessageMicro.FieldMap __fieldMap__ = MessageMicro.initFieldMap(
            new int[]{8},                 // protobuf tag: field_number << 3 | wire_type
            new String[]{"scene"},
            new Object[]{0},
            ReqBody.class
        );
        public final PBEnumField scene = PBField.initEnum(0);
    }

    public static final class RspBody extends MessageMicro<RspBody> {
        static final MessageMicro.FieldMap __fieldMap__ = MessageMicro.initFieldMap(
            new int[]{8, 16, 24, 32, 40, 56, 64},
            new String[]{"isSVip", "today", "cycleStart", "currentDay", "status", "cardNum", "missedDays"},
            new Object[]{false, 0, 0, 0, 0, 0, 0},
            RspBody.class
        );
        public final PBBoolField isSVip = PBField.initBool(false);
        public final PBInt32Field today = PBField.initInt32(0);
        // ...
    }
}
```

tag 规则：`varint/ int32/ bool/ enum` 是 `field_number << 3`，`bytes/string` 是 `(field_number << 3) | 2`。
只声明你关心的字段就行，未声明的字段解析时会被跳过。

## 2. 加 Manager 方法

文件：`app/src/main/java/me/teble/xposed/autodaily/hook/function/impl/LevelTaskManager.kt`

标准 OIDB 服务名（`OidbSvcTrpcTcp.0xXXXX_0`）直接用 `syncOidbRequest`：

```kotlin
// 2026年12月02日起 xxx 任务
open fun syncXxx(): Boolean {
    return syncOidbRequest(
        0x9e99,                       // 十进制 cmd
        oidb_0x9e99.ReqBody().apply {
            scene.set(1)
        }.toByteArray(),
        oidb_0x9e99.RspBody(),
        "xxx任务"
    )
}
```

服务名不是 `OidbSvcTrpcTcp` 的（比如 `MQUpdateSvc_com_qq_vip.web.OidbSvcTrpcJsapiTcp.0x9de7_0`），
参考 `syncCompleteRead0916()`：用 `OidbUtil.createToServiceMsg(serviceCmd)` + `syncRequest()`。

返回值建议检查 `RspBody` 里的状态字段，像 `syncSignIn1117` 那样区分「已签到 / 成功 / 断签」，
否则任务会一直被标记为成功。

## 3. 加路由

文件：`app/src/main/java/me/teble/xposed/autodaily/task/request/impl/FuncTaskReqUtil.kt`

加在 `when` 的**末尾**（`else` 之前），减少和上游更新的冲突：

```kotlin
url.startsWith("xa://LevelTaskManager/syncXxx") -> {
    levelTaskManager.syncXxx()
}
```

## 4. 挂到自定义任务上

文件：`app/src/main/java/me/teble/xposed/autodaily/task/util/CustomTasks.kt`

1. `ENABLED` 改成 `true`
2. 在 `tasks = persistentListOf(...)` 里加一个 `Task`，或者在 `levelSignTask()` 旁边复制一个：

```kotlin
private fun xxxTask() = Task(
    id = "custom_level_xxx",
    desc = "xxx（自定义）",
    cron = "0 0 9 * * ?",                 // Quartz 6 位：秒 分 时 日 月 周
    relay = null,
    rear = null,
    envs = null,
    conditions = null,
    repeat = "1",
    delay = 0,
    reqUrl = "xa://LevelTaskManager/syncXxx",
    reqMethod = "GET",
    reqHeaders = null,
    reqData = null,
    domain = null,
    callback = TaskCallback(null, null, null, null, null, null)
)
```

注意：

- `TaskGroup.type` 首段必须是 `func`（`ReqType.getType` 只认 `func` / `web` / `mini`）
- `Task.enable` 默认 `false`，装好后要在 XAutoDaily 设置页手动勾选一次
- 任务 id 全局唯一，别和上游配置里的 id 撞

## 5. 调试

- 设置里开 `enableDebugLog`，LSPosed 日志按 `LevelTaskManager` / `FuncTaskReqUtil` / `TaskExecutor` 过滤
- `syncRequest` 超时 10s，超时会抛 `TaskTimeoutException`
- 看「今日执行」列表和任务状态，确认 cron 有没有算对：`ConfigUtil.checkExecuteTask` 用 `CronPatternUtil.nextDateAfter` 计算下次执行时间

## 为什么不能直接改 `default_conf`

`default_conf` 是 RSA(加密 AES key) + AES(配置内容)，解密在 `app/src/main/cpp/native-lib.cpp` 的
`decryptXAConf`，**只有 decrypt 没有 encrypt**。改 `CustomTasks` 是唯一不破坏上游配置更新的做法。
