package com.lockin.app.ui.recap

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lockin.app.R
import com.lockin.app.domain.AppBlockerRuleEvaluator
import com.lockin.app.domain.WibTimeConverter
import com.lockin.app.ui.MainUiState
import java.time.ZonedDateTime
import com.lockin.app.ui.MainViewModel
import com.lockin.app.ui.components.BentoTile
import com.lockin.app.ui.components.LiquidGlassButton
import com.lockin.app.ui.components.LiquidGlassPrimaryButton
import com.lockin.app.ui.components.OpalMineralBadge
import com.lockin.app.ui.components.PhosphorIcon
import com.lockin.app.ui.components.StatusPill
import com.lockin.app.ui.components.warmSageSliderColors
import com.lockin.app.ui.theme.LockInColors

private fun brandDrawableForPackage(pkg: String): Int? = when {
    pkg.contains("tiktok") || pkg.contains("musically") || pkg.contains("trill") -> R.drawable.ic_brand_tiktok
    pkg.contains("instagram") -> R.drawable.ic_brand_instagram
    pkg.contains("youtube") -> R.drawable.ic_brand_youtube
    pkg.contains("chrome") -> R.drawable.ic_brand_chrome
    pkg.contains("twitter") -> R.drawable.ic_brand_x
    pkg.contains("reddit") -> R.drawable.ic_brand_reddit
    pkg.contains("discord") -> R.drawable.ic_brand_discord
    else -> null
}

private fun loadAppBitmap(pm: PackageManager, pkg: String): ImageBitmap? = runCatching {
    val d = pm.getApplicationIcon(pkg)
    val bmp = if (d is BitmapDrawable && d.bitmap != null) {
        d.bitmap
    } else {
        val w = d.intrinsicWidth.coerceAtLeast(64)
        val h = d.intrinsicHeight.coerceAtLeast(64)
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            d.setBounds(0, 0, c.width, c.height)
            d.draw(c)
        }
    }
    bmp.asImageBitmap()
}.getOrNull()

