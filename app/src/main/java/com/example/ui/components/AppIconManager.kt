package com.example.ui.components

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.core.graphics.createBitmap
import com.example.MainActivity
import com.example.R

enum class AppIconStyle(
    val label: String,
    val subtitle: String,
    val aliasClassName: String,
    @param:DrawableRes val previewRes: Int,
    @param:DrawableRes val launcherIconRes: Int,
    @param:DrawableRes val launcherRoundIconRes: Int,
    val accentColorArgb: Long,
) {
    DEFAULT(
        label = "Bawaan",
        subtitle = "Klasik MLFinder",
        aliasClassName = "com.example.LauncherDefault",
        previewRes = R.drawable.ic_launcher_art,
        launcherIconRes = R.mipmap.ic_launcher,
        launcherRoundIconRes = R.mipmap.ic_launcher_round,
        accentColorArgb = 0xFF3B82F6L,
    ),
    SPIDER(
        label = "Spider",
        subtitle = "Kustom 1",
        aliasClassName = "com.example.LauncherSpider",
        previewRes = R.drawable.ic_custom_spider,
        launcherIconRes = R.mipmap.ic_launcher_spider,
        launcherRoundIconRes = R.mipmap.ic_launcher_spider_round,
        accentColorArgb = 0xFF56685CL,
    ),
    NOIR(
        label = "Noir",
        subtitle = "Kustom 2",
        aliasClassName = "com.example.LauncherNoir",
        previewRes = R.drawable.ic_custom_noir,
        launcherIconRes = R.mipmap.ic_launcher_noir,
        launcherRoundIconRes = R.mipmap.ic_launcher_noir_round,
        accentColorArgb = 0xFF232228L,
    ),
    SKETCH(
        label = "Sketch",
        subtitle = "Kustom 3",
        aliasClassName = "com.example.LauncherSketch",
        previewRes = R.drawable.ic_custom_sketch,
        launcherIconRes = R.mipmap.ic_launcher_sketch,
        launcherRoundIconRes = R.mipmap.ic_launcher_sketch_round,
        accentColorArgb = 0xFF2B2D24L,
    ),
    SLAYER(
        label = "Slayer",
        subtitle = "Kustom 4",
        aliasClassName = "com.example.LauncherSlayer",
        previewRes = R.drawable.ic_custom_slayer,
        launcherIconRes = R.mipmap.ic_launcher_slayer,
        launcherRoundIconRes = R.mipmap.ic_launcher_slayer_round,
        accentColorArgb = 0xFF595959L,
    ),
    FLAG(
        label = "Tricolor",
        subtitle = "Kustom 5",
        aliasClassName = "com.example.LauncherFlag",
        previewRes = R.drawable.ic_custom_flag,
        launcherIconRes = R.mipmap.ic_launcher_flag,
        launcherRoundIconRes = R.mipmap.ic_launcher_flag_round,
        accentColorArgb = 0xFF1F4FA8L,
    ),
    MONO(
        label = "Mono",
        subtitle = "Kustom 6",
        aliasClassName = "com.example.LauncherMono",
        previewRes = R.drawable.ic_custom_mono,
        launcherIconRes = R.mipmap.ic_launcher_mono,
        launcherRoundIconRes = R.mipmap.ic_launcher_mono_round,
        accentColorArgb = 0xFF181818L,
    ),
}

object AppIconManager {
    private const val PREF_NAME = "mlfinder_icon_cache"
    private const val KEY_ACTIVE_ICON = "active_icon_style"

    private val circularBitmapCache = HashMap<AppIconStyle, Bitmap>()

    fun getActiveIcon(context: Context): AppIconStyle {
        val pm = context.packageManager
        val pkg = context.packageName
        val fromPm = AppIconStyle.entries.firstOrNull { style ->
            val state = pm.getComponentEnabledSetting(ComponentName(pkg, style.aliasClassName))
            state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        if (fromPm != null) return fromPm

        val cached = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_ICON, null)
        return AppIconStyle.entries.firstOrNull { it.name == cached } ?: AppIconStyle.DEFAULT
    }

    fun applyAppIcon(context: Context, selected: AppIconStyle) {
        val pm = context.packageManager
        val pkg = context.packageName
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_ICON, selected.name)
            .apply()

        // Enable the newly selected alias first so the launcher never loses the app entry
        val selectedComponent = ComponentName(pkg, selected.aliasClassName)
        if (pm.getComponentEnabledSetting(selectedComponent) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            pm.setComponentEnabledSetting(
                selectedComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        }

        AppIconStyle.entries.forEach { style ->
            if (style == selected) return@forEach
            val component = ComponentName(pkg, style.aliasClassName)
            if (pm.getComponentEnabledSetting(component) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                pm.setComponentEnabledSetting(
                    component,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

    fun createLaunchIntent(
        context: Context,
        style: AppIconStyle = getActiveIcon(context),
    ): Intent {
        val aliasIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = ComponentName(context.packageName, style.aliasClassName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val resolves = context.packageManager.resolveActivity(aliasIntent, 0) != null
        return if (resolves) {
            aliasIntent
        } else {
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }
    }

    fun loadCircularIconBitmap(
        context: Context,
        style: AppIconStyle = getActiveIcon(context),
    ): Bitmap? {
        synchronized(circularBitmapCache) {
            circularBitmapCache[style]?.let { cached ->
                if (!cached.isRecycled) return cached
            }
        }
        val decoded = runCatching {
            val targetPx = 192
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, style.previewRes, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > targetPx * 2 && bounds.outHeight / sampleSize > targetPx * 2) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val raw = BitmapFactory.decodeResource(context.resources, style.previewRes, opts) ?: return null
            val side = minOf(raw.width, raw.height)
            val left = (raw.width - side) / 2
            val top = (raw.height - side) / 2
            val output = createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
            val rect = RectF(0f, 0f, targetPx.toFloat(), targetPx.toFloat())
            canvas.drawOval(rect, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(raw, Rect(left, top, left + side, top + side), rect, paint)
            if (raw != output) raw.recycle()
            output
        }.getOrNull() ?: return null

        synchronized(circularBitmapCache) {
            circularBitmapCache[style] = decoded
        }
        return decoded
    }

    fun applyTaskDescription(
        activity: Activity,
        style: AppIconStyle = getActiveIcon(activity),
    ) {
        runCatching {
            val label = activity.getString(R.string.app_name)
            val desc = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    ActivityManager.TaskDescription.Builder()
                        .setLabel(label)
                        .setIcon(style.launcherRoundIconRes)
                        .build()
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                    @Suppress("DEPRECATION")
                    ActivityManager.TaskDescription(label, style.launcherRoundIconRes)
                }
                else -> {
                    @Suppress("DEPRECATION")
                    ActivityManager.TaskDescription(label, loadCircularIconBitmap(activity, style))
                }
            }
            activity.setTaskDescription(desc)
        }
    }
}
