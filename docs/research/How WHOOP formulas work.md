# Outsiders rebuild WHOOP's Recovery from HRV

WHOOP has never published its formulas, but its own statements, its patents and a handful of hobbyists who fitted equations to their own data now agree on the basic recipe for Recovery: **the score is mostly about how tonight's heart rate variability (HRV) compares with your own recent normal**, adjusted by how well you slept, with resting heart rate and breathing rate playing smaller roles, and the result is squeezed onto a 0-100 scale by an S-shaped curve. WHOOP says HRV counts most, then resting heart rate, then sleep, and that breathing rate only matters when it rises above your usual level; it gives no numbers. The best public attempt to copy it, the GitHub project majcheradam/whoop-formulas, lands within about 4.3 points of WHOOP on average, but only for the one person whose data it was built on. On the Wateen user's own 3 weeks of data, Wateen's current formula already does better than that project's equation as published (about 5 points of average error against about 8), mainly because whoop-formulas' numbers are tuned to someone else and need months of history; but its equation got the hardest day, 20 December, almost exactly right (52 against WHOOP's 51), which points to something Wateen is missing. Strain, Sleep Need and Sleep Performance turn out to be easier to copy than Recovery: public fits match WHOOP to within a few minutes or a couple of points. For Wateen, the biggest gains probably come from measuring HRV the way WHOOP now says it does, comparing it against both a 1-week and a 1-month normal, and treating breathing rate as a penalty that only applies when it is clearly high. Those are untested ideas, listed in order at the end. WHOOP is suing another app, Bevel, over four patents, which is worth knowing about before copying WHOOP's features closely.

A note on sources: the session's network blocked whoop.com, WHOOP's support and community sites, the main patent databases, Reddit and several blogs. Much of what follows about WHOOP's own statements and patents comes from search-engine extracts of those pages, not full reads, so exact wording should be re-checked before anything is hard-coded. The GitHub projects were read directly.

## WHOOP names four inputs and ranks them, but publishes no weights

