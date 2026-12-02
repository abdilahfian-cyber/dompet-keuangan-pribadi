package com.dompet.keuangan

import android.animation.ValueAnimator
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.text.method.DigitsKeyListener
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.media.ExifInterface
import android.net.Uri
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewOutlineProvider
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.io.File
import java.util.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : android.app.Activity() {
    private class Tx(val out: Boolean, val amount: Long, val cat: String, val note: String, val time: Long)
    private class Mo(val label: String, val inc: Long, val out: Long)

    private lateinit var container: FrameLayout
    private var current: View? = null
    private var onDashboard = true
    private val ease = DecelerateInterpolator(1.5f)
    private val prefs by lazy { getSharedPreferences("dompet", Context.MODE_PRIVATE) }
    private val txs = ArrayList<Tx>()
    private val dateFmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id","ID"))
    private val palette = intArrayOf(
        Color.rgb(37,99,235), Color.rgb(249,115,22), Color.rgb(22,163,74), Color.rgb(147,51,234),
        Color.rgb(219,39,119), Color.rgb(13,148,136), Color.rgb(202,138,4), Color.rgb(100,116,139)
    )
    private var judul = "Dompet"
    // filter periode laporan: 0 hari, 1 bulan, 2 tahun, 3 rentang, 4 semua
    private var repMode = 1
    private val repCal: Calendar = Calendar.getInstance()
    private var repFrom = System.currentTimeMillis()
    private var repTo = System.currentTimeMillis()
    private var skipStagger = false
    private val budgetAmt = LinkedHashMap<String, Long>()
    private val budgetOn = HashSet<String>()
    private val rpFmt = NumberFormat.getInstance(Locale("id","ID"))
    private val dShort = SimpleDateFormat("d MMM yyyy", Locale("id","ID"))
    private val dDay = SimpleDateFormat("d MMM", Locale("id","ID"))
    private val monShort = SimpleDateFormat("MMM", Locale("id","ID"))
    private val idMonths = arrayOf("Januari","Februari","Maret","April","Mei","Juni","Juli","Agustus","September","Oktober","November","Desember")
    private class Bk(val label: String, val from: Long, val to: Long)
    private class BStat(val cat: String, val budget: Long, val spent: Long)
    private class Snap(val fl: List<Tx>, val pin: Long, val pout: Long, val spent: LinkedHashMap<String, Long>, val scale: Double, val stats: List<BStat>)
    private val dAmt = LinkedHashMap<String, Long>()
    private val dOn = HashSet<String>()
    private var dirty = false
    private var budgetRoot: View? = null
    private val aliases = mapOf(
        "makanan" to "Makanan & minuman", "makan" to "Makanan & minuman", "minuman" to "Makanan & minuman",
        "makanan dan minuman" to "Makanan & minuman",
        "transport" to "Transportasi", "servis" to "Servis kendaraan", "service" to "Servis kendaraan",
        "tagihan" to "Tagihan & kewajiban", "kewajiban" to "Tagihan & kewajiban", "tagihan dan kewajiban" to "Tagihan & kewajiban",
        "tabungan" to "Tabungan & investasi", "investasi" to "Tabungan & investasi", "donasi" to "Sosial & donasi",
        "sedekah" to "Sosial & donasi", "pribadi" to "Kebutuhan pribadi", "rumah" to "Rumah tangga"
    )
    private var bgBitmap: Bitmap? = null
    private lateinit var aurora: AuroraView
    private val moneyFmt = NumberFormat.getCurrencyInstance(Locale("id","ID"))
    private val updFmt = SimpleDateFormat("EEEE, d MMMM yyyy • HH:mm", Locale("id","ID"))
    private val clockTimeFmt = SimpleDateFormat("HH:mm:ss", Locale("id","ID"))
    private val clockDateFmt = SimpleDateFormat("EEE, d MMM yyyy", Locale("id","ID"))
    private val clockHandler = Handler(Looper.getMainLooper())
    private var clockTime: TextView? = null
    private var clockDate: TextView? = null
    private val tick = object : Runnable {
        override fun run() {
            val t = clockTime ?: return
            val d = clockDate ?: return
            if (!onDashboard) return
            val now = Date()
            t.text = clockTimeFmt.format(now)
            d.text = clockDateFmt.format(now)
            clockHandler.postDelayed(this, 1000)
        }
    }
    private var saldo = 0L
    private var masuk = 0L
    private var keluar = 0L

    private fun money(v: Long): String =
        moneyFmt.format(v).replace(",00","")

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun ico(v: TextView, res: Int) {
        v.setCompoundDrawablesRelativeWithIntrinsicBounds(res, 0, 0, 0)
        v.compoundDrawablePadding = dp(10)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        load(); recalc(); loadBudget()
        val c0 = Calendar.getInstance(); c0.set(Calendar.DAY_OF_MONTH, 1); repFrom = c0.timeInMillis
        repTo = System.currentTimeMillis()
        container = FrameLayout(this)
        judul = prefs.getString("judul", "Dompet") ?: "Dompet"
        aurora = AuroraView(this)
        loadBackground()
        applyBackground()
        val windowRoot = FrameLayout(this)
        windowRoot.addView(aurora, FrameLayout.LayoutParams(-1, -1))
        windowRoot.addView(container, FrameLayout.LayoutParams(-1, -1))
        setContentView(windowRoot)
        showDashboard(animate = false)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (current != null && current === budgetRoot) leaveBudget()
        else if (!onDashboard) showDashboard(forward = false)
        else super.onBackPressed()
    }

    override fun onPause() {
        clockHandler.removeCallbacks(tick)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (onDashboard && clockTime != null) {
            clockHandler.removeCallbacks(tick)
            clockHandler.post(tick)
        }
    }

    // ---------- Data: riwayat transaksi disimpan sebagai JSON di SharedPreferences ----------
    private fun load() {
        val s = prefs.getString("tx", null)
        if (s != null) {
            val a = JSONArray(s)
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                txs.add(Tx(o.getBoolean("o"), o.getLong("a"), normCat(o.getBoolean("o"), o.getString("c")), o.optString("n", ""), o.getLong("t")))
            }
        } else { // migrasi dari versi lama yang hanya menyimpan 3 total
            val now = System.currentTimeMillis()
            val m = prefs.getLong("masuk", 0); val k = prefs.getLong("keluar", 0)
            if (m > 0) txs.add(Tx(false, m, "Saldo awal", "Migrasi data lama", now))
            if (k > 0) txs.add(Tx(true, k, "Pengeluaran lainnya", "Migrasi data lama", now))
            persist()
        }
    }

    private fun persist() {
        val a = JSONArray()
        for (t in txs) a.put(JSONObject().put("o", t.out).put("a", t.amount).put("c", t.cat).put("n", t.note).put("t", t.time))
        prefs.edit().putString("tx", a.toString()).putLong("upd", System.currentTimeMillis()).apply()
    }

    private fun recalc() {
        masuk = 0; keluar = 0
        for (t in txs) if (t.out) keluar += t.amount else masuk += t.amount
        saldo = masuk - keluar
    }

    // ---------- Transisi antar layar: geser + zoom + putar 3D halus (hanya properti transform/alpha) ----------
    private fun show(next: View, forward: Boolean, animate: Boolean) {
        while (container.childCount > 1) container.removeViewAt(0)
        val old = current
        current = next
        container.addView(next)
        if (!animate || old == null) {
            old?.let { container.removeView(it) }
            return
        }
        val dir = if (forward) 1f else -1f
        val shift = resources.displayMetrics.widthPixels * 0.3f * dir
        val cd = 12000f * resources.displayMetrics.density
        next.cameraDistance = cd; old.cameraDistance = cd
        next.translationX = shift; next.rotationY = -16f * dir
        next.scaleX = 0.92f; next.scaleY = 0.92f; next.alpha = 0f
        old.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        next.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        old.animate().translationX(-shift).rotationY(16f * dir).scaleX(0.92f).scaleY(0.92f).alpha(0f)
            .setDuration(320).setInterpolator(ease)
            .withEndAction { container.removeView(old); old.setLayerType(View.LAYER_TYPE_NONE, null) }
            .start()
        next.animate().translationX(0f).rotationY(0f).scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(320).setInterpolator(ease)
            .withEndAction { next.setLayerType(View.LAYER_TYPE_NONE, null) }
            .start()
    }

    private fun tv(text:String, size:Float=16f, bold:Boolean=false): TextView {
        val t=TextView(this); t.text=text; t.textSize=size
        t.setTextColor(Color.rgb(20,30,45)); t.setPadding(0,8,0,8)
        if(bold) t.setTypeface(null,1)
        return t
    }

    private fun page(): LinearLayout {
        val root=LinearLayout(this); root.orientation=LinearLayout.VERTICAL
        root.setPadding(dp(16), dp(24), dp(16), dp(24))
        return root
    }

    private fun scrolled(root: View): ScrollView {
        val s = ScrollView(this)
        s.isFillViewport = true
        s.addView(root)
        if (root is LinearLayout && !skipStagger) {
            for (i in 0 until root.childCount) {
                val ch = root.getChildAt(i)
                ch.alpha = 0f; ch.translationY = dp(30).toFloat()
                ch.animate().alpha(1f).translationY(0f).setStartDelay(140L + minOf(i, 8) * 55L)
                    .setDuration(380).setInterpolator(ease).start()
            }
        }
        return s
    }

    private fun bg(c1: Int, c2: Int, r: Int): GradientDrawable {
        val g = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2))
        g.cornerRadius = dp(r).toFloat()
        return g
    }

    private fun bg3(a: Int, b: Int, c: Int, r: Int): GradientDrawable {
        val g = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(a, b, c))
        g.cornerRadius = dp(r).toFloat()
        return g
    }

    private fun solid(c: Int, r: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(c); g.cornerRadius = dp(r).toFloat()
        return g
    }

    private fun glass(r: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(Color.argb(228, 255, 255, 255))
        g.setStroke(dp(1), Color.argb(200, 226, 232, 240))
        g.cornerRadius = dp(r).toFloat()
        return g
    }

    private fun mlp(): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(-1, -2)
        p.topMargin = dp(8); p.bottomMargin = dp(8)
        return p
    }

    private fun styleBtn(b: Button) {
        b.transformationMethod = null
        b.textSize = 16f
        b.setTextColor(Color.rgb(30,41,59))
        b.setPadding(dp(18), dp(14), dp(18), dp(14))
        b.background = glass(20)
        b.elevation = dp(3).toFloat()
    }

    private fun menuBtn(text: String, icon: Int, onClick: () -> Unit): Button {
        val b = Button(this); b.text = text
        styleBtn(b); ico(b, icon)
        b.setOnClickListener { onClick() }
        make3d(b)
        return b
    }

    // Kolom menu 3D: menekan = timbul, geser mendatar = berputar bebas 360 derajat lalu kembali ke posisi depan
    private fun make3d(v: View) {
        v.elevation = dp(6).toFloat()
        v.cameraDistance = 9000f * resources.displayMetrics.density
        var sx = 0f
        var drag = false
        var base = 0f
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sx = e.rawX; drag = false; base = view.rotationY
                    view.animate().scaleX(0.97f).scaleY(0.97f).setStartDelay(0).setDuration(90)
                        .setInterpolator(DecelerateInterpolator()).start()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - sx
                    if (!drag && abs(dx) > dp(14)) { drag = true; view.parent?.requestDisallowInterceptTouchEvent(true) }
                    if (drag) view.rotationY = base + dx * 0.6f
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (drag) {
                        val target = Math.round(view.rotationY / 360f) * 360f
                        view.animate().scaleX(1f).scaleY(1f).rotationY(target).setStartDelay(0).setDuration(500)
                            .setInterpolator(OvershootInterpolator(1.1f)).withEndAction { view.rotationY = 0f }.start()
                    } else {
                        view.animate().scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(120)
                            .setInterpolator(DecelerateInterpolator()).start()
                        if (e.actionMasked == MotionEvent.ACTION_UP) view.performClick()
                    }
                }
            }
            true
        }
    }

    // ---------- Dashboard ----------
    private fun greeting(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when {
            h < 11 -> "Selamat pagi"
            h < 15 -> "Selamat siang"
            h < 18 -> "Selamat sore"
            else -> "Selamat malam"
        }
    }

    private fun lastUpdate(): String {
        var t = prefs.getLong("upd", 0L)
        if (t == 0L) for (x in txs) if (x.time > t) t = x.time
        return if (t == 0L) "Belum ada data" else updFmt.format(Date(t))
    }

    // Angka naik perlahan dari 0 ke nilai akhir
    private fun countUp(t: TextView, target: Long, fmt: (Long) -> String) {
        t.text = fmt(0)
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 900; a.startDelay = 250; a.interpolator = DecelerateInterpolator(2f)
        a.addUpdateListener { t.text = fmt((target * (it.animatedValue as Float)).toLong()) }
        a.start()
    }

    // Titik berdenyut lembut (berhenti otomatis saat view dilepas)
    private fun pulse(v: View) {
        val a = ValueAnimator.ofFloat(1f, 0.25f)
        a.duration = 1100; a.repeatMode = ValueAnimator.REVERSE; a.repeatCount = ValueAnimator.INFINITE
        a.addUpdateListener { v.alpha = it.animatedValue as Float }
        v.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(x: View) { a.start() }
            override fun onViewDetachedFromWindow(x: View) { a.cancel() }
        })
    }

    // Ubin aksi cepat: ikon berwarna di atas, label di bawah. primary = aksi utama (gradasi merek)
    private fun quickTile(label: String, icon: Int, primary: Boolean, onClick: () -> Unit): LinearLayout {
        val t = LinearLayout(this); t.orientation = LinearLayout.VERTICAL; t.gravity = Gravity.CENTER_HORIZONTAL
        t.setPadding(dp(Ds.s2), dp(Ds.s4), dp(Ds.s2), dp(Ds.s3))
        t.background = if (primary) bg3(Ds.brand, Ds.violet, Ds.accent, Ds.rMd) else glass(Ds.rMd)
        val iv = ImageView(this); iv.setImageResource(icon)
        t.addView(iv, LinearLayout.LayoutParams(dp(30), dp(30)))
        val l = tv(label, 11f, true)
        l.gravity = Gravity.CENTER; l.setTextColor(if (primary) Color.WHITE else Ds.ink)
        l.setPadding(0, dp(Ds.s2), 0, 0)
        t.addView(l)
        t.contentDescription = label
        t.setOnClickListener { onClick() }
        make3d(t)
        return t
    }

    private fun statCard(label: String, color: Int, icon: Int, value: Long): LinearLayout {
        val c = LinearLayout(this); c.orientation = LinearLayout.VERTICAL
        c.setPadding(dp(Ds.s4), dp(Ds.s4), dp(Ds.s4), dp(Ds.s4)); c.background = glass(Ds.rMd)
        val l = tv(label, 12f, true); l.setTextColor(Ds.mute); ico(l, icon)
        val v = tv("", 17f, true); v.setTextColor(color)
        countUp(v, value) { money(it) }
        c.addView(l); c.addView(v)
        make3d(c)
        return c
    }

    private fun showDashboard(forward: Boolean = false, animate: Boolean = true) {
        onDashboard = true
        val root = page()

        // 1) spanduk bendera bergerak + logo koin dolar (kiri atas) + jam real time (kanan atas)
        val flag = FlagHeader(this)
        flag.setTexts(judul, "${greeting()} • keuangan pribadi")
        flag.contentDescription = "$judul, aplikasi keuangan pribadi"
        val headWrap = FrameLayout(this)
        headWrap.addView(flag, FrameLayout.LayoutParams(-1, dp(96)))
        val clock = LinearLayout(this); clock.orientation = LinearLayout.VERTICAL
        clock.setPadding(dp(Ds.s3), dp(Ds.s2), dp(Ds.s3), dp(Ds.s2)); clock.background = glass(16)
        val ct = tv("", 16f, true); ct.gravity = Gravity.END; ct.setPadding(0, 0, 0, 0)
        val cd = tv("", 10f); cd.gravity = Gravity.END; cd.setPadding(0, 0, 0, 0); cd.setTextColor(Ds.mute)
        clock.addView(ct); clock.addView(cd)
        val cp = FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL); cp.marginEnd = dp(28)
        headWrap.addView(clock, cp)
        root.addView(headWrap, mlp())
        clockTime = ct; clockDate = cd
        clockHandler.removeCallbacks(tick)
        clockHandler.post(tick)

        // 2) kartu saldo utama: kilau bergerak + waktu update data
        val hero = ShimmerLayout(this); hero.orientation = LinearLayout.VERTICAL
        hero.setPadding(dp(Ds.s5), dp(Ds.s5), dp(Ds.s5), dp(Ds.s5))
        hero.background = bg3(Ds.deep, Ds.brand, Ds.accent, Ds.rLg)
        hero.clipToOutline = true; hero.outlineProvider = ViewOutlineProvider.BACKGROUND
        val hl = tv("TOTAL SALDO", 12f, true); hl.letterSpacing = 0.1f; hl.setTextColor(Color.argb(200, 255, 255, 255))
        val hv = tv("", 34f, true); hv.setTextColor(Color.WHITE)
        countUp(hv, saldo) { money(it) }
        val updRow = LinearLayout(this); updRow.orientation = LinearLayout.HORIZONTAL
        updRow.gravity = Gravity.CENTER_VERTICAL
        val dot = tv("●", 11f); dot.setTextColor(Color.rgb(74,222,128)); dot.setPadding(0, 0, dp(8), 0)
        pulse(dot)
        val ut = tv("Diperbarui: ${lastUpdate()}", 12f); ut.setTextColor(Color.argb(230, 255, 255, 255)); ut.setPadding(0, 0, 0, 0)
        updRow.addView(dot); updRow.addView(ut)
        hero.addView(hl); hero.addView(hv); hero.addView(updRow)
        hero.contentDescription = "Total saldo ${money(saldo)}"
        make3d(hero)
        root.addView(hero, mlp())

        // 3) aksi cepat
        val tiles = LinearLayout(this); tiles.orientation = LinearLayout.HORIZONTAL
        val tl = arrayOf(
            quickTile("Tambah", R.drawable.ic_add, true) { showTransaction() },
            quickTile("Laporan", R.drawable.ic_chart, false) { showReport() },
            quickTile("Budget", R.drawable.ic_budget, false) { showBudget() },
            quickTile("Pengaturan", R.drawable.ic_settings, false) { showSettings() }
        )
        for (t in tl) {
            val p = LinearLayout.LayoutParams(0, -2, 1f); p.setMargins(dp(4), 0, dp(4), 0)
            tiles.addView(t, p)
        }
        val tp = LinearLayout.LayoutParams(-1, -2); tp.setMargins(-dp(4), dp(8), -dp(4), dp(8))
        root.addView(tiles, tp)

        // 4) angka utama masuk dan keluar
        val grid = LinearLayout(this); grid.orientation = LinearLayout.HORIZONTAL
        val gl = LinearLayout.LayoutParams(0, -2, 1f); gl.rightMargin = dp(6)
        val gr = LinearLayout.LayoutParams(0, -2, 1f); gr.leftMargin = dp(6)
        grid.addView(statCard("Masuk", Ds.good, R.drawable.ic_in, masuk), gl)
        grid.addView(statCard("Keluar", Ds.bad, R.drawable.ic_out, keluar), gr)
        root.addView(grid, mlp())

        // 5) ringkasan dan status budget
        val sum = LinearLayout(this); sum.orientation = LinearLayout.VERTICAL
        sum.setPadding(dp(Ds.s4), dp(Ds.s3), dp(Ds.s4), dp(Ds.s3))
        sum.background = glass(Ds.rLg); sum.elevation = dp(3).toFloat()
        sum.addView(tv("Ringkasan", 19f, true))
        sum.addView(tv("Sisa yang dapat ditabung: ${money((masuk-keluar).coerceAtLeast(0))}", 16f))
        val su = tv("Terakhir diperbarui: ${lastUpdate()}", 12f); su.setTextColor(Ds.mute)
        sum.addView(su)
        val ring = RingChart(this)
        ring.setTarget(if (masuk > 0) keluar.toFloat() / masuk else 0f)
        val rp = LinearLayout.LayoutParams(dp(180), dp(180)); rp.gravity = Gravity.CENTER_HORIZONTAL; rp.topMargin = dp(8)
        sum.addView(ring, rp)
        root.addView(sum, mlp())
        root.addView(budgetGlance(snapshot(monthRange(), 1.0)), mlp())

        // 6) tindakan berisiko dibuat tidak mencolok
        val reset = tv("Reset data", 13f, true)
        reset.setTextColor(Ds.bad); reset.gravity = Gravity.CENTER
        reset.setPadding(0, dp(Ds.s4), 0, dp(Ds.s4))
        reset.setOnClickListener {
            AlertDialog.Builder(this).setMessage("Hapus semua transaksi?")
                .setPositiveButton("Hapus") { _, _ -> txs.clear(); persist(); recalc(); showDashboard() }
                .setNegativeButton("Batal", null).show()
        }
        root.addView(reset, LinearLayout.LayoutParams(-1, -2))
        show(scrolled(root), forward, animate)
    }

    // ---------- Latar belakang (foto dari galeri) ----------
    private fun loadBackground() {
        val f = File(filesDir, "bg.jpg")
        bgBitmap = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
    }

    private fun applyBackground() {
        val b = bgBitmap
        if (b != null) {
            aurora.visibility = View.GONE
            container.background = LayerDrawable(arrayOf<Drawable>(
                BitmapDrawable(resources, b), ColorDrawable(Color.argb(95, 255, 255, 255))))
        } else {
            aurora.visibility = View.VISIBLE
            container.background = null
        }
    }

    private fun resetBackground() {
        File(filesDir, "bg.jpg").delete()
        bgBitmap = null
        applyBackground()
    }

    // Foto dipotong tengah sesuai rasio layar, diputar sesuai EXIF, lalu disalin ke penyimpanan aplikasi
    private fun importBackground(uri: Uri): Boolean {
        return try {
            val opt = BitmapFactory.Options(); opt.inJustDecodeBounds = true
            contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opt) }
            val m = resources.displayMetrics
            val tw = minOf(m.widthPixels, 1080)
            val th = tw * m.heightPixels / m.widthPixels
            var sample = 1
            while (opt.outWidth / (sample * 2) >= tw && opt.outHeight / (sample * 2) >= th) sample *= 2
            val o2 = BitmapFactory.Options(); o2.inSampleSize = sample
            var bmp = contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, o2) } ?: return false
            val rot = try {
                contentResolver.openInputStream(uri).use { st ->
                    when (ExifInterface(st!!).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                }
            } catch (e: Throwable) { 0f }
            if (rot != 0f) {
                val mx = Matrix(); mx.postRotate(rot)
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, mx, true)
            }
            val ratio = tw.toFloat() / th
            var cw = bmp.width
            var ch = (cw / ratio).toInt()
            if (ch > bmp.height) { ch = bmp.height; cw = (ch * ratio).toInt() }
            val crop = Bitmap.createBitmap(bmp, (bmp.width - cw) / 2, (bmp.height - ch) / 2, cw, ch)
            val out = Bitmap.createScaledBitmap(crop, tw, th, true)
            File(filesDir, "bg.jpg").outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            bgBitmap = out
            true
        } catch (e: Throwable) {
            false
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001 && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null && importBackground(uri)) {
                applyBackground()
                Toast.makeText(this, "Latar belakang diperbarui", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Foto tidak dapat dibuka", Toast.LENGTH_SHORT).show()
            }
            showSettings(animate = false)
        }
    }

    // ---------- Pengaturan: judul dan latar belakang ----------
    private fun showSettings(forward: Boolean = true, animate: Boolean = true) {
        onDashboard = false
        val root = page()
        root.addView(tv("Pengaturan", 26f, true))

        val c1 = LinearLayout(this); c1.orientation = LinearLayout.VERTICAL
        c1.setPadding(dp(16), dp(12), dp(16), dp(12))
        c1.background = solid(Color.WHITE, 22); c1.elevation = dp(4).toFloat()
        c1.addView(tv("Judul di bagian atas", 17f, true))
        val title = EditText(this); title.setText(judul); title.hint = "Contoh: Dompet Abdilah"
        title.setSingleLine()
        c1.addView(title)
        val saveT = Button(this); saveT.text = "Simpan judul"; styleBtn(saveT); ico(saveT, R.drawable.ic_check)
        saveT.setOnClickListener {
            judul = title.text.toString().trim().ifEmpty { "Dompet" }
            prefs.edit().putString("judul", judul).apply()
            Toast.makeText(this, "Judul tersimpan", Toast.LENGTH_SHORT).show()
        }
        c1.addView(saveT, mlp())
        root.addView(c1, mlp())

        val c2 = LinearLayout(this); c2.orientation = LinearLayout.VERTICAL
        c2.setPadding(dp(16), dp(12), dp(16), dp(12))
        c2.background = solid(Color.WHITE, 22); c2.elevation = dp(4).toFloat()
        c2.addView(tv("Latar belakang", 17f, true))
        val prev = ImageView(this)
        prev.scaleType = ImageView.ScaleType.CENTER_CROP
        prev.background = bg(Color.rgb(224,242,254), Color.rgb(250,245,255), 16)
        prev.outlineProvider = ViewOutlineProvider.BACKGROUND
        prev.clipToOutline = true
        bgBitmap?.let { prev.setImageBitmap(it) }
        c2.addView(prev, LinearLayout.LayoutParams(-1, dp(150)))
        val pick = Button(this); pick.text = "Pilih foto dari galeri"; styleBtn(pick); ico(pick, R.drawable.ic_image)
        pick.setOnClickListener {
            val i = Intent(Intent.ACTION_GET_CONTENT)
            i.type = "image/*"
            i.addCategory(Intent.CATEGORY_OPENABLE)
            startActivityForResult(Intent.createChooser(i, "Pilih foto latar"), 1001)
        }
        c2.addView(pick, mlp())
        if (bgBitmap != null) {
            val clr = Button(this); clr.text = "Kembalikan latar bawaan"; styleBtn(clr); ico(clr, R.drawable.ic_trash)
            clr.setOnClickListener {
                resetBackground()
                Toast.makeText(this, "Latar bawaan dipulihkan", Toast.LENGTH_SHORT).show()
                showSettings(animate = false)
            }
            c2.addView(clr, mlp())
        }
        root.addView(c2, mlp())

        val back = Button(this); back.text = "Kembali"; ico(back, R.drawable.ic_back); styleBtn(back)
        back.setOnClickListener { showDashboard(forward = false) }
        root.addView(back, mlp())
        show(scrolled(root), forward, animate)
    }

    // ---------- Tambah transaksi ----------
    private val dateLong = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id","ID"))

    // Aturan deteksi kategori dari catatan (urutan = prioritas; yang lebih spesifik di atas)
    private val outRules = arrayOf(
        "Servis kendaraan" to arrayOf("servis","service","oli","bengkel","ganti ban","tambal ban","aki","kampas","tune up","cuci motor","cuci mobil","sparepart","spare part"),
        "Kesehatan" to arrayOf("obat","apotek","dokter","vitamin","klinik","rumah sakit","periksa","medis","suplemen","puskesmas","lab"),
        "Hiburan" to arrayOf("nonton","bioskop","game","netflix","spotify","youtube","wisata","liburan","konser","karaoke","rekreasi"),
        "Pendidikan" to arrayOf("buku","kursus","les","spp","ukt","sekolah","kuliah","seminar","pelatihan","alat tulis","fotokopi","print"),
        "Transportasi" to arrayOf("bensin","pertalite","pertamax","solar","bbm","parkir","tol","ojek","gojek","grab","maxim","taksi","bus","kereta","krl","tiket","travel","angkot"),
        "Tagihan & kewajiban" to arrayOf("utang","hutang","denda","iuran","angsuran","listrik","token","pln","pdam","wifi","internet","indihome","pulsa","kuota","paket data","cicilan","kredit","bpjs","asuransi","pajak","sewa","kos","kontrakan","langganan"),
        "Kebutuhan pribadi" to arrayOf("sabun","sampo","shampoo","pasta gigi","odol","skincare","parfum","deodoran","baju","celana","sepatu","sandal","potong rambut","cukur","salon","laundry","kosmetik","pakaian","kebutuhan pribadi","tisu"),
        "Rumah tangga" to arrayOf("gas","elpiji","deterjen","pewangi","sapu","pel","ember","lampu","perabot","renovasi","tukang"),
        "Sosial & donasi" to arrayOf("sedekah","infak","zakat","donasi","sumbangan","kondangan","amplop","arisan","hadiah"),
        "Tabungan & investasi" to arrayOf("nabung","tabungan","menabung","dana darurat","reksadana","saham","emas"),
        "Belanja" to arrayOf("belanja","supermarket","alfamart","indomaret","minimarket","shopee","tokopedia","lazada","elektronik","online"),
        "Makanan & minuman" to arrayOf("nasi","makan","minum","air mineral","kopi","teh","es","bakso","mie","mi","ayam","soto","sate","roti","snack","jajan","warteg","restoran","cafe","kafe","gofood","grabfood","sarapan","galon","gorengan","lauk","sayur","buah","susu","martabak","pecel","geprek","rawon","kue")
    )
    private val inRules = arrayOf(
        "Gaji" to arrayOf("gaji","honor","upah","salary","thr","tunjangan","insentif"),
        "Bonus" to arrayOf("bonus","komisi","reward"),
        "Usaha & penjualan" to arrayOf("jual","penjualan","usaha","dagang","untung","laba","omzet","order","orderan","proyek","freelance","jasa"),
        "Hadiah" to arrayOf("hadiah","angpao","kado","uang saku","warisan"),
        "Investasi" to arrayOf("bunga","dividen","saham","reksadana","deposito","investasi","emas"),
        "Pengembalian dana" to arrayOf("refund","cashback","kembalian","pengembalian","reimburse","piutang")
    )

    private fun detect(note: String, out: Boolean): String? {
        val text = note.lowercase(Locale("id","ID"))
        val tokens = text.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        val rules = if (out) outRules else inRules
        for ((cat, words) in rules) {
            for (w in words) {
                val hit = if (w.contains(' ')) text.contains(w)
                          else tokens.any { it == w || (w.length >= 4 && it.startsWith(w)) }
                if (hit) return cat
            }
        }
        return null
    }

    private fun watcher(after: (Editable) -> Unit): TextWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(e: Editable?) { if (e != null) after(e) }
    }

    private fun cardStyle(v: TextView, sel: Boolean, c: Int, tint: Int) {
        val g = GradientDrawable()
        g.cornerRadius = dp(20).toFloat()
        g.setColor(if (sel) tint else Color.WHITE)
        g.setStroke(dp(if (sel) 3 else 1), if (sel) c else Color.rgb(203,213,225))
        v.background = g
        v.setTextColor(if (sel) c else Color.rgb(30,41,59))
        v.elevation = dp(if (sel) 16 else 8).toFloat()
    }

    private fun showTransaction() {
        onDashboard = false
        val root = page()
        root.addView(tv("Tambah transaksi",26f,true))

        var tipe = -1          // -1 belum dipilih, 0 uang masuk, 1 uang keluar
        var manualCat = false  // true jika kategori diketik/diubah sendiri
        var settingCat = false
        var fmtBusy = false
        val catsOut = (outRules.map { it.first } + "Pengeluaran lainnya").toTypedArray()
        val catsIn = (inRules.map { it.first } + "Pemasukan lainnya").toTypedArray()

        // dua pilihan timbul
        fun typeCard(label: String, icon: Int): TextView {
            val t = tv(label, 16f, true)
            t.gravity = Gravity.CENTER_HORIZONTAL
            t.setPadding(dp(8), dp(18), dp(8), dp(18))
            t.setCompoundDrawablesRelativeWithIntrinsicBounds(0, icon, 0, 0)
            t.compoundDrawablePadding = dp(6)
            make3d(t)
            return t
        }
        val cIn = typeCard("Uang masuk", R.drawable.ic_in)
        val cOut = typeCard("Uang keluar", R.drawable.ic_out)
        cardStyle(cIn, false, Color.rgb(22,163,74), Color.rgb(220,252,231))
        cardStyle(cOut, false, Color.rgb(220,38,38), Color.rgb(254,226,226))
        val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL
        val pl = LinearLayout.LayoutParams(0, -2, 1f); pl.rightMargin = dp(6)
        val pr = LinearLayout.LayoutParams(0, -2, 1f); pr.leftMargin = dp(6)
        row.addView(cIn, pl); row.addView(cOut, pr)
        root.addView(row, mlp())

        // formulir
        val form = LinearLayout(this); form.orientation = LinearLayout.VERTICAL
        form.setPadding(dp(16), dp(12), dp(16), dp(12))
        form.background = solid(Color.WHITE, 22); form.elevation = dp(4).toFloat()
        val lock = tv("Pilih uang masuk atau uang keluar terlebih dahulu untuk mengisi.", 13f)
        lock.setTextColor(Color.rgb(217,119,6))
        val tgl = tv("Tanggal (otomatis): ${dateLong.format(Date())}", 14f)
        val amount = EditText(this); amount.hint = "Nominal, contoh: Rp 25.000"
        amount.keyListener = DigitsKeyListener.getInstance("0123456789.Rp ")
        val note = EditText(this); note.hint = "Catatan, contoh: beli nasi"
        val category = AutoCompleteTextView(this); category.hint = "Kategori (otomatis dari catatan)"
        category.threshold = 1
        category.setOnClickListener { category.showDropDown() }
        val catHint = tv("Kategori terisi otomatis dari catatan.", 12f)
        catHint.setTextColor(Color.rgb(100,116,139))
        val saveBtn = Button(this); saveBtn.text = "Simpan"; ico(saveBtn, R.drawable.ic_check); styleBtn(saveBtn)
        form.addView(lock); form.addView(tgl); form.addView(amount); form.addView(note)
        form.addView(category); form.addView(catHint); form.addView(saveBtn, mlp())
        root.addView(form, mlp())

        fun setForm(on: Boolean, anim: Boolean) {
            for (v in arrayOf<View>(amount, note, category, saveBtn)) {
                v.isEnabled = on
                val a = if (on) 1f else 0.4f
                if (anim) v.animate().alpha(a).setStartDelay(0).setDuration(250).start() else v.alpha = a
            }
        }

        fun refreshCat() {
            if (tipe < 0 || manualCat) return
            val n = note.text.toString().trim()
            val det = if (n.isEmpty()) null else detect(n, tipe == 1)
            settingCat = true
            category.setText(det ?: (if (n.isEmpty()) "" else fallback(tipe == 1)), false)
            settingCat = false
            catHint.text = when {
                n.isEmpty() -> "Kategori terisi otomatis dari catatan."
                det != null -> "Terdeteksi otomatis: $det (bisa diubah)"
                else -> "Belum dikenali, dimasukkan ke ${fallback(tipe == 1)}. Ketik kategori sendiri jika perlu."
            }
        }

        fun selectType(t: Int) {
            tipe = t
            cardStyle(cIn, t == 0, Color.rgb(22,163,74), Color.rgb(220,252,231))
            cardStyle(cOut, t == 1, Color.rgb(220,38,38), Color.rgb(254,226,226))
            lock.visibility = View.GONE
            setForm(true, true)
            category.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, if (t == 1) catsOut else catsIn))
            manualCat = false
            refreshCat()
            amount.requestFocus()
        }
        cIn.setOnClickListener { selectType(0) }
        cOut.setOnClickListener { selectType(1) }
        setForm(false, false)

        // nominal otomatis berformat rupiah: Rp 1.250.000
        amount.addTextChangedListener(watcher { e ->
            if (!fmtBusy) {
                fmtBusy = true
                val digits = e.toString().filter { it.isDigit() }.take(12)
                val txt = if (digits.isEmpty()) "" else "Rp " + NumberFormat.getInstance(Locale("id","ID")).format(digits.toLong())
                if (e.toString() != txt) e.replace(0, e.length, txt)
                amount.setSelection(amount.text.length)
                fmtBusy = false
            }
        })
        // catatan -> kategori otomatis
        note.addTextChangedListener(watcher { _ -> refreshCat() })
        category.addTextChangedListener(watcher { e -> if (!settingCat) manualCat = e.isNotEmpty() })

        saveBtn.setOnClickListener {
            val n = amount.text.toString().filter { it.isDigit() }.toLongOrNull()
            if (tipe < 0) { Toast.makeText(this, "Pilih uang masuk atau uang keluar dulu", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            if (n == null || n <= 0) { amount.error = "Masukkan nominal"; return@setOnClickListener }
            val c = canon(tipe == 1, category.text.toString())
            txs.add(Tx(tipe == 1, n, c, note.text.toString().trim(), System.currentTimeMillis()))
            persist(); recalc(); showDashboard(forward = false)
            Toast.makeText(this, "Transaksi tersimpan", Toast.LENGTH_SHORT).show()
            if (tipe == 1) checkBudget(c)
        }

        val back = Button(this); back.text = "Batal"; ico(back, R.drawable.ic_close); styleBtn(back)
        back.setOnClickListener { showDashboard(forward = false) }
        root.addView(back, mlp())
        show(scrolled(root), true, true)
    }

    // ---------- Helper budget & periode ----------
    private fun fallback(out: Boolean) = if (out) "Pengeluaran lainnya" else "Pemasukan lainnya"

    private fun normCat(out: Boolean, c: String): String = canon(out, c)

    // Satu nama baku per kategori supaya transaksi, budget, dan laporan selalu cocok
    private fun canon(out: Boolean, raw: String): String {
        val loc = Locale("id","ID")
        val k = raw.trim().lowercase(loc)
        if (k.isEmpty() || k == "lainnya" || k == "lain-lain" || k == "lain lain") return fallback(out)
        if (out) aliases[k]?.let { return it }
        val names = if (out) outRules.map { it.first } + "Pengeluaran lainnya" else inRules.map { it.first } + "Pemasukan lainnya"
        for (n in names) if (n.lowercase(loc) == k) return n
        return raw.trim().lowercase().replaceFirstChar { it.uppercase() }
    }

    private fun fmtRp(v: Long): String = if (v <= 0L) "" else "Rp " + rpFmt.format(v)

    private fun dayStart(c: Calendar) {
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
    }

    private fun monthRange(): LongArray {
        val c = Calendar.getInstance(); dayStart(c); c.set(Calendar.DAY_OF_MONTH, 1)
        val a = c.timeInMillis; c.add(Calendar.MONTH, 1)
        return longArrayOf(a, c.timeInMillis)
    }

    private fun loadBudget() {
        val s = prefs.getString("budget", null) ?: return
        val o = JSONObject(s)
        val ks = o.keys()
        while (ks.hasNext()) {
            val raw = ks.next()
            val e = o.getJSONObject(raw)
            val k = canon(true, raw)
            val a = e.getLong("a")
            if (a > 0L) {
                budgetAmt[k] = maxOf(budgetAmt[k] ?: 0L, a)
                if (e.getBoolean("e")) budgetOn.add(k)
            }
        }
    }

    private fun saveBudget() {
        val o = JSONObject()
        for ((k, v) in budgetAmt) o.put(k, JSONObject().put("a", v).put("e", budgetOn.contains(k)))
        prefs.edit().putString("budget", o.toString()).apply()
    }

    private fun activeBudget(cat: String): Long {
        val v = budgetAmt[cat] ?: 0L
        return if (budgetOn.contains(cat) && v > 0L) v else 0L
    }

    private fun budgetCats(): List<String> {
        val set = LinkedHashSet<String>()
        set.addAll(outRules.map { it.first }); set.add("Pengeluaran lainnya")
        set.addAll(budgetAmt.keys)
        for (t in txs) if (t.out) set.add(t.cat)
        return set.toList()
    }

    private fun statusLabel(spent: Long, budget: Long): String = when {
        spent <= 0L -> "Belum terpakai"
        spent < budget * 0.8 -> "Aman"
        spent < budget -> "Hampir penuh"
        spent == budget -> "Penuh"
        else -> "Melebihi budget"
    }

    private fun statusColor(spent: Long, budget: Long): Int = when {
        spent >= budget -> Color.rgb(220,38,38)
        spent >= budget * 0.8 -> Color.rgb(245,158,11)
        else -> Color.rgb(22,163,74)
    }

    private fun checkBudget(cat: String) {
        val bud = activeBudget(cat)
        if (bud <= 0L) return
        val r = monthRange()
        var sp = 0L
        for (t in txs) if (t.out && t.cat == cat && t.time >= r[0] && t.time < r[1]) sp += t.amount
        val msg = when {
            sp > bud -> "Budget $cat melebihi batas: ${money(sp)} dari ${money(bud)}"
            sp == bud -> "Budget $cat sudah penuh"
            sp >= bud * 0.8 -> "Budget $cat hampir penuh (${Math.round(sp * 100f / bud)}%)"
            else -> null
        }
        if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    // Satu perhitungan untuk Laporan, Budget, dan Dashboard
    private fun snapshot(r: LongArray, scale: Double): Snap {
        val fl = txs.filter { it.time >= r[0] && it.time < r[1] }
        var pin = 0L; var pout = 0L
        val sp = LinkedHashMap<String, Long>()
        for (t in fl) {
            if (t.out) { pout += t.amount; sp[t.cat] = (sp[t.cat] ?: 0L) + t.amount } else pin += t.amount
        }
        return Snap(fl, pin, pout, sp, scale, budgetStats(sp, scale))
    }

    private fun dirtyNow(): Boolean = dAmt != budgetAmt || dOn != budgetOn

    private fun commitBudget(): Int {
        budgetAmt.clear(); budgetAmt.putAll(dAmt)
        budgetOn.clear(); budgetOn.addAll(dOn)
        saveBudget()
        dirty = false
        return budgetCats().count { activeBudget(it) > 0L }
    }

    private fun leaveBudget() {
        if (!dirty) { showDashboard(forward = false); return }
        AlertDialog.Builder(this).setTitle("Simpan perubahan budget?")
            .setMessage("Ada perubahan yang belum disimpan. Simpan agar laporan, ringkasan, dan dashboard ikut diperbarui.")
            .setPositiveButton("Simpan") { _, _ -> commitBudget(); showDashboard(forward = false) }
            .setNegativeButton("Buang") { _, _ -> dirty = false; showDashboard(forward = false) }
            .setNeutralButton("Batal", null).show()
    }

    private fun budgetGlance(sn: Snap): LinearLayout {
        val grey = Color.rgb(100,116,139)
        val card = LinearLayout(this); card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(16), dp(12), dp(16), dp(12)); card.background = glass(24)
        card.addView(tv("Status budget bulan ini", 17f, true))
        val st = sn.stats
        if (st.isEmpty()) {
            val t = tv("Belum ada budget aktif. Ketuk untuk mengatur budget per kategori.", 13f); t.setTextColor(grey)
            card.addView(t)
        } else {
            var tb = 0L; var ts = 0L
            for (x in st) { tb += x.budget; ts += x.spent }
            val bar = BarMeter(this); bar.set(ts.toFloat() / tb, statusColor(ts, tb))
            val bp = LinearLayout.LayoutParams(-1, dp(12)); bp.topMargin = dp(6); bp.bottomMargin = dp(6)
            card.addView(bar, bp)
            card.addView(tv("Terpakai ${money(ts)} dari ${money(tb)} (${Math.round(ts * 100f / tb)}%)", 14f))
            val over = st.count { it.spent > it.budget }
            val full = st.count { it.spent == it.budget }
            val near = st.count { it.spent < it.budget && it.spent >= it.budget * 0.8 }
            val safe = st.size - over - full - near
            val line = tv("$over melebihi • $full penuh • $near hampir penuh • $safe aman", 12f)
            line.setTextColor(if (over > 0) Color.rgb(220,38,38) else if (full + near > 0) Color.rgb(217,119,6) else Color.rgb(22,163,74))
            card.addView(line)
        }
        card.setOnClickListener { showBudget() }
        make3d(card)
        return card
    }

    private fun range(shift: Int): LongArray {
        val c = repCal.clone() as Calendar
        dayStart(c)
        return when (repMode) {
            0 -> { c.add(Calendar.DAY_OF_MONTH, shift); val a = c.timeInMillis; c.add(Calendar.DAY_OF_MONTH, 1); longArrayOf(a, c.timeInMillis) }
            1 -> { c.set(Calendar.DAY_OF_MONTH, 1); c.add(Calendar.MONTH, shift); val a = c.timeInMillis; c.add(Calendar.MONTH, 1); longArrayOf(a, c.timeInMillis) }
            2 -> { c.set(Calendar.DAY_OF_YEAR, 1); c.add(Calendar.YEAR, shift); val a = c.timeInMillis; c.add(Calendar.YEAR, 1); longArrayOf(a, c.timeInMillis) }
            3 -> {
                val f = Calendar.getInstance(); f.timeInMillis = minOf(repFrom, repTo); dayStart(f)
                val t = Calendar.getInstance(); t.timeInMillis = maxOf(repFrom, repTo); dayStart(t); t.add(Calendar.DAY_OF_MONTH, 1)
                longArrayOf(f.timeInMillis, t.timeInMillis)
            }
            else -> longArrayOf(0L, Long.MAX_VALUE)
        }
    }

    private fun periodLabel(): String = when (repMode) {
        0 -> dateLong.format(repCal.time)
        1 -> idMonths[repCal.get(Calendar.MONTH)] + " " + repCal.get(Calendar.YEAR)
        2 -> "Tahun " + repCal.get(Calendar.YEAR)
        3 -> dShort.format(Date(minOf(repFrom, repTo))) + " – " + dShort.format(Date(maxOf(repFrom, repTo)))
        else -> "Seluruh data"
    }

    // pembagi sumbu diagram sesuai periode
    private fun buckets(r: LongArray): List<Bk> {
        val out = ArrayList<Bk>()
        val c = Calendar.getInstance()
        when (repMode) {
            0 -> {
                val names = arrayOf("00-06", "06-12", "12-18", "18-24")
                for (i in 0 until 4) out.add(Bk(names[i], r[0] + i * 21600000L, r[0] + (i + 1) * 21600000L))
            }
            1 -> {
                c.timeInMillis = r[0]
                val dim = c.getActualMaximum(Calendar.DAY_OF_MONTH)
                var d = 1
                while (d <= dim) {
                    val e = minOf(d + 6, dim)
                    c.timeInMillis = r[0]; c.add(Calendar.DAY_OF_MONTH, d - 1); val a = c.timeInMillis
                    c.timeInMillis = r[0]; c.add(Calendar.DAY_OF_MONTH, e)
                    out.add(Bk("$d-$e", a, c.timeInMillis))
                    d += 7
                }
            }
            2 -> for (m in 0 until 12) {
                c.timeInMillis = r[0]; c.add(Calendar.MONTH, m); val a = c.timeInMillis
                c.add(Calendar.MONTH, 1)
                out.add(Bk(idMonths[m].take(3), a, c.timeInMillis))
            }
            3 -> {
                val days = Math.max(1L, (r[1] - r[0]) / 86400000L).toInt()
                val k = minOf(6, days)
                val seg = (r[1] - r[0]) / k
                for (i in 0 until k) out.add(Bk(dDay.format(Date(r[0] + seg * i)), r[0] + seg * i, if (i == k - 1) r[1] else r[0] + seg * (i + 1)))
            }
            else -> {
                var lo = Long.MAX_VALUE; var hi = 0L
                for (t in txs) { if (t.time < lo) lo = t.time; if (t.time > hi) hi = t.time }
                if (txs.isEmpty()) { lo = System.currentTimeMillis(); hi = lo }
                c.timeInMillis = lo; c.set(Calendar.DAY_OF_MONTH, 1); dayStart(c)
                val all = ArrayList<Bk>()
                while (c.timeInMillis <= hi) {
                    val a = c.timeInMillis; c.add(Calendar.MONTH, 1)
                    all.add(Bk(monShort.format(Date(a)), a, c.timeInMillis))
                }
                out.addAll(all.takeLast(12))
            }
        }
        return out
    }

    // budget bulanan diskalakan ke panjang periode
    private fun budgetScale(r: LongArray): Double = when (repMode) {
        0 -> { val c = Calendar.getInstance(); c.timeInMillis = r[0]; 1.0 / c.getActualMaximum(Calendar.DAY_OF_MONTH) }
        1 -> 1.0
        2 -> 12.0
        3 -> Math.max(1.0, (r[1] - r[0]) / 86400000.0) / 30.0
        else -> {
            var lo = Long.MAX_VALUE; var hi = 0L
            for (t in txs) { if (t.time < lo) lo = t.time; if (t.time > hi) hi = t.time }
            if (txs.isEmpty()) 1.0 else {
                val a = Calendar.getInstance(); a.timeInMillis = lo
                val b = Calendar.getInstance(); b.timeInMillis = hi
                Math.max(1, (b.get(Calendar.YEAR) * 12 + b.get(Calendar.MONTH)) - (a.get(Calendar.YEAR) * 12 + a.get(Calendar.MONTH)) + 1).toDouble()
            }
        }
    }

    private fun budgetStats(spent: Map<String, Long>, scale: Double): List<BStat> {
        val out = ArrayList<BStat>()
        for (cat in budgetCats()) {
            val bud = activeBudget(cat)
            if (bud > 0L) out.add(BStat(cat, maxOf(1L, Math.round(bud * scale)), spent[cat] ?: 0L))
        }
        return out
    }

    private fun chip(t: String, sel: Boolean): TextView {
        val c = tv(t, 13f, true)
        c.gravity = Gravity.CENTER
        c.setPadding(dp(4), dp(8), dp(4), dp(8))
        val g = GradientDrawable(); g.cornerRadius = dp(16).toFloat()
        g.setColor(if (sel) Color.rgb(79,70,229) else Color.rgb(241,245,249))
        c.background = g
        c.setTextColor(if (sel) Color.WHITE else Color.rgb(71,85,105))
        return c
    }

    private fun chipLp(): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(0, -2, 1f)
        p.setMargins(dp(3), dp(6), dp(3), 0)
        return p
    }

    private fun pickDate(initial: Long, onPick: (Long) -> Unit) {
        val c = Calendar.getInstance(); c.timeInMillis = initial
        DatePickerDialog(this, { _, y, m, d ->
            val x = Calendar.getInstance(); x.set(y, m, d, 12, 0, 0)
            onPick(x.timeInMillis)
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun pickPeriod() {
        if (repMode == 0) { pickDate(repCal.timeInMillis) { repCal.timeInMillis = it; refreshReport() }; return }
        val withMonth = repMode == 1
        val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL; row.gravity = Gravity.CENTER
        row.setPadding(dp(16), dp(16), dp(16), dp(8))
        val mp = NumberPicker(this); mp.minValue = 0; mp.maxValue = 11; mp.displayedValues = idMonths
        mp.value = repCal.get(Calendar.MONTH)
        val yp = NumberPicker(this); yp.minValue = 2000; yp.maxValue = 2100; yp.value = repCal.get(Calendar.YEAR)
        if (withMonth) row.addView(mp)
        row.addView(yp)
        AlertDialog.Builder(this).setTitle(if (withMonth) "Pilih bulan dan tahun" else "Pilih tahun").setView(row)
            .setPositiveButton("Pilih") { _, _ ->
                repCal.set(Calendar.DAY_OF_MONTH, 1)
                repCal.set(Calendar.YEAR, yp.value)
                if (withMonth) repCal.set(Calendar.MONTH, mp.value)
                refreshReport()
            }.setNegativeButton("Batal", null).show()
    }

    private fun refreshReport() {
        skipStagger = true
        showReport(animate = false)
        skipStagger = false
    }

    private fun periodCard(): LinearLayout {
        val grey = Color.rgb(100,116,139)
        val card = LinearLayout(this); card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(14), dp(12), dp(14), dp(12))
        card.background = glass(22); card.elevation = dp(3).toFloat()
        card.addView(tv("Periode laporan", 17f, true))
        val chips = LinearLayout(this); chips.orientation = LinearLayout.HORIZONTAL
        val names = arrayOf("Hari", "Bulan", "Tahun", "Rentang", "Semua")
        for (i in names.indices) {
            val c = chip(names[i], i == repMode)
            c.setOnClickListener { repMode = i; refreshReport() }
            chips.addView(c, chipLp())
        }
        card.addView(chips)
        when (repMode) {
            0, 1, 2 -> {
                val unit = if (repMode == 0) Calendar.DAY_OF_MONTH else if (repMode == 1) Calendar.MONTH else Calendar.YEAR
                val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL; row.gravity = Gravity.CENTER_VERTICAL
                val prev = chip("‹", false); val next = chip("›", false)
                prev.textSize = 20f; next.textSize = 20f
                val mid = tv(periodLabel() + " ▾", 15f, true); mid.gravity = Gravity.CENTER
                prev.setOnClickListener { repCal.add(unit, -1); refreshReport() }
                next.setOnClickListener { repCal.add(unit, 1); refreshReport() }
                mid.setOnClickListener { pickPeriod() }
                row.addView(prev, LinearLayout.LayoutParams(dp(48), -2))
                row.addView(mid, LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(next, LinearLayout.LayoutParams(dp(48), -2))
                val rp = LinearLayout.LayoutParams(-1, -2); rp.topMargin = dp(8)
                card.addView(row, rp)
                val h = tv("Ketuk nama periode untuk memilih langsung.", 11f); h.setTextColor(grey)
                card.addView(h)
            }
            3 -> {
                val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL
                val f = chip("Dari: " + dShort.format(Date(repFrom)), false)
                val t = chip("Sampai: " + dShort.format(Date(repTo)), false)
                f.setOnClickListener { pickDate(repFrom) { repFrom = it; refreshReport() } }
                t.setOnClickListener { pickDate(repTo) { repTo = it; refreshReport() } }
                row.addView(f, chipLp()); row.addView(t, chipLp())
                card.addView(row)
            }
            else -> {
                val h = tv("Menampilkan seluruh data tanpa batas tanggal.", 13f); h.setTextColor(grey)
                card.addView(h)
            }
        }
        return card
    }

    private fun budgetCard(name: String, budget: Long, spent: Long, color: Int): LinearLayout {
        val card = LinearLayout(this); card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(16), dp(12), dp(16), dp(12)); card.background = glass(20); card.elevation = dp(2).toFloat()
        val top = LinearLayout(this); top.orientation = LinearLayout.HORIZONTAL; top.gravity = Gravity.CENTER_VERTICAL
        val dot = tv("●", 14f); dot.setTextColor(color); dot.setPadding(0, 0, dp(8), 0)
        val sc = statusColor(spent, budget)
        val st = tv(statusLabel(spent, budget), 13f, true); st.setTextColor(sc)
        top.addView(dot); top.addView(tv(name, 16f, true), LinearLayout.LayoutParams(0, -2, 1f)); top.addView(st)
        card.addView(top)
        val bar = BarMeter(this); bar.set(spent.toFloat() / budget, sc)
        val bp = LinearLayout.LayoutParams(-1, dp(10)); bp.topMargin = dp(4); bp.bottomMargin = dp(4)
        card.addView(bar, bp)
        card.addView(tv("Terpakai ${money(spent)} dari ${money(budget)} (${Math.round(spent * 100f / budget)}%)", 13f))
        val rest = budget - spent
        val d = tv(if (rest > 0L) "Sisa ${money(rest)}" else if (rest == 0L) "Budget penuh (100%)" else "Melebihi ${money(-rest)}", 13f, true)
        d.setTextColor(sc)
        card.addView(d)
        return card
    }

    private fun addBudgetStatus(root: LinearLayout, stats: List<BStat>, spent: Map<String, Long>, scale: Double) {
        val grey = Color.rgb(100,116,139)
        val head = tv("Status budget", 19f, true); head.setPadding(0, dp(16), 0, 8)
        root.addView(head)
        if (stats.isEmpty()) {
            val t = tv("Belum ada budget aktif. Atur di menu Budget agar statusnya tampil di sini.", 13f); t.setTextColor(grey)
            root.addView(t)
            root.addView(menuBtn("Atur budget", R.drawable.ic_budget) { showBudget() }, mlp())
            return
        }
        val sc = tv("Sumber: menu Budget (nilai bulanan) • periode ${periodLabel()}" +
            (if (abs(scale - 1.0) > 0.001) " • budget disesuaikan × ${"%.2f".format(scale)}" else ""), 12f)
        sc.setTextColor(grey)
        root.addView(sc)
        var tb = 0L; var ts = 0L
        for (x in stats) { tb += x.budget; ts += x.spent }
        root.addView(budgetCard("Total semua budget", tb, ts, Color.rgb(79,70,229)), mlp())
        for ((i, x) in stats.withIndex()) root.addView(budgetCard(x.cat, x.budget, x.spent, palette[i % palette.size]), mlp())
        val unb = spent.filter { (k, _) -> activeBudget(k) <= 0L }.keys
        if (unb.isNotEmpty()) {
            val n = tv("Belum dianggarkan: ${unb.joinToString(", ")}", 12f); n.setTextColor(grey)
            root.addView(n)
        }
        root.addView(menuBtn("Ubah budget", R.drawable.ic_budget) { showBudget() }, mlp())
    }

    // ---------- Budget: draf + tombol Simpan, tersinkron ke Laporan dan Dashboard ----------
    private fun showBudget(forward: Boolean = true, animate: Boolean = true, fresh: Boolean = true) {
        onDashboard = false
        if (fresh) {
            dAmt.clear(); dAmt.putAll(budgetAmt)
            dOn.clear(); dOn.addAll(budgetOn)
            dirty = false
        }
        val root = page()
        root.setPadding(dp(16), dp(24), dp(16), dp(110))
        val grey = Color.rgb(100,116,139)
        root.addView(tv("Budget bulanan", 26f, true))
        val spent = snapshot(monthRange(), 1.0).spent

        val sum = LinearLayout(this); sum.orientation = LinearLayout.VERTICAL
        sum.setPadding(dp(16), dp(12), dp(16), dp(12)); sum.background = glass(24); sum.elevation = dp(3).toFloat()
        sum.addView(tv("Ringkasan bulan ini", 17f, true))
        val sumTxt = tv("", 14f)
        val sumBar = BarMeter(this)
        sum.addView(sumTxt)
        val sbp = LinearLayout.LayoutParams(-1, dp(12)); sbp.topMargin = dp(4); sbp.bottomMargin = dp(8)
        sum.addView(sumBar, sbp)
        val tools = LinearLayout(this); tools.orientation = LinearLayout.HORIZONTAL
        val cSug = chip("Saran otomatis", false); val cClr = chip("Hapus semua", false)
        tools.addView(cSug, chipLp()); tools.addView(cClr, chipLp())
        sum.addView(tools)
        val note = tv("Ubah angka, penggeser, atau tombol cepat, lalu tekan Simpan budget agar tersinkron ke Laporan, Ringkasan, dan Dashboard.", 11f)
        note.setTextColor(grey)
        sum.addView(note)
        root.addView(sum, mlp())

        val stateTv = tv("", 13f, true)
        stateTv.setPadding(0, 0, dp(8), 0)
        val saveBtn = Button(this); saveBtn.text = "Simpan budget"; ico(saveBtn, R.drawable.ic_check)
        saveBtn.transformationMethod = null; saveBtn.textSize = 16f; saveBtn.setTextColor(Color.WHITE)
        saveBtn.background = solid(Color.rgb(79,70,229), 18)
        saveBtn.setPadding(dp(18), dp(10), dp(18), dp(10))

        fun refreshState() {
            if (dirty) { stateTv.text = "Ada perubahan, belum disimpan"; stateTv.setTextColor(Color.rgb(217,119,6)) }
            else { stateTv.text = "Tersimpan, sinkron ke laporan"; stateTv.setTextColor(Color.rgb(22,163,74)) }
        }

        fun refreshSummary() {
            var tb = 0L; var ts = 0L
            for (cat in budgetCats()) {
                val bud = if (dOn.contains(cat)) dAmt[cat] ?: 0L else 0L
                if (bud > 0L) { tb += bud; ts += spent[cat] ?: 0L }
            }
            sumTxt.text = if (tb == 0L) "Belum ada budget aktif. Atur per kategori di bawah."
                else "Total budget ${money(tb)} • terpakai ${money(ts)} (${Math.round(ts * 100f / tb)}%)"
            sumBar.set(if (tb > 0L) ts.toFloat() / tb else 0f, if (tb > 0L) statusColor(ts, tb) else Color.rgb(22,163,74))
        }

        cSug.setOnClickListener {
            val c = Calendar.getInstance(); dayStart(c); c.set(Calendar.DAY_OF_MONTH, 1)
            val end = c.timeInMillis; c.add(Calendar.MONTH, -3); val start = c.timeInMillis
            val tot = LinkedHashMap<String, Long>()
            for (t in txs) if (t.out && t.time >= start && t.time < end) tot[t.cat] = (tot[t.cat] ?: 0L) + t.amount
            val src = if (tot.isEmpty()) spent else tot
            val div = if (tot.isEmpty()) 1.0 else 3.0
            if (src.isEmpty()) { Toast.makeText(this, "Belum ada data pengeluaran untuk dijadikan saran", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            for ((k, v) in src) {
                val rounded = (Math.ceil(v / div * 1.1 / 50000.0) * 50000.0).toLong()
                if (rounded > 0L) { dAmt[k] = rounded; dOn.add(k) }
            }
            dirty = dirtyNow()
            skipStagger = true; showBudget(animate = false, fresh = false); skipStagger = false
            Toast.makeText(this, "Saran masuk ke draf. Tekan Simpan budget untuk menerapkan.", Toast.LENGTH_SHORT).show()
        }
        cClr.setOnClickListener {
            AlertDialog.Builder(this).setMessage("Kosongkan semua budget di draf ini?")
                .setPositiveButton("Kosongkan") { _, _ ->
                    dAmt.clear(); dOn.clear(); dirty = dirtyNow()
                    skipStagger = true; showBudget(animate = false, fresh = false); skipStagger = false
                }.setNegativeButton("Batal", null).show()
        }

        for ((idx, cat) in budgetCats().withIndex()) {
            val color = palette[idx % palette.size]
            val card = LinearLayout(this); card.orientation = LinearLayout.VERTICAL
            card.setPadding(dp(16), dp(12), dp(16), dp(12)); card.background = glass(22); card.elevation = dp(2).toFloat()
            val top = LinearLayout(this); top.orientation = LinearLayout.HORIZONTAL; top.gravity = Gravity.CENTER_VERTICAL
            val dot = tv("●", 14f); dot.setTextColor(color); dot.setPadding(0, 0, dp(8), 0)
            val sw = Switch(this); sw.isChecked = dOn.contains(cat)
            top.addView(dot); top.addView(tv(cat, 16f, true), LinearLayout.LayoutParams(0, -2, 1f)); top.addView(sw)
            card.addView(top)

            val et = EditText(this); et.hint = "Budget per bulan, contoh: Rp 1.000.000"
            et.keyListener = DigitsKeyListener.getInstance("0123456789.Rp ")
            et.setText(fmtRp(dAmt[cat] ?: 0L))
            card.addView(et)
            val sb = SeekBar(this); sb.max = 200
            sb.progress = ((dAmt[cat] ?: 0L) / 50000L).toInt().coerceAtMost(200)
            sb.progressTintList = ColorStateList.valueOf(color); sb.thumbTintList = ColorStateList.valueOf(color)
            card.addView(sb)
            val info = tv("", 12f)

            fun refreshInfo() {
                val amt = dAmt[cat] ?: 0L; val sp = spent[cat] ?: 0L
                if (amt <= 0L) { info.text = "Terpakai bulan ini: ${money(sp)} • belum ada budget"; info.setTextColor(grey) }
                else if (!dOn.contains(cat)) { info.text = "Budget nonaktif • terpakai bulan ini ${money(sp)}"; info.setTextColor(grey) }
                else {
                    info.text = "Terpakai bulan ini: ${money(sp)} (${Math.round(sp * 100f / amt)}%) • ${statusLabel(sp, amt)}"
                    info.setTextColor(statusColor(sp, amt))
                }
            }

            var busy = false
            et.addTextChangedListener(watcher { e ->
                if (!busy) {
                    busy = true
                    val v = e.toString().filter { it.isDigit() }.take(11).toLongOrNull() ?: 0L
                    val txt = fmtRp(v)
                    if (e.toString() != txt) e.replace(0, e.length, txt)
                    et.setSelection(et.text.length)
                    if (v > 0L) dAmt[cat] = v else dAmt.remove(cat)
                    if (v > 0L && !sw.isChecked) sw.isChecked = true
                    val p = (v / 50000L).toInt().coerceAtMost(200)
                    if (sb.progress != p) sb.progress = p
                    dirty = dirtyNow(); refreshState(); refreshInfo(); refreshSummary()
                    busy = false
                }
            })
            sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) et.setText(fmtRp(p * 50000L)) }
                override fun onStartTrackingTouch(s: SeekBar?) { s?.parent?.requestDisallowInterceptTouchEvent(true) }
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
            sw.setOnCheckedChangeListener { _, on ->
                if (on) dOn.add(cat) else dOn.remove(cat)
                dirty = dirtyNow(); refreshState(); refreshInfo(); refreshSummary()
            }

            val chips = LinearLayout(this); chips.orientation = LinearLayout.HORIZONTAL
            for ((label, add) in arrayOf("+50rb" to 50000L, "+100rb" to 100000L, "+500rb" to 500000L, "Kosongkan" to -1L)) {
                val c = chip(label, false)
                c.setOnClickListener { et.setText(fmtRp(if (add < 0L) 0L else (dAmt[cat] ?: 0L) + add)) }
                chips.addView(c, chipLp())
            }
            card.addView(chips)
            card.addView(info)
            refreshInfo()
            root.addView(card, mlp())
        }

        val back = Button(this); back.text = "Kembali"; ico(back, R.drawable.ic_back); styleBtn(back)
        back.setOnClickListener { leaveBudget() }
        root.addView(back, mlp())

        // bilah Simpan tetap di bawah layar
        val sv = scrolled(root)
        val wrap = FrameLayout(this)
        wrap.addView(sv, FrameLayout.LayoutParams(-1, -1))
        val bar = LinearLayout(this); bar.orientation = LinearLayout.HORIZONTAL; bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(16), dp(10), dp(16), dp(10))
        bar.setBackgroundColor(Color.argb(246, 255, 255, 255)); bar.elevation = dp(12).toFloat()
        bar.addView(stateTv, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(saveBtn)
        wrap.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        budgetRoot = wrap
        refreshState(); refreshSummary()

        saveBtn.setOnClickListener {
            if (!dirty) {
                Toast.makeText(this, "Budget sudah tersimpan dan sinkron dengan laporan", Toast.LENGTH_SHORT).show()
            } else {
                val n = commitBudget()
                refreshState()
                Toast.makeText(this, "Budget tersimpan ($n kategori aktif). Laporan, ringkasan, dan dashboard ikut diperbarui.", Toast.LENGTH_LONG).show()
            }
        }
        show(wrap, forward, animate)
    }

    // ---------- Laporan: periode, diagram, kategori, status budget, riwayat ----------
    private fun showReport(forward: Boolean = true, animate: Boolean = true) {
        onDashboard = false
        val root = page()
        val grey = Color.rgb(100,116,139)
        root.addView(tv("Laporan & kategori", 26f, true))
        root.addView(periodCard(), mlp())

        val r = range(0)
        val scale = budgetScale(r)
        val sn = snapshot(r, scale)
        val fl = sn.fl; val pin = sn.pin; val pout = sn.pout; val spentMap = sn.spent; val stats = sn.stats
        val prevOut: Long? = if (repMode in 0..2) {
            val p = range(-1)
            txs.filter { it.out && it.time >= p[0] && it.time < p[1] }.sumOf { it.amount }
        } else null

        val sumLine = tv("${periodLabel()}  •  Masuk ${money(pin)}  •  Keluar ${money(pout)}", 13f); sumLine.setTextColor(grey)
        root.addView(sumLine)

        root.addView(tv("Diagram ${periodLabel()}", 16f, true))
        val bk = buckets(r)
        val bi = LongArray(bk.size); val bo = LongArray(bk.size)
        for (t in fl) for (i in bk.indices) {
            if (t.time >= bk[i].from && t.time < bk[i].to) { if (t.out) bo[i] += t.amount else bi[i] += t.amount; break }
        }
        val bars = BarChart3D(this)
        bars.background = solid(Color.WHITE, 22); bars.elevation = dp(4).toFloat()
        bars.setData(Array(bk.size) { bk[it].label }, bi, bo)
        root.addView(bars, LinearLayout.LayoutParams(-1, dp(260)))
        root.addView(tv("Geser diagram dengan jari untuk memutar 360°", 12f))
        val lg = LinearLayout(this); lg.orientation = LinearLayout.HORIZONTAL; lg.gravity = Gravity.CENTER_HORIZONTAL
        val l1 = tv("●  Masuk      ", 13f); l1.setTextColor(Color.rgb(22,163,74))
        val l2 = tv("●  Keluar", 13f); l2.setTextColor(Color.rgb(220,38,38))
        lg.addView(l1); lg.addView(l2)
        root.addView(lg)

        val ex = tv("Penjelasan ringkasan\n\n" + explain(sn, prevOut), 14f)
        ex.setPadding(dp(14), dp(12), dp(14), dp(12)); ex.background = solid(Color.rgb(255,251,235), 16)
        val ep = LinearLayout.LayoutParams(-1, -2); ep.topMargin = dp(8)
        root.addView(ex, ep)

        val h2 = tv("Pengeluaran per kategori", 16f, true); h2.setPadding(0, dp(16), 0, 8)
        root.addView(h2)
        val sorted = spentMap.entries.sortedByDescending { it.value }
        val donut = DonutChart(this)
        donut.setData(FloatArray(sorted.size) { sorted[it].value.toFloat() },
                      IntArray(sorted.size) { palette[it % palette.size] })
        val lp = LinearLayout.LayoutParams(dp(210), dp(210))
        lp.gravity = Gravity.CENTER_HORIZONTAL; lp.topMargin = dp(8); lp.bottomMargin = dp(8)
        root.addView(donut, lp)
        for ((i, e) in sorted.withIndex()) {
            val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            val dot = tv("●", 16f); dot.setTextColor(palette[i % palette.size]); dot.setPadding(0, 8, dp(8), 8)
            val pct = Math.round(e.value * 100f / pout)
            row.addView(dot)
            row.addView(tv(e.key, 16f), LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(tv("$pct% • ${money(e.value)}", 14f))
            root.addView(row)
        }

        addBudgetStatus(root, stats, spentMap, scale)

        val head = tv("Riwayat transaksi", 19f, true); head.setPadding(0, dp(16), 0, 8)
        root.addView(head)
        if (fl.isEmpty()) root.addView(tv("Belum ada transaksi pada periode ini.", 14f))
        else {
            root.addView(tv("Tahan lama pada transaksi untuk menghapus.", 12f))
            if (fl.size > 100) root.addView(tv("Menampilkan 100 transaksi terbaru dari ${fl.size}.", 12f))
        }
        for (t in fl.asReversed().take(100)) root.addView(txRow(t))

        val back=Button(this); back.text="Kembali"; ico(back, R.drawable.ic_back); styleBtn(back)
        back.setOnClickListener { showDashboard(forward = false) }
        root.addView(back, mlp())
        show(scrolled(root), forward, animate)
    }

    // Penjelasan otomatis: diambil dari snapshot yang sama dengan diagram dan status budget
    private fun explain(sn: Snap, prevOut: Long?): String {
        val fl = sn.fl; val pin = sn.pin; val pout = sn.pout
        if (fl.isEmpty()) return "Belum ada transaksi pada periode ini. Ubah periode atau catat transaksi baru."
        val sb = StringBuilder()
        if (pin > 0L) {
            val r = Math.round(pout * 100f / pin)
            val nilai = when {
                r <= 50 -> "sangat sehat"
                r <= 80 -> "cukup sehat"
                r <= 100 -> "mendekati batas, perlu dikendalikan"
                else -> "melebihi pemasukan (defisit)"
            }
            sb.append("• Pengeluaran mencapai $r% dari pemasukan periode ini: kondisi $nilai.\n")
        } else {
            sb.append("• Belum ada pemasukan pada periode ini, rasio pengeluaran belum bisa dihitung.\n")
        }
        val sel = pin - pout
        if (sel >= 0L) sb.append("• Selisih periode ini ${money(sel)} (surplus).\n")
        else sb.append("• Defisit ${money(-sel)} pada periode ini: pengeluaran lebih besar dari pemasukan.\n")
        val top = sn.spent.entries.maxByOrNull { it.value }
        if (top != null && pout > 0L) {
            val p = Math.round(top.value * 100f / pout)
            sb.append("• Pengeluaran terbesar: ${top.key} ($p% dari total pengeluaran, ${money(top.value)})")
            if (p >= 40) sb.append(". Porsinya dominan, cek apakah bisa dihemat.\n") else sb.append(".\n")
        }
        if (prevOut != null && prevOut > 0L) {
            val name = when (repMode) { 0 -> "hari sebelumnya"; 1 -> "bulan lalu"; else -> "tahun lalu" }
            val ch = Math.round((pout - prevOut) * 100f / prevOut)
            if (ch > 0) sb.append("• Pengeluaran naik $ch% dibanding $name.\n")
            else if (ch < 0) sb.append("• Pengeluaran turun ${-ch}% dibanding $name.\n")
            else sb.append("• Pengeluaran sama dengan $name.\n")
        }
        val st = sn.stats
        if (st.isEmpty()) {
            sb.append("• Belum ada budget aktif. Atur dan simpan di menu Budget agar status tampil di laporan.\n")
        } else {
            var tb = 0L; var ts = 0L
            for (x in st) { tb += x.budget; ts += x.spent }
            sb.append("• Budget aktif ${st.size} kategori, total ${money(tb)} untuk periode ini; terpakai ${money(ts)} (${Math.round(ts * 100f / tb)}%).\n")
            val over = st.filter { it.spent > it.budget }
            val full = st.filter { it.spent == it.budget }
            val near = st.filter { it.spent < it.budget && it.spent >= it.budget * 0.8 }
            if (over.isNotEmpty()) sb.append("• Melebihi budget: " + over.joinToString(", ") { "${it.cat} (+${money(it.spent - it.budget)})" } + ".\n")
            if (full.isNotEmpty()) sb.append("• Budget penuh: " + full.joinToString(", ") { it.cat } + ".\n")
            if (near.isNotEmpty()) sb.append("• Hampir penuh (80% ke atas): " + near.joinToString(", ") { "${it.cat} (${Math.round(it.spent * 100f / it.budget)}%)" } + ".\n")
            if (over.isEmpty() && full.isEmpty() && near.isEmpty()) sb.append("• Semua budget masih aman.\n")
            val outside = sn.spent.filter { (k, _) -> !st.any { it.cat == k } }
            val os = outside.values.sum()
            if (os > 0L) sb.append("• Pengeluaran di luar budget: ${money(os)} (${outside.keys.joinToString(", ")}).\n")
        }
        return sb.toString().trim()
    }

    private fun txRow(t: Tx): View {
        val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(0, dp(6), 0, dp(6))
        val left = LinearLayout(this); left.orientation = LinearLayout.VERTICAL
        left.addView(tv(t.cat, 16f, true))
        val sub = tv((if (t.note.isEmpty()) "" else t.note + " • ") + dateFmt.format(Date(t.time)), 12f)
        sub.setTextColor(Color.rgb(100,116,139))
        left.addView(sub)
        row.addView(left, LinearLayout.LayoutParams(0, -2, 1f))
        val amt = tv((if (t.out) "- " else "+ ") + money(t.amount), 15f, true)
        amt.setTextColor(if (t.out) Color.rgb(220,38,38) else Color.rgb(22,163,74))
        row.addView(amt)
        row.setOnLongClickListener {
            AlertDialog.Builder(this).setMessage("Hapus transaksi ini?")
                .setPositiveButton("Hapus") { _, _ -> txs.remove(t); persist(); recalc(); showReport(animate = false) }
                .setNegativeButton("Batal", null).show()
            true
        }
        return row
    }
}

// ---------- Grafik (onDraw tanpa alokasi objek; animasi lewat ValueAnimator) ----------
private abstract class AnimatedView(ctx: Context) : View(ctx) {
    protected var progress = 0f
    private var anim: ValueAnimator? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 800; startDelay = 120; interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        super.onDetachedFromWindow()
    }

    protected fun fit(oval: RectF, stroke: Float) {
        val side = minOf(width, height) - stroke
        val l = (width - side) / 2f
        val t = (height - side) / 2f
        oval.set(l, t, l + side, t + side)
    }
}

private class RingChart(ctx: Context) : AnimatedView(ctx) {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sub = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private var target = 0f
    private var lastPct = -1
    private var text = "0%"

    init {
        val d = ctx.resources.displayMetrics.density
        track.style = Paint.Style.STROKE; track.strokeWidth = 16 * d; track.color = Color.rgb(226,232,240)
        arc.style = Paint.Style.STROKE; arc.strokeWidth = 16 * d; arc.strokeCap = Paint.Cap.ROUND
        label.textAlign = Paint.Align.CENTER; label.textSize = 30 * d; label.isFakeBoldText = true
        label.color = Color.rgb(20,30,45)
        sub.textAlign = Paint.Align.CENTER; sub.textSize = 12 * d; sub.color = Color.rgb(100,116,139)
    }

    fun setTarget(p: Float) {
        target = p.coerceIn(0f, 1f)
        arc.color = if (target > 0.8f) Color.rgb(220,38,38) else Color.rgb(37,99,235)
    }

    override fun onDraw(c: Canvas) {
        fit(oval, track.strokeWidth)
        c.drawOval(oval, track)
        val v = target * progress
        c.drawArc(oval, -90f, 360f * v, false, arc)
        val pct = (v * 100).toInt()
        if (pct != lastPct) { lastPct = pct; text = "$pct%" }
        val cy = height / 2f
        c.drawText(text, width / 2f, cy - (label.ascent() + label.descent()) / 2f, label)
        c.drawText("dari pemasukan", width / 2f, cy + track.strokeWidth * 0.9f, sub)
    }
}

private class DonutChart(ctx: Context) : AnimatedView(ctx) {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val seg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private var values = FloatArray(0)
    private var colors = IntArray(0)
    private var total = 0f

    init {
        val d = ctx.resources.displayMetrics.density
        track.style = Paint.Style.STROKE; track.strokeWidth = 28 * d; track.color = Color.rgb(226,232,240)
        seg.style = Paint.Style.STROKE; seg.strokeWidth = 28 * d
        label.textAlign = Paint.Align.CENTER; label.textSize = 14 * d; label.color = Color.rgb(100,116,139)
    }

    fun setData(v: FloatArray, c: IntArray) { values = v; colors = c; total = v.sum() }

    override fun onDraw(c: Canvas) {
        fit(oval, track.strokeWidth)
        c.drawOval(oval, track)
        val ty = height / 2f - (label.ascent() + label.descent()) / 2f
        if (total <= 0f) { c.drawText("Belum ada data", width / 2f, ty, label); return }
        var start = -90f
        for (i in values.indices) {
            val sweep = 360f * values[i] / total * progress
            seg.color = colors[i]
            c.drawArc(oval, start, sweep, false, seg)
            start += sweep
        }
        c.drawText("Pengeluaran", width / 2f, ty, label)
    }
}

// Diagram batang berkelompok: pemasukan (hijau) vs pengeluaran (merah) per bulan
private class BarChart(ctx: Context) : AnimatedView(ctx) {
    private val pIn = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pOut = Paint(Paint.ANTI_ALIAS_FLAG)
    private val axis = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private var labels = arrayOf<String>()
    private var ins = LongArray(0)
    private var outs = LongArray(0)
    private var max = 1f
    private val d = ctx.resources.displayMetrics.density

    init {
        pIn.color = Color.rgb(22,163,74); pOut.color = Color.rgb(220,38,38)
        axis.color = Color.rgb(203,213,225); axis.strokeWidth = 1.5f * d
        txt.color = Color.rgb(100,116,139); txt.textSize = 12 * d; txt.textAlign = Paint.Align.CENTER
    }

    fun setData(l: Array<String>, i: LongArray, o: LongArray) {
        labels = l; ins = i; outs = o
        max = maxOf(1L, ins.maxOrNull() ?: 0L, outs.maxOrNull() ?: 0L).toFloat()
    }

    override fun onDraw(c: Canvas) {
        val n = labels.size
        if (n == 0) return
        val left = 8 * d
        val top = 8 * d
        val bottom = height - 24 * d
        val slot = (width - 2 * left) / n
        val bw = slot * 0.32f
        c.drawLine(left, bottom, width - left, bottom, axis)
        for (k in 0 until n) {
            val cx = left + slot * (k + 0.5f)
            val hIn = (bottom - top) * (ins[k] / max) * progress
            val hOut = (bottom - top) * (outs[k] / max) * progress
            c.drawRect(cx - bw - d, bottom - hIn, cx - d, bottom, pIn)
            c.drawRect(cx + d, bottom - hOut, cx + bw + d, bottom, pOut)
            c.drawText(labels[k], cx, height - 6 * d, txt)
        }
    }
}

// Diagram batang 3D: seret dengan jari untuk memutar bebas 360 derajat (putaran + kemiringan), ada inersia.
// Digambar manual dengan proyeksi perspektif; buffer dialokasikan sekali sehingga onDraw tanpa alokasi.
private class BarChart3D(ctx: Context) : AnimatedView(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val floorP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var labels = arrayOf<String>()
    private var ins = LongArray(0)
    private var outs = LongArray(0)
    private var max = 1f
    private var yaw = 28f
    private var pitch = -24f
    private var vYaw = 0f
    private var vPitch = 0f
    private var lx = 0f
    private var ly = 0f
    private var tCy = 1f
    private var tSy = 0f
    private var tCp = 1f
    private var tSp = 0f
    private var tCx = 0f
    private var tCyc = 0f
    private var tS = 1f
    private val px = FloatArray(208)
    private val py = FloatArray(208)
    private val pz = FloatArray(208)
    private val keys = FloatArray(144)
    private val order = IntArray(144)
    private val nz = FloatArray(6)
    private val shade = FloatArray(6)
    private val faceIdx = arrayOf(
        intArrayOf(0, 1, 5, 4), intArrayOf(2, 3, 7, 6), intArrayOf(0, 2, 6, 4),
        intArrayOf(1, 3, 7, 5), intArrayOf(0, 1, 3, 2), intArrayOf(4, 5, 7, 6)
    )
    private val wnx = floatArrayOf(0f, 0f, -1f, 1f, 0f, 0f)
    private val wny = floatArrayOf(-1f, 1f, 0f, 0f, 0f, 0f)
    private val wnz = floatArrayOf(0f, 0f, 0f, 0f, -1f, 1f)
    private val colorIn = Color.rgb(22, 163, 74)
    private val colorOut = Color.rgb(239, 68, 68)

    private val spin = object : Runnable {
        override fun run() {
            yaw += vYaw; pitch += vPitch
            vYaw *= 0.94f; vPitch *= 0.94f
            invalidate()
            if (abs(vYaw) + abs(vPitch) > 0.05f) postOnAnimation(this)
        }
    }

    init {
        fill.style = Paint.Style.FILL
        floorP.style = Paint.Style.FILL; floorP.color = Color.argb(60, 100, 116, 139)
        txt.color = Color.rgb(71, 85, 105); txt.textSize = 12 * d; txt.textAlign = Paint.Align.CENTER
    }

    fun setData(l: Array<String>, i: LongArray, o: LongArray) {
        labels = l; ins = i; outs = o
        max = maxOf(1L, ins.maxOrNull() ?: 0L, outs.maxOrNull() ?: 0L).toFloat()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                removeCallbacks(spin)
                lx = e.x; ly = e.y; vYaw = 0f; vPitch = 0f
            }
            MotionEvent.ACTION_MOVE -> {
                vYaw = -(e.x - lx) * 0.5f; vPitch = -(e.y - ly) * 0.4f
                lx = e.x; ly = e.y
                yaw += vYaw; pitch += vPitch
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                postOnAnimation(spin)
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(spin)
        super.onDetachedFromWindow()
    }

    private fun proj(i: Int, wx: Float, wy: Float, wz: Float) {
        val x1 = wx * tCy + wz * tSy
        val z1 = -wx * tSy + wz * tCy
        val y2 = wy * tCp - z1 * tSp
        val z2 = wy * tSp + z1 * tCp
        val k = 22f / (22f + z2)
        px[i] = tCx + x1 * k * tS
        py[i] = tCyc - y2 * k * tS
        pz[i] = z2
    }

    override fun onDraw(c: Canvas) {
        val n = labels.size
        if (n == 0) return
        val ry = Math.toRadians(yaw.toDouble()).toFloat()
        val rp = Math.toRadians(pitch.toDouble()).toFloat()
        tCy = cos(ry); tSy = sin(ry); tCp = cos(rp); tSp = sin(rp)
        tCx = width / 2f; tCyc = height / 2f
        tS = minOf(width / (n * 1.1f + 2f), height / 6.6f)
        txt.textSize = (if (n > 8) 10f else 12f) * d

        // normal tiap sisi setelah diputar + pencahayaan
        for (f in 0 until 6) {
            val x1 = wnx[f] * tCy + wnz[f] * tSy
            val z1 = -wnx[f] * tSy + wnz[f] * tCy
            val y2 = wny[f] * tCp - z1 * tSp
            val z2 = wny[f] * tSp + z1 * tCp
            nz[f] = z2
            shade[f] = 0.5f + 0.5f * maxOf(0f, x1 * -0.4f + y2 * 0.7f + z2 * -0.6f)
        }

        // lantai dan label bulan
        val fb = 2 * n * 8
        val fw = n * 1.1f / 2f + 0.3f
        proj(fb, -fw, -1.4f, -1.5f); proj(fb + 1, fw, -1.4f, -1.5f)
        proj(fb + 2, fw, -1.4f, 1.5f); proj(fb + 3, -fw, -1.4f, 1.5f)
        for (k in 0 until n) proj(fb + 4 + k, (k - (n - 1) / 2f) * 1.1f, -1.4f, -1.7f)
        path.reset()
        path.moveTo(px[fb], py[fb]); path.lineTo(px[fb + 1], py[fb + 1]); path.lineTo(px[fb + 2], py[fb + 2]); path.lineTo(px[fb + 3], py[fb + 3])
        path.close()
        c.drawPath(path, floorP)

        // sudut tiap balok (baris depan = masuk, baris belakang = keluar)
        val total = 2 * n
        for (b in 0 until total) {
            val k = if (b < n) b else b - n
            val v = if (b < n) ins[k] else outs[k]
            val h = 3.2f * (v / max) * progress
            val xa = (k - (n - 1) / 2f) * 1.1f - 0.38f
            val xb = xa + 0.76f
            val za = (if (b < n) -0.75f else 0.75f) - 0.4f
            val zb = za + 0.8f
            for (i in 0 until 8) {
                val wx = if (i and 1 != 0) xb else xa
                val wy = if (i and 2 != 0) h - 1.4f else -1.4f
                val wz = if (i and 4 != 0) zb else za
                proj(b * 8 + i, wx, wy, wz)
            }
        }

        // kumpulkan sisi yang menghadap kamera, urutkan dari terjauh (painter's algorithm)
        var cnt = 0
        for (b in 0 until total) {
            for (f in 0 until 6) {
                if (nz[f] >= 0f) continue
                val fi = faceIdx[f]
                val base = b * 8
                keys[cnt] = (pz[base + fi[0]] + pz[base + fi[1]] + pz[base + fi[2]] + pz[base + fi[3]]) / 4f
                order[cnt] = b * 6 + f
                var j = cnt
                while (j > 0 && keys[j - 1] < keys[j]) {
                    val tk = keys[j]; keys[j] = keys[j - 1]; keys[j - 1] = tk
                    val to = order[j]; order[j] = order[j - 1]; order[j - 1] = to
                    j--
                }
                cnt++
            }
        }
        for (q in 0 until cnt) {
            val id = order[q]
            val b = id / 6
            val f = id % 6
            val fi = faceIdx[f]
            val base = b * 8
            path.reset()
            path.moveTo(px[base + fi[0]], py[base + fi[0]])
            path.lineTo(px[base + fi[1]], py[base + fi[1]])
            path.lineTo(px[base + fi[2]], py[base + fi[2]])
            path.lineTo(px[base + fi[3]], py[base + fi[3]])
            path.close()
            val col = if (b < n) colorIn else colorOut
            val sh = shade[f]
            fill.color = Color.rgb((Color.red(col) * sh).toInt(), (Color.green(col) * sh).toInt(), (Color.blue(col) * sh).toInt())
            c.drawPath(path, fill)
        }
        for (k in 0 until n) c.drawText(labels[k], px[fb + 4 + k], py[fb + 4 + k], txt)
    }
}

// Kartu dengan kilau cahaya yang menyapu perlahan (hanya menggambar satu persegi bergradasi per frame)
private class ShimmerLayout(ctx: Context) : LinearLayout(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val m = Matrix()
    private var shader: LinearGradient? = null
    private var band = 0f
    private var phase = 0f
    private var anim: ValueAnimator? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        band = w * 0.45f
        shader = LinearGradient(0f, 0f, band, 0f,
            intArrayOf(Color.argb(0, 255, 255, 255), Color.argb(70, 255, 255, 255), Color.argb(0, 255, 255, 255)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        paint.shader = shader
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 5200; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
            addUpdateListener { phase = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        super.onDetachedFromWindow()
    }

    override fun dispatchDraw(c: Canvas) {
        super.dispatchDraw(c)
        val sh = shader ?: return
        val p = phase / 0.62f
        if (p > 1f) return
        m.setSkew(-0.3f, 0f)
        m.postTranslate(-band + (width + band) * p, 0f)
        sh.setLocalMatrix(m)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }
}

// Latar aurora: tiga gumpalan warna lembut yang melayang pelan di belakang semua layar
private class AuroraView(ctx: Context) : View(ctx) {
    private val base = Paint()
    private val blobs = Array(3) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val cols = intArrayOf(Color.rgb(99,102,241), Color.rgb(14,165,233), Color.rgb(236,72,153))
    private val fx = floatArrayOf(1f, 2f, 1f)
    private val fy = floatArrayOf(1f, 1f, 2f)
    private val px = floatArrayOf(0f, 2.1f, 4.2f)
    private val py = floatArrayOf(1f, 3f, 5f)
    private var r = 1f
    private var t = 0f
    private var anim: ValueAnimator? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        base.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), Color.rgb(238,242,255), Color.rgb(250,245,255), Shader.TileMode.CLAMP)
        r = w * 0.75f
        for (i in 0 until 3) {
            val c = cols[i]
            blobs[i].shader = RadialGradient(0f, 0f, r, Color.argb(90, Color.red(c), Color.green(c), Color.blue(c)),
                Color.argb(0, Color.red(c), Color.green(c), Color.blue(c)), Shader.TileMode.CLAMP)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 36000; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
            addUpdateListener { t = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), base)
        val tau = 6.2831855f
        for (i in 0 until 3) {
            val cx = width * (0.5f + 0.42f * sin(tau * t * fx[i] + px[i]))
            val cy = height * (0.5f + 0.4f * cos(tau * t * fy[i] + py[i]))
            c.save()
            c.translate(cx, cy)
            c.drawCircle(0f, 0f, r, blobs[i])
            c.restore()
        }
    }
}

