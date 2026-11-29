package com.wateen.android.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Person2
import androidx.compose.material.icons.filled.PhonelinkRing
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Square
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.HeartBroken
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The iPhone app's SF Symbols, mapped to the closest Material icons, so the
 * screens can name icons the same way.
 */
object Sym {
    private val map: Map<String, ImageVector> = mapOf(
        "plus" to Icons.Filled.Add,
        "plus.circle" to Icons.Filled.AddCircleOutline,
        "heart.fill" to Icons.Filled.Favorite,
        "heart.text.square" to Icons.Filled.MonitorHeart,
        "bolt.heart.fill" to Icons.Filled.MonitorHeart,
        "chevron.forward" to Icons.AutoMirrored.Filled.KeyboardArrowRight,
        "chevron.backward" to Icons.AutoMirrored.Filled.KeyboardArrowLeft,
        "chevron.up.chevron.down" to Icons.Filled.UnfoldMore,
        "exclamationmark.triangle.fill" to Icons.Filled.Warning,
        "square.and.arrow.up" to Icons.Filled.IosShare,
        "square.and.arrow.down" to Icons.Filled.Download,
        "square.and.pencil" to Icons.Filled.EditNote,
        "moon.fill" to Icons.Filled.Nightlight,
        "moon.haze.fill" to Icons.Filled.NightsStay,
        "moon.stars.fill" to Icons.Filled.NightsStay,
        "moon.zzz.fill" to Icons.Filled.Bedtime,
        "bed.double.fill" to Icons.Filled.Hotel,
        "cup.and.saucer.fill" to Icons.Filled.Coffee,
        "cup.and.saucer" to Icons.Outlined.Coffee,
        "mug.fill" to Icons.Filled.Coffee,
        "waveform.path.ecg" to Icons.Filled.MonitorHeart,
        "doc.on.clipboard" to Icons.Filled.ContentPaste,
        "waveform" to Icons.Filled.Vibration,
        "sparkles" to Icons.Filled.AutoAwesome,
        "drop.fill" to Icons.Filled.WaterDrop,
        "dot.radiowaves.right" to Icons.Filled.Sensors,
        "dot.radiowaves.left.and.right" to Icons.Filled.SettingsInputAntenna,
        "iphone.radiowaves.left.and.right" to Icons.Filled.PhonelinkRing,
        "checkmark.circle.fill" to Icons.Filled.CheckCircle,
        "checkmark" to Icons.Filled.Check,
        "calendar" to Icons.Filled.CalendarMonth,
        "sun.max.fill" to Icons.Filled.WbSunny,
        "sun.horizon.fill" to Icons.Filled.WbTwilight,
        "fork.knife" to Icons.Filled.Restaurant,
        "fork.knife.circle" to Icons.Filled.RestaurantMenu,
        "figure.run" to Icons.AutoMirrored.Filled.DirectionsRun,
        "figure.stand" to Icons.Filled.Person,
        "figure.stand.dress" to Icons.Filled.Person2,
        "circle.fill" to Icons.Filled.Circle,
        "circle" to Icons.Outlined.Circle,
        "circle.circle" to Icons.Filled.RadioButtonChecked,
        "circle.dashed" to Icons.Filled.RadioButtonUnchecked,
        "bolt.fill" to Icons.Filled.Bolt,
        "applewatch.side.right" to Icons.Filled.Watch,
        "alarm.fill" to Icons.Filled.Alarm,
        "xmark.circle" to Icons.Filled.Close,
        "xmark" to Icons.Filled.Close,
        "trash" to Icons.Outlined.Delete,
        "stop.fill" to Icons.Filled.Stop,
        "square.fill" to Icons.Filled.Square,
        "shippingbox" to Icons.Filled.Inventory2,
        "play.rectangle" to Icons.Filled.PlayCircle,
        "photo.on.rectangle" to Icons.Filled.Collections,
        "photo.badge.plus" to Icons.Filled.AddPhotoAlternate,
        "photo" to Icons.Filled.Image,
        "list.bullet.rectangle" to Icons.AutoMirrored.Filled.ListAlt,
        "light.beacon.max.fill" to Icons.Filled.FlashlightOn,
        "gearshape" to Icons.Outlined.Settings,
        "flame.fill" to Icons.Filled.Whatshot,
        "doc.zipper" to Icons.Filled.FolderZip,
        "doc.text" to Icons.Filled.Description,
        "doc.badge.plus" to Icons.Filled.NoteAdd,
        "chart.bar.xaxis" to Icons.Filled.BarChart,
        "chart.bar.fill" to Icons.Filled.BarChart,
        "character.bubble" to Icons.Filled.Translate,
        "camera.fill" to Icons.Filled.CameraAlt,
        "arrow.up.right.square" to Icons.AutoMirrored.Filled.OpenInNew,
        "arrow.up" to Icons.Filled.ArrowUpward,
        "arrow.triangle.2.circlepath" to Icons.Filled.Sync,
        "arrow.forward" to Icons.AutoMirrored.Filled.ArrowForward,
        "barcode.viewfinder" to Icons.Filled.QrCodeScanner,
        "bubble.left.and.bubble.right.fill" to Icons.AutoMirrored.Filled.Chat,
        "text.bubble.fill" to Icons.AutoMirrored.Filled.Chat,
        "diamond.fill" to Icons.Filled.Diamond,
        "eye.slash" to Icons.Filled.VisibilityOff,
        "eye" to Icons.Filled.Visibility,
        "sparkle" to Icons.Filled.AutoAwesome,
        "lock.fill" to Icons.Filled.Lock,
        "lock.open" to Icons.Filled.LockOpen,
        "lock.iphone" to Icons.Filled.ScreenLockPortrait,
        "lungs.fill" to Icons.Filled.Air,
        "server.rack" to Icons.Filled.Storage,
        "thermometer.medium" to Icons.Filled.Thermostat,
        "bluetooth" to Icons.Filled.Bluetooth,
        "insights" to Icons.Filled.Insights,
        "fitness" to Icons.Filled.FitnessCenter,
        "unarchive" to Icons.Filled.Unarchive,
        "heartbroken" to Icons.Filled.HeartBroken,
        "settings" to Icons.Filled.Settings,
        "magnifyingglass" to Icons.Filled.Search,
        "xmark.circle.fill" to Icons.Filled.Cancel,
        "barcode" to Icons.Filled.QrCode,
        "wind" to Icons.Filled.Air,
    )

    operator fun invoke(name: String): ImageVector = map[name] ?: Icons.Filled.Circle
}