WHOOP's own help pages say Recovery is "calculated based on your heart rate variability (HRV), resting heart rate (RHR), and sleep performance", that it "now factors in respiratory rate as well", and that on WHOOP 4.0 and later, blood oxygen and skin temperature "are included" too ([WHOOP Community FAQ](https://www.community.whoop.com/t/what-is-the-recovery-score-and-how-is-it-calculated/107); [WHOOP Locker](https://www.whoop.com/us/en/thelocker/how-does-whoop-recovery-work-101/)). Its podcasts and articles describe **HRV as the most heavily weighted input**, resting heart rate as "context" and sleep as "supporting information" ([WHOOP Podcast 40](https://www.whoop.com/us/en/thelocker/podcast-40-whoop-recovery-maximize-readiness/)). Resting heart rate earns its place mainly in odd cases such as "parasympathetic saturation", where a very fit, well-rested person shows low HRV together with a low resting heart rate ([WHOOP Podcast 29](https://www.whoop.com/us/en/thelocker/podcast-29-heart-rate-variability-hrv/)). WHOOP's patents add one input the app never mentions: an "exemplary" Recovery that is "a weighted combination of the user's heart rate variability (HRV), resting heart rate, sleep quality indicated by a sleep score, and recent strain" ([Bevel complaint quoting WHOOP's patent text](https://ai-lab.exparte.com/case/dct/ded/1:26-cv-00289/doc/1)). No patent extract seen in this research gives weights, baseline lengths or the curve.

**Breathing rate joined in July 2020 as the "4th pillar"**, and WHOOP said it changes the score only when breathing rate is elevated above the member's own baseline, particularly when Recovery is already low, so most members would see little or no change ([WHOOP Locker: Recovery now factors in respiratory rate](https://whoop.com/en-gb/thelocker/adding-respiratory-rate-to-recovery); [WHOOP Podcast 84](https://www.whoop.com/us/en/thelocker/podcast-84-recovery-update/)). In other words, it behaves like a one-sided penalty, not a symmetric "lower is better" term. Blood oxygen and skin temperature are described as illness-prediction signals that feed Recovery ([WHOOP Support: SpO2](https://support.whoop.com/APP_FEATURES__COACHING/Understanding_Your_WHOOP_Features/4.0_Sensor_Feature:_Measuring_Blood_Oxygen_Levels_(SPO2))), with no thresholds published.

### The HRV measurement moved from one 5-minute window to the whole night

How WHOOP measures HRV matters as much as how it weighs it. HRV is RMSSD in milliseconds ([developer.whoop.com](https://developer.whoop.com/docs/developing/user-data/recovery)). WHOOP's patent US 9,750,415 computes it at the end of the **last slow-wave (deep) sleep period before waking** ([USPTO 9750415](https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/9750415)), and a May 2023 research FAQ still said "usually the last 5-minute episode of the last Slow Wave Sleep period" ([WHOOP Unite Research FAQs](https://www.sensorlab.arizona.edu/sites/default/files/2023-05/WHOOP%20Unite%20Research%20FAQs_0.pdf)). WHOOP's current support page instead describes **"a weighted average across your entire night of sleep, with more weight given to slow-wave sleep (SWS) and later stages of the night"** ([WHOOP Support: WHOOP Recovery](https://support.whoop.com/s/article/WHOOP-Recovery?language=en_US)). A company-voice reply on WHOOP's forum (about August 2025; the author's staff role could not be confirmed) adds the mechanics: 5-minute windows stepping forward every 30 seconds across the night, wake periods removed, then a weighted average, and concedes that unusually high variability "can still impact the score more than we'd like" ([WHOOP Community](https://community.whoop.com/t/hrv-extreme-spikes/6472/31)). Resting heart rate is "a dynamic average weighted toward your last period of slow-wave sleep" ([WHOOP Locker](https://www.whoop.com/us/en/thelocker/what-your-normal-heart-rate-can-tell-you/)). The exact weighting is unpublished, and the switch date is unknown (some time between mid-2023 and mid-2025), so older copies built on "last deep-sleep window" are likely biased against today's numbers.

### Baselines, calibration and the 0-100 scale

Recovery first appears on **day 4** of wear, and the personal baseline is "complete" after 30 Recoveries, after which WHOOP keeps using the most recent 30 days ([WHOOP Support: First 30 Days](https://support.whoop.com/hc/en-us/articles/360057137353-What-to-Expect-in-Your-First-30-Days)). Search extracts of the support page mention comparing HRV "to your 30-day baseline" ([WHOOP Support](https://support.whoop.com/s/article/WHOOP-Recovery?language=en_US)), and WHOOP's founder has spoken of 3-, 7- and 30-day comparisons ([WHOOP Podcast 74](https://www.whoop.com/us/en/thelocker/podcast-74-story-of-whoop/)). Whether that baseline is a mean, median or weighted average is not disclosed. The bands are **green 67-100, yellow 34-66, red 0-33** (one guide says 1-99), the score does not change during the day unless sleep is edited, and the **average member Recovery is 58%** ([WHOOP Locker: Member averages](https://www.whoop.com/us/en/thelocker/member-averages-recovery-strain-sleep-hrv/)). That average sits just under green, which suggests an "ordinary" night maps to the high 50s or low 60s rather than to 50.

## Every serious copy lands on the same S-curve around a personal baseline

Independent attempts differ in detail but share a shape: compute how far tonight's HRV sits from your own recent normal (as a log-ratio or z-score), add a sleep term, and pass the total through a logistic curve to get 0-100.

The most detailed is **majcheradam/whoop-formulas**, an MIT-licensed project posted around 16 December 2026, with 2 stars and all 19 commits made within about an hour on 17 December ([GitHub](https://github.com/majcheradam/whoop-formulas)). It was fitted to **one wearer**: 660 cycles from January 2025 to November 2026 on WHOOP 4.0 and then MG ([METHODS.md](https://github.com/majcheradam/whoop-formulas/blob/main/docs/METHODS.md)). It cites no WHOOP patents or documents, and its NOTICE says it borrows formulas and constants from an earlier project, wearable5.0, so the two are not independent evidence. Its Recovery reaches a **mean absolute error of 4.34 points on 388 nights**, with 43% of nights within 3 points, scored "walk-forward" (each night predicted only from earlier data) ([results.md](https://github.com/majcheradam/whoop-formulas/blob/main/results.md)). The author warns that the shape was chosen while looking at the same data, so the margin is "somewhat optimistic", and that nothing has been tested on a second WHOOP wearer ([METHODS.md](https://github.com/majcheradam/whoop-formulas/blob/main/docs/METHODS.md)).

Three of its findings stand out. First, **it uses two baselines**: the median HRV of the last 7 nights and of the last 30, plus a penalty when the 7-night median has dropped below the 30-night one, and a penalty when HRV has been jumpy over the past month. Second, **sleep performance is the second driver**, and its effect doubles below 65%. Third, and in tension with WHOOP's own description, **resting heart rate, breathing rate, skin temperature and blood oxygen "add little or nothing"** once HRV and sleep are in, and machine-learning models on about 60 inputs "do not clearly improve it" ([METHODS.md](https://github.com/majcheradam/whoop-formulas/blob/main/docs/METHODS.md)). The author also notes that errors on neighbouring nights are still correlated (about 0.4), meaning some slow-moving input is still missing. Its binned real WHOOP data shows how strongly HRV drives the score for that wearer:

| Tonight's HRV vs 30-night median | Average WHOOP Recovery |
|---|---:|
| about 26% below | 36% |
| about 15% below | 48% |
| equal | 69% |
| about 15% above | 87% |
| about 29% above | 93% |

Source: [WHAT_MOVES_SCORES.md](https://github.com/majcheradam/whoop-formulas/blob/main/docs/WHAT_MOVES_SCORES.md). The curve is **steeper above baseline than below** (roughly 7 against 4.6 in logit slope, by the researchers' own calculation), so a good night lifts the score faster than a bad night drops it.

Other attempts are weaker but point the same way. LeonardSEO/wearable5.0's model uses a logistic of ln(HRV ÷ a shrunk all-history average), a sleep term and a resting-heart-rate term; it scored 7.4% of scale on its author and 9.8-11.9 points on the whoop-formulas author ([wearable5.0](https://github.com/LeonardSEO/wearable5.0); [results.md](https://github.com/majcheradam/whoop-formulas/blob/main/results.md)). NOOP's "Charge" uses design weights (HRV 55%, resting HR 20%, sleep 15%, breathing 5%, skin temperature 5%) and ran **11.9 points low** on average as shipped, improving to 6.7 when recalibrated to the wearer ([RecoveryScorer.swift](https://github.com/ryanbr/noop/blob/main/Packages/StrandAnalytics/Sources/StrandAnalytics/RecoveryScorer.swift); [results.md](https://github.com/majcheradam/whoop-formulas/blob/main/results.md)). A 2022 linear regression on one person's export explained 79% of the variance with HRV (+0.97 points per ms), resting HR (−0.73 per bpm) and hours of sleep (+1.96 per hour) ([RPubs](https://rstudio-pubs-static.s3.amazonaws.com/896715_0cb97b951bcf40e0ac3b7bf5ffcd01d9.html)). The lesson from that spread is that **constants do not travel between people**: a formula fitted on one wearer loses several points on another, while refitting to the wearer recovers most of it. Every public result is n = 1; no multi-user fit against real WHOOP scores exists.

### The equations, for reference

whoop-formulas writes Recovery as follows ([README](https://github.com/majcheradam/whoop-formulas); constants from [constants.json](https://github.com/majcheradam/whoop-formulas/blob/main/constants.json)):

```
recovery = 100 / (1 + e^-(0.63 + H + S))
H = 2.96a + 5.13a² + 3.87b² + 0.51·b/v − 1.22·max(b − a, 0) − 0.62·ln(v/0.15)
S = 0.197p + 0.198·min(p + 1, 0) − 0.006(c − 60)

a = ln(tonight's HRV / median HRV of last 7 nights)
b = ln(tonight's HRV / median HRV of last 30 nights)
v = standard deviation of ln(HRV) over last 30 nights
p = (sleep performance − 75) / 10
c = sleep consistency %   (missing counts as 80; needs ≥10 past nights)
```

With both medians equal, v = 0.15, sleep performance 80 and consistency 80, the equation gives:

| HRV ÷ baseline | 0.8 | 0.9 | 1.0 | 1.1 | 1.2 | 1.3 |
|---|---:|---:|---:|---:|---:|---:|
| Recovery | 41 | 51 | 65 | 79 | 89 | 95 |

Two cautions apply. The squared terms make the curve **turn back up far below baseline** (37 at 0.7 but 43 at 0.6), an artifact anyone reusing it must guard against. And its sleep-consistency weight is negative (more consistency, slightly lower Recovery), which is counter-intuitive and was picked on the same data it was tested on. Recovery error depended heavily on history: **7.2 points when fitted on 30 nights, 5.0 on 90 and 4.8 on 120 or more** ([METHODS.md](https://github.com/majcheradam/whoop-formulas/blob/main/docs/METHODS.md)).

For comparison, NOOP maps a weighted z-score through `100/(1+e^(−1.6(z + 0.20)))`, chosen so that an average night gives about 58%, WHOOP's published member average ([RecoveryScorer.swift](https://github.com/ryanbr/noop/blob/main/Packages/StrandAnalytics/Sources/StrandAnalytics/RecoveryScorer.swift)).

## Strain and sleep scores are far easier to match than Recovery

Officially, Strain is a non-linear 0-21 score built from time at elevated heart rate relative to **heart-rate reserve** (the gap between resting and maximum heart rate), plus muscular load since Strength Trainer launched in 2023 ([WHOOP Support: Max HR and zones](https://support.whoop.com/s/article/What-is-Max-Heart-Rate-and-How-Do-I-Adjust-It); [WHOOP Locker: Strength Trainer](https://www.whoop.com/us/en/thelocker/introducing-strength-trainer-a-new-way-to-quantify-the-impact-of-your-strength-training/)). Sleep Need is officially **baseline + recent strain + sleep debt − naps**, with an average baseline of 7.6 hours and the example that "a 15.0 Day Strain adds 37 minutes" ([WHOOP Support: Sleep Need](https://support.whoop.com/hc/en-us/articles/360023075574-How-is-Tonight-s-Sleep-Need-calculated-)). Text indexed from WHOOP's sleep-coaching patents describes the same structure ([USPTO 11627946](https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/11627946)). Sleep Performance used to be simply hours slept ÷ hours needed; since about May 2025 it combines sufficiency, consistency, efficiency and sleep stress, with weights unpublished ([WHOOP Support: WHOOP Sleep](https://support.whoop.com/s/article/WHOOP-Sleep?language=en_US); [Gadgets & Wearables](https://gadgetsandwearables.com/2025/05/05/whoop-new-sleep-score-metric/)). Because Sleep Performance feeds Recovery, that change likely nudged Recovery too.

whoop-formulas reports much tighter fits for these than for Recovery ([results.md](https://github.com/majcheradam/whoop-formulas/blob/main/results.md)):

| Score | whoop-formulas error (one wearer) | NOOP as shipped |
|---|---|---|
| Activity strain | 0.23 on the 0-21 scale (n = 195) | 1.83 |
| Day strain (heart rate only) | 1.10 (n = 227) | 4.72 |
| Heart-rate zones | 3.2% of workout time misplaced | — |
| Sleep need | 3.2 minutes (n = 404) | 131 minutes |
| Sleep debt | 2.0 minutes | 39 minutes |
| Sleep performance | 1.6 points | 9.2 points |

The formulas behind those numbers ([README](https://github.com/majcheradam/whoop-formulas); [formulas.py](https://github.com/majcheradam/whoop-formulas/blob/main/formulas.py)):

```
Strain       = 3.76 + 8.53·ln(1 + 0.0106·load)
               load = Σ over minutes of e^(5.99(x − 0.5)),  x = (HR − resting)/(max − resting)
               only minutes above x ≈ 0.31 count; resting = mean RHR of last 28 nights
Zones        = resting + {0.4, 0.6, 0.7, 0.8, 0.9} × (max − resting)
Sleep need   = 465 + 9.57·d^−0.28·e^(0.156d) + debt − naps       (d = day strain)
Sleep debt   = k × (last night's need − last night's sleep), 0 to 127.8 min,
               k = 9/14 if last sleep performance > 74%, else 1/2   (switch rule is a guess)
Sleep perf.  = 71 / (1 + e^(−8.35(r − 0.449))) + 0.19c + 0.37f − 33.8
               r = asleep/need (max 1), c = consistency %, f = efficiency %
```

The strain term adds 13, 24, 41 and 61 minutes at day strain 5, 10, 14 and 17. A separate NOOP fork found a simpler rule, **7.3 minutes per strain point above 10**, which reproduces WHOOP's official "15.0 adds 37 minutes" example almost exactly ([reinmaker/noop PR #56](https://github.com/reinmaker/noop/pull/56)). In the strain curve, one minute at 80% of heart-rate reserve counts as much as six at 50% ([WHAT_MOVES_SCORES.md](https://github.com/majcheradam/whoop-formulas/blob/main/docs/WHAT_MOVES_SCORES.md)). The baseline sleep need (about 465 minutes) and maximum heart rate (194) are that wearer's personal values. The project's own confidence ranking puts zones and activity strain as "most solid", Recovery's core terms as "good", and the later Recovery terms as "less certain" ([CHANGELOG.md](https://github.com/majcheradam/whoop-formulas/blob/main/CHANGELOG.md)).

## On the user's own data, Wateen beats the published equation but misses a pattern

A local test in this session (not from the web) compared both approaches against the user's WHOOP export for 1-20 December 2026. Wateen's current Recovery (build #375) is also an S-curve: it blends personal z-scores of HRV, resting heart rate, breathing rate and sleep performance, and maps them through `100/(1+e^-(0.35 + 0.9·blend))`, clamped to 1-99. Fed WHOOP's own measured inputs, it missed WHOOP by **4.94 points on average** over 16 days; fed the band's own measurements, by **6.0 points** (the older linear version missed by 7.9). The whoop-formulas equation, used exactly as published on WHOOP's inputs and with only up to 20 earlier nights for its baselines, missed by **about 8.3 points** over 15 days.

| Day (Dec) | WHOOP | Wateen (band inputs) | whoop-formulas (WHOOP inputs) |
|---|---:|---:|---:|
| 5 | 70 | 70 | — |
| 6 | 45 | 48 | 58 |
| 7 | 39 | 41 | 33 |
| 8 | 34 | 43 | 38 |
| 9 | 24 | 19 | 19 |
| 10 | 69 | 63 | 78 |
| 11 | 88 | 89 | 97 |
| 12 | 48 | 56 | 76 |
| 13 | 70 | 70 | 70 |
| 14 | 50 | 63 | 55 |
| 15 | 33 | 31 | 52 |
| 16 | 77 | 65 | 80 |
| 17 | 27 | 26 | 33 |
| 18 | 28 | 22 | 41 |
| 19 | 85 | 73 | 84 |
| 20 | 51 | 35 | 52 |

The result cuts both ways. The published constants clearly **do not transfer**: whoop-formulas misses badly on 12, 15 and 18 December, as expected for numbers fitted to another person and baselines built on only three weeks of history. But it hits **20 December (52 against 51), 19 December (84 against 85) and 13 December (70 against 70)**, the first two being among Wateen's worst days. On 20 December, Wateen's formula gives only about 43-47 even on WHOOP's own inputs, and about 4 points of the band's further shortfall trace to its breathing rate reading (18.5 against WHOOP's 18.3, and above the user's baseline). Refitting Wateen's weights lowered band-input error to about 4.9 but moved 20 December only to about 40. That suggests a structural gap rather than a tuning one: whoop-formulas' 7-night-versus-30-night HRV comparison, which ignores breathing rate entirely, explains a day where HRV sat near its median and WHOOP was not penalising breathing.

A second pattern shows in the table: with band inputs, Wateen **underestimates the high days** (16 December 77 → 65, 19 December 85 → 73) and **overestimates several middling ones** (8 December 34 → 43, 14 December 50 → 63). That is what a curve too flat at the top would produce, and it matches the steeper-above-baseline shape outsiders found, though input differences could also explain it. Sixteen days is a small sample, and one or two days move the averages noticeably, so none of these differences is statistically settled.

## WHOOP is enforcing patents against a score-copying app

On 17 March 2026 WHOOP sued Finerpoint, Inc. (d/b/a Bevel), an app that computes WHOOP-like scores from other hardware, in the US District Court for Delaware (case 1:26-cv-00289), asserting **four patents: US 11,602,279, 11,627,946, 12,220,112 and 12,318,226**, described as covering exercise recommendations, cycle-based sleep coaching, cycle-based workout coaching and determining sleep need from physiological measurements ([Justia docket](https://dockets.justia.com/docket/delaware/dedce/1:2026cv00289/92454); [the5krunner](https://the5krunner.com/2026/04/04/whoop-sues-bevel/); [complaint](https://ai-lab.exparte.com/case/dct/ded/1:26-cv-00289/doc/1)). The complaint quotes the shared patent language describing Recovery as a weighted combination of HRV, resting heart rate, sleep score and recent strain. A further sleep-need patent, US 12,765,843, was reported granted on 20 October 2026 ([the5krunner](https://the5krunner.com/2026/10/22/3-trademark-patent-filing-week-ending-22-october-2026/)), and 2026 WHOOP filings cover breathing-rate variability as a recovery and sleep-staging signal ([Wareable](https://www.wareable.com/wearable-tech/whoop-respiratory-rate-variability-patent-exclusive)). The outcome of the Bevel case was not found. Wateen has features in some of the same areas (sleep need, strain targets), so any question about risk belongs with a patent lawyer; this report is not legal advice.

## Ideas Wateen could test next (all untested)

None of the following has been tried. They are ordered by how much each is likely to close the gap, judged from the evidence above. Under the project's standing rule, any change to a calculation needs the owner's sign-off before it ships, and each should be judged walk-forward (predict each day only from earlier days) against the user's WHOOP export.

**1. Measure HRV and resting heart rate the way WHOOP now describes (untested).** The jump from 4.94 to 6.0 points when switching from WHOOP's inputs to the band's own shows that roughly a fifth of the error is in the measurements, not the formula. Computing RMSSD over 5-minute windows stepped every 30 seconds through the night, dropping awake periods, and weighting deep sleep and the later part of the night more heavily would mirror WHOOP's current statement. Resting heart rate could be weighted toward the last deep-sleep period. The test is simple: compare band HRV and resting HR against WHOOP's values night by night before and after.

**2. Add a short-versus-long HRV baseline to Wateen's blend (untested).** Keep Wateen's formula but add tonight's HRV against the 7-night median alongside the 30-night one, plus a term for when the 7-night median has fallen below the 30-night median. This is the feature that let whoop-formulas hit 19 and 20 December. Using medians of log HRV rather than means would also make the baseline robust to single odd nights.

**3. Make breathing rate a true one-sided penalty with a dead zone (untested).** WHOOP says breathing rate only bites when it is elevated, mostly on already-low days. Applying no penalty until it exceeds the personal baseline by a clear margin, and scaling it up when the rest of the score is low, would have removed most of the roughly 4-point breathing-rate hit on 20 December. Checking whether the band reads breathing rate consistently higher than WHOOP, and correcting for that offset, belongs in the same test.

**4. Steepen the curve above baseline (untested).** Wateen's band-input scores run low on high days and high on middling ones. Letting the HRV term rise faster above baseline than below, as outsiders' data shows, could fix both. If squared terms are used, the score should be forced to keep falling as HRV falls, to avoid the upturn seen in whoop-formulas' low tail.

**5. Reshape the sleep term (untested).** Give sleep performance a doubled penalty below about 65% and flatten it above about 85%, matching both the fitted equation and the binned WHOOP averages (28% Recovery when sleep performance was below 50%, no further gain above 85%).

**6. Plan a per-user refit once enough history exists (untested).** Error fell from 7.2 points with 30 nights to about 4.8 with 120 or more in whoop-formulas. A refit of Wateen's weights every couple of weeks, pulled toward the current weights so it cannot swing wildly, would become worthwhile at around 90 nights of paired WHOOP data, which this user would reach around March 2027 with continued wear.

**7. Copy the better-matched Strain and Sleep Need shapes, heart-rate only (untested).** The heart-rate-reserve strain curve with a 28-night resting baseline, and a sleep need of baseline + about 7.3 minutes per strain point above 10 + half to nine-fourteenths of last night's shortfall (capped at 127.8 minutes) − naps, could be tried against the user's export. Per the project's earlier decision, Strain stays heart-rate only, so WHOOP's muscular-load component would be left out.

**8. Treat the first three days as calibrating (untested).** Match WHOOP by showing no Recovery on nights 1-3, then using all available nights up to a rolling 30.

## Conclusion

The research shifts the question from "what are WHOOP's weights?" to "what is WHOOP comparing against, and how does it measure it?" Outsiders who fit WHOOP's numbers find that the answer is mostly HRV against two personal baselines, a sharp penalty for poor sleep, and very little else on ordinary days; WHOOP's own talk of resting heart rate and breathing rate seems to matter mainly at the edges, in illness or unusual physiology, which average-error fits barely see. For Wateen, that means its existing formula is already in the right family and better tuned to this user than any public equation, but it is probably over-weighting breathing rate on normal days, missing the short-term-versus-long-term HRV signal, and inheriting roughly a fifth of its error from how the band measures HRV.

The honest limit is that every public model, including Wateen's own test, rests on one person and a few weeks to two years of data, with WHOOP's own pages often seen only through search snippets. Matching WHOOP within about 4-5 points looks achievable; matching it exactly does not, since WHOOP has not published its HRV weighting or its illness thresholds, and it computes scores on its own servers, where the formula can change without notice.