// Batang meter berbentuk pil, tumbuh dengan animasi saat muncul
private class BarMeter(ctx: Context) : AnimatedView(ctx) {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var ratio = 0f

    init { track.color = Color.rgb(226, 232, 240) }

    fun set(r: Float, color: Int) {
        ratio = r.coerceIn(0f, 1f)
        fill.color = color
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val h = height.toFloat()
        val rad = h / 2f
        rect.set(0f, 0f, width.toFloat(), h)
        c.drawRoundRect(rect, rad, rad, track)
        val w = width * ratio * progress
        if (w > 0f) {
            rect.set(0f, 0f, maxOf(w, h), h)
            c.drawRoundRect(rect, rad, rad, fill)
        }
    }
}

// Token desain: satu sumber nilai untuk warna, spasi (kelipatan 4dp), radius, dan gerak
private object Ds {
    val brand = Color.rgb(79, 70, 229)
    val violet = Color.rgb(124, 58, 237)
    val deep = Color.rgb(30, 27, 75)
    val accent = Color.rgb(14, 165, 233)
    val ink = Color.rgb(15, 23, 42)
    val mute = Color.rgb(100, 116, 139)
    val good = Color.rgb(22, 163, 74)
    val bad = Color.rgb(220, 38, 38)
    const val s2 = 8
    const val s3 = 12
    const val s4 = 16
    const val s5 = 20
    const val rMd = 20
    const val rLg = 28
}

