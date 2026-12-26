package com.orbisvehicleconverter

import android.app.Activity
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.widget.FrameLayout
import android.content.Intent
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.ByteArrayOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var report: TextView
    private lateinit var chooseButton: Button
    private lateinit var extractButton: Button
    private lateinit var statusLabel: TextView
    private lateinit var resultsContainer: LinearLayout
    private val scanExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var selectedArchiveUri: Uri? = null
    private var soundEnabled = true
    private lateinit var contentScroll: ScrollView
    private var welcomeTone: ToneGenerator? = null
    private val uiHandler = Handler(Looper.getMainLooper())

    private val bg = Color.rgb(7, 19, 13)
    private val panel = Color.rgb(13, 34, 22)
    private val green = Color.rgb(67, 220, 119)
    private val pale = Color.rgb(190, 255, 207)
    private val muted = Color.rgb(133, 170, 145)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        soundEnabled = getSharedPreferences("wrfly_settings", MODE_PRIVATE).getBoolean("welcome_sound", true)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(28))
            setBackgroundColor(Color.TRANSPARENT)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val brand = TextView(this).apply {
            text = "■  WRFLY TOOLS  ■"
            textSize = 12f
            letterSpacing = 0.16f
            typeface = Typeface.MONOSPACE
            setTextColor(green)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(12))
        }
        page.addView(brand)

        val hero = card()
        hero.setPadding(dp(18), dp(22), dp(18), dp(22))
        val title = TextView(this).apply {
            text = "أداة ورفلي"
            textSize = 29f
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            setTextColor(pale)
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "مركز تجهيز وفحص مودات المركبات"
            textSize = 14f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(14))
        }
        val pixelTag = TextView(this).apply {
            text = "◆  PIXEL GARAGE  ◆"
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(green)
            gravity = Gravity.CENTER
        }
        hero.addView(pixelMark(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(82)))
        hero.addView(title)
        hero.addView(subtitle)
        hero.addView(pixelTag)
        page.addView(hero, matchWidth())

        val section = TextView(this).apply {
            text = "ابدأ من هنا"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pale)
            setPadding(0, dp(24), 0, dp(10))
        }
        page.addView(section)

        val actions = card()
        actions.setPadding(dp(14), dp(14), dp(14), dp(14))
        val chooseCaption = TextView(this).apply {
            text = "01  /  اختيار ملف السيارة"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(muted)
            setPadding(0, 0, 0, dp(8))
        }
        chooseButton = pixelButton("اختيار ملف ZIP / RAR / 7Z  ＋", true).apply {
            setOnClickListener { openPicker() }
        }
        val extractCaption = TextView(this).apply {
            text = "02  /  استخراج الملفات"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(muted)
            setPadding(0, dp(16), 0, dp(8))
        }
        extractButton = pixelButton("فك الضغط والبحث عن السيارة", false).apply {
            isEnabled = false
            setOnClickListener { chooseExtractionFolder() }
        }
        actions.addView(chooseCaption)
        actions.addView(chooseButton, matchWidth())
        actions.addView(extractCaption)
        actions.addView(extractButton, matchWidth())
        page.addView(actions, matchWidth())

        val statusHeader = TextView(this).apply {
            text = "حالة العملية"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pale)
            setPadding(0, dp(22), 0, dp(10))
        }
        page.addView(statusHeader)

        val statusCard = card()
        statusCard.setPadding(dp(14), dp(14), dp(14), dp(14))
        statusLabel = TextView(this).apply {
            text = "●  جاهز لاستقبال ملف"
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setTextColor(green)
        }
        report = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setTextColor(pale)
            setTextIsSelectable(true)
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            setPadding(0, dp(12), 0, 0)
            text = "اختر ملف ZIP أو RAR أو 7Z لفحص محتوياته.\n\nالمحرك المستهدف: ${OrbxEngineProfile.V1_4.label}\nإصدار اللعبة: 1.56 مدعوم حسب وصف Orbx v1.4.\n\nالفحص والاستخراج الآمن متاحان.\nتحويل ملفات الموديل والخامات وتجهيز DLC ما زال قيد التطوير."
        }
        statusCard.addView(statusLabel)
        resultsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        statusCard.addView(resultsContainer)
        statusCard.addView(report)
        page.addView(statusCard, matchWidth())

        val quickAccess = card().apply {
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        quickAccess.addView(TextView(this).apply {
            text = "لوحة الوصول السريع"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pale)
            setPadding(0, 0, 0, dp(10))
        })
        val importShortcut = pixelButton("＋  استيراد مركبة", true).apply {
            setOnClickListener { openPicker() }
        }
        val reportShortcut = pixelButton("▤  عرض حالة الفحص", false).apply {
            setOnClickListener { contentScroll.smoothScrollTo(0, statusCard.top) }
        }
        val soundShortcut = pixelButton(
            if (soundEnabled) "♫  صوت الترحيب: يعمل" else "♪  صوت الترحيب: مكتوم",
            false
        ).apply {
            setOnClickListener {
                soundEnabled = !soundEnabled
                getSharedPreferences("wrfly_settings", MODE_PRIVATE)
                    .edit().putBoolean("welcome_sound", soundEnabled).apply()
                text = if (soundEnabled) "♫  صوت الترحيب: يعمل" else "♪  صوت الترحيب: مكتوم"
                if (soundEnabled) playWelcomeSound()
            }
        }
        quickAccess.addView(importShortcut, matchWidth())
        quickAccess.addView(reportShortcut, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })
        quickAccess.addView(soundShortcut, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })
        page.addView(quickAccess, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(18) })

        val footer = TextView(this).apply {
            text = "WRFLY  •  BUILD 0.2  •  GREEN PIXEL EDITION"
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(22), 0, 0)
        }
        page.addView(footer)

        val content = ScrollView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isFillViewport = true
            addView(page)
        }
        contentScroll = content

        val root = FrameLayout(this).apply {
            setBackgroundColor(bg)
            addView(PixelBackdrop(this@MainActivity), FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
            addView(content, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }
        setContentView(root)
        showWelcomeAnimation(root)
        if (soundEnabled) playWelcomeSound()
    }


    private fun showWelcomeAnimation(root: FrameLayout) {
        val splash = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(bg)
            alpha = 0f
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            addView(pixelMark(), LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(112)
            ))
            addView(TextView(this@MainActivity).apply {
                text = "أداة ورفلي"
                textSize = 30f
                typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
                setTextColor(pale)
                gravity = Gravity.CENTER
                setPadding(0, dp(12), 0, dp(8))
            })
            addView(TextView(this@MainActivity).apply {
                text = "PIXEL GARAGE  •  WRFLY"
                textSize = 11f
                letterSpacing = 0.18f
                typeface = Typeface.MONOSPACE
                setTextColor(green)
                gravity = Gravity.CENTER
            })
            addView(TextView(this@MainActivity).apply {
                text = "جاري تجهيز المرآب..."
                textSize = 12f
                setTextColor(muted)
                gravity = Gravity.CENTER
                setPadding(0, dp(22), 0, 0)
            })
            addView(Button(this@MainActivity).apply {
                text = if (soundEnabled) "♫  الصوت يعمل — اضغط للكتم" else "♪  الصوت مكتوم — اضغط للتشغيل"
                textSize = 12f
                isAllCaps = false
                setTextColor(pale)
                background = shape(Color.rgb(22, 54, 34), green, 2)
                setPadding(dp(16), dp(8), dp(16), dp(8))
                setOnClickListener {
                    soundEnabled = !soundEnabled
                    getSharedPreferences("wrfly_settings", MODE_PRIVATE).edit().putBoolean("welcome_sound", soundEnabled).apply()
                    text = if (soundEnabled) "♫  الصوت يعمل — اضغط للكتم" else "♪  الصوت مكتوم — اضغط للتشغيل"
                    if (soundEnabled) playWelcomeSound()
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).apply {
                topMargin = dp(24)
                gravity = Gravity.CENTER
            })
        }
        root.addView(splash, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        splash.translationY = dp(16).toFloat()
        splash.scaleX = 0.94f
        splash.scaleY = 0.94f
        splash.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(360L)
            .withEndAction {
                root.postDelayed({
                    splash.animate()
                        .alpha(0f)
                        .translationY(-dp(8).toFloat())
                        .setDuration(220L)
                        .setListener(object : AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: Animator) {
                                root.removeView(splash)
                            }
                        })
                        .start()
                }, 520L)
            }
            .start()
    }

    private fun playWelcomeSound() {
        try {
            welcomeTone?.release()
            welcomeTone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
            welcomeTone?.startTone(ToneGenerator.TONE_PROP_ACK, 180)
            uiHandler.postDelayed({
                if (soundEnabled && !isFinishing && !isDestroyed) {
                    welcomeTone?.startTone(ToneGenerator.TONE_PROP_BEEP, 140)
                }
                uiHandler.postDelayed({
                    welcomeTone?.release()
                    welcomeTone = null
                }, 220L)
            }, 210L)
        } catch (_: RuntimeException) {
            welcomeTone?.release()
            welcomeTone = null
        }
    }

    /** Animated pixel-art garage backdrop with drifting particles and a moving scan beam. */
    private inner class PixelBackdrop(context: android.content.Context) : View(context) {
        private var phase = 0f
        private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 62, 37)
            strokeWidth = dp(1).toFloat()
        }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pixelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 11000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
        }
        private val particles = Array(22) { i ->
            floatArrayOf(((i * 47) % 101) / 100f, ((i * 73 + 19) % 97) / 100f, 1f + (i % 3))
        }

        init { animator.start() }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            backgroundPaint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(Color.rgb(4, 14, 9), Color.rgb(8, 29, 17), Color.rgb(3, 12, 8)),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, backgroundPaint)
            backgroundPaint.shader = null

            val step = dp(28).toFloat()
            val offset = phase * step
            var x = -step + offset
            while (x < w + step) {
                canvas.drawLine(x, 0f, x, h, gridPaint)
                x += step
            }
            var y = -step + offset
            while (y < h + step) {
                canvas.drawLine(0f, y, w, y, gridPaint)
                y += step
            }

            // Soft moving green glow behind the interface.
            val glowX = w * (0.18f + 0.64f * phase)
            val glowY = h * (0.22f + 0.12f * kotlin.math.sin(phase * Math.PI * 2).toFloat())
            glowPaint.shader = android.graphics.RadialGradient(
                glowX, glowY, dp(190).toFloat(),
                intArrayOf(Color.argb(42, 42, 220, 105), Color.argb(0, 20, 110, 55)),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(glowX, glowY, dp(190).toFloat(), glowPaint)
            glowPaint.shader = null

            // Tiny pixel particles drift upward at different speeds.
            particles.forEachIndexed { index, p ->
                val px = p[0] * w + kotlin.math.sin((phase * 6.28f + index) * 1.7f) * dp(12)
                val py = ((p[1] - phase * (0.18f + (index % 4) * 0.035f) + 1.2f) % 1f) * h
                val alpha = (65 + 70 * (0.5 + 0.5 * kotlin.math.sin(phase * 6.28f + index))).toInt()
                pixelPaint.color = Color.argb(alpha, 70, 230, 125)
                val size = dp(p[2].toInt() + 1).toFloat()
                canvas.drawRect(px, py, px + size, py + size, pixelPaint)
            }

            // A thin scan beam travels through the garage background.
            val beamY = (phase * 1.35f % 1.2f) * h - h * 0.1f
            beamPaint.shader = LinearGradient(
                0f, beamY - dp(18), 0f, beamY + dp(18),
                intArrayOf(Color.TRANSPARENT, Color.argb(34, 67, 220, 119), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, beamY - dp(18), w, beamY + dp(18), beamPaint)
            beamPaint.shader = null
        }

        override fun onDetachedFromWindow() {
            animator.cancel()
            super.onDetachedFromWindow()
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            if (!animator.isStarted) animator.start()
        }
    }

    private fun pixelMark(): View = object : View(this) {
        private val pixelPaint = Paint().apply { style = Paint.Style.FILL }
        private val pixels = arrayOf(
            "......................",
            "..........GG..........",
            ".......GGGGGGGG.......",
            ".....GGGGGGGGGGGG.....",
            "...BBBBBBBBBBBBBBBB...",
            "..BBBBBBBBBBBBBBBBBB..",
            "..BBBBBBBBBBBBBBBBBB..",
            "....BBBBBBBBBBBBBB....",
            ".....WW........WW.....",
            "....WWWW......WWWW...."
        )

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val unit = dp(6).toFloat()
            val totalWidth = pixels.maxOf { it.length } * unit
            val totalHeight = pixels.size * unit
            val left = (width - totalWidth) / 2f
            val top = (height - totalHeight) / 2f
            pixels.forEachIndexed { row, line ->
                line.forEachIndexed { col, pixel ->
                    pixelPaint.color = when (pixel) {
                        'B' -> green
                        'G' -> pale
                        'W' -> Color.rgb(5, 13, 9)
                        else -> Color.TRANSPARENT
                    }
                    if (pixel != '.') {
                        val x = left + col * unit
                        val y = top + row * unit
                        canvas.drawRect(x, y, x + unit - 1f, y + unit - 1f, pixelPaint)
                    }
                }
            }
        }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(panel)
            setCornerRadius(0f)
            setStroke(dp(1), Color.rgb(35, 91, 55))
        }
        elevation = dp(3).toFloat()
    }

    private fun renderVehicleCards(groups: List<VehicleAssetDiscovery.VehicleGroup>) {
        resultsContainer.removeAllViews()
        if (groups.isEmpty()) {
            resultsContainer.visibility = View.GONE
            return
        }
        resultsContainer.visibility = View.VISIBLE
        val heading = TextView(this).apply {
            text = "المركبات التي عثرنا عليها  •  ${groups.size}"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pale)
            setPadding(0, dp(16), 0, dp(10))
        }
        resultsContainer.addView(heading)

        groups.take(40).forEachIndexed { index, group ->
            val assessment = VehiclePackageAssessment.evaluate(group)
            val item = card().apply {
                setPadding(dp(14), dp(14), dp(14), dp(14))
                background = shape(Color.rgb(10, 29, 19), Color.rgb(48, 125, 75), 1)
            }
            val name = TextView(this).apply {
                text = "▣  ${group.key.substringAfterLast('/').ifBlank { "مركبة ${index + 1}" }}"
                textSize = 16f
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                setTextColor(pale)
            }
            val state = TextView(this).apply {
                text = assessment.label
                textSize = 12f
                setTextColor(if (assessment.hasModel && assessment.hasTexture) green else Color.rgb(242, 194, 91))
                setPadding(0, dp(7), 0, dp(10))
            }
            item.addView(name)
            item.addView(state)
            item.addView(metricLine("الموديلات", group.models.size, "الخامات", group.textures.size))
            item.addView(metricLine("البيانات", group.metadata.size, "ملفات مساعدة", group.supporting.size))
            val stage = TextView(this).apply {
                text = "مرحلة العمل: ${assessment.conversionStage}"
                textSize = 11f
                setTextColor(muted)
                setPadding(0, dp(10), 0, dp(4))
            }
            item.addView(stage)
            val compatibility = TextView(this).apply {
                text = "حزمة Orbx: غير جاهزة — التحويل وإعادة بناء الموارد لم يُنفّذا بعد"
                textSize = 11f
                setTextColor(Color.rgb(242, 194, 91))
                setPadding(0, dp(4), 0, 0)
            }
            item.addView(compatibility)
            val files = (group.models + group.textures).take(6)
            if (files.isNotEmpty()) {
                val preview = TextView(this).apply {
                    text = files.joinToString("\\n") { "•  ${it.substringAfterLast('/')}" } +
                        if (group.models.size + group.textures.size > files.size) "\\n… وملفات أخرى" else ""
                    textSize = 10f
                    typeface = Typeface.MONOSPACE
                    setTextColor(muted)
                    setPadding(0, dp(10), 0, 0)
                }
                item.addView(preview)
            }
            resultsContainer.addView(item, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) })
        }
    }

    private fun metricLine(leftLabel: String, leftValue: Int, rightLabel: String, rightValue: Int): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val left = TextView(this@MainActivity).apply {
                text = "$leftLabel  $leftValue"
                textSize = 12f
                typeface = Typeface.MONOSPACE
                setTextColor(green)
            }
            val right = TextView(this@MainActivity).apply {
                text = "$rightLabel  $rightValue"
                textSize = 12f
                typeface = Typeface.MONOSPACE
                setTextColor(green)
                gravity = Gravity.END
            }
            addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            setPadding(0, dp(5), 0, dp(5))
        }
    }

    private fun pixelButton(label: String, primary: Boolean): Button = Button(this).apply {
        text = label
        textSize = 14f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        isAllCaps = false
        setTextColor(if (primary) bg else pale)
        background = shape(if (primary) green else Color.rgb(22, 54, 34), if (primary) pale else green, 2)
        minHeight = dp(56)
        stateListAnimator = null
        letterSpacing = 0.025f
        setPadding(dp(12), dp(8), dp(12), dp(8))
    }

    private fun shape(color: Int, stroke: Int, width: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = 0f
            setStroke(dp(width), stroke)
        }

    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun openPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_PICK_FILE)
    }

    private fun chooseExtractionFolder() {
        if (selectedArchiveUri == null) return
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        startActivityForResult(intent, REQUEST_PICK_FOLDER)
    }

    @Deprecated("Uses Android's Storage Access Framework for broad device compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data!!
        when (requestCode) {
            REQUEST_PICK_FILE -> {
                selectedArchiveUri = if (displayName(uri).substringAfterLast('.', "").lowercase() in setOf("zip", "rar", "7z")) uri else null
                extractButton.isEnabled = selectedArchiveUri != null
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: SecurityException) {
                    // Some document providers grant only a temporary read permission.
                }
                inspect(uri)
            }
            REQUEST_PICK_FOLDER -> {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    // The current activity grant remains usable for this extraction.
                }
                extractSelectedZip(uri)
            }
        }
    }

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index) ?: "selected file"
            }
        }
        return uri.lastPathSegment ?: "selected file"
    }

    private fun setBusy(busy: Boolean) {
        chooseButton.isEnabled = !busy
        extractButton.isEnabled = !busy && selectedArchiveUri != null
        statusLabel.text = if (busy) "◌  جارٍ العمل..." else "●  جاهز"
        statusLabel.setTextColor(if (busy) pale else green)
    }

    private fun inspect(uri: Uri) {
        val name = displayName(uri)
        setBusy(true)
        report.text = "جارٍ فحص $name ..."
        scanExecutor.execute {
            val result = try {
                inspectSelectedFile(uri, name)
            } catch (e: Exception) {
                "فشل الفحص: ${e.message ?: e.javaClass.simpleName}"
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    report.text = result
                    renderVehicleCards(discoveredGroups)
                    setBusy(false)
                }
            }
        }
    }

    private fun extractSelectedZip(folderUri: Uri) {
        val zipUri = selectedArchiveUri ?: return
        val name = displayName(zipUri)
        setBusy(true)
        report.text = "جارٍ استخراج $name إلى المجلد المحدد..."
        scanExecutor.execute {
            var discoveredGroups: List<VehicleAssetDiscovery.VehicleGroup> = emptyList()
            val result = try {
                val input = contentResolver.openInputStream(zipUri)
                    ?: throw IllegalArgumentException("Could not open the selected ZIP archive.")
                input.use {
                    val extension = name.substringAfterLast('.', "").lowercase()
                    val extracted = if (extension == "zip") {
                        SafVehicleArchiveExtractor.extract(this, it, folderUri)
                    } else {
                        ExternalArchiveExtractor.extract(this, it, extension, folderUri)
                    }
                    buildString {
                        appendLine("تم استخراج الأرشيف بنجاح")
                        appendLine("الملفات: ${extracted.fileCount}")
                        appendLine("المجلدات: ${extracted.directoryCount}")
                        appendLine("الحجم بعد الاستخراج: ${extracted.expandedBytes} bytes")
                        appendLine()
                        val discovery = VehicleAssetDiscovery.discover(extracted.extractedFiles)
                        discoveredGroups = discovery.groups
                        appendLine("اكتمل فك الضغط والبحث التلقائي عن ملفات السيارة")
                        appendLine("الملفات المستخرجة: ${extracted.fileCount}")
                        appendLine("المجلدات: ${extracted.directoryCount}")
                        appendLine("الحجم بعد الاستخراج: ${extracted.expandedBytes} bytes")
                        appendLine()
                        appendLine("مجموعات المركبات المكتشفة: ${discovery.groups.size}")
                        discovery.groups.take(40).forEach { group ->
                            appendLine()
                            val assessment = VehiclePackageAssessment.evaluate(group)
                            appendLine("المجموعة: ${group.key}")
                            appendLine("  التقييم: ${assessment.label}")
                            appendLine("  مرحلة المعالجة: ${assessment.conversionStage}")
                            appendLine("  إنشاء حزمة Orbx: ${if (assessment.canBuildOrbxPackage) "متاح" else "غير متاح بعد"}")
                            appendLine("  ملفات الموديل: ${group.models.size}")
                            group.models.take(12).forEach { appendLine("    $it") }
                            appendLine("  ملفات الخامات: ${group.textures.size}")
                            group.textures.take(12).forEach { appendLine("    $it") }
                            appendLine("  ملفات البيانات: ${group.metadata.size}")
                            group.metadata.take(8).forEach { appendLine("    $it") }
                            appendLine("  ملفات مساعدة: ${group.supporting.size}")
                            group.supporting.take(8).forEach { appendLine("    $it") }
                            assessment.recommendations.forEach { appendLine("  الخطوة التالية: $it") }
                        }
                        if (discovery.nestedArchives.isNotEmpty()) {
                            appendLine()
                            appendLine("أرشيفات داخلية لم يتم فكها تلقائياً: ${discovery.nestedArchives.size}")
                            discovery.nestedArchives.take(20).forEach { appendLine("  $it") }
                        }
                        if (discovery.ungrouped.isNotEmpty()) {
                            appendLine()
                            appendLine("ملفات أخرى: ${discovery.ungrouped.size}")
                            discovery.ungrouped.take(30).forEach { appendLine("  $it") }
                        }
                        appendLine()
                        appendLine("تم الاكتشاف والتجميع.")
                        append(inspectExtractedAssets(folderUri, extracted.extractedFiles))
                        appendLine()
                        appendLine("المحرك المستهدف: ${OrbxEngineProfile.V1_4.label}")
                        appendLine("توافق إصدار اللعبة 1.56: ${OrbxEngineProfile.V1_4.supportsGameUpdate("1.56")}")
                        appendLine("أنواع الملفات التي يذكر وصف المحرك تحميلها: ${OrbxEngineProfile.V1_4.loadableExtensions.joinToString()}")
                        appendLine("ملاحظة: Orbx يحمّل حزم RPF/DLC RPF وملفات إعدادات محددة؛ هذا لا يعني أن ملفات YFT/YTD الخام صارت متوافقة تلقائياً.")
                        append("هذه نتيجة اكتشاف وتقييم فقط؛ التحويل الفعلي للموديل والخامات وبناء حزمة DLC متوافقة ما زال قيد التطوير.")
                    }
                }
            } catch (e: Exception) {
                "فشل الاستخراج: ${e.message ?: e.javaClass.simpleName}"
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    report.text = result
                    setBusy(false)
                }
            }
        }
    }


    /**
     * Reads a small, bounded sample of extracted game resources through SAF and
     * runs the existing read-only parsers. This is inspection, not conversion.
     */
    private fun inspectExtractedAssets(folderUri: Uri, paths: List<String>): String {
        val candidates = paths.filter {
            it.substringAfterLast('.', "").lowercase() in setOf("yft", "ytd", "ydr", "ydd", "ybn", "otd")
        }.take(12)
        if (candidates.isEmpty()) return "\nلم يتم العثور على ملفات موارد قابلة للفحص البنيوي."

        return buildString {
            appendLine()
            appendLine()
            appendLine("فحص بنية عينات ملفات المركبات (قراءة فقط)")
            var totalRead = 0L
            var inspected = 0
            for (path in candidates) {
                if (totalRead >= 64L * 1024 * 1024) {
                    appendLine("اكتملت عينة الفحص المحدودة؛ بقية الملفات مستوردة دون فحص كامل.")
                    break
                }
                val uri = findExtractedDocument(folderUri, path)
                if (uri == null) {
                    appendLine()
                    appendLine(path)
                    appendLine("  تعذر العثور على الملف داخل المجلد المحدد.")
                    continue
                }
                try {
                    val output = ByteArrayOutputStream()
                    var fileBytes = 0L
                    contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            fileBytes += count
                            if (fileBytes > 8L * 1024 * 1024 || totalRead + fileBytes > 24L * 1024 * 1024) break
                            output.write(buffer, 0, count)
                        }
                    } ?: throw IllegalArgumentException("تعذر فتح الملف.")
                    totalRead += fileBytes
                    appendLine()
                    appendLine("$path (${fileBytes} bytes)")
                    appendLine(AssetInspector.inspect(output.toByteArray(), path).take(1600))
                    inspected++
                } catch (failure: Exception) {
                    appendLine()
                    appendLine(path)
                    appendLine("  تعذر فحص البنية: ${failure.message ?: failure.javaClass.simpleName}")
                }
            }
            appendLine()
            appendLine("ملفات موارد فُحصت بنيوياً: $inspected من أصل ${candidates.size} مرشحة.")
            appendLine("حجم الاستيراد غير مقيّد بحد العينة؛ هذا الفحص لا يحوّل ملفات PC إلى موارد PS4.")
        }
    }

    private fun findExtractedDocument(treeUri: Uri, relativePath: String): Uri? {
        var parentId = DocumentsContract.getTreeDocumentId(treeUri)
        val segments = relativePath.replace('\\', '/').split('/').filter { it.isNotEmpty() }
        for (segment in segments) {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
            var foundId: String? = null
            contentResolver.query(
                childrenUri,
                arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndex(Document.COLUMN_DOCUMENT_ID)
                val nameColumn = cursor.getColumnIndex(Document.COLUMN_DISPLAY_NAME)
                if (idColumn >= 0 && nameColumn >= 0) {
                    while (cursor.moveToNext()) {
                        if (cursor.getString(nameColumn) == segment) {
                            foundId = cursor.getString(idColumn)
                            break
                        }
                    }
                }
            }
            parentId = foundId ?: return null
        }
        return DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
    }

    private fun inspectSelectedFile(uri: Uri, name: String): String {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "zip" -> contentResolver.openInputStream(uri)?.use {
                VehicleArchiveInspector.inspectZip(it).format()
            } ?: "Could not open the selected ZIP archive."

            "rar", "7z" ->
                "تم التعرف على أرشيف .${name.substringAfterLast('.', "").lowercase()}\nيمكنك فك ضغطه والبحث عن ملفات السيارة.\nلا يوجد حد حجم ثابت للأرشيف أو ملفات السيارة؛ يعتمد الاستخراج على المساحة المتوفرة بالجهاز."

            else -> contentResolver.openInputStream(uri)?.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > 4 * 1024 * 1024) {
                        return "تم إيقاف قراءة العينة عند 4 MiB لحماية الذاكرة؛ الملف لم يُرفض بسبب حجمه."
                    }
                    output.write(buffer, 0, read)
                }
                "File: $name\n\n" + AssetInspector.inspect(output.toByteArray(), name)
            } ?: "Could not open the selected file."
        }
    }

    override fun onDestroy() {
        uiHandler.removeCallbacksAndMessages(null)
        welcomeTone?.release()
        welcomeTone = null
        scanExecutor.shutdownNow()
        super.onDestroy()
    }

    private companion object {
        const val REQUEST_PICK_FILE = 1001
        const val REQUEST_PICK_FOLDER = 1002
    }
}
