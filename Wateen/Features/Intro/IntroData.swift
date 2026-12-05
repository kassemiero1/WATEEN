import SwiftUI

// MARK: - Feature intros (approved 4-5 Dec 2026). Generated from the
// redesign preview (wateen-ui/whoop-layout): artwork from Mazen's Whoop
// recordings with Wateen wording, plus Wateen-made line art. Shown once per
// feature; the info button replays them.

struct IntroCard: Hashable {
    let image: String?
    let photo: Bool
    let fade: Bool
    let tag: String?
    let title: String
    let body: String?
}

enum IntroSet: String, CaseIterable, Identifiable {
    case sp, jr, st, sm, co, cm, hc, sv, lb, nu, ra, ix
    var id: String { rawValue }

    var title: String {
        switch self {
        case .sp: "Sleep planner"
        case .jr: "Journal"
        case .st: "Strength trainer"
        case .sm: "Stress monitor"
        case .co: "Coach"
        case .cm: "Coach memory"
        case .hc: "Cycle insights"
        case .sv: "Strain & recovery"
        case .lb: "Lab"
        case .nu: "Nutrition"
        case .ra: "Ramadan mode"
        case .ix: "Import Whoop export"
        }
    }

    /// Label on the last card's button.
    var lastLabel: String {
        switch self {
        case .sp: "Get started"
        case .jr: "Add first entry"
        case .st: "Done"
        case .sm: "Let's go"
        case .co: "Done"
        case .cm: "View my memory"
        case .hc: "Done"
        case .sv: "Got it"
        case .lb: "Done"
        case .nu: "Done"
        case .ra: "Done"
        case .ix: "Import"
        }
    }