@Composable
fun BlockerSettingsScreen(
    state: MainUiState,
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    BackHandler(onBack = onBack)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshPermissionsAndApps()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val rulesByPkg = state.blockerRules.associateBy { it.packageName }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    PhosphorIcon(R.drawable.ic_arrow_left, contentDescription = "Kembali", tint = LockInColors.Ink, size = 20.dp)
                }
                OpalMineralBadge(iconRes = R.drawable.ic_shield_check, accent = LockInColors.AccentHi, size = 38.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("App Blocker", style = MaterialTheme.typography.titleLarge, color = LockInColors.Ink)
                    Text("WhatsApp, Gemini, ChatGPT, Chrome & YouTube bebas", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi)
                }
                LiquidGlassButton(onClick = { vm.triggerPushReminderTest() }, compact = true) {
                    Text("Tes Notif", style = MaterialTheme.typography.labelSmall, color = LockInColors.Ink)
                }
            }
        }

        // Live Blocker Status Diagnostic Card (explains EXACTLY why apps are free or locked right now)
        item {
            val wibNow = remember(System.currentTimeMillis() / 30_000L) {
                ZonedDateTime.now(WibTimeConverter.WIB_ZONE)
            }
            val activeBlock = remember(state.schedules, wibNow) {
                AppBlockerRuleEvaluator.findActiveStudyBlock(state.schedules, wibNow)
            }
            val scheduleLockOn = state.settings.blockDuringSchedule && activeBlock != null
            val manualLockOn = state.settings.focusShieldManualOn
            val timerLockOn = state.timer.isRunning && state.timer.blockApps
            val quotaLockOn = state.settings.enforceDailyQuota
            val anyHardLock = scheduleLockOn || manualLockOn || timerLockOn
            val lockReasonText = when {
                manualLockOn -> "Kunci Manual sedang AKTIF (mengunci sosmed meski di luar jam belajar)."
                timerLockOn -> "Sesi Fokus saat ini mengaktifkan opsi Kunci Sosmed."
                scheduleLockOn -> "Sedang dalam Jam Belajar terjadwal: ${activeBlock?.title}."
                quotaLockOn -> "Di luar jam belajar, tetapi Pembatasan Kuota Harian aktif."
                else -> "BEBAS. Di luar jam belajar, seluruh aplikasi sosmed & game terbuka normal."
            }
            BentoTile(accentGlow = if (anyHardLock) LockInColors.Accent else LockInColors.Good) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Status Kunci Saat Ini", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                        StatusPill(
                            text = if (anyHardLock) "TERKUNCI" else "BEBAS",
                            fg = if (anyHardLock) LockInColors.AccentHi else LockInColors.Good,
                            bg = if (anyHardLock) LockInColors.AccentBg else LockInColors.GoodBg
                        )
                    }
                    Text(lockReasonText, style = MaterialTheme.typography.bodySmall, color = LockInColors.Muted)
                    if (manualLockOn || timerLockOn) {
                        LiquidGlassButton(
                            onClick = {
                                if (manualLockOn) vm.toggleManualShield(false)
                                if (timerLockOn) vm.stopTimer()
                            },
                            compact = true,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Matikan Kunci Manual / Sesi Sekarang", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Permissions Card
        item {
            BentoTile(accentGlow = if (state.permissions.allGranted) LockInColors.Good else LockInColors.Amber) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Izin Sistem Android", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                    PermissionRow("1. Usage Access (Kuota harian)", state.permissions.usageAccess) {
                        runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                    PermissionRow("2. Accessibility Service (Wajib untuk blokir)", state.permissions.accessibility) {
                        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                    if (!state.permissions.accessibility) {
                        Text(
                            text = "Catatan Android 13-15: jika tombol Aksesibilitas terkunci (Setelan Terbatas), buka Info Aplikasi Scholarin -> ketuk titik 3 kanan atas -> Izinkan setelan terbatas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LockInColors.Muted
                        )
                        LiquidGlassButton(
                            onClick = {
                                val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { context.startActivity(appInfo) }
                            },
                            compact = true,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Buka Info Aplikasi (Izinkan Setelan Terbatas)", color = LockInColors.Ink, fontWeight = FontWeight.Medium)
                        }
                    }
                    PermissionRow("3. Display Over Other Apps", state.permissions.overlay) {
                        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { context.startActivity(intent) }
                    }
                    LiquidGlassButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("4. Bebaskan dari Battery Saver", color = LockInColors.Ink, fontWeight = FontWeight.SemiBold) }
                }
            }
        }

        // Strictness Toggles
        item {
            BentoTile {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Aturan App Blocker", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                    Text(
                        "Blokir aktif otomatis saat jam belajar. Di luar jam belajar, sosmed tidak diblokir dan kamu tetap bebas memakai timer untuk belajar tambahan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LockInColors.Muted
                    )
                    ToggleRow("Blokir Otomatis Saat Jam Belajar", state.settings.blockDuringSchedule) { vm.setBlockDuringSchedule(it) }
                    ToggleRow("Kunci Manual Sekarang", state.settings.focusShieldManualOn) { vm.toggleManualShield(it) }
                    ToggleRow("Batasi Kuota Harian (Di Luar Jam Belajar)", state.settings.enforceDailyQuota) { vm.setEnforceDailyQuota(it) }
                    ToggleRow("Strict Mode (Cooldown 30d + Math)", state.settings.strictModeEnabled) { vm.setStrictMode(it) }
                }
            }
        }

        // Whitelist Banner listing all 5 permanently allowed apps
        item {
            BentoTile(accentGlow = LockInColors.Accent) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Whitelist Permanen Aktif", style = MaterialTheme.typography.titleMedium, color = LockInColors.AccentHi)
                    Text(
                        "WhatsApp, Gemini, ChatGPT, Chrome, dan YouTube tidak pernah diblokir saat Focus Shield aktif.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LockInColors.Muted
                    )
                }
            }
        }

        // Quick Social Presets using Simple Icons brand marks (TikTok, Instagram, X, Reddit, Discord)
        item {
            BentoTile {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Target Sosmed Utama", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                    val presetPkgs = listOf(
                        "com.zhiliaoapp.musically" to "TikTok",
                        "com.instagram.android" to "Instagram",
                        "com.twitter.android" to "X / Twitter",
                        "com.reddit.frontpage" to "Reddit",
                        "com.discord" to "Discord"
                    )
                    presetPkgs.forEach { (pkg, lbl) ->
                        val rule = rulesByPkg[pkg]
                        val isBlocked = rule?.isBlocked ?: true
                        val brandRes = brandDrawableForPackage(pkg)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(32.dp).clip(CircleShape).background(LockInColors.SurfaceAlt),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (brandRes != null) {
                                        val isMonoWhiteIcon = brandRes == R.drawable.ic_brand_tiktok || brandRes == R.drawable.ic_brand_x
                                        Image(
                                            painter = painterResource(brandRes),
                                            contentDescription = lbl,
                                            colorFilter = if (isMonoWhiteIcon) ColorFilter.tint(LockInColors.Ink) else null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(lbl, style = MaterialTheme.typography.bodyLarge, color = LockInColors.Ink)
                            }
                            Switch(
                                checked = isBlocked,
                                onCheckedChange = { vm.toggleBlockedApp(pkg, lbl, isBlocked, rule?.dailyLimitMinutes ?: 15) },
                                colors = warmSageSwitchColors()
                            )
                        }
                    }
                }
            }
        }

        item {
            LiquidGlassPrimaryButton(
                onClick = { vm.blockAllDetectedSocialAndGames() },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                PhosphorIcon(R.drawable.ic_lock, tint = LockInColors.OnAccent, size = 16.dp)
                Spacer(Modifier.width(6.dp))
                Text("Blokir Semua Sosmed & Game", color = LockInColors.OnAccent, fontWeight = FontWeight.Bold)
            }
        }

        item {
            Text("Aplikasi Terpasang (${state.installedApps.size})", style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
        }

        items(state.installedApps, key = { it.packageName }) { app ->
            val isPermWhitelist = app.packageName in AppBlockerRuleEvaluator.PERMANENT_WHITELIST
            val rule = rulesByPkg[app.packageName]
            val isBlocked = !isPermWhitelist && (rule?.isBlocked ?: (app.packageName in AppBlockerRuleEvaluator.DEFAULT_BLOCKED_SOCIAL_PACKAGES))
            val quota = (rule?.dailyLimitMinutes ?: 15).coerceIn(5, 120)
            var sliderQuota by remember(app.packageName, quota) { mutableFloatStateOf(quota.toFloat()) }
            val appIcon = remember(app.packageName) { loadAppBitmap(context.packageManager, app.packageName) }

            BentoTile {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            if (appIcon != null) {
                                Image(
                                    bitmap = appIcon,
                                    contentDescription = app.label,
                                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column {
                                Text(app.label, style = MaterialTheme.typography.titleMedium, color = LockInColors.Ink)
                                Text(app.packageName, style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                            }
                        }
                        if (isPermWhitelist) {
                            StatusPill("WHITELIST", fg = LockInColors.Good, bg = LockInColors.GoodBg)
                        } else {
                            Switch(
                                checked = isBlocked,
                                onCheckedChange = { vm.toggleBlockedApp(app.packageName, app.label, isBlocked, quota) },
                                colors = warmSageSwitchColors()
                            )
                        }
                    }
                    if (rule != null && rule.isBlocked && !isPermWhitelist) {
                        Spacer(Modifier.height(4.dp))
                        Text("Kuota harian: ${sliderQuota.toInt()} menit", style = MaterialTheme.typography.labelMedium, color = LockInColors.Muted)
                        Slider(
                            value = sliderQuota.coerceIn(5f, 120f),
                            onValueChange = { sliderQuota = it.coerceIn(5f, 120f) },
                            onValueChangeFinished = { vm.updateAppDailyLimit(rule, sliderQuota.toInt().coerceIn(5, 120)) },
                            valueRange = 5f..120f,
                            steps = 22,
                            colors = warmSageSliderColors()
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(92.dp)) }
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onGrant: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink, modifier = Modifier.weight(1f))
        if (granted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PhosphorIcon(R.drawable.ic_check_circle, tint = LockInColors.Good, size = 16.dp)
                Spacer(Modifier.width(4.dp))
                Text("Aktif", style = MaterialTheme.typography.labelMedium, color = LockInColors.Good)
            }
        } else {
            LiquidGlassButton(onClick = onGrant, compact = true, tint = LockInColors.AccentHi) {
                Text("Aktifkan", style = MaterialTheme.typography.labelMedium, color = LockInColors.AccentHi, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun warmSageSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = LockInColors.SurfacePure,
    checkedTrackColor = LockInColors.Accent,
    uncheckedThumbColor = LockInColors.SurfacePure,
    uncheckedTrackColor = LockInColors.SurfaceAlt,
    uncheckedBorderColor = LockInColors.Border
)

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = LockInColors.Ink, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, colors = warmSageSwitchColors())
    }
}
