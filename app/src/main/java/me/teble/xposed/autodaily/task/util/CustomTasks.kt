package me.teble.xposed.autodaily.task.util

import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import me.teble.xposed.autodaily.task.model.Task
import me.teble.xposed.autodaily.task.model.TaskCallback
import me.teble.xposed.autodaily.task.model.TaskGroup
import me.teble.xposed.autodaily.task.model.TaskProperties

/**
 * 本地自定义任务注入点。
 *
 * 上游配置 default_conf 是 RSA+AES 加密的，native 只有解密没有加密，
 * 所以不要改配置文件；在解密后的 [TaskProperties] 上追加，还能继续吃作者的远程配置更新。
 *
 * 约束（写错会直接抛异常或任务不执行）：
 * - [TaskGroup.type] 首段必须是 func / web / mini（见 ReqType.getType）
 * - cron 是 Quartz 风格 6 位：秒 分 时 日 月 周，例如 "0 30 8 * * ?"
 * - Task.enable 默认 false，注入后需要在 UI 里手动勾选一次
 */
object CustomTasks {

    /** 改成 true 才会注入，避免和上游配置里的同名任务重复执行 */
    private const val ENABLED = false

    private const val GROUP_ID = "custom-level"
    private const val LEVEL_SIGN_ID = "custom_level_sign"

    fun inject(props: TaskProperties): TaskProperties {
        if (!ENABLED) return props
        val group = TaskGroup(
            id = GROUP_ID,
            type = "func",
            preTasks = persistentListOf(),
            tasks = persistentListOf(levelSignTask())
        )
        return props.copy(
            // 同一 group id 直接替换，避免重复加载时堆叠
            taskGroups = (props.taskGroups.filterNot { it.id == GROUP_ID } + group).toPersistentList()
        )
    }

    /**
     * 示例：复用现有的 0x9e99/0x9e9a 会员连续签到，但用你自己的时间调度。
     * 新增任务时优先复制这个结构，再把 reqUrl 换成 FuncTaskReqUtil 里新加的路由。
     */
    private fun levelSignTask() = Task(
        id = LEVEL_SIGN_ID,
        desc = "QQ会员连续签到（自定义调度）",
        cron = "0 30 8 * * ?",
        relay = null,
        rear = null,
        envs = null,
        conditions = null,
        repeat = "1",
        delay = 0,
        reqUrl = "xa://LevelTaskManager/syncSignIn1117",
        reqMethod = "GET",
        reqHeaders = null,
        reqData = null,
        domain = null,
        callback = TaskCallback(null, null, null, null, null, null)
    )
}
