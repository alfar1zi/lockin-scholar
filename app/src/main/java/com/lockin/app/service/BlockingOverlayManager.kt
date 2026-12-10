package com.lockin.app.service

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.CountDownTimer
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.lockin.app.MainActivity
import com.lockin.app.R
import com.lockin.app.domain.BlockDecisionReason
import com.lockin.app.domain.StrictModeChallengeGenerator

class BlockingOverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: View? = null
    private var cooldownTimer: CountDownTimer? = null

    fun isShowing(): Boolean = overlayView != null

    fun show(
        blockedPackage: String,
        appLabel: String,
        reason: BlockDecisionReason,
        activeGoalTitle: String,
        strictModeEnabled: Boolean,
        onTemporaryUnlock: (String) -> Unit
    ) {
        if (!Settings.canDrawOverlays(context)) return
        if (overlayView != null) dismiss()

        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()
        val fontBold = runCatching { ResourcesCompat.getFont(context, R.font.inter_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        val fontSemi = runCatching { ResourcesCompat.getFont(context, R.font.inter_semibold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        val fontRegular = runCatching { ResourcesCompat.getFont(context, R.font.inter_regular) }.getOrNull() ?: Typeface.DEFAULT

        val root = ScrollView(context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#F7F8F3"), Color.parseColor("#E9EDE4"))
            )
            isFillViewport = true
            isFocusableInTouchMode = true
            setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    dismiss()
                    val homeIntent = Intent(context, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                    context.startActivity(homeIntent)
                    true
                } else false
            }
        }

        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(48), dp(20), dp(36))
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(28), dp(24), dp(24))
            elevation = dp(12).toFloat()
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#FFFFFF"), Color.parseColor("#F7F8F4"))
            ).apply {
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), Color.parseColor("#DCE0D5"))
            }
        }

        val logoView = ImageView(context).apply {
            setImageResource(R.drawable.logo_lockin)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(64), dp(64)).apply {
                bottomMargin = dp(14)
            }
        }

        val badge = TextView(context).apply {
            text = when (reason) {
                BlockDecisionReason.FOCUS_ACTIVE -> "SCHOLARIN FOCUS SHIELD AKTIF"
                BlockDecisionReason.SCHEDULE_ACTIVE -> "JADWAL BELAJAR AKTIF (WIB)"
                BlockDecisionReason.QUOTA_EXCEEDED -> "KUOTA HARIAN HABIS"
            }
            setTextColor(Color.parseColor("#4A6B5D"))
            textSize = 11.5f
            typeface = fontSemi
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E1EAE5"))
                cornerRadius = dp(50).toFloat()
            }
            setPadding(dp(14), dp(6), dp(14), dp(6))
        }

        val headline = TextView(context).apply {
            text = "$appLabel diblokir sementara"
            setTextColor(Color.parseColor("#1F2620"))
            textSize = 23f
            typeface = fontBold
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(8))
        }

        val sub = TextView(context).apply {
            text = if (activeGoalTitle.isNotBlank()) {
                "Sasaran aktif: $activeGoalTitle.\nWhatsApp, Gemini, ChatGPT, Chrome & YouTube tetap bisa dibuka; sosmed dikunci agar tetap fokus."
            } else {
                "WhatsApp, Gemini, ChatGPT, Chrome & YouTube tetap terbuka untuk belajar; sosmed dikunci saat Focus Shield aktif."
            }
            setTextColor(Color.parseColor("#5D695F"))
            textSize = 14f
            typeface = fontRegular
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(24))
        }

        val returnBtn = Button(context).apply {
            text = "Kembali ke Scholarin"
            isAllCaps = false
            setTextColor(Color.parseColor("#FAFBF8"))
            textSize = 15f
            typeface = fontSemi
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#587B6C"), Color.parseColor("#3F5D50"))
            ).apply {
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
            setPadding(dp(24), dp(14), dp(24), dp(14))
            setOnClickListener {
                dismiss()
                val homeIntent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                context.startActivity(homeIntent)
            }
        }

        val challengeContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(8), dp(20), dp(8), dp(8))
        }

        val unlockBtn = Button(context).apply {
            text = if (strictModeEnabled) "Buka Darurat 5 Menit (Strict Challenge)" else "Buka 5 Menit"
            isAllCaps = false
            setTextColor(Color.parseColor("#5D695F"))
            textSize = 13f
            typeface = fontSemi
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(12), dp(14), dp(12), dp(12))
        }

        if (!strictModeEnabled) {
            unlockBtn.setOnClickListener {
                dismiss()
                onTemporaryUnlock(blockedPackage)
            }
        } else {
            val challenges = StrictModeChallengeGenerator.generate()
            val cooldownText = TextView(context).apply {
                setTextColor(Color.parseColor("#7D6652"))
                textSize = 13f
                typeface = fontSemi
                fontFeatureSettings = "tnum"
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(12))
            }
            val inputs = mutableListOf<EditText>()
            for (ch in challenges) {
                val qLabel = TextView(context).apply {
                    text = ch.prompt
                    setTextColor(Color.parseColor("#1F2620"))
                    textSize = 13f
                    typeface = fontRegular
                    setPadding(0, dp(8), 0, dp(4))
                }
                val et = EditText(context).apply {
                    hint = "Jawaban angka..."
                    setHintTextColor(Color.parseColor("#8C978E"))
                    setTextColor(Color.parseColor("#1F2620"))
                    typeface = fontRegular
                    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#FAFBF8"))
                        setStroke(dp(1), Color.parseColor("#DCE0D5"))
                        cornerRadius = dp(12).toFloat()
                    }
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                inputs.add(et)
                challengeContainer.addView(qLabel)
                challengeContainer.addView(et)
            }
            val statusText = TextView(context).apply {
                setTextColor(Color.parseColor("#A8544E"))
                textSize = 12f
                typeface = fontRegular
                setPadding(0, dp(8), 0, dp(8))
            }
            val verifyBtn = Button(context).apply {
                text = "Tunggu Cooldown..."
                isAllCaps = false
                isEnabled = false
                typeface = fontSemi
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#A8544E"))
                    cornerRadius = dp(16).toFloat()
                }
            }
            challengeContainer.addView(cooldownText)
            challengeContainer.addView(statusText)
            challengeContainer.addView(verifyBtn)

            unlockBtn.setOnClickListener {
                unlockBtn.visibility = View.GONE
                challengeContainer.visibility = View.VISIBLE
                cooldownTimer?.cancel()
                cooldownTimer = object : CountDownTimer(30_000L, 1_000L) {
                    override fun onTick(millisUntilFinished: Long) {
                        val sec = (millisUntilFinished / 1000L) + 1
                        cooldownText.text = "Cooldown anti-impulsif: ${sec}s"
                        verifyBtn.isEnabled = false
                        verifyBtn.text = "Tunggu ${sec}s..."
                    }

                    override fun onFinish() {
                        cooldownText.text = "Cooldown selesai. Selesaikan 2 soal di atas."
                        verifyBtn.isEnabled = true
                        verifyBtn.text = "Verifikasi & Buka 5 Menit"
                    }
                }.start()

                verifyBtn.setOnClickListener {
                    val answers = inputs.map { it.text.toString() }
                    if (StrictModeChallengeGenerator.verify(challenges, answers)) {
                        dismiss()
                        onTemporaryUnlock(blockedPackage)
                    } else {
                        statusText.text = "Jawaban salah. Fokus ke target dulu, atau hitung ulang."
                    }
                }
            }
        }

        container.addView(logoView)
        container.addView(badge)
        container.addView(headline)
        container.addView(sub)
        container.addView(returnBtn)
        container.addView(unlockBtn)
        container.addView(challengeContainer)
        outer.addView(container)
        root.addView(outer)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            @Suppress("DEPRECATION")
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        runCatching {
            windowManager.addView(root, params)
            overlayView = root
        }
    }

    fun dismiss() {
        cooldownTimer?.cancel()
        cooldownTimer = null
        overlayView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        overlayView = null
    }
}
