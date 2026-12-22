package com.christmasdream.launcher

import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.widget.Toast
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

object TvAppUpdater {
    private const val RELEASES_API = "https://api.github.com/repos/sultanxan222222-sudo/Christmas/releases?per_page=30"
    private const val APK_NAME = "Winter-Dream-TV-Launcher.apk"

    fun check(context: Context) {
        Toast.makeText(context, "Проверяем обновления…", Toast.LENGTH_SHORT).show()
        thread {
            try {
                val connection = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"; connectTimeout = 15000; readTimeout = 20000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "Winter-Dream-TV-Updater")
                }
                val releases = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
                connection.disconnect()
                var latest: org.json.JSONObject? = null
                var latestVersionCode = -1L
                for (i in 0 until releases.length()) {
                    val candidate = releases.getJSONObject(i)
                    if (!candidate.optString("tag_name").startsWith("tv-") || !candidate.optBoolean("prerelease")) continue
                    val candidateCode = Regex("versionCode\\s*=\\s*(\\d+)").find(candidate.optString("body"))?.groupValues?.get(1)?.toLongOrNull() ?: continue
                    if (candidateCode > latestVersionCode) { latestVersionCode = candidateCode; latest = candidate }
                }
                val release = latest ?: throw IllegalStateException("Пока нет опубликованных TV-обновлений с корректным номером версии.")
                val versionCode = latestVersionCode
                val current = installedVersionCode(context)
                if (versionCode <= current) {
                    (context as? android.app.Activity)?.runOnUiThread { Toast.makeText(context, "Установлена последняя версия.", Toast.LENGTH_LONG).show() }
                    return@thread
                }
                val assets = release.getJSONArray("assets")
                var downloadUrl: String? = null
                for (i in 0 until assets.length()) if (assets.getJSONObject(i).optString("name") == APK_NAME) downloadUrl = assets.getJSONObject(i).optString("browser_download_url")
                val url = downloadUrl ?: throw IllegalStateException("APK обновления не найден в релизе.")
                val activity = context as? android.app.Activity ?: return@thread
                activity.runOnUiThread {
                    AlertDialog.Builder(activity).setTitle("Доступно обновление")
                        .setMessage("Новая версия " + release.optString("name") + " готова. Скачать и перейти к установке?")
                        .setPositiveButton("Скачать и установить") { _, _ -> downloadAndInstall(activity, url) }
                        .setNegativeButton("Позже", null).show()
                }
            } catch (e: Exception) {
                (context as? android.app.Activity)?.runOnUiThread { Toast.makeText(context, e.message ?: "Не удалось проверить обновления.", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun installedVersionCode(context: Context): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else legacyVersionCode(info)
    }

    @Suppress("DEPRECATION")
    private fun legacyVersionCode(info: android.content.pm.PackageInfo): Long = info.versionCode.toLong()

    private fun downloadAndInstall(context: Context, url: String) {
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(context).setTitle("Разрешение на обновление")
                .setMessage("Разрешите этому приложению устанавливать собственные обновления. Android откроет системные настройки; включите разрешение и повторите проверку.")
                .setPositiveButton("Открыть настройки") { _, _ ->
                    context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)))
                }.setNegativeButton("Отмена", null).show()
            return
        }
        Toast.makeText(context, "Скачиваем обновление…", Toast.LENGTH_LONG).show()
        thread {
            try {
                val connection = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 20000; readTimeout = 60000; instanceFollowRedirects = true }
                val apk = File(context.cacheDir, APK_NAME)
                connection.inputStream.use { input -> apk.outputStream().use { output -> input.copyTo(output) } }
                connection.disconnect()
                if (!apk.isFile || apk.length() < 1_000_000L) throw IllegalStateException("Файл APK скачан не полностью.")
                val installer = context.packageManager.packageInstaller
                val sessionId = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
                installer.openSession(sessionId).use { session ->
                    apk.inputStream().use { input -> session.openWrite("winter-dream-update.apk", 0, apk.length()).use { output -> input.copyTo(output); session.fsync(output) } }
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                    val pending = PendingIntent.getBroadcast(context, sessionId, Intent(context, UpdateInstallReceiver::class.java), flags)
                    session.commit(pending.intentSender)
                }
                (context as? android.app.Activity)?.runOnUiThread { Toast.makeText(context, "Загрузка завершена. Подтвердите установку в системном окне.", Toast.LENGTH_LONG).show() }
            } catch (e: Exception) {
                (context as? android.app.Activity)?.runOnUiThread { Toast.makeText(context, e.message ?: "Не удалось установить обновление.", Toast.LENGTH_LONG).show() }
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun legacyConfirmationIntent(intent: Intent): Intent? = intent.getParcelableExtra(Intent.EXTRA_INTENT)

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmation: Intent? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else legacyConfirmationIntent(intent)
                confirmation?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (confirmation != null) context.startActivity(confirmation)
            }
            PackageInstaller.STATUS_SUCCESS -> Toast.makeText(context, "Winter Dream TV успешно обновлён.", Toast.LENGTH_LONG).show()
            else -> Toast.makeText(context, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Установка не выполнена.", Toast.LENGTH_LONG).show()
        }
    }
}