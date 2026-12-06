package com.noble.spacein

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

object Store {
    private fun sp(c: Context) = c.getSharedPreferences("spacein", 0)
    fun games(c: Context): List<String> = sp(c).getString("games", "")!!.split(",").filter { it.isNotBlank() }
    fun setGames(c: Context, l: List<String>) = sp(c).edit().putString("games", l.joinToString(",")).apply()
    fun accent(c: Context) = sp(c).getInt("accent", 0)
    fun setAccent(c: Context, i: Int) = sp(c).edit().putInt("accent", i).apply()
    fun intro(c: Context) = sp(c).getBoolean("intro", true)
    fun setIntro(c: Context, b: Boolean) = sp(c).edit().putBoolean("intro", b).apply()
    fun side(c: Context) = sp(c).getInt("side", 0)
    fun setSide(c: Context, i: Int) = sp(c).edit().putInt("side", i).apply()
    fun last(c: Context) = sp(c).getString("last", null)
    fun setLast(c: Context, p: String) = sp(c).edit().putString("last", p).apply()
    val accents = listOf(0xFF7C5CFF, 0xFF00D4FF, 0xFFFF4D8D, 0xFF35F2A0)
}

object Perm {
    fun overlay(c: Context) = Settings.canDrawOverlays(c)
    fun write(c: Context) = Settings.System.canWrite(c)
    fun dnd(c: Context) = (c.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).isNotificationPolicyAccessGranted
    fun acc(c: Context): Boolean {
        val s = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return s.contains(c.packageName)
    }
    fun mic(c: Context) = c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
    fun openOverlay(c: Context) = go(c, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.packageName)))
    fun openWrite(c: Context) = go(c, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.packageName)))
    fun openDnd(c: Context) = go(c, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    fun openAcc(c: Context) = go(c, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    private fun go(c: Context, i: Intent) { if (c !is Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i) }
}

fun launchGame(c: Context, pkg: String) {
    if (!Perm.overlay(c)) {
        Toast.makeText(c, "Izinkan tampil di atas aplikasi lain dulu", Toast.LENGTH_LONG).show()
        Perm.openOverlay(c); return
    }
    Store.setLast(c, pkg)
    c.startForegroundService(Intent(c, OverlayService::class.java).putExtra("pkg", pkg))
}