// Spanduk bendera: tepi atas dan bawah bergelombang yang merambat dari tiang (kiri) ke ujung bebas (kanan).
// Koin dolar dan teks ikut berayun mengikuti gelombang, selalu bergerak. onDraw tanpa alokasi objek.
private class FlagHeader(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val rad = 24 * d
    private val amp = 6 * d
    private val notch = 16 * d
    private val seg = 28
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val coin = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG)
    private val drop = Paint(Paint.ANTI_ALIAS_FLAG)
    private val titleP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val subP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val topY = FloatArray(seg + 1)
    private val botY = FloatArray(seg + 1)
    private var title = CharArray(0)
    private var sub = CharArray(0)
    private var titleX = FloatArray(0)
    private var subX = FloatArray(0)
    private var t = 0f
    private var anim: ValueAnimator? = null

    init {
        coin.shader = RadialGradient(-rad * 0.35f, -rad * 0.35f, rad * 1.5f,
            Color.rgb(254, 240, 138), Color.rgb(217, 119, 6), Shader.TileMode.CLAMP)
        ring.style = Paint.Style.STROKE; ring.strokeWidth = 2 * d; ring.color = Color.argb(170, 146, 64, 14)
        glyph.textAlign = Paint.Align.CENTER; glyph.textSize = 28 * d; glyph.isFakeBoldText = true
        glyph.color = Color.rgb(120, 53, 15)
        drop.color = Color.argb(60, 0, 0, 0)
        titleP.color = Color.WHITE; titleP.isFakeBoldText = true
        titleP.setShadowLayer(3 * d, 0f, d, Color.argb(90, 0, 0, 0))
        subP.color = Color.argb(225, 224, 231, 255)
    }

    fun setTexts(a: String, b: String) {
        title = a.toCharArray(); sub = b.toCharArray()
        titleX = FloatArray(title.size); subX = FloatArray(sub.size)
        layoutText()
        invalidate()
    }

    private fun layoutText() {
        if (width <= 0 || title.isEmpty()) return
        val avail = width - (20 * d + 2 * rad + 14 * d) - 124 * d
        titleP.textSize = 28 * d
        val tw = titleP.measureText(title, 0, title.size)
        if (tw > avail && avail > 0f) titleP.textSize = maxOf(14 * d, 28 * d * avail / tw)
        var x = 0f
        for (i in title.indices) { titleX[i] = x; x += titleP.measureText(title, i, 1) }
        subP.textSize = 12 * d
        val sw = subP.measureText(sub, 0, sub.size)
        if (sw > avail && avail > 0f) subP.textSize = maxOf(9 * d, 12 * d * avail / sw)
        x = 0f
        for (i in sub.indices) { subX[i] = x; x += subP.measureText(sub, i, 1) }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        body.shader = LinearGradient(0f, 0f, w.toFloat(), 0f,
            intArrayOf(Color.rgb(79, 70, 229), Color.rgb(124, 58, 237), Color.rgb(14, 165, 233)), null, Shader.TileMode.CLAMP)
        layoutText()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2600; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
            addUpdateListener { t = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        super.onDetachedFromWindow()
    }

    // pergeseran vertikal di posisi x: kecil dekat tiang, membesar menuju ujung bebas
    private fun off(x: Float, w: Float): Float {
        val u = x / w
        return amp * (0.25f + 0.75f * u) * sin(6.2831855f * (u * 1.15f - t))
    }

    private fun slopeDeg(x: Float, w: Float): Float {
        val x1 = minOf(x + 2f, w)
        val x0 = maxOf(x - 2f, 0f)
        return Math.toDegrees(Math.atan(((off(x1, w) - off(x0, w)) / (x1 - x0)).toDouble())).toFloat()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f) return
        val padY = amp + 4 * d
        val n = seg
        for (i in 0..n) {
            val o = off(w * i / n, w)
            topY[i] = padY + o
            botY[i] = h - padY + o
        }
        // badan bendera dengan ekor berlekuk
        path.reset()
        path.moveTo(0f, topY[0])
        for (i in 1..n) path.lineTo(w * i / n, topY[i])
        path.lineTo(w - notch, (topY[n] + botY[n]) / 2f)
        for (i in n downTo 0) path.lineTo(w * i / n, botY[i])
        path.close()
        c.drawPath(path, body)
        // kilau dan bayangan kain mengikuti kemiringan gelombang
        for (i in 0 until n) {
            val sl = (topY[i + 1] - topY[i]) / (w / n)
            val a = (abs(sl) * 260f).toInt().coerceAtMost(70)
            shade.color = if (sl > 0f) Color.argb(a, 0, 0, 0) else Color.argb(a, 255, 255, 255)
            path.reset()
            path.moveTo(w * i / n, topY[i]); path.lineTo(w * (i + 1) / n, topY[i + 1])
            path.lineTo(w * (i + 1) / n, botY[i + 1]); path.lineTo(w * i / n, botY[i])
            path.close()
            c.drawPath(path, shade)
        }
        // logo koin dolar di pojok kiri atas, ikut berayun
        val cx = 20 * d + rad
        val cy = h / 2f + off(cx, w)
        c.save()
        c.translate(cx, cy)
        c.rotate(slopeDeg(cx, w) * 1.4f)
        c.drawCircle(1.5f * d, 3 * d, rad, drop)
        c.drawCircle(0f, 0f, rad, coin)
        c.drawCircle(0f, 0f, rad - 4 * d, ring)
        c.drawText("$", 0f, -(glyph.ascent() + glyph.descent()) / 2f, glyph)
        c.restore()
        // judul dan sapaan: tiap huruf bergerak mengikuti gelombang
        val tx0 = 20 * d + 2 * rad + 14 * d
        val y1 = h / 2f
        for (i in title.indices) {
            val x = tx0 + titleX[i]
            val o = off(x, w)
            c.save(); c.rotate(slopeDeg(x, w), x, y1 + o)
            c.drawText(title, i, 1, x, y1 + o, titleP)
            c.restore()
        }
        val y2 = y1 + 17 * d
        for (i in sub.indices) {
            val x = tx0 + subX[i]
            val o = off(x, w)
            c.save(); c.rotate(slopeDeg(x, w), x, y2 + o)
            c.drawText(sub, i, 1, x, y2 + o, subP)
            c.restore()
        }
    }
}