    var cards: [IntroCard] {
        switch self {
        case .sp: return [
            .init(image: "intro-sp1", photo: false, fade: false, tag: "New", title: "Create an alarm schedule with Sleep Planner", body: nil),
            .init(image: "intro-sp2", photo: false, fade: false, tag: "Organize", title: "Make different schedules for different days", body: nil),
            .init(image: "intro-sp3", photo: false, fade: false, tag: "Customize", title: "Pick the days you want your alarm to repeat", body: nil),
            .init(image: "intro-sp4", photo: false, fade: false, tag: "Plan", title: "Set your wake time from your sleep goal", body: nil),
            .init(image: "intro-sp5", photo: false, fade: false, tag: "Wake up", title: "Double-tap your band to turn the alarm off", body: nil),
            .init(image: "intro-sp6", photo: false, fade: false, tag: "Manage", title: "See your next alarm on the Sleep Planner page", body: nil),
            .init(image: "intro-sp7", photo: false, fade: false, tag: "Turn off", title: "Turn the schedule and alarm off with one switch", body: nil),
            .init(image: "intro-sp8", photo: true, fade: false, tag: nil, title: "Improve your sleep consistency and performance", body: "An alarm schedule helps Sleep Planner learn your routine, so bedtime tips and consistency get better.")
        ]
        case .jr: return [
            .init(image: "intro-j1", photo: true, fade: false, tag: nil, title: "Welcome to your Daily Journal", body: nil),
            .init(image: "intro-j2", photo: true, fade: false, tag: nil, title: "Track your habits to see how they affect you", body: nil),
            .init(image: "intro-j3", photo: true, fade: false, tag: nil, title: "See if your new sleep routine is working…", body: nil),
            .init(image: "intro-j4", photo: true, fade: false, tag: nil, title: "…or how stress at work affects your performance.", body: nil),
            .init(image: "intro-j5a", photo: false, fade: false, tag: nil, title: "Journal every day to learn how your habits affect you", body: nil),
            .init(image: "intro-j5", photo: false, fade: false, tag: nil, title: "See patterns appear as you track your habits over time.", body: nil),
            .init(image: "intro-j6", photo: true, fade: false, tag: nil, title: "Let's add your first journal entry", body: "Log it as it happens, or look back the next day. Whatever works for you.")
        ]
        case .st: return [
            .init(image: "intro-st1", photo: true, fade: false, tag: nil, title: "Welcome to Strength Trainer", body: "Strength Trainer adds muscular load, so you see how lifting affects your muscles, joints and Strain."),
            .init(image: "intro-st2", photo: false, fade: false, tag: nil, title: "A more accurate Strain score", body: "Heart rate alone undercounts lifting. Adding muscular load makes Strain fair to strength days."),
            .init(image: "intro-st3", photo: false, fade: false, tag: nil, title: "Train smarter", body: "Muscular load tracks the effort on your muscles and joints and adds it to your total Strain."),
            .init(image: "intro-st4", photo: true, fade: false, tag: nil, title: "See your training journey", body: "Track weighted and bodyweight exercises, hit new personal bests and celebrate each milestone."),
            .init(image: "intro-st5", photo: true, fade: false, tag: nil, title: "Let's start lifting!", body: "Use Strength Trainer while you train for a more accurate muscular load.")
        ]
        case .sm: return [
            .init(image: "intro-sm1", photo: true, fade: false, tag: nil, title: "Welcome to Stress Monitor", body: "See how your body responds to stress, and use breathing to take back control of body and mind."),
            .init(image: "intro-sm2", photo: false, fade: false, tag: nil, title: "Your stress score", body: "It shows how stressed your body is right now. Stress isn't always bad: low stress helps you relax, and high stress can lift your performance."),
            .init(image: "intro-sm3", photo: false, fade: false, tag: nil, title: "Watch your stress", body: "Follow how body and mind connect, and spot what sets your stress off."),
            .init(image: "intro-sm4", photo: false, fade: false, tag: nil, title: "Try breathing exercises", body: "Breathing can raise or lower your stress. Practice often to handle stress better."),
            .init(image: "intro-sm5", photo: false, fade: false, tag: nil, title: "Daily stress summary", body: "Every evening Wateen sums up your day's stress, so you see what affects you and can act with breathing."),
            .init(image: "intro-sm6", photo: true, fade: false, tag: nil, title: "Let's go!", body: "Now you know the basics. Let's explore Stress Monitor.")
        ]
        case .co: return [
            .init(image: nil, photo: false, fade: false, tag: nil, title: "Hey Mazen! I'm here to make sense of your data and guide you toward your goals. I remember what you share, so my advice keeps getting better.", body: nil),
            .init(image: nil, photo: false, fade: false, tag: nil, title: "Tap the + button to send a photo or start a new chat.", body: nil),
            .init(image: nil, photo: false, fade: false, tag: nil, title: "There are two ways to talk to me, and you can switch anytime. Type, just like a normal chat…", body: nil),
            .init(image: nil, photo: false, fade: false, tag: nil, title: "…or speak out loud and I'll turn it into text.", body: nil),
            .init(image: nil, photo: false, fade: false, tag: nil, title: "I learn from our chats. You'll find them all in History, at the top.", body: nil)
        ]
        case .cm: return [
            .init(image: "intro-cm1", photo: false, fade: false, tag: nil, title: "Your life changes. Your coaching should too.", body: "Wateen now learns your goals, routine and health, so check-ins and advice fit you when it matters."),
            .init(image: "intro-cm2", photo: false, fade: false, tag: nil, title: "Tell Wateen what's going on.", body: "Add updates about your goals, routine or health anytime. The more Wateen knows, the better it guides you."),
            .init(image: "intro-cm3", photo: false, fade: false, tag: nil, title: "You're always in control.", body: "See what Wateen knows about you and change it anytime. Fix what's wrong, and your coaching follows.")
        ]
        case .hc: return [
            .init(image: "intro-hc1", photo: true, fade: false, tag: nil, title: "Feel in tune with your body", body: "Get guidance that follows your cycle and hormonal changes, so you work with your body, not against it."),
            .init(image: "intro-hc2", photo: false, fade: false, tag: nil, title: "You control your data", body: "Your health data is private. You can see or delete it anytime."),
            .init(image: "intro-hc3", photo: false, fade: false, tag: nil, title: "Your cycle tells a story", body: "See how your symptoms, cycle and body data connect, and feel in control of your hormonal health."),
            .init(image: "intro-hc4", photo: true, fade: false, tag: nil, title: "A deeper connection to your body starts today", body: "Track your cycle, log symptoms and spot patterns. Wateen is with you every step.")
        ]
        case .sv: return [
            .init(image: "intro-sv1", photo: false, fade: true, tag: nil, title: "Recovery: how ready you are", body: "Each morning Wateen scores how ready your body is, from 0 to 100%, in green, yellow or red."),
            .init(image: "intro-sv2", photo: false, fade: true, tag: nil, title: "Strain: how hard you worked", body: "Strain measures heart and muscle effort on a 0 to 21 scale, for your whole day and each activity."),
            .init(image: "intro-sv3", photo: false, fade: true, tag: nil, title: "Balance the two", body: "On green days your body can take more Strain. On red days, go easier. It is always your choice."),
            .init(image: "intro-sv4", photo: false, fade: false, tag: nil, title: "Your daily Strain target", body: "Each day Wateen suggests a Strain range that fits your Recovery, so effort and rest stay balanced.")
        ]
        case .lb: return [
            .init(image: "intro-lab1", photo: false, fade: false, tag: nil, title: "Welcome to Lab", body: "Lab is where Wateen tests itself: its scores, your band data, and how they compare to Whoop."),
            .init(image: "intro-lab2", photo: false, fade: false, tag: nil, title: "Scores bake-off", body: "Wateen runs many scoring versions on your nights and keeps the one closest to Whoop on nights it hasn't seen."),
            .init(image: "intro-lab3", photo: false, fade: false, tag: nil, title: "Wateen vs Whoop", body: "See last night's sleep, HRV and heart rate from both apps, side by side."),
            .init(image: "intro-lab4", photo: false, fade: false, tag: nil, title: "Your data, yours to keep", body: "Look at raw band data, import your Whoop export, or back up everything to a file.")
        ]
        case .nu: return [
            .init(image: "intro-nu1", photo: false, fade: false, tag: nil, title: "Welcome to Nutrition", body: "Log what you eat and see how food affects your sleep and recovery."),
            .init(image: "intro-nu2", photo: false, fade: false, tag: nil, title: "Snap or scan", body: "Take a photo of your meal or scan a barcode. Wateen knows Saudi foods and brands."),
            .init(image: "intro-nu3", photo: false, fade: false, tag: nil, title: "Your daily targets", body: "Calories and protein set from your goal: lose, keep or gain."),
            .init(image: "intro-nu4", photo: false, fade: false, tag: nil, title: "Food meets recovery", body: "Over time, see which meals help or hurt your sleep and recovery.")
        ]
        case .ra: return [
            .init(image: "intro-ra1", photo: false, fade: false, tag: nil, title: "Ramadan mode", body: "Wateen adjusts to fasting days, late meals and short nights."),
            .init(image: "intro-ra2", photo: false, fade: false, tag: nil, title: "Your times, your plan", body: "Set your suhoor and iftar times. Wateen plans your sleep and meals around them."),
            .init(image: "intro-ra3", photo: false, fade: false, tag: nil, title: "Fair scores while fasting", body: "Sleep and recovery tips account for fasting, so a short night isn't treated like a bad one.")
        ]
        case .ix: return [
            .init(image: "intro-im1", photo: false, fade: false, tag: nil, title: "Bring your Whoop history", body: "Import your Whoop data export so Wateen starts with your past, not from zero."),
            .init(image: "intro-im2", photo: false, fade: false, tag: nil, title: "Ask Whoop for your file", body: "In the Whoop app, open App settings, then Data export. Whoop emails you a file."),
            .init(image: "intro-im3", photo: false, fade: false, tag: nil, title: "Pick the file", body: "Save the file from the email, then pick it here. Your data stays on your phone.")
        ]
        }
    }

    static let getStarted = "Get started"
    static let next = "Next"
    static let askPlaceholder = "Ask a question…"
}
