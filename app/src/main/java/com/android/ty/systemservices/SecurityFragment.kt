package com.android.ty.systemservices

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.preference.Preference
import androidx.preference.TwoStatePreference
import com.android.ty.systemservices.compose.ui.preference.BasePreferenceFragment

/**
 * 安全设置页。
 *
 * 暴露三个开关：setup_stop 与两个 doze 开关，每个都同时读写 Settings.Global 与 Settings.Secure。
 * Global 供 shell 直接改，Secure 是系统侧真实读取的命名空间（setup_stop 由守护端读 Global）。
 *
 * 两侧对齐有两个入口：
 * - 应用启动时 [syncAll]（由 [com.android.ty.systemservices.service.ServiceSettings] 调用），
 *   把应用没运行期间的 shell 改动补齐到另一侧；
 * - 页面停留期间注册的 ContentObserver，任一侧被改动即时镜像过去并回填开关。
 *
 * Preference 自身不持久化（setPersistent(false)），显示值始终取自 Settings。
 */
class SecurityFragment : BasePreferenceFragment() {

    private lateinit var appContext: Context
    private val observers = mutableListOf<ContentObserver>()

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.security_preferences, rootKey)
        appContext = requireContext().applicationContext

        KEYS.forEach(::bindSwitch)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        applyTransparentListBackground(view)
    }

    override fun onResume() {
        super.onResume()
        // 处理外部修改：先对齐两侧，再按 Settings 实际值回填
        KEYS.forEach { syncKey(appContext, it) }
        KEYS.forEach { syncSwitch(it) }
        registerObservers()
    }

    override fun onPause() {
        super.onPause()
        unregisterObservers()
    }

    /** 开关 <-> Settings：开启写 1，关闭写 0，Global 与 Secure 双写 */
    private fun bindSwitch(key: String) {
        val pref = findPreference<TwoStatePreference>(key) ?: return
        pref.isPersistent = false
        pref.setOnPreferenceChangeListener { changed, newValue ->
            val value = newValue as? Boolean ?: false
            val label = labelOf(changed, key)
            try {
                if (write(appContext, key, if (value) 1 else 0)) {
                    toast(
                        appContext.getString(
                            if (value) R.string.pref_switch_on else R.string.pref_switch_off,
                            label,
                        ),
                    )
                    return@setOnPreferenceChangeListener true
                }
                toast(appContext.getString(R.string.pref_switch_failed, label))
                false
            } catch (e: Exception) {
                Log.e(TAG, "write $key to Settings.Global/Secure failed", e)
                toast(
                    appContext.getString(
                        R.string.pref_switch_failed_reason,
                        label,
                        e.message?.toString() ?: e.javaClass.simpleName,
                    ),
                )
                false
            }
        }
    }

    private fun syncSwitch(key: String) {
        val pref = findPreference<TwoStatePreference>(key) ?: return
        pref.isChecked = read(appContext, key) == 1
    }

    /** 两个命名空间都注册，靠 uri 区分改动来自哪一侧 */
    private fun registerObservers() {
        unregisterObservers()
        val cr = appContext.contentResolver
        KEYS.forEach { key ->
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    val fromGlobal = when (uri) {
                        Settings.Global.getUriFor(key) -> true
                        Settings.Secure.getUriFor(key) -> false
                        else -> null
                    }
                    syncKey(appContext, key, fromGlobal)
                    syncSwitch(key)
                }
            }
            cr.registerContentObserver(Settings.Global.getUriFor(key), false, observer)
            cr.registerContentObserver(Settings.Secure.getUriFor(key), false, observer)
            observers += observer
        }
    }

    private fun unregisterObservers() {
        if (observers.isEmpty()) return
        val cr = appContext.contentResolver
        observers.forEach(cr::unregisterContentObserver)
        observers.clear()
    }

    /** 提示文案优先用条目标题，避免把英文 key 直接抛给用户 */
    private fun labelOf(pref: Preference, fallbackKey: String): String {
        val title = pref.title
        return if (title.isNullOrEmpty()) fallbackKey else title.toString()
    }

    private fun toast(message: String?) {
        if (message == null) return
        val ctx = context ?: return
        Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val TAG = "SecurityFragment"

        /** Settings.Secure.DOZE_ENABLED */
        const val KEY_DOZE_ENABLED = "doze_enabled"

        /** Settings.Secure.DOZE_ALWAYS_ON */
        const val KEY_DOZE_ALWAYS_ON = "doze_always_on"

        /** Settings.Global.setup_stop */
        const val KEY_SETUP_STOP = "setup_stop"

        private val KEYS = listOf(KEY_DOZE_ENABLED, KEY_DOZE_ALWAYS_ON, KEY_SETUP_STOP)

        /**
         * 把三个开关在 Global 与 Secure 之间各对齐一次。
         *
         * 应用进程启动时调用，覆盖"应用没运行时用 shell 改了 Global"的情况。
         */
        @JvmStatic
        fun syncAll(context: Context) {
            val app = context.applicationContext
            KEYS.forEach { syncKey(app, it) }
        }

        /**
         * 两侧不一致时以 Global 为准写到 Secure（Global 是 shell 通道，setup_stop 的消费方也是它）。
         * [fromGlobal] 非空表示明确知道外部改了哪一侧，直接以那一侧为准；
         * 值为空（被删除）时不做反向写入。
         */
        private fun syncKey(context: Context, key: String, fromGlobal: Boolean? = null) {
            val globalRaw = readRaw(context, key, global = true)
            val secureRaw = readRaw(context, key, global = false)
            if (globalRaw == secureRaw) return
            val winner = when {
                fromGlobal == true -> globalRaw?.toIntOrNull() ?: return
                fromGlobal == false -> secureRaw?.toIntOrNull() ?: return
                globalRaw != null -> globalRaw.toIntOrNull() ?: return
                else -> secureRaw?.toIntOrNull() ?: return
            }
            try {
                write(context, key, winner)
            } catch (t: Throwable) {
                Log.w(TAG, "sync $key failed", t)
            }
        }

        /** 显示值：Global 优先，没写过退到 Secure，都没有用系统默认值 */
        private fun read(context: Context, key: String): Int {
            val raw = readRaw(context, key, global = true) ?: readRaw(context, key, global = false)
            return raw?.toIntOrNull() ?: defaultOf(key)
        }

        /** 双写 Global 与 Secure，任一失败即视为失败 */
        private fun write(context: Context, key: String, value: Int): Boolean {
            val cr = context.contentResolver
            val globalOk = Settings.Global.putInt(cr, key, value)
            val secureOk = Settings.Secure.putInt(cr, key, value)
            return globalOk && secureOk
        }

        private fun readRaw(context: Context, key: String, global: Boolean): String? = try {
            if (global) {
                Settings.Global.getString(context.contentResolver, key)
            } else {
                Settings.Secure.getString(context.contentResolver, key)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "read $key failed", t)
            null
        }

        /** 系统默认值：doze_enabled 默认开，其余默认关 */
        private fun defaultOf(key: String): Int = when (key) {
            KEY_DOZE_ENABLED -> 1
            else -> 0
        }
    }
}
