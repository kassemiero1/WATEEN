package com.wateen.android.l10n

/**
 * Text that only the Android app shows (Android settings, permissions and
 * system names), in the same Saudi Arabic style as the iPhone catalog. Every
 * other string comes from the iPhone app's catalog.
 */
object AndroidStrings {
    val arabic: Map<String, String> = mapOf(
        "Bluetooth is off for Wateen. Allow Nearby devices for Wateen in Settings." to "البلوتوث مقفل لوتين. اسمح بـ«الأجهزة القريبة» لوتين من الإعدادات.",
        "Bluetooth is off. Turn it on in Quick Settings." to "البلوتوث مقفل. شغّله من الإعدادات السريعة.",
        "Couldn't search for bands. Turn Bluetooth off and on, then try again." to "ما قدرنا ندوّر على الأساور. طفّ البلوتوث وشغّله، وجرّب مرة ثانية.",
        "The band and this phone are out of step. In Settings > Connections > Bluetooth, unpair the band. Make sure no other app is using it, then pair again here." to
            "السوار والجوال مو متوافقين حالياً. من الإعدادات > الاتصالات > البلوتوث، ألغِ إقران السوار. تأكد إن ما فيه تطبيق ثاني يستخدمه، وبعدين اقرنه من هنا مرة ثانية.",
        "Allow Nearby devices" to "اسمح بالأجهزة القريبة",
        "Wateen needs Nearby devices permission to find and connect to your band." to "وتين يحتاج إذن «الأجهزة القريبة» عشان يلقى السوار ويتصل فيه.",
        "Band connection" to "اتصال السوار",
        "Keeps the band connected so nights and live heart rate are saved." to "يخلي السوار متصل عشان تنحفظ الليالي ونبض القلب المباشر.",
        "Wateen is connected to your band" to "وتين متصل بالسوار",
        "Alarm" to "المنبه",
        "Stop" to "إيقاف",
        "Snooze" to "غفوة",
        "Touch and hold an entry to delete it." to "اضغط مطولاً على أي إدخال لحذفه.",
        "Clear" to "مسح",
        "Look up" to "ابحث",
        "Allow alarms for Wateen" to "اسمح بالمنبهات لوتين",
        "Allow \"Alarms & reminders\" for Wateen in Settings to use the phone alarm." to "اسمح بـ«المنبهات والتذكيرات» لوتين من الإعدادات عشان تستخدم منبه الجوال.",
        "Phone alarm set. It rings even in Silent mode." to "تم ضبط منبه الجوال. يرن حتى لو الجوال على الصامت.",
        "Make sure Samsung Health, Whoop or your other apps share sleep with Health Connect." to "تأكد إن Samsung Health أو Whoop أو تطبيقاتك الثانية تشارك النوم مع Health Connect.",
        "Tap below and allow Sleep and Resting heart rate." to "اضغط تحت واسمح بـ«النوم» و«نبض القلب وقت الراحة».",
        "Wateen reads them on this iPhone; nothing is sent anywhere." to "وتين يقراها على هالجوال، وما ينرسل شي لأي مكان.",
        "Reading Health Connect…" to "جاري القراءة من Health Connect…",
        "Import again" to "استيراد مرة ثانية",
        "Health Connect has no sleep yet. Apps like Samsung Health or Whoop write it there." to "ما فيه نوم في Health Connect للحين. تطبيقات مثل Samsung Health وWhoop تحفظه فيه.",
        "Allow Sleep and Resting heart rate for Wateen in Health Connect to import." to "اسمح لوتين بـ«النوم» و«نبض القلب وقت الراحة» في Health Connect عشان تستورد.",
        "Health Connect isn't on this phone. Install it from Google Play." to "Health Connect مو موجود على هالجوال. نزّله من Google Play.",
        "Sleep nights fill your history where the band and Whoop have none, and don't set your recovery baseline." to "ليالي النوم تكمّل سجلك في الأيام اللي ما فيها بيانات من السوار أو Whoop، وما تحدد خط الأساس للتعافي.",
        // ECG (Whoop MG)
        "ECG" to "تخطيط القلب",
        "Take a 30-second ECG with your Whoop MG." to "سوّ تخطيط قلب لمدة 30 ثانية بسوار Whoop MG.",
        "Take an ECG" to "سوّ تخطيط قلب",
        "ECG needs a Whoop MG. This band is a Whoop 5.0, or Wateen hasn't recognised it yet." to "تخطيط القلب يحتاج Whoop MG. هذا السوار Whoop 5.0، أو وتين ما تعرّف عليه للحين.",
        "How to take it" to "طريقة القياس",
        "Sit still and rest your arm on a table. Touch the band's clasp with a finger of your other hand and hold it there for 30 seconds." to
            "اجلس بهدوء وحط يدك على طاولة. المس قفل السوار بإصبع من يدك الثانية وخله عليه 30 ثانية.",
        "Which wrist is the band on?" to "السوار على أي يد؟",
        "Left" to "اليسار",
        "Right" to "اليمين",
        "%lld s" to "%lld ث",
        "Start ECG" to "ابدأ التخطيط",
        "Connect the band first: open Wateen near it and wait for Connected." to "وصّل السوار أول: افتح وتين قريب منه وانتظر لين يطلع «متصل».",
        "Wateen is not a medical device. It shows the raw trace from the band and can't tell you whether your rhythm is normal. If you have chest pain, fainting or a racing heartbeat, see a doctor or call 997." to
            "وتين مو جهاز طبي. يعرض إشارة السوار الخام وما يقدر يحدد إذا نظم قلبك طبيعي. إذا عندك ألم في الصدر أو إغماء أو خفقان سريع، راجع الطبيب أو اتصل على 997.",
        "Starting…" to "جاري البدء…",
        "Ready" to "جاهز",
        "ECG needs a Whoop MG." to "تخطيط القلب يحتاج Whoop MG.",
        "The band didn't answer. Keep it close and try again." to "السوار ما رد. قرّبه وجرّب مرة ثانية.",
        "The band said no. Close the Whoop app and try again." to "السوار رفض. سكّر تطبيق Whoop وجرّب مرة ثانية.",
        "Waiting for the trace. Keep your finger on the clasp." to "ننتظر الإشارة. خل إصبعك على القفل.",
        "Recording. Hold still." to "جاري التسجيل. لا تتحرك.",
        "Touch the clasp with your finger." to "المس القفل بإصبعك.",
        "Done. Your trace is above." to "خلصنا. الإشارة فوق.",
        "No trace came from the band." to "ما وصلت أي إشارة من السوار.",
        "ECG trace" to "إشارة تخطيط القلب",
        // Daily report (Telegram)
        "Daily report" to "التقرير اليومي",
        "Once a day, Wateen sends one Telegram message with last night's sleep, recovery, HRV, resting heart rate and strain, plus a file with the band's data from the last 36 hours and any Whoop export you imported. It goes straight from this phone to Telegram. Nothing else is sent: no food logs, no location, no AI chats." to
            "مرة باليوم، وتين يرسل رسالة وحدة في Telegram فيها نومك البارحة والتعافي وHRV ونبض الراحة والإجهاد، ومعها ملف فيه بيانات السوار لآخر 36 ساعة وأي تصدير من Whoop استوردته. تروح من جوالك لـTelegram مباشرة. وما يُرسل غيرها: لا سجل أكل، ولا موقع، ولا محادثات الذكاء الاصطناعي.",
        "Paste the bot token" to "الصق رمز البوت",
        "Connect" to "وصّل",
        "Reports go to %@ on Telegram." to "التقارير تروح لـ%@ في Telegram.",
        "Sends to" to "يرسل إلى",
        "Send every day" to "أرسل كل يوم",
        "Send at" to "وقت الإرسال",
        "Include raw Bluetooth data" to "أرفق بيانات البلوتوث الخام",
        "Bigger file, but it lets the scores be worked out again with better methods." to "الملف أكبر، بس يخلي النتائج تنحسب من جديد بطرق أفضل.",
        "Send now" to "أرسل الحين",
        "Sent." to "تم الإرسال.",
        "Last sent %@." to "آخر إرسال %@.",
        "Stop and remove" to "إيقاف وحذف",
        "Stop the daily report?" to "توقف التقرير اليومي؟",
        "Wateen stops sending and forgets the bot. Reports already sent stay in Telegram." to "وتين يوقف الإرسال وينسى البوت. التقارير اللي انرسلت تبقى في Telegram.",
        "That bot token isn't right. Copy it again from the message you were sent." to "رمز البوت مو صحيح. انسخه مرة ثانية من الرسالة اللي وصلتك.",
        "No one has started this bot yet. Ask the person who sent it to open the bot in Telegram and tap Start, then try again." to "محد فتح هذا البوت للحين. اطلب من اللي أرسله لك يفتح البوت في Telegram ويضغط Start، وبعدين جرّب مرة ثانية.",
        "Set up the Telegram bot first." to "جهّز بوت Telegram أول.",
        "Turn off demo mode first. Demo numbers are never sent." to "طفّ وضع التجربة أول. أرقام التجربة ما تنرسل أبد.",
        "No internet connection. Wateen tries again in an hour." to "ما فيه اتصال بالإنترنت. وتين بيحاول مرة ثانية بعد ساعة.",
        "Share a daily report?" to "تشارك تقرير يومي؟",
        "Optional. If a friend is helping test Wateen, paste the Telegram bot token they sent you. Each day Wateen sends them your scores and the band's data, so you don't have to send screenshots. You can turn it off any time in Settings." to
            "اختياري. إذا فيه صديق يساعد في تجربة وتين، الصق رمز بوت Telegram اللي أرسله لك. كل يوم وتين يرسل له نتائجك وبيانات السوار، عشان ما تحتاج ترسل صور شاشة. تقدر توقفه أي وقت من الإعدادات.",
    )
}
