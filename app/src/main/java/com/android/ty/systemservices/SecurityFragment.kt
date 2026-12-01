package com.android.ty.systemservices

import android.content.Context
import android.os.Bundle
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
 * 只做一件事：把两个 doze 相关的 Settings.Secure 开关和 setup_stop 开关暴露出来。
 * setup_stop 走 Settings.Global，与守护端 ServiceDaemon.isSetupStopRequested 的读取侧一致。
 * 状态以 Settings 为准，Preference 自身不持久化（setPersistent(false)），
 * 这样从别处（adb / 系统设置 / RRO）改动后回到本页能立刻看到最新值。
 */
class SecurityFragment : BasePreferenceFragment() {

    private lateinit var appContext: Context

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.security_preferences, rootKey)
        appContext = requireContext().applicationContext

        bindSwitch(KEY_SETUP_STOP, global = true)
        bindSwitch(KEY_DOZE_ENABLED, global = false)
        bindSwitch(KEY_DOZE_ALWAYS_ON, global = false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        applyTransparentListBackground(view)
    }

    override fun onResume() {
        super.onResume()
        // 处理外部修改：进页面时按 Settings 实际值回填
        syncSwitch(KEY_SETUP_STOP, global = true)
        syncSwitch(KEY_DOZE_ENABLED, global = false)
        syncSwitch(KEY_DOZE_ALWAYS_ON, global = false)
    }

    /** 开关 <-> Settings：开启写 1，关闭写 0 */
    private fun bindSwitch(key: String, global: Boolean) {
        val pref = findPreference<TwoStatePreference>(key) ?: return
        pref.isPersistent = false
        pref.setOnPreferenceChangeListener { changed, newValue ->
            val value = newValue as? Boolean ?: false
            val label = labelOf(changed, key)
            try {
                val ok = writeSetting(key, global, if (value) 1 else 0)
                if (ok) {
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
                Log.e(TAG, "write ${namespaceOf(global)} $key failed", e)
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

    private fun syncSwitch(key: String, global: Boolean) {
        val pref = findPreference<TwoStatePreference>(key) ?: return
        val fallback = defaultOf(key)
        pref.isChecked = try {
            readSetting(key, global, fallback) == 1
        } catch (e: Exception) {
            Log.e(TAG, "read ${namespaceOf(global)} $key failed", e)
            fallback == 1
        }
    }

    private fun writeSetting(key: String, global: Boolean, value: Int): Boolean =
        if (global) {
            Settings.Global.putInt(appContext.contentResolver, key, value)
        } else {
            Settings.Secure.putInt(appContext.contentResolver, key, value)
        }

    private fun readSetting(key: String, global: Boolean, fallback: Int): Int =
        if (global) {
            Settings.Global.getInt(appContext.contentResolver, key, fallback)
        } else {
            Settings.Secure.getInt(appContext.contentResolver, key, fallback)
        }

    private fun namespaceOf(global: Boolean): String =
        if (global) "Settings.Global" else "Settings.Secure"

    /** 系统默认值：doze_enabled 默认开，doze_always_on 默认关 */
    private fun defaultOf(key: String): Int = when (key) {
        KEY_DOZE_ENABLED -> 1
        else -> 0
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
    }
}
