package com.wateen.android.l10n

// MARK: Arabic names for the scoreboard's method versions (MethodNames.swift).
// The versions are generated in the core with English names; scientists' and
// projects' names (NOOP, OpenStrap, Banister, Keytel, Malik...) and HRV/SD
// stay as they are, the rest is translated phrase by phrase.

object MethodNames {
    fun display(name: String): String {
        if (!L10n.isArabic) return name
        var s = name
        for ((en, ar) in phrases) s = s.replace(en, ar)
        for ((p, t) in patterns) s = p.replace(s, t)
        return s.replace(", ", "، ")
    }

    /** "Wateen v2" / "وتين، الإصدار 2". */
    fun versioned(name: String, version: String): String =
        if (L10n.isArabic) display(name) + " (" + tr("v%@", version) + ")" else "$name v$version"

    /** Longest first, so whole phrases win over their parts. */
    private val phrases = listOf(
        "Wateen window, NOOP stages" to "نافذة وتين ومراحل NOOP",
        "Wake gaps up to" to "دمج فترات الصحيان لين",
        "Wake only from bigger movements" to "صحيان من الحركات الكبيرة بس",
        "Wake from smaller movements" to "صحيان من الحركات الصغيرة",
        "Heavy smoothing" to "تنعيم قوي",
        "Light smoothing" to "تنعيم خفيف",
        "epochs" to "فترات",
        "More deep" to "عميق أكثر",
        "Less deep" to "عميق أقل",
        "More REM" to "أحلام أكثر",
        "Less REM" to "أحلام أقل",
        "Stillness" to "السكون",
        "-min window" to " د نافذة",
        "joined" to "مدموجة",
        "Blend of top 3" to "مزيج أفضل 3",
        "Wateen crossings" to "وتين (التقاطعات)",
        "Wateen peaks" to "وتين (القمم)",
        "NOOP session mean" to "متوسط جلسة NOOP",
        "Waking 5 minutes" to "أول 5 دقائق بعد الصحيان",
        "At lowest heart rate" to "عند أقل نبض",
        "Last deep sleep mean" to "متوسط آخر نوم عميق",
        "Last deep sleep" to "آخر نوم عميق",
        "Deep sleep mean" to "متوسط النوم العميق",
        "Light + deep mean" to "متوسط الخفيف والعميق",
        "Deep sleep" to "النوم العميق",
        "Sleep median" to "وسيط النوم",
        "Settled sleep" to "النوم المستقر",
        "Whole night" to "الليل كامل",
        "Last 3 h mean" to "متوسط آخر 3 س",
        "Last 3 h" to "آخر 3 س",
        "Peaks, light + deep only" to "القمم، الخفيف والعميق بس",
        "Peaks, mean of windows" to "القمم، متوسط النوافذ",
        "Peaks" to "القمم",
        "All sleep" to "كل النوم",
        "all sleep" to "كل النوم",
        "Light + deep" to "الخفيف والعميق",
        "light + deep" to "الخفيف والعميق",
        "Deep only" to "العميق بس",
        "deep only" to "العميق بس",
        "REM only" to "نوم الأحلام بس",
        "First 4 h" to "أول 4 س",
        "first 4 h" to "أول 4 س",
        "Last 4 h" to "آخر 4 س",
        "last 4 h" to "آخر 4 س",
        "calibrated" to "معايَر",
        "pooled" to "مجمّع",
        "log-mean" to "متوسط لوغاريتمي",
        "trimmed" to "متوسط مشذّب",
        "HRV-heavy blend" to "مزيج يميل لـ HRV",
        "HRV only" to "HRV بس",
        "resting HR" to "نبض الراحة",
        "sleep, temp" to "النوم، الحرارة",
        "sleep" to "النوم",
        "Banister log" to "Banister لوغاريتمي",
        "scale" to "مقياس",
        "Fox 220 − age" to "Fox 220 − العمر",
        "Edwards on % HR max" to "Edwards على نسبة أقصى نبض",
        "Lucia 3-zone" to "Lucia بثلاث نطاقات",
        "Keytel from" to "Keytel من",
        "robust" to "متين",
        "linear" to "خطي",
        "cdf" to "منحنى طبيعي",
        "step" to "خطوة",
        "-beat" to " نبضات",
        "Wateen" to "وتين",
        "median" to "الوسيط",
        "mean" to "المتوسط",
        "Lowest" to "أقل",
    )

    private val patterns = listOf(
        Regex("(\\d+)th percentile") to "المئين \$1",
        Regex("(\\d+)-min") to "\$1 د",
        Regex("(\\d+) d\\b") to "\$1 يوم",
        Regex("\\bmin\\b") to "د",
        Regex("\\bvar p(\\d+)") to "تباين p\$1",
        Regex("\\bHR p(\\d+)") to "نبض p\$1",
        Regex("\\bHRV p(\\d+)") to "HRV p\$1",
        Regex("\\((\\d+) فترات\\)") to "(\$1 فترات)",
    )
}
