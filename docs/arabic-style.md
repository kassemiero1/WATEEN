# Wateen Arabic style guide (Saudi)

Wateen's Arabic is natural, modern Saudi Arabic: a neutral Saudi base with a
light Najdi/Riyadh feel. It should read like a knowledgeable Saudi friend who
knows health, not like an English app translated into فصحى.

## Voice
Natural, warm, clear, confident, respectful. Short sentences. No classical
phrasing, no literal translation, no heavy slang, no forced jokes, nothing too
local to be understood across Saudi Arabia.

| Instead of (formal) | Write (Wateen) |
|---|---|
| مستوى تعافيك جيد اليوم | تعافيك اليوم ممتاز |
| تحتاج إلى المزيد من النوم | جسمك يحتاج نوم أكثر |
| معدل ضربات قلبك مرتفع | نبضك أعلى من المعتاد |
| كيف تشعر اليوم؟ | كيف حاس اليوم؟ |
| يُنصح بشرب المزيد من الماء | لا تنسى تشرب موية |
| قم بتسجيل وجبتك | وش أكلت اليوم؟ |
| لم يتم العثور على | ما لقينا |
| جارٍ البحث… | ندوّر… |
| يمكنك فعل ذلك لاحقًا | تقدر تسويها بعدين |

## Everyday words
الحين (now), للحين (yet), وش (what), زين (good), شوي (a bit), موية (water),
البارحة (last night), بكرة (tomorrow), عشان (so that), لين (until), بعدين
(later), حقك (your, for things like "your AI"), مو (not), ما فيه (there's no).

## By area
- **Greetings and Today**: warm. صباح الخير، هذا وضع جسمك اليوم.
- **Health insights**: clear and specific. تقلّب نبضك أعلى من معدلك.
- **Coach**: conversational and personal, same personality as English.
- **Nutrition**: Saudi food words: كبسة، مندي، جريش، سليق، مطازيز، لبن، فنجال قهوة، صحن، نص صحن.
- **Notifications**: short and direct. تعافيك جاهز.
- **Sleep**: friendly and supportive. حاول تكون في السرير قبل 11.
- **Ramadan**: respectful: السحور، الإفطار، الصيام، وقت الأكل.
- **Medical and safety**: no casual tone. Precise and serious; say to see a doctor (or call 997 in an emergency).
- **Errors**: say what happened and what to do: ما قدرنا نوصل للسوار. قرّبه وجرّب مرة ثانية.

## Terms
- Recovery = التعافي, Strain = الإجهاد, Sleep need = احتياجك من النوم, Sleep debt = نقص النوم.
- HRV = تقلّب النبض (keep "HRV" in charts and where space is tight), Resting HR = نبض الراحة.
- REM = نوم الأحلام / أحلام, Deep = عميق, Light = خفيف, Awake = صاحي.
- Band = السوار, Sensor = الحساس, Strap = السير, Pair = اقرن, Sync = زامن.
- Claim tags: Measured = مقاس, Estimate = تقدير, Pattern = نمط; "Likely related, not proven" = غالباً له علاقة، بس مو مثبت.
- Brand and tech names stay in Latin script: Whoop, Apple Health stays تطبيق الصحة, iPhone in prose = الآيفون.
- The person is addressed in the masculine by default; cycle-tracking text addresses women (سجّلي، تلبسين).

## Numbers, dates and units
Western digits by default (Arabic-Indic is a Settings option). Metric units:
ملغ، مل، سعرة، نبضة/د، دقيقة، ساعة. 24-hour Riyadh time. The Hijri date (Umm
al-Qura) is shown in Arabic beside the Gregorian date.

## How it's built
- All UI text lives in `Wateen/Resources/Localizable.xcstrings` (English keys, Saudi Arabic values). Text built in code goes through `tr("English format %@", …)`.
- The language is chosen in setup (first screen) and in Settings, independent of the iPhone language, and saved. Switching is live for the UI; Siri and notification texts follow on the next launch.
- Arabic turns on right-to-left layout. Charts with a time axis (hypnogram, dot strips) stay left-to-right, as time runs left to right in both languages.
- Coach and the meal estimator are told to reply in Saudi dialect when the app is in Arabic (`CoachContext.languageRules`).
