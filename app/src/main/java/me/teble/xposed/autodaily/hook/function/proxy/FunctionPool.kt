package me.teble.xposed.autodaily.hook.function.proxy

import android.content.Context
import kotlinx.collections.immutable.toPersistentHashMap
import me.teble.xposed.autodaily.hook.base.hostContext
import me.teble.xposed.autodaily.hook.function.base.BaseFunction
import me.teble.xposed.autodaily.hook.function.impl.FriendsManager
import me.teble.xposed.autodaily.hook.function.impl.GuildManager
import me.teble.xposed.autodaily.hook.function.impl.LevelTaskManager
import me.teble.xposed.autodaily.hook.function.impl.MiniLoginManager
import me.teble.xposed.autodaily.hook.function.impl.MiniProfileManager
import me.teble.xposed.autodaily.hook.function.impl.TicketManager
import me.teble.xposed.autodaily.hook.function.impl.TroopManager
import net.bytebuddy.ByteBuddy
import net.bytebuddy.android.AndroidClassLoadingStrategy
import net.bytebuddy.implementation.MethodDelegation
import net.bytebuddy.matcher.ElementMatchers
import java.lang.reflect.Modifier


object FunctionPool {

    // fork-local: 只保留等级签到所需的实现，其余任务实现已移除
    private val functionArray: Array<Class<out BaseFunction>> = arrayOf(
        TicketManager::class.java,
        FriendsManager::class.java,
        TroopManager::class.java,
        GuildManager::class.java,
        MiniLoginManager::class.java,
        MiniProfileManager::class.java,
        LevelTaskManager::class.java,
    )

    private val strategy = AndroidClassLoadingStrategy.Wrapping(
        hostContext.getDir(
            "generated",
            Context.MODE_PRIVATE
        )
    )

    private val functionMap = functionArray.associateWith { cls ->
        if (Modifier.toString(cls.modifiers).contains("final")) {
            throw RuntimeException("修饰符错误")
        }
        ByteBuddy()
            .subclass(cls)
            .method(
                ElementMatchers.not(ElementMatchers.isDeclaredBy(Any::class.java))
                    .and(ElementMatchers.not(ElementMatchers.isOverriddenFrom(BaseFunction::class.java)))
            )
            .intercept(MethodDelegation.to(FunctionProxy()))
            .make()
            .load(cls.classLoader, strategy)
            .loaded.getDeclaredConstructor().newInstance()
    }.toPersistentHashMap()

    @Suppress("UNCHECKED_CAST")
    fun <T : BaseFunction> getFunction(functionClass: Class<T>) = functionMap[functionClass] as T

    val ticketManager by lazy { getFunction(TicketManager::class.java) }

    val friendsManager by lazy { getFunction(FriendsManager::class.java) }

    val troopManager by lazy { getFunction(TroopManager::class.java) }

    val levelTaskManager by lazy { getFunction(LevelTaskManager::class.java) }

    val guildManager by lazy { getFunction(GuildManager::class.java) }

    val miniLoginManager by lazy { getFunction(MiniLoginManager::class.java) }

    val miniProfileManager by lazy { getFunction(MiniProfileManager::class.java) }
}
