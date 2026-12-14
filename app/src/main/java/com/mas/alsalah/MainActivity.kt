package com.mas.alsalah

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Intent
import android.content.ClipboardManager
import android.content.ClipData
import android.widget.Toast
import android.net.Uri
import android.provider.Settings
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.GeomagneticField
import android.location.Geocoder
import android.os.Bundle
import android.os.Build
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.mas.alsalah.core.*
import com.mas.alsalah.data.*
import com.mas.alsalah.notifications.PrayerNotificationScheduler
import com.mas.alsalah.notifications.DailyMotivationCard
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.ZonedDateTime
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

private val LuxuryInk = Color(0xFF101A2B)
private val LuxuryMuted = Color(0xFF71829B)
private val LuxurySilver = Color(0xFFFFFFFF)
private val LightCanvas = Color(0xFFF3F7F3)
private val DarkCanvas = Color(0xFF081A15)
private val HeritageGold = Color(0xFF8B7CF6)
private val HeritageNight = Color(0xFFBFEFFF)
private val HeritageCream = Color(0xFFDCEBFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // adb can send this as an int or a string extra; accept either.
        Perf.enabled = intent?.extras?.get("perf")?.toString() == "1"
        Perf.mark("launch")
        if (Perf.enabled) android.util.Log.i(Perf.TAG, "perf_enabled")
        super.onCreate(savedInstanceState)
        // This used to block on a DataStore read before it drew anything, which
        // is a stall on the main thread during cold start. The window now takes
        // the system theme and the saved theme applies a frame later, behind the
        // splash, which is exactly what the splash is for.
        val initialDark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val initialBarColor = if (initialDark) android.graphics.Color.rgb(8, 8, 11) else android.graphics.Color.rgb(247, 243, 234)
        window.statusBarColor = initialBarColor
        window.navigationBarColor = initialBarColor
        window.setBackgroundDrawable(ColorDrawable(initialBarColor))
        window.decorView.systemUiVisibility = if (initialDark) 0 else
            android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        PrayerNotificationScheduler.createChannel(this)
        // Read and index the Quran text on a background thread from the moment the
        // process starts, so opening the reader never parses it on the main thread
        // and never waits for it either.
        if (!QPageText.isReady()) {
            Thread({ runCatching { QPageText.warm(applicationContext) } }, "quran-warm").start()
        }
        setContent { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { App("SYSTEM") } }
    }

    override fun onResume() {
        super.onResume()
        PrayerNotificationScheduler.scheduleNext(this)
    }
}
private data class EgyptGovernorate(val id: String, val name: String)
private data class EgyptCenter(val governorateId: String, val name: String)
private data class EgyptLocationData(val governorates: List<EgyptGovernorate>, val centers: List<EgyptCenter>)
private enum class Tab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    HOME("الرئيسية", Icons.Outlined.Home),
    QIBLA("القبلة", Icons.Outlined.Explore),
    ADHKAR("الأذكار", Icons.Outlined.AutoStories),
    TASBEEH("المسبحة", Icons.Outlined.Fingerprint),
    MORE("المزيد", Icons.Outlined.GridView)
}
private data class Dhikr(val text: String, val repetitions: Int, val eveningText: String? = null, val source: String = "")
private val dhikrList = listOf(
    Dhikr("اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ ۚ لَا تَأْخُذُهُ سِنَةٌ وَلَا نَوْمٌ ۚ لَهُ مَا فِي السَّمَاوَاتِ وَمَا فِي الْأَرْضِ ۗ مَن ذَا الَّذِي يَشْفَعُ عِندَهُ إِلَّا بِإِذْنِهِ ۚ يَعْلَمُ مَا بَيْنَ أَيْدِيهِمْ وَمَا خَلْفَهُمْ ۖ وَلَا يُحِيطُونَ بِشَيْءٍ مِّنْ عِلْمِهِ إِلَّا بِمَا شَاءَ ۚ وَسِعَ كُرْسِيُّهُ السَّمَاوَاتِ وَالْأَرْضَ ۖ وَلَا يَئُودُهُ حِفْظُهُمَا ۚ وَهُوَ الْعَلِيُّ الْعَظِيمُ",1),
    Dhikr("قُلْ هُوَ اللَّهُ أَحَدٌ ۝ اللَّهُ الصَّمَدُ ۝ لَمْ يَلِدْ وَلَمْ يُولَدْ ۝ وَلَمْ يَكُن لَّهُ كُفُوًا أَحَدٌ",3),
    Dhikr("أَصْبَحْنَا وَأَصْبَحَ الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَٰهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ، رَبِّ أَسْأَلُكَ خَيْرَ مَا فِي هَذَا الْيَوْمِ وَخَيْرَ مَا بَعْدَهُ، وَأَعُوذُ بِكَ مِنْ شَرِّ مَا فِي هَذَا الْيَوْمِ وَشَرِّ مَا بَعْدَهُ",1,
        "أَمْسَيْنَا وَأَمْسَى الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَٰهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ، رَبِّ أَسْأَلُكَ خَيْرَ مَا فِي هَذِهِ اللَّيْلَةِ وَخَيْرَ مَا بَعْدَهَا، وَأَعُوذُ بِكَ مِنْ شَرِّ مَا فِي هَذِهِ اللَّيْلَةِ وَشَرِّ مَا بَعْدَهَا"),
    Dhikr("اللَّهُمَّ بِكَ أَصْبَحْنَا وَبِكَ أَمْسَيْنَا وَبِكَ نَحْيَا وَبِكَ نَمُوتُ وَإِلَيْكَ النُّشُورُ",1,
        "اللَّهُمَّ بِكَ أَمْسَيْنَا وَبِكَ أَصْبَحْنَا وَبِكَ نَحْيَا وَبِكَ نَمُوتُ وَإِلَيْكَ الْمَصِيرُ"),
    Dhikr("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",100),
    Dhikr("لَا إِلَٰهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ",100),
    Dhikr("اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ",10),
    Dhikr("أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ",100),
    Dhikr("قُلْ أَعُوذُ بِرَبِّ الْفَلَقِ ۝ مِن شَرِّ مَا خَلَقَ ۝ وَمِن شَرِّ غَاسِقٍ إِذَا وَقَبَ ۝ وَمِن شَرِّ النَّفَّاثَاتِ فِي الْعُقَدِ ۝ وَمِن شَرِّ حَاسِدٍ إِذَا حَسَدَ",3),
    Dhikr("قُلْ أَعُوذُ بِرَبِّ النَّاسِ ۝ مَلِكِ النَّاسِ ۝ إِلَٰهِ النَّاسِ ۝ مِن شَرِّ الْوَسْوَاسِ الْخَنَّاسِ ۝ الَّذِي يُوَسْوِسُ فِي صُدُورِ النَّاسِ ۝ مِنَ الْجِنَّةِ وَالنَّاسِ",3),
    Dhikr("بِسْمِ اللَّهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ",3),
    Dhikr("رَضِيتُ بِاللَّهِ رَبًّا، وَبِالْإِسْلَامِ دِينًا، وَبِمُحَمَّدٍ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ نَبِيًّا",3),
    Dhikr("حَسْبِيَ اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ عَلَيْهِ تَوَكَّلْتُ وَهُوَ رَبُّ الْعَرْشِ الْعَظِيمِ",7),
    Dhikr("أَعُوذُ بِكَلِمَاتِ اللَّهِ التَّامَّاتِ مِنْ شَرِّ مَا خَلَقَ",3),
    Dhikr("اللَّهُمَّ إِنِّي أَصْبَحْتُ أُشْهِدُكَ وَأُشْهِدُ حَمَلَةَ عَرْشِكَ وَمَلَائِكَتَكَ وَجَمِيعَ خَلْقِكَ أَنَّكَ أَنْتَ اللَّهُ لَا إِلَهَ إِلَّا أَنْتَ وَحْدَكَ لَا شَرِيكَ لَكَ وَأَنَّ مُحَمَّدًا عَبْدُكَ وَرَسُولُكَ",4,
        "اللَّهُمَّ إِنِّي أَمْسَيْتُ أُشْهِدُكَ وَأُشْهِدُ حَمَلَةَ عَرْشِكَ وَمَلَائِكَتَكَ وَجَمِيعَ خَلْقِكَ أَنَّكَ أَنْتَ اللَّهُ لَا إِلَهَ إِلَّا أَنْتَ وَحْدَكَ لَا شَرِيكَ لَكَ وَأَنَّ مُحَمَّدًا عَبْدُكَ وَرَسُولُكَ", "سنن أبي داود"),
    Dhikr("اللَّهُمَّ مَا أَصْبَحَ بِي مِنْ نِعْمَةٍ فَمِنْكَ وَحْدَكَ لَا شَرِيكَ لَكَ فَلَكَ الْحَمْدُ وَلَكَ الشُّكْرُ",1,
        "اللَّهُمَّ مَا أَمْسَى بِي مِنْ نِعْمَةٍ فَمِنْكَ وَحْدَكَ لَا شَرِيكَ لَكَ فَلَكَ الْحَمْدُ وَلَكَ الشُّكْرُ"),
    Dhikr("يَا حَيُّ يَا قَيُّومُ بِرَحْمَتِكَ أَسْتَغِيثُ أَصْلِحْ لِي شَأْنِي كُلَّهُ وَلَا تَكِلْنِي إِلَى نَفْسِي طَرْفَةَ عَيْنٍ",1),
    Dhikr("اللَّهُمَّ عَالِمَ الْغَيْبِ وَالشَّهَادَةِ فَاطِرَ السَّمَاوَاتِ وَالْأَرْضِ رَبَّ كُلِّ شَيْءٍ وَمَلِيكَهُ أَشْهَدُ أَنْ لَا إِلَهَ إِلَّا أَنْتَ",1),
    Dhikr("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ عَدَدَ خَلْقِهِ وَرِضَا نَفْسِهِ وَزِنَةَ عَرْشِهِ وَمِدَادَ كَلِمَاتِهِ",3),
    Dhikr("اللَّهُمَّ أَنْتَ رَبِّي لَا إِلَهَ إِلَّا أَنْتَ، خَلَقْتَنِي وَأَنَا عَبْدُكَ، وَأَنَا عَلَى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ، أَعُوذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ، أَبُوءُ لَكَ بِنِعْمَتِكَ عَلَيَّ، وَأَبُوءُ بِذَنْبِي، فَاغْفِرْ لِي، فَإِنَّهُ لَا يَغْفِرُ الذُّنُوبَ إِلَّا أَنْتَ",1,
        "اللَّهُمَّ أَنْتَ رَبِّي لَا إِلَهَ إِلَّا أَنْتَ، خَلَقْتَنِي وَأَنَا عَبْدُكَ، وَأَنَا عَلَى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ، أَعُوذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ، أَبُوءُ لَكَ بِنِعْمَتِكَ عَلَيَّ، وَأَبُوءُ بِذَنْبِي، فَاغْفِرْ لِي، فَإِنَّهُ لَا يَغْفِرُ الذُّنُوبَ إِلَّا أَنْتَ", "صحيح البخاري"),
    Dhikr("اللَّهُمَّ إِنِّي أَسْأَلُكَ الْعَفْوَ وَالْعَافِيَةَ فِي الدُّنْيَا وَالْآخِرَةِ، اللَّهُمَّ إِنِّي أَسْأَلُكَ الْعَفْوَ وَالْعَافِيَةَ فِي دِينِي وَدُنْيَايَ وَأَهْلِي وَمَالِي، اللَّهُمَّ اسْتُرْ عَوْرَاتِي وَآمِنْ رَوْعَاتِي، اللَّهُمَّ احْفَظْنِي مِنْ بَيْنِ يَدَيَّ وَمِنْ خَلْفِي وَعَنْ يَمِينِي وَعَنْ شِمَالِي وَمِنْ فَوْقِي، وَأَعُوذُ بِعَظَمَتِكَ أَنْ أُغْتَالَ مِنْ تَحْتِي",1,
        "اللَّهُمَّ إِنِّي أَسْأَلُكَ الْعَفْوَ وَالْعَافِيَةَ فِي الدُّنْيَا وَالْآخِرَةِ، اللَّهُمَّ إِنِّي أَسْأَلُكَ الْعَفْوَ وَالْعَافِيَةَ فِي دِينِي وَدُنْيَايَ وَأَهْلِي وَمَالِي، اللَّهُمَّ اسْتُرْ عَوْرَاتِي وَآمِنْ رَوْعَاتِي، اللَّهُمَّ احْفَظْنِي مِنْ بَيْنِ يَدَيَّ وَمِنْ خَلْفِي وَعَنْ يَمِينِي وَعَنْ شِمَالِي وَمِنْ فَوْقِي، وَأَعُوذُ بِعَظَمَتِكَ أَنْ أُغْتَالَ مِنْ تَحْتِي", "سنن أبي داود"),
    Dhikr("اللَّهُمَّ عَافِنِي فِي بَدَنِي، اللَّهُمَّ عَافِنِي فِي سَمْعِي، اللَّهُمَّ عَافِنِي فِي بَصَرِي، لَا إِلَهَ إِلَّا أَنْتَ. اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنَ الْكُفْرِ وَالْفَقْرِ، وَأَعُوذُ بِكَ مِنْ عَذَابِ الْقَبْرِ، لَا إِلَهَ إِلَّا أَنْتَ",3,
        "اللَّهُمَّ عَافِنِي فِي بَدَنِي، اللَّهُمَّ عَافِنِي فِي سَمْعِي، اللَّهُمَّ عَافِنِي فِي بَصَرِي، لَا إِلَهَ إِلَّا أَنْتَ. اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنَ الْكُفْرِ وَالْفَقْرِ، وَأَعُوذُ بِكَ مِنْ عَذَابِ الْقَبْرِ، لَا إِلَهَ إِلَّا أَنْتَ", "سنن أبي داود")
)
private val afterPrayerDhikr = listOf(
    Dhikr("أَسْتَغْفِرُ اللَّهَ",3),
    Dhikr("اللَّهُمَّ أَنْتَ السَّلَامُ وَمِنْكَ السَّلَامُ تَبَارَكْتَ يَا ذَا الْجَلَالِ وَالْإِكْرَامِ",1),
    Dhikr("لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ، اللَّهُمَّ لَا مَانِعَ لِمَا أَعْطَيْتَ وَلَا مُعْطِيَ لِمَا مَنَعْتَ وَلَا يَنْفَعُ ذَا الْجَدِّ مِنْكَ الْجَدُّ",1),
    Dhikr("سُبْحَانَ اللَّهِ",33),
    Dhikr("الْحَمْدُ لِلَّهِ",33),
    Dhikr("اللَّهُ أَكْبَرُ",33),
    Dhikr("لَا إِلَٰهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ",1)
)
private data class DuaItem(val text: String, val source: String, val category: String)
private val duas = listOf(
    DuaItem("رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً وَفِي الْآخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ", "سورة البقرة: 201", "قرآني"),
    DuaItem("رَبِّ اشْرَحْ لِي صَدْرِي ۝ وَيَسِّرْ لِي أَمْرِي", "سورة طه: 25–26", "قرآني"),
    DuaItem("رَبَّنَا لَا تُزِغْ قُلُوبَنَا بَعْدَ إِذْ هَدَيْتَنَا وَهَبْ لَنَا مِن لَّدُنكَ رَحْمَةً إِنَّكَ أَنتَ الْوَهَّابُ", "سورة آل عمران: 8", "قرآني"),
    DuaItem("اللَّهُمَّ إِنِّي أَسْأَلُكَ الْهُدَى وَالتُّقَى وَالْعَفَافَ وَالْغِنَى", "صحيح مسلم: 2721", "نبوي"),
    DuaItem("اللَّهُمَّ أَعِنِّي عَلَى ذِكْرِكَ وَشُكْرِكَ وَحُسْنِ عِبَادَتِكَ", "سنن أبي داود: 1522", "نبوي"),
    DuaItem("اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنَ الْهَمِّ وَالْحَزَنِ وَالْعَجْزِ وَالْكَسَلِ", "صحيح البخاري: 6369", "نبوي")
)

@Composable private fun App(initialThemeMode: String = "SYSTEM") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel: AppViewModel = viewModel()
    val settings by viewModel.settings.collectAsState()
    var tab by remember { mutableStateOf(Tab.HOME) }
    var page by remember { mutableStateOf((context as? android.app.Activity)?.intent?.getStringExtra("open").orEmpty()) }
    val pageStack = remember { mutableStateListOf<String>() }
    val tabStack = remember { mutableStateListOf<Tab>() }
    var city by remember(settings.city) { mutableStateOf(settings.city) }
    var locationMessage by remember { mutableStateOf<String?>(null) }
    val openPage: (String) -> Unit = { destination ->
        if (destination != page) { pageStack.add(page); Perf.mark("nav"); page = destination }
    }
    val goBack: () -> Unit = {
        if (pageStack.isNotEmpty()) page = pageStack.removeAt(pageStack.lastIndex)
        else if (tabStack.isNotEmpty()) tab = tabStack.removeAt(tabStack.lastIndex)
        else if (tab != Tab.HOME) { tabStack.add(tab); tab = Tab.HOME }
    }
    val selectTab: (Tab) -> Unit = { destination ->
        if (destination != tab) { tabStack.add(tab); Perf.mark("nav"); tab = destination; pageStack.clear(); page = "" }
    }
    BackHandler(enabled = pageStack.isNotEmpty() || page.isNotEmpty() || tabStack.isNotEmpty() || tab != Tab.HOME) { goBack() }
    val zone = remember { ZoneId.systemDefault() }
    // Only the date matters up here. Recomputing it every minute recomposed the
    // whole app shell once a minute for nothing.
    var today by remember { mutableStateOf(ZonedDateTime.now(zone).toLocalDate()) }
    LaunchedEffect(zone) {
        while (true) {
            delay(60_000)
            val fresh = ZonedDateTime.now(zone).toLocalDate()
            if (fresh != today) today = fresh
        }
    }
    // Read and index the Quran text once, off the main thread, at launch, so the
    // reader never has to parse 1.37 MB of text while the reader is opening.
    LaunchedEffect(Unit) {
        if (!QPageText.isReady()) {
            withContext(Dispatchers.Default) { runCatching { QPageText.warm(context) } }
        }
    }
    if (Perf.enabled) {
        val perfDest = androidx.compose.runtime.rememberUpdatedState("tab=" + tab.name + "|page=" + page)
        LaunchedEffect(Unit) {
            while (true) {
                delay(10_000)
                Perf.dump("window10s|" + perfDest.value)
                Perf.resetCounts()
            }
        }
    }
    LaunchedEffect(settings.latitude, settings.longitude, settings.calculationMethod, today, zone.id) {
        viewModel.cachePrayerTimes(settings)
    }
    val latitude = settings.latitude
    val longitude = settings.longitude
    val qiblaDeclination = remember(latitude, longitude) {
        if (latitude != null && longitude != null)
            GeomagneticField(latitude.toFloat(), longitude.toFloat(), 0f, System.currentTimeMillis()).declination
        else 0f
    }
    val method = PrayerMethod.values().firstOrNull { it.id == settings.calculationMethod } ?: PrayerMethod.EGYPT
    LaunchedEffect(settings.latitude, settings.longitude, settings.calculationMethod) {
        if (settings.latitude != null && settings.longitude != null) PrayerNotificationScheduler.scheduleNext(context)
    }
    // Keep the daily khatma reminder alive across launches and updates, at the
    // exact time the reader chose.
    LaunchedEffect(Unit) {
        val plan = KhatmaStore.load(context)
        if (plan.active) KhatmaReminder.schedule(context, plan)
    }
    val prayerTimes = remember(settings.latitude, settings.longitude, settings.calculationMethod, today) {
        if (latitude != null && longitude != null)
            runCatching { PrayerCalculator.calculate(today, latitude, longitude, zone, method.calculation()) }.getOrNull()
        else null
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) {
            try {
                LocationServices.getFusedLocationProviderClient(context).getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                    .addOnSuccessListener { loc ->
                        if (loc != null) scope.launch {
                            locationMessage = "جارٍ تحديد عنوان موقعك..."
                            val resolvedAddress = withContext(Dispatchers.IO) {
                                runCatching {
                                    if (Geocoder.isPresent()) Geocoder(context, Locale("ar", "EG"))
                                        .getFromLocation(loc.latitude, loc.longitude, 1)
                                        ?.firstOrNull()?.let { it.subLocality ?: it.locality ?: it.subAdminArea ?: it.adminArea }
                                    else null
                                }.getOrNull()
                            }
                            val address = resolvedAddress?.takeIf { it.isNotBlank() }
                                ?: "موقعك الحالي"
                            city = address
                            viewModel.saveLocation(loc.latitude, loc.longitude, address)
                            locationMessage = "تم تحديد الموقع: $address"
                        } else locationMessage = "تعذر الحصول على موقعك. شغّل GPS وحاول مرة أخرى."
                    }
            } catch (_: SecurityException) { locationMessage = "لم يتم منح إذن الموقع." }
        } else locationMessage = "لم تسمح بإذن الموقع. يمكنك تفعيله من إعدادات التطبيق."
    }
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) PrayerNotificationScheduler.scheduleNext(context)
        else locationMessage = "الإشعارات متوقفة؛ فعّلها من إعدادات Android حتى تصلك مواقيت الصلاة."
    }
    val enableNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33) notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else PrayerNotificationScheduler.scheduleNext(context)
    }
    val enableExactAlarms: () -> Unit = {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)))
        } else PrayerNotificationScheduler.scheduleNext(context)
    }
    val locate: () -> Unit = { locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }

    val systemDark = isSystemInDarkTheme()
    val effectiveThemeMode = if (settings.themeMode == "SYSTEM" && initialThemeMode != "SYSTEM")
        initialThemeMode else settings.themeMode
    val isDark = when (effectiveThemeMode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> systemDark
    }
    NurTheme(isDark = isDark) {
        SideEffect {
            (context as? MainActivity)?.window?.let { window ->
                val bar = if (isDark) android.graphics.Color.rgb(8, 8, 11) else android.graphics.Color.rgb(247, 243, 234)
                window.statusBarColor = bar
                window.navigationBarColor = bar
                window.decorView.systemUiVisibility = if (isDark) 0 else
                    android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
        }
        AuroraBackground {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    val activePage = page
                    val activeTab = tab
                    Crossfade(
                        targetState = if (activePage.isEmpty()) "tab:${activeTab.name}" else "page:$activePage",
                        animationSpec = tween(durationMillis = 170),
                        label = "screen-transition"
                    ) { destination ->
                        if (destination.startsWith("page:")) {
                            when (val dest = destination.removePrefix("page:")) {
                                "tasbeeh" -> TasbeehPage(settings.tasbeehCount, settings.tasbeehTarget, viewModel::saveTasbeeh, goBack)
                                "prayer" -> PrayerPage(prayerTimes, locate, settings.use24Hour, settings.showSunrise, latitude, longitude, method, zone, settings.hijriDayOffset)
                                "favorites" -> FavoritesPage(goBack)
                                "about" -> AboutPage(goBack)
                                "calendar" -> CalendarPage(goBack, settings.hijriDayOffset)
                                "duas" -> DuasPage(goBack)
                                "quran" -> QuranSection(
                                    open = { openPage("mushaf:$it") },
                                    back = goBack,
                                    initialTab = when ((context as? android.app.Activity)?.intent?.getStringExtra("tab")) {
                                        "juz" -> 1
                                        "bookmarks" -> 2
                                        else -> 0
                                    },
                                    autodownload = (context as? android.app.Activity)?.intent?.getStringExtra("download") == "1"
                                )
                                "settings" -> SettingsPage(
                                    settings, city, { value -> city = value; viewModel.saveCity(value) }, locate,
                                    { id -> viewModel.saveCalculationMethod(id) },
                                    enableNotifications, enableExactAlarms,
                                    { lat, lon, name -> city = name; viewModel.saveLocation(lat, lon, name) },
                                    locationMessage, viewModel::savePrayerAlert, viewModel::savePrayerVolume, viewModel::setAllPrayerAlertsEnabled, viewModel::savePrayerOffset,
                                    viewModel::saveClockFormat, viewModel::saveHijriDayOffset, viewModel::saveShowSunrise,
                                    viewModel::saveThemeMode, goBack
                                )
                                "khatma" -> KhatmaScreen(
                                    back = goBack,
                                    onOpenPage = { openPage("mushaf:$it") },
                                    prayers = listOfNotNull(
                                        prayerTimes?.let { "الفجر" to it.fajr },
                                        prayerTimes?.let { "الظهر" to it.dhuhr },
                                        prayerTimes?.let { "العصر" to it.asr },
                                        prayerTimes?.let { "المغرب" to it.maghrib },
                                        prayerTimes?.let { "العشاء" to it.isha }
                                    ),
                                    askNotifications = enableNotifications,
                                    askExactAlarms = enableExactAlarms
                                )
                                else -> if (dest.startsWith("mushaf-image:"))
                                    MushafScreen(
                                        startPage = dest.removePrefix("mushaf-image:").toIntOrNull() ?: 1,
                                        back = goBack,
                                        autodownload = (context as? android.app.Activity)?.intent?.getStringExtra("download") == "1"
                                    )
                                else if (dest.startsWith("mushaf:"))
                                    MushafReader(
                                        startPage = dest.removePrefix("mushaf:").toIntOrNull() ?: 1,
                                        back = goBack,
                                        onOpenKhatma = { openPage("khatma") },
                                        onOpenImagePages = { openPage("mushaf-image:$it") }
                                    )
                                else MorePage(openPage)
                            }
                        } else {
                            when (Tab.valueOf(destination.removePrefix("tab:"))) {
                                Tab.HOME -> HomePage(settings.city, prayerTimes, locate, { openPage("prayer") }, { selectTab(Tab.ADHKAR) }, latitude, longitude, method, zone, settings.use24Hour, settings.showSunrise)
                                Tab.QIBLA -> QiblaPage(
                                    if (latitude != null && longitude != null) QiblaCalculator.bearing(latitude, longitude).toFloat() else null,
                                    qiblaDeclination
                                )
                                Tab.ADHKAR -> AdhkarPage(settings.adhkarCategory, settings.adhkarIndex, settings.adhkarCount) { category, index, count -> viewModel.saveAdhkarProgress(category, index, count) }
                                Tab.TASBEEH -> TasbeehPage(settings.tasbeehCount, settings.tasbeehTarget, viewModel::saveTasbeeh) { selectTab(Tab.HOME) }
                                Tab.MORE -> MorePage(openPage)
                            }
                        }
                    }
                }
                if (page.isEmpty()) BottomBar(tab, selectTab)
            }
            var splash by remember { mutableStateOf(true) }
            // No artificial wait any more: the splash holds for a short beat and
            // then fades. It used to sit for 900ms and then take another 450ms to
            // fade, all of it in front of a screen that was already drawn.
            LaunchedEffect(Unit) { delay(200); splash = false }
            val splashAlpha by animateFloatAsState(if (splash) 1f else 0f, tween(240), label = "splash")
            LaunchedEffect(splashAlpha) {
                if (splashAlpha <= 0.01f) Perf.since("launch", "splash_gone")
            }
            if (splashAlpha > 0.01f) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = splashAlpha }.background(if (isDark) Nur.Ink else Nur.Paper),
                    contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Image(painterResource(R.drawable.logo_full), contentDescription = null,
                            modifier = Modifier.size(112.dp).clip(CircleShape), contentScale = ContentScale.Fit)
                        Text("المؤذن", color = MaterialTheme.colorScheme.onSurface, fontFamily = Amiri, fontSize = 30.sp)
                        Text("AL-SALAH", color = MaterialTheme.colorScheme.primary, fontSize = 9.sp,
                            letterSpacing = 5.sp, fontFamily = PlexArabic)
                    }
                }
            }
        }
    }
}

private fun rows(p: PrayerCalculation) = listOf("الفجر" to p.fajr, "الشروق" to p.sunrise, "الظهر" to p.dhuhr, "العصر" to p.asr, "المغرب" to p.maghrib, "العشاء" to p.isha)
private fun time(t: java.time.LocalTime, use24Hour: Boolean = true) = t.format(DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "hh:mm a", Locale("ar")))
private fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "تم النسخ", Toast.LENGTH_SHORT).show()
}
private fun shareText(context: Context, title: String, value: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, value)
    }
    context.startActivity(Intent.createChooser(send, "مشاركة $title"))
}
private fun savedSet(context: Context, key: String): MutableSet<String> =
    context.getSharedPreferences("al_salah_favorites", Context.MODE_PRIVATE)
        .getStringSet(key, emptySet()).orEmpty().toMutableSet()
private fun storeSavedSet(context: Context, key: String, values: Set<String>) {
    context.getSharedPreferences("al_salah_favorites", Context.MODE_PRIVATE)
        .edit().putStringSet(key, values.toSet()).apply()
}

@Composable private fun HeroCountdown(nextPrayerAt: ZonedDateTime, startAt: ZonedDateTime?, use24Hour: Boolean) {
    var now by remember(nextPrayerAt) { mutableStateOf(ZonedDateTime.now(nextPrayerAt.zone)) }
    LaunchedEffect(nextPrayerAt) {
        while (true) {
            now = ZonedDateTime.now(nextPrayerAt.zone)
            delay(1000)
        }
    }
    val t = nur
    val remaining = Duration.between(now, nextPrayerAt).seconds.coerceAtLeast(0)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "%02d:%02d:%02d".format(remaining / 3600, (remaining % 3600) / 60, remaining % 60),
            color = t.dim, fontSize = 15.sp, fontWeight = FontWeight.Light,
            letterSpacing = 7.sp, fontFamily = PlexArabic
        )
        Text(
            "متبقي على الأذان", color = t.faint, fontSize = 8.sp,
            letterSpacing = 2.8.sp, fontFamily = PlexArabic, modifier = Modifier.padding(top = 7.dp)
        )
    }
}

private fun prayerIcon(name: String) = when (name) {
    "الفجر" -> Icons.Outlined.NightsStay
    "الشروق" -> Icons.Outlined.WbTwilight
    "الظهر" -> Icons.Outlined.WbSunny
    "العصر" -> Icons.Outlined.WbCloudy
    "المغرب" -> Icons.Outlined.WbTwilight
    else -> Icons.Outlined.DarkMode
}

@Composable private fun HomePage(
    city: String, prayers: PrayerCalculation?, locate: () -> Unit, openPrayer: () -> Unit, openDhikr: () -> Unit,
    latitude: Double?, longitude: Double?, method: PrayerMethod, zone: ZoneId,
    use24Hour: Boolean, showSunrise: Boolean
) {
    PerfRecompose("HomePage"); PerfFirstFrame("HOME")
    var now by remember { mutableStateOf(ZonedDateTime.now(zone)) }
    LaunchedEffect(zone) {
        while (true) {
            delay(5_000)
            val fresh = ZonedDateTime.now(zone)
            // Nothing on this page changes inside a minute, so only take a new
            // value when the minute turns over.
            if (fresh.minute != now.minute || fresh.dayOfYear != now.dayOfYear) now = fresh
        }
    }
    val t = nur
    val prayerRows = prayers?.let { p -> rows(p).filter { it.first != "الشروق" } }.orEmpty()
    val nextPrayer = remember(prayers, now.toLocalDate(), now.minute, now.hour, latitude, longitude, method) {
        if (prayers == null || latitude == null || longitude == null) null else {
            val upcoming = prayerRows.firstOrNull { it.second.isAfter(now.toLocalTime()) }
            if (upcoming != null) upcoming.first to now.toLocalDate().atTime(upcoming.second).atZone(zone)
            else {
                val tomorrow = now.toLocalDate().plusDays(1)
                val next = PrayerCalculator.calculate(tomorrow, latitude, longitude, zone, method.calculation())
                "الفجر" to tomorrow.atTime(next.fajr).atZone(zone)
            }
        }
    }
    val prevAt: ZonedDateTime? = nextPrayer?.let { np ->
        val d = np.second.toLocalDate()
        val idx = prayerRows.indexOfFirst { it.first == np.first }
        when {
            d != now.toLocalDate() -> prayerRows.lastOrNull()?.let { now.toLocalDate().atTime(it.second).atZone(zone) }
            idx > 0 -> d.atTime(prayerRows[idx - 1].second).atZone(zone)
            else -> prayerRows.lastOrNull()?.let { d.minusDays(1).atTime(it.second).atZone(zone) }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 26.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.clickable(onClick = locate)
            ) {
                Icon(Icons.Outlined.Place, null, tint = t.accent.copy(alpha = 0.85f), modifier = Modifier.size(11.dp))
                Text(city.ifBlank { "حدد موقعك" }, color = t.mute, fontSize = 10.sp,
                    letterSpacing = 1.2.sp, fontFamily = PlexArabic, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    HijrahDate.now().format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ar"))),
                    color = t.text, fontFamily = Amiri, fontSize = 16.sp
                )
                Text(
                    now.format(DateTimeFormatter.ofPattern("EEEE · d MMMM yyyy", Locale("ar"))),
                    color = t.faint, fontSize = 9.sp, letterSpacing = 1.8.sp, fontFamily = PlexArabic
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (nextPrayer != null) {
                Text("الصلاة القادمة", color = t.accent.copy(alpha = 0.62f), fontSize = 9.sp,
                    letterSpacing = 3.4.sp, fontFamily = PlexArabic)
                Text(nextPrayer.first, color = t.text, fontFamily = Amiri, fontSize = 60.sp,
                    lineHeight = 68.sp, modifier = Modifier.padding(top = 2.dp))
                Text(time(nextPrayer.second.toLocalTime(), use24Hour), color = t.accent,
                    fontSize = 23.sp, fontWeight = FontWeight.Light, letterSpacing = 6.sp,
                    fontFamily = PlexArabic, modifier = Modifier.padding(top = 2.dp))
                Box(Modifier.padding(vertical = 18.dp).width(32.dp).height(1.dp).background(t.hair))
                HeroCountdown(nextPrayer.second, prevAt, use24Hour)
            } else {
                Text("مواقيت الصلاة", color = t.text, fontFamily = Amiri, fontSize = 44.sp, lineHeight = 56.sp)
                Text("حدد موقعك لحساب المواقيت بدقة", color = t.faint, fontSize = 10.sp,
                    letterSpacing = 1.6.sp, fontFamily = PlexArabic, modifier = Modifier.padding(top = 10.dp))
                GoldButton("تحديد الموقع", locate, Modifier.fillMaxWidth().padding(top = 24.dp), Icons.Outlined.MyLocation)
            }
        }
        if (prayers != null) {
            TimeRail(prayerRows, nextPrayer?.first, use24Hour, now.toLocalTime())
        }
    }
}

/** The day's prayers on one vertical rail: the next one lit, the passed ones dimmed. */
@Composable private fun TimeRail(
    prayerRows: List<Pair<String, java.time.LocalTime>>,
    nextName: String?, use24Hour: Boolean, nowTime: java.time.LocalTime
) {
    val t = nur
    val rowHeight = 50.dp
    Box(Modifier.fillMaxWidth().padding(top = 30.dp).height(rowHeight * prayerRows.size)) {
        Box(
            Modifier.align(Alignment.TopEnd).padding(end = 54.5.dp).width(1.dp).fillMaxHeight()
                .background(Brush.verticalGradient(listOf(t.hair, t.hairSoft)))
        )
        Column(Modifier.fillMaxSize()) {
            prayerRows.forEach { row ->
                val name = row.first
                val at = row.second
                val isNext = name == nextName
                val passed = !isNext && !at.isAfter(nowTime)
                Row(
                    Modifier.fillMaxWidth().height(rowHeight),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    if (isNext) {
                        Box(
                            Modifier.border(1.dp, t.accent.copy(alpha = 0.3f), RoundedCornerShape(2.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("القادمة", color = t.accent, fontSize = 8.sp, letterSpacing = 2.4.sp, fontFamily = PlexArabic)
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    Text(
                        name, color = if (isNext) t.accent else t.text, fontFamily = Amiri, fontSize = 18.5.sp,
                        modifier = Modifier.graphicsLayer { alpha = if (passed) 0.36f else 1f }
                    )
                    Spacer(Modifier.width(9.dp))
                    Box(Modifier.width(18.dp), contentAlignment = Alignment.Center) {
                        if (isNext) {
                            Box(
                                Modifier.size(15.dp).clip(CircleShape).background(t.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) { Box(Modifier.size(9.dp).clip(CircleShape).background(t.accent)) }
                        } else {
                            Box(
                                Modifier.size(5.dp).clip(CircleShape)
                                    .border(1.dp, t.text.copy(alpha = if (passed) 0.18f else 0.3f), CircleShape)
                            )
                        }
                    }
                    Text(
                        time(at, use24Hour), color = if (isNext) t.text else t.mute,
                        fontSize = 12.sp, fontWeight = FontWeight.Light, letterSpacing = 0.6.sp,
                        fontFamily = PlexArabic, textAlign = TextAlign.End,
                        modifier = Modifier.width(46.dp).graphicsLayer { alpha = if (passed) 0.36f else 1f }
                    )
                }
            }
        }
    }
}

@Composable private fun PrayerPage(
    prayers: PrayerCalculation?, locate: () -> Unit, use24Hour: Boolean, showSunrise: Boolean,
    latitude: Double?, longitude: Double?, method: PrayerMethod, zone: ZoneId, hijriOffset: Int
) {
    PerfRecompose("PrayerPage"); PerfFirstFrame("PRAYER")
    var monthStart by remember { mutableStateOf(HijrahDate.now().plus(hijriOffset.toLong(), ChronoUnit.DAYS).with(ChronoField.DAY_OF_MONTH, 1)) }
    val monthDays = remember(monthStart, latitude, longitude, method, zone, showSunrise) {
        (1..monthStart.lengthOfMonth()).map { day ->
            val hijri = monthStart.with(ChronoField.DAY_OF_MONTH, day.toLong())
            val gregorian = LocalDate.from(hijri)
            val times = if (latitude != null && longitude != null)
                runCatching { PrayerCalculator.calculate(gregorian, latitude, longitude, zone, method.calculation()) }.getOrNull()
            else null
            Triple(hijri, gregorian, times)
        }
    }
    val todayDate = LocalDate.now()
    val t = nur
    Page {
        Header("مواقيت الشهر", "جدول الشهر الهجري كاملًا")
        Row(
            Modifier.fillMaxWidth().nurHairlineTop(t.hair).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconButton(Icons.Outlined.ChevronLeft, "الشهر السابق",
                { monthStart = monthStart.minus(1, ChronoUnit.MONTHS).with(ChronoField.DAY_OF_MONTH, 1) }, size = 40.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    monthStart.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale("ar"))),
                    fontFamily = Amiri, fontSize = 22.sp, color = t.text
                )
                Text("الشهر الهجري", color = t.faint, fontSize = 8.sp, letterSpacing = 2.2.sp, fontFamily = PlexArabic)
            }
            GlassIconButton(Icons.Outlined.ChevronRight, "الشهر التالي",
                { monthStart = monthStart.plus(1, ChronoUnit.MONTHS).with(ChronoField.DAY_OF_MONTH, 1) }, size = 40.dp)
        }
        if (latitude == null || longitude == null) {
            Text("نحتاج إلى موقعك لحساب مواقيت الشهر بالكامل.", color = t.mute, textAlign = TextAlign.End)
            GoldButton("تحديد الموقع", locate, Modifier.fillMaxWidth(), Icons.Outlined.MyLocation)
        } else {
            monthDays.forEach { day ->
                val hijri = day.first
                val gregorian = day.second
                val times = day.third
                val isToday = gregorian == todayDate
                Column(
                    Modifier.fillMaxWidth().nurHairlineBottom(t.hair).padding(vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            gregorian.format(DateTimeFormatter.ofPattern("EEE d/M", Locale("ar"))),
                            fontSize = 10.sp, color = t.faint, letterSpacing = 1.2.sp, fontFamily = PlexArabic
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isToday) Text("اليوم", color = t.accent, fontSize = 8.sp, letterSpacing = 2.sp, fontFamily = PlexArabic)
                            Text(
                                hijri.format(DateTimeFormatter.ofPattern("d MMMM", Locale("ar"))),
                                fontSize = 17.sp, fontFamily = Amiri,
                                color = if (isToday) t.accent else t.text
                            )
                        }
                    }
                    if (times != null) {
                        val visibleRows = rows(times).filter { showSunrise || it.first != "الشروق" }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            visibleRows.forEach { row ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(row.first, fontSize = 8.sp, color = t.faint, letterSpacing = 1.sp, fontFamily = PlexArabic)
                                    Text(
                                        time(row.second, use24Hour), fontSize = 11.sp, fontFamily = PlexArabic,
                                        fontWeight = FontWeight.Light, color = if (isToday) t.accent else t.dim
                                    )
                                }
                            }
                        }
                    } else Text("تعذر حساب المواقيت لهذا اليوم", fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        Text(
            "المواقيت محسوبة حسب موقعك وطريقة الحساب المحددة في الإعدادات.",
            color = t.faint, fontSize = 9.sp, textAlign = TextAlign.End, letterSpacing = 0.8.sp,
            modifier = Modifier.padding(top = 6.dp, bottom = 10.dp)
        )
    }
}

@Composable private fun StatTile(value: String, label: String, modifier: Modifier = Modifier, accent: Boolean = false) {
    val t = nur
    Column(modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value, color = if (accent) t.accent else t.text,
            fontFamily = PlexArabic, fontWeight = FontWeight.Light, fontSize = 22.sp, letterSpacing = 1.5.sp
        )
        Text(label, color = t.faint, fontSize = 8.sp, letterSpacing = 1.4.sp, fontFamily = PlexArabic,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable private fun ColumnScope.QiblaBody(relativeQibla: Float, correctedAzimuth: Float, bearing: Float?, azimuth: Float) {
    val t = nur
    val aligned = !relativeQibla.isNaN() && kotlin.math.abs(relativeQibla) < 4f
    Box(Modifier.fillMaxWidth().padding(top = 18.dp).height(322.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(300.dp).graphicsLayer { rotationZ = if (correctedAzimuth.isNaN()) 0f else -correctedAzimuth },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension / 2f
                drawCircle(t.hair, radius = r - 0.5.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.dp.toPx()))
                drawCircle(t.hairSoft, radius = r * 0.60f, center = Offset(cx, cy), style = Stroke(1.dp.toPx()))
                val outer = r - 7.dp.toPx()
                for (tick in 0 until 72) {
                    val angle = Math.toRadians(tick * 5.0)
                    val major = tick % 6 == 0
                    val inner = outer - if (major) 13.dp.toPx() else 6.dp.toPx()
                    drawLine(
                        color = if (major) t.accent.copy(alpha = 0.5f) else t.text.copy(alpha = 0.2f),
                        start = Offset(cx + kotlin.math.sin(angle).toFloat() * inner, cy - kotlin.math.cos(angle).toFloat() * inner),
                        end = Offset(cx + kotlin.math.sin(angle).toFloat() * outer, cy - kotlin.math.cos(angle).toFloat() * outer),
                        strokeWidth = if (major) 1.2.dp.toPx() else 0.8.dp.toPx()
                    )
                }
            }
            Text("شمال", color = t.text, fontFamily = Amiri, fontSize = 15.sp,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp))
            Text("جنوب", color = t.mute, fontFamily = Amiri, fontSize = 15.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp))
            Text("شرق", color = t.mute, fontFamily = Amiri, fontSize = 15.sp,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp))
            Text("غرب", color = t.mute, fontFamily = Amiri, fontSize = 15.sp,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp))
            if (bearing != null) {
                Canvas(
                    Modifier.fillMaxSize().graphicsLayer {
                        rotationZ = if (relativeQibla.isNaN()) bearing else correctedAzimuth + relativeQibla
                    }
                ) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val len = size.minDimension / 2f * 0.60f
                    drawLine(
                        color = t.accent, start = Offset(cx, cy), end = Offset(cx, cy - len),
                        strokeWidth = 1.6.dp.toPx()
                    )
                    val head = androidx.compose.ui.graphics.Path().apply {
                        moveTo(cx, cy - len - 13.dp.toPx())
                        lineTo(cx - 6.dp.toPx(), cy - len + 3.dp.toPx())
                        lineTo(cx + 6.dp.toPx(), cy - len + 3.dp.toPx())
                        close()
                    }
                    drawPath(head, t.accent)
                }
            }
            Box(
                Modifier.size(34.dp).border(1.dp, t.accent.copy(alpha = 0.5f), RoundedCornerShape(2.dp)),
                contentAlignment = Alignment.Center
            ) { Box(Modifier.size(13.dp).border(1.4.dp, t.accent, RoundedCornerShape(1.dp))) }
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (bearing == null) "--" else arabicDigits(bearing.roundToInt().toString()) + "°",
            color = t.accent, fontFamily = Amiri, fontSize = 44.sp
        )
        Text("من الشمال الحقيقي", color = t.faint, fontSize = 9.sp, letterSpacing = 2.4.sp,
            fontFamily = PlexArabic, modifier = Modifier.padding(top = 8.dp))
    }
    Row(Modifier.fillMaxWidth().padding(top = 22.dp).nurHairlineTop(t.hair)) {
        StatTile(
            if (correctedAzimuth.isNaN()) "--°" else arabicDigits(correctedAzimuth.roundToInt().toString()) + "°",
            "اتجاه الهاتف", Modifier.weight(1f)
        )
        StatTile(
            if (azimuth.isNaN()) "--°" else arabicDigits(azimuth.roundToInt().toString()) + "°",
            "دقة الحساس", Modifier.weight(1f), accent = aligned
        )
    }
    Text(
        if (bearing == null) "حدد موقعك لحساب اتجاه القبلة"
        else if (azimuth.isNaN()) "فعّل مستشعر البوصلة أو تحقق من الهاتف"
        else if (aligned) "أنت الآن في اتجاه القبلة ✓"
        else "حرّك الهاتف حتى يتجه المؤشر نحو القبلة، وأبعِده عن المعادن",
        color = if (aligned) t.accent else t.faint,
        fontSize = 10.sp, lineHeight = 19.sp, letterSpacing = 1.sp, fontFamily = PlexArabic,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp)
    )
}

private fun arabicDigits(value: String): String {
    val digits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    return value.map { ch -> if (ch in '0'..'9') digits[ch - '0'] else ch }.joinToString("")
}

@Composable private fun AdhkarPage(savedCategory: String, savedIndex: Int, savedCount: Int, save: (String, Int, Int) -> Unit) {
    PerfRecompose("AdhkarPage"); PerfFirstFrame("ADHKAR")
    var category by remember(savedCategory) { mutableStateOf(savedCategory) }
    var index by remember(savedCategory, savedIndex) { mutableIntStateOf(savedIndex) }
    var count by remember(savedCategory, savedIndex, savedCount) { mutableIntStateOf(savedCount) }
    val context = LocalContext.current
    val favoriteId = "$category:$index"
    val favoritesKey = "adhkar"
    val savedFavorites = remember(favoritesKey) { savedSet(context, favoritesKey) }
    var favorite by remember(favoriteId) { mutableStateOf(savedFavorites.contains(favoriteId)) }
    val activeList = when (category) {
        "بعد الصلاة" -> afterPrayerDhikr
        else -> dhikrList
    }
    val safeIndex = index.coerceIn(activeList.indices)
    val item = activeList[safeIndex]
    val text = if (category == "المساء") item.eveningText ?: item.text else item.text
    val t = nur
    val tap: () -> Unit = {
        if (count + 1 >= item.repetitions) {
            count = 0
            index = if (safeIndex < activeList.lastIndex) safeIndex + 1 else 0
        } else count++
        save(category, index, count)
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    arabicDigits("${safeIndex + 1}") + " / " + arabicDigits("${activeList.size}"),
                    color = t.faint, fontSize = 9.sp, letterSpacing = 2.sp, fontFamily = PlexArabic
                )
                Text("الأذكار", color = t.text, fontFamily = Amiri, fontSize = 22.sp)
            }
            Text(
                when (category) {
                    "المساء" -> "تُقال مَرَّةً واحدة بعد المغرب"
                    "الصباح" -> "تُقال مَرَّةً واحدة بعد الفجر"
                    "بعد الصلاة" -> "أذكار تُقال بعد كل صلاة"
                    else -> "ألا بذكر الله تطمئن القلوب"
                },
                color = t.faint, fontSize = 8.5.sp, letterSpacing = 2.2.sp, fontFamily = PlexArabic,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.End
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                listOf("بعد الصلاة", "المساء", "الصباح").reversed().forEach { name ->
                    Box(Modifier.weight(1f)) {
                        PillTab(name, category == name, {
                            category = name; index = 0; count = 0; save(name, 0, 0)
                        }, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().weight(1f).clickable(onClick = tap).padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text, color = t.text, fontFamily = Amiri, fontSize = 22.sp, lineHeight = 45.sp,
                    textAlign = TextAlign.Center
                )
                Row(
                    Modifier.padding(top = 26.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(Modifier.width(54.dp).height(1.dp).background(Brush.horizontalGradient(listOf(t.accent.copy(alpha = 0.35f), Color.Transparent))))
                    NurStar(diameter = 13.dp, color = t.accent.copy(alpha = 0.45f))
                    Box(Modifier.width(54.dp).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, t.accent.copy(alpha = 0.35f)))))
                }
                Text(
                    if (item.source.isNotBlank()) item.source + " · التكرار " + arabicDigits("${item.repetitions}")
                    else "التكرار " + arabicDigits("${item.repetitions}"),
                    color = t.faint, fontSize = 9.sp, letterSpacing = 1.6.sp, fontFamily = PlexArabic,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 26.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconButton(Icons.Outlined.SkipNext, "تخطي الذكر", { index = (safeIndex + 1) % activeList.size; count = 0; save(category, index, 0) }, size = 40.dp)
            GlassIconButton(Icons.Outlined.Refresh, "تصفير العداد", { count = 0; save(category, index, 0) }, size = 40.dp)
            GlassIconButton(Icons.Outlined.Share, "مشاركة الذكر", { shareText(context, "الذكر", text) }, size = 40.dp)
            GlassIconButton(Icons.Outlined.ContentCopy, "نسخ الذكر", { copyToClipboard(context, "الذكر", text) }, size = 40.dp)
            GlassIconButton(
                if (favorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                "إضافة للمفضلة",
                {
                    val values = savedSet(context, favoritesKey)
                    if (favorite) values.remove(favoriteId) else values.add(favoriteId)
                    storeSavedSet(context, favoritesKey, values)
                    favorite = !favorite
                },
                size = 40.dp, tint = if (favorite) t.accent else Color.Unspecified, active = favorite
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 12.dp)
                .border(1.dp, t.hair, RoundedCornerShape(2.dp)).clickable(onClick = tap)
                .padding(horizontal = 18.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            Text("اضغط للتسبيح", color = t.faint, fontSize = 9.sp, letterSpacing = 2.4.sp, fontFamily = PlexArabic)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    arabicDigits("$count"), color = t.accent, fontFamily = PlexArabic,
                    fontWeight = FontWeight.Light, fontSize = 24.sp
                )
                Text(
                    "من " + arabicDigits("${item.repetitions}"), color = t.faint,
                    fontSize = 9.sp, letterSpacing = 1.4.sp, fontFamily = PlexArabic
                )
            }
        }
    }
}

@Composable private fun MorePage(open: (String) -> Unit) {
    PerfRecompose("MorePage"); PerfFirstFrame("MORE")
    val t = nur
    val entries = listOf(
        Triple("القرآن الكريم", "المصحف الشريف بدون إنترنت", Icons.Outlined.MenuBook) to "quran",
        Triple("خطة الختم", "ورد يومي وتذكير وتقدّم", Icons.Outlined.AutoStories) to "khatma",
        Triple("التقويم الهجري", "التاريخ والمناسبات", Icons.Outlined.CalendarMonth) to "calendar",
        Triple("مواقيت الصلاة", "جدول الشهر الهجري", Icons.Outlined.AccessTime) to "prayer",
        Triple("الأدعية", "من القرآن والسنة", Icons.Outlined.FavoriteBorder) to "duas",
        Triple("السبحة", "عداد الذكر", Icons.Outlined.Fingerprint) to "tasbeeh",
        Triple("المفضلة", "ما حفظته", Icons.Outlined.Favorite) to "favorites",
        Triple("الإعدادات", "خصص تجربتك", Icons.Outlined.Settings) to "settings",
        Triple("حول التطبيق", "AL-SALAH by MAS", Icons.Outlined.Info) to "about"
    )
    Page {
        Header("اكتشف المزيد", "أدواتك اليومية في مكان واحد")
        entries.forEach { pair ->
            val entry = pair.first
            val key = pair.second
            Row(
                Modifier.fillMaxWidth().clickable { open(key) }.nurHairlineBottom(t.hair).padding(vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(entry.third, null, tint = t.accent.copy(alpha = 0.85f), modifier = Modifier.size(17.dp))
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(entry.first, color = t.text, fontFamily = Amiri, fontSize = 18.sp)
                    Text(entry.second, color = t.faint, fontSize = 8.5.sp, letterSpacing = 1.4.sp, fontFamily = PlexArabic)
                }
                Spacer(Modifier.width(12.dp))
                Text("‹", color = t.faint, fontSize = 13.sp)
            }
        }
    }
}

@Composable private fun QiblaPage(bearing: Float?, declination: Float) {
    PerfRecompose("QiblaPage"); PerfFirstFrame("QIBLA")
    val context = LocalContext.current
    var azimuth by remember { mutableFloatStateOf(Float.NaN) }
    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        var gravity: FloatArray? = null
        var magnetic: FloatArray? = null
        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) gravity = event.values.clone()
                if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) magnetic = event.values.clone()
                val g = gravity ?: return
                val m = magnetic ?: return
                if (SensorManager.getRotationMatrix(rotationMatrix, null, g, m)) {
                    SensorManager.getOrientation(rotationMatrix, orientation)
                    val heading = (Math.toDegrees(orientation[0].toDouble()).toFloat() + 360f) % 360f
                    val previous = azimuth
                    if (previous.isNaN()) azimuth = heading
                    else {
                        val delta = ((heading - previous + 540f) % 360f) - 180f
                        if (kotlin.math.abs(delta) >= 0.35f) azimuth = (previous + delta * 0.24f + 360f) % 360f
                    }
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (accelerometer != null && magnetometer != null) {
            sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
            sensorManager.registerListener(listener, magnetometer, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { sensorManager.unregisterListener(listener) }
    }
    val correctedAzimuth = if (azimuth.isNaN()) Float.NaN else (azimuth + declination + 360f) % 360f
    val relativeQibla = if (bearing == null || correctedAzimuth.isNaN()) Float.NaN
        else ((bearing - correctedAzimuth + 540f) % 360f) - 180f
    Page {
        Header("اتجاه القبلة", "بوصلة تفاعلية لتحديد اتجاه الكعبة")
        QiblaBody(relativeQibla, correctedAzimuth, bearing, azimuth)
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun SettingsPage(
    settings: SavedSettings, city: String, onCity: (String) -> Unit, locate: () -> Unit,
    setMethod: (String) -> Unit, enableNotifications: () -> Unit, enableExactAlarms: () -> Unit,
    saveManualLocation: (Double, Double, String) -> Unit, locationMessage: String?,
    saveAlert: (String, PrayerAlertSettings) -> Unit, saveVolume: (String, Int) -> Unit, setAllPrayerAlertsEnabled: (Boolean) -> Unit, saveOffset: (String, Int) -> Unit,
    saveClockFormat: (Boolean) -> Unit, saveHijriOffset: (Int) -> Unit,
    saveShowSunrise: (Boolean) -> Unit, saveThemeMode: (String) -> Unit, back: () -> Unit
) {
    var section by remember { mutableStateOf("home") }
    var latitudeText by remember(settings.latitude) { mutableStateOf(settings.latitude?.toString() ?: "") }
    var longitudeText by remember(settings.longitude) { mutableStateOf(settings.longitude?.toString() ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    var permissionRefresh by remember { mutableIntStateOf(0) }
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionRefresh++
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }
    val systemNotificationManager = remember(context) {
        context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    }
    val notificationsAllowed = remember(permissionRefresh) {
        systemNotificationManager.areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 ||
                context.packageManager.checkPermission(Manifest.permission.POST_NOTIFICATIONS, context.packageName) == android.content.pm.PackageManager.PERMISSION_GRANTED)
    }
    val exactAlarmsAllowed = remember(permissionRefresh) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
    }
    val scope = rememberCoroutineScope()
    val prayers = listOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء")
    val title = when(section) {
        "location" -> "الموقع والمدينة"; "prayers" -> "مواقيت الصلاة"; "alerts" -> "تنبيهات الصلاة"
        "appearance" -> "المظهر والعرض"; "calendar" -> "التقويم الهجري"; "system" -> "أذونات التطبيق"; else -> "الإعدادات"
    }
    Page {
        Header(title, if(section=="home") "كل إعداد في مكانه.. براحة ووضوح" else "تحكم في التفاصيل واحفظ تفضيلاتك",
            if(section=="home") back else ({ section="home" }))
        Spacer(Modifier.height(16.dp))
        if(section=="home") {
            Text("إعداداتك", color=MaterialTheme.colorScheme.onSurface, fontSize=19.sp, fontWeight=FontWeight.ExtraBold)
            val entries=listOf(
                Triple("location","الموقع والمدينة","العنوان الحالي وتحديد الموقع بدقة") to Icons.Outlined.LocationOn,
                Triple("prayers","مواقيت الصلاة","طريقة الحساب وتنسيق الوقت والشروق") to Icons.Outlined.AccessTime,
                Triple("alerts","تنبيهات الصلاة","الأذان والتنبيه الصوتي قبل الصلاة") to Icons.Outlined.NotificationsActive,
                Triple("appearance","المظهر والعرض","الوضع الليلي وطريقة العرض") to Icons.Outlined.Palette,
                Triple("calendar","التقويم الهجري","ضبط التاريخ حسب بلدك") to Icons.Outlined.CalendarMonth,
                Triple("system","أذونات التطبيق","الإشعارات والمنبهات الدقيقة") to Icons.Outlined.Tune
            )
            entries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { (entry, icon) ->
                        FeatureTile(entry.second, entry.third, icon, Modifier.weight(1f)) { section = entry.first }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            GlassCard(Modifier.fillMaxWidth()) {
                Text("ملخص سريع",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface)
                SettingInfoRow("الموقع",if(settings.latitude!=null) settings.city.ifBlank{"تم حفظ الإحداثيات"} else "لم يتم تحديده")
                SettingInfoRow("طريقة الحساب",PrayerMethod.values().firstOrNull{it.id==settings.calculationMethod}?.titleArabic ?: "مصر")
            }
        } else if(section=="location") {
            val locationData = remember { mutableStateOf<EgyptLocationData?>(null) }
            LaunchedEffect(Unit) {
                if (locationData.value == null) {
                    val loaded = withContext(Dispatchers.IO) {
                        runCatching {
                            val root = org.json.JSONObject(context.assets.open("egypt_locations.json").bufferedReader().use { it.readText() })
                            val governorates = root.getJSONArray("governorates").let { array ->
                                (0 until array.length()).map { index ->
                                    val item = array.getJSONObject(index)
                                    EgyptGovernorate(item.getString("id"), item.getString("name"))
                                }
                            }
                            val centers = root.getJSONArray("centers").let { array ->
                                (0 until array.length()).map { index ->
                                    val item = array.getJSONObject(index)
                                    EgyptCenter(item.getString("governorateId"), item.getString("name"))
                                }
                            }
                            EgyptLocationData(governorates, centers)
                        }.getOrNull()
                    }
                    locationData.value = loaded
                }
            }
            var manualLocationStatus by remember { mutableStateOf<String?>(null) }
            var selectedGovernorate by remember { mutableStateOf("") }
            var selectedCenter by remember { mutableStateOf("") }
            var governorateExpanded by remember { mutableStateOf(false) }
            var centerExpanded by remember { mutableStateOf(false) }
            val data = locationData.value
            val selectedGov = data?.governorates?.firstOrNull { it.id == selectedGovernorate }
            val availableCenters = remember(data, selectedGovernorate) {
                data?.centers?.asSequence()?.filter { it.governorateId == selectedGovernorate }
                    ?.map { it.name }?.distinct()?.sorted()?.toList().orEmpty()
            }
            GlassCard(Modifier.fillMaxWidth()) {
                Text("الموقع الحالي",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface)
                Text(if(settings.latitude==null) "لم يتم تحديد موقع بعد" else settings.city.ifBlank { "تم تحديد الموقع" },
                    color=MaterialTheme.colorScheme.primary,fontSize=17.sp,fontWeight=FontWeight.SemiBold)
                locationMessage?.let{Text(it,color=MaterialTheme.colorScheme.primary,fontSize=12.sp)}
                manualLocationStatus?.let{Text(it,color=MaterialTheme.colorScheme.primary,fontSize=12.sp)}
                GoldButton("تحديد موقعي تلقائيًا", locate, Modifier.fillMaxWidth(), Icons.Outlined.MyLocation)
            }
            GlassCard(Modifier.fillMaxWidth()) {
                Text("تحديد الموقع يدويًا",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface)
                Text("اختر المحافظة ثم المركز أو المدينة. سيتم تحديد الإحداثيات بدقة من اسم المكان.",
                    color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp)
                if (data == null) {
                    CircularProgressIndicator(modifier=Modifier.align(Alignment.CenterHorizontally))
                    Text("جارٍ تحميل بيانات محافظات ومراكز مصر...",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp)
                } else {
                    ExposedDropdownMenuBox(expanded=governorateExpanded,onExpandedChange={governorateExpanded=it}) {
                        OutlinedTextField(
                            value=selectedGov?.name.orEmpty(),onValueChange={},readOnly=true,
                            modifier=Modifier.menuAnchor().fillMaxWidth(),
                            label={Text("المحافظة")},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(governorateExpanded)},
                            singleLine=true
                        )
                        ExposedDropdownMenu(expanded=governorateExpanded,onDismissRequest={governorateExpanded=false}) {
                            data.governorates.forEach { governorate ->
                                DropdownMenuItem(text={Text(governorate.name)},onClick={
                                    selectedGovernorate=governorate.id
                                    selectedCenter=""
                                    governorateExpanded=false
                                })
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    ExposedDropdownMenuBox(expanded=centerExpanded,onExpandedChange={centerExpanded=it && selectedGovernorate.isNotBlank()}) {
                        OutlinedTextField(
                            value=selectedCenter,onValueChange={},readOnly=true,
                            enabled=selectedGovernorate.isNotBlank(),
                            modifier=Modifier.menuAnchor().fillMaxWidth(),
                            label={Text("المركز / المدينة")},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(centerExpanded)},
                            singleLine=true
                        )
                        ExposedDropdownMenu(expanded=centerExpanded,onDismissRequest={centerExpanded=false}) {
                            availableCenters.forEach { center ->
                                DropdownMenuItem(text={Text(center)},onClick={selectedCenter=center;centerExpanded=false})
                            }
                        }
                    }
                    Button(
                        onClick={
                            if(selectedGov==null || selectedCenter.isBlank()) {
                                error="اختار المحافظة والمركز أولاً"
                            } else {
                                error=null
                                scope.launch {
                                    manualLocationStatus="جارٍ تحديد إحداثيات $selectedCenter..."
                                    val result=withContext(Dispatchers.IO) {
                                        runCatching {
                                            if(!Geocoder.isPresent()) null
                                            else Geocoder(context,Locale("ar","EG"))
                                                .getFromLocationName("$selectedCenter، ${selectedGov.name}، مصر",5)
                                                ?.firstOrNull()
                                        }.getOrNull()
                                    }
                                    if(result!=null) {
                                        val displayName="$selectedCenter، ${selectedGov.name}"
                                        saveManualLocation(result.latitude,result.longitude,displayName)
                                        manualLocationStatus="تم حفظ موقع $displayName بنجاح"
                                    } else {
                                        manualLocationStatus="تعذر تحديد إحداثيات هذا المركز تلقائيًا. جرّب اختيار الموقع الحالي أو أعد المحاولة."
                                    }
                                }
                            }
                        },
                        enabled=selectedGovernorate.isNotBlank() && selectedCenter.isNotBlank(),
                        modifier=Modifier.fillMaxWidth()
                    ) { Text("حفظ الموقع المختار") }
                }
                error?.let{Text(it,color=MaterialTheme.colorScheme.error,fontSize=12.sp)}
                Text("بيانات المحافظات والمراكز متاحة داخل التطبيق وتعمل دون إنترنت. يلزم اتصال عند تحويل الاسم المختار إلى إحداثيات دقيقة.",
                    color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=11.sp)
            }
        } else if(section=="prayers") {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("طريقة حساب مواقيت الصلاة",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface)
                PrayerMethod.values().forEach{m->Row(Modifier.fillMaxWidth().clickable{setMethod(m.id)}.padding(vertical=6.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){RadioButton(settings.calculationMethod==m.id,{setMethod(m.id)});Text(m.titleArabic,color=MaterialTheme.colorScheme.onSurface)}}
            }
            GlassCard(Modifier.fillMaxWidth()) {
                Text("تنسيق المواقيت",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface)
                SettingSwitchRow("نظام 24 ساعة",settings.use24Hour,saveClockFormat)
                SettingSwitchRow("إظهار وقت الشروق",settings.showSunrise,saveShowSunrise)
            }
            GlassCard(Modifier.fillMaxWidth()) {
                Text("ضبط يدوي لموعد الصلاة",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface)
                prayers.forEach{p->Row(Modifier.fillMaxWidth().padding(vertical=5.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                    OutlinedButton(onClick={saveOffset(p,(settings.offsetFor(p)-1).coerceAtLeast(-30))}){Text("−")}
                    Text("$p • ${settings.offsetFor(p)} دقيقة",color=MaterialTheme.colorScheme.onSurface,fontSize=12.sp)
                    OutlinedButton(onClick={saveOffset(p,(settings.offsetFor(p)+1).coerceAtMost(30))}){Text("+")}
                }}
            }
        } else if(section=="alerts") {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)) {
                            Icon(Icons.Outlined.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(13.dp).size(25.dp))
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text("تنبيهات الصلاة والأذان", fontWeight = FontWeight.Bold, fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text("صوت الأذان في موعد الصلاة، وإعلان صوتي باسم الصلاة قبلها بالمدة التي تختارها.",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End)
                        }
                    }
                    SettingSwitchRow("تفعيل تنبيهات الصلوات", prayers.any { settings.alertFor(it).enabled },
                        { setAllPrayerAlertsEnabled(it) })
                }

                val allPrayerAlertsEnabled = prayers.all { settings.alertFor(it).enabled }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(2.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, nur.hair)
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            Modifier.border(1.dp, nur.accent.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                                .clickable { setAllPrayerAlertsEnabled(!allPrayerAlertsEnabled) }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text(
                                if (allPrayerAlertsEnabled) "إيقاف الكل" else "تشغيل الكل",
                                color = nur.accent, fontSize = 11.sp, letterSpacing = 1.2.sp, fontFamily = PlexArabic
                            )
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text("التحكم في الصلوات الخمس", color = nur.text, fontFamily = Amiri, fontSize = 17.sp)
                            Text(
                                "يمكن تخصيص كل صلاة بشكل مستقل", color = nur.faint,
                                fontSize = 8.5.sp, letterSpacing = 1.2.sp, fontFamily = PlexArabic
                            )
                        }
                    }
                }

                GlassCard(Modifier.fillMaxWidth()) {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    GoldButton("تجربة التنبيه الصوتي", {
                        runCatching {
                            val i = android.content.Intent(ctx, com.mas.alsalah.notifications.PrayerSpeechService::class.java)
                                .putExtra("speech_text", "اقتربت صلاة العصر")
                                .putExtra("speech_fallback", "Prayer time is approaching")
                                .putExtra("speech_volume", 100)
                            ctx.startForegroundService(i)
                        }
                    }, Modifier.fillMaxWidth())
                }

                prayers.forEach { prayer ->
                    val alert = settings.alertFor(prayer)
                    var custom by remember(prayer, alert.preAlertMinutes) {
                        mutableStateOf(if (alert.preAlertMinutes !in listOf(0, 5, 10, 15, 20, 30))
                            alert.preAlertMinutes.toString() else "")
                    }
                    val customValue = custom.toIntOrNull()
                    GlassCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Switch(
                                checked = alert.enabled,
                                onCheckedChange = { saveAlert(prayer, alert.copy(enabled = it, sound = AlertSound.TAKBEER)) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = nur.accent, checkedTrackColor = nur.accent.copy(alpha = 0.28f),
                                    checkedBorderColor = nur.accent.copy(alpha = 0.55f),
                                    uncheckedThumbColor = nur.faint, uncheckedTrackColor = Color.Transparent,
                                    uncheckedBorderColor = nur.hair
                                )
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text("صلاة $prayer", fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface)
                                Text(if (alert.enabled) "التنبيه مفعّل" else "التنبيه متوقف",
                                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        SettingSwitchRow("إشعار عند دخول وقت الصلاة", alert.atPrayerTime,
                            { saveAlert(prayer, alert.copy(atPrayerTime = it, sound = AlertSound.TAKBEER)) }, alert.enabled)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("التذكير قبل الصلاة", fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(0, 5, 10, 15, 20, 30).forEach { minutes ->
                                    FilterChip(selected = alert.preAlertMinutes == minutes,
                                        onClick = { saveAlert(prayer, alert.copy(preAlertMinutes = minutes, sound = AlertSound.TAKBEER)) },
                                        enabled = alert.enabled,
                                        label = { Text(if (minutes == 0) "إيقاف" else "$minutes د", fontSize = 10.sp) },
                                        modifier = Modifier.weight(1f))
                                }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = custom,
                                    onValueChange = { custom = it.filter(Char::isDigit).take(2) },
                                    modifier = Modifier.weight(1f), enabled = alert.enabled, singleLine = true,
                                    shape = RoundedCornerShape(14.dp), label = { Text("مدة مخصصة بالدقائق") },
                                    placeholder = { Text("1–60") })
                                OutlinedButton(onClick = {
                                    customValue?.let { saveAlert(prayer, alert.copy(preAlertMinutes = it, sound = AlertSound.TAKBEER)) }
                                }, enabled = alert.enabled && customValue != null && customValue in 1..60) {
                                    Text("حفظ")
                                }
                            }
                        }
                        SettingSwitchRow("اهتزاز الإشعار", alert.vibration,
                            { saveAlert(prayer, alert.copy(vibration = it, sound = AlertSound.TAKBEER)) }, alert.enabled)
                        SettingSwitchRow("تكرار الإشعار بعد 5 دقائق", alert.repeat,
                            { saveAlert(prayer, alert.copy(repeat = it, sound = AlertSound.TAKBEER)) }, alert.enabled)
                    }
                }
                CustomAdhanManager()
            }
        } else if(section=="appearance") {
            GlassCard(Modifier.fillMaxWidth()){
                Text("مظهر التطبيق",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf("SYSTEM" to "تلقائي","LIGHT" to "فاتح","DARK" to "داكن").forEach{(mode,label)->FilterChip(settings.themeMode==mode,{saveThemeMode(mode)},label={Text(label)},modifier=Modifier.weight(1f) )}}
            }
        } else if(section=="calendar") {
            GlassCard(Modifier.fillMaxWidth()){
                Text("تعديل التاريخ الهجري",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface)
                Text("فرق الأيام: ${settings.hijriDayOffset}",color=MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    OutlinedButton(onClick={saveHijriOffset((settings.hijriDayOffset-1).coerceAtLeast(-3))},modifier=Modifier.weight(1f)){Text("− يوم")}
                    OutlinedButton(onClick={saveHijriOffset((settings.hijriDayOffset+1).coerceAtMost(3))},modifier=Modifier.weight(1f)){Text("+ يوم")}
                }
            }
        } else if(section=="system") {
            GlassCard(Modifier.fillMaxWidth()){
                Text("أذونات التشغيل",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface)
                PermissionStatusRow(
                    title = "إشعارات الصلاة",
                    enabled = notificationsAllowed,
                    enabledLabel = "الإشعارات مفعّلة",
                    disabledLabel = "الإشعارات متوقفة",
                    actionLabel = if (notificationsAllowed) "مفعّل ✓" else "تفعيل الإشعارات",
                    onClick = enableNotifications
                )
                PermissionStatusRow(
                    title = "المنبهات الدقيقة",
                    enabled = exactAlarmsAllowed,
                    enabledLabel = "السماح بالمنبهات الدقيقة مفعّل",
                    disabledLabel = "السماح بالمنبهات الدقيقة غير مفعّل",
                    actionLabel = if (exactAlarmsAllowed) "مفعّل ✓" else "تفعيل المنبهات الدقيقة",
                    onClick = enableExactAlarms
                )
                OutlinedButton(
                    onClick={context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName))},
                    modifier=Modifier.fillMaxWidth()
                ) {
                    Icon(if (notificationsAllowed) Icons.Outlined.CheckCircle else Icons.Outlined.NotificationsOff, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (notificationsAllowed) "إعدادات إشعارات Android • مفعّلة" else "إعدادات إشعارات Android • تحتاج تفعيل")
                }
                Text(
                    "يتم تحديث حالة الأذونات تلقائيًا عند الرجوع من إعدادات Android.",
                    color=MaterialTheme.colorScheme.onSurfaceVariant, fontSize=11.sp, textAlign=TextAlign.End
                )
            }
        }
    }
}
@Composable
private fun PermissionStatusRow(
    title: String,
    enabled: Boolean,
    enabledLabel: String,
    disabledLabel: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    if (enabled) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Text(if (enabled) enabledLabel else disabledLabel, fontSize = 11.sp,
                    color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold)
            }
            Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        }
        if (!enabled) {
            GoldButton(actionLabel, onClick, Modifier.fillMaxWidth(), Icons.Outlined.Check)
        } else {
            Box(
                Modifier.fillMaxWidth().height(48.dp).border(1.dp, nur.hair, RoundedCornerShape(2.dp)),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(Icons.Outlined.CheckCircle, null, tint = nur.faint, modifier = Modifier.size(15.dp))
                    Text(actionLabel, color = nur.faint, fontSize = 11.sp, letterSpacing = 1.2.sp, fontFamily = PlexArabic)
                }
            }
        }
    }
}

@Composable
private fun SettingInfoRow(title: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Switch(
            checked = checked, onCheckedChange = onCheckedChange, enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = nur.accent, checkedTrackColor = nur.accent.copy(alpha = 0.28f),
                checkedBorderColor = nur.accent.copy(alpha = 0.55f),
                uncheckedThumbColor = nur.faint, uncheckedTrackColor = Color.Transparent,
                uncheckedBorderColor = nur.hair, disabledUncheckedThumbColor = nur.faint
            )
        )
        Text(title, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}








@Composable
private fun QuickTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier.glass(RoundedCornerShape(24.dp)).clickable(onClick = onClick).padding(16.dp),
        horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconBadge(icon, size = 44.dp)
        Spacer(Modifier.height(4.dp))
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    }
}

@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val t = nur
    // One geometry for the bar and the pill inside it.
    val BarHeight = 56.dp
    val BarInset = 4.dp
    val BarRadius = 28.dp
    // Laid out left-to-right on purpose: the capsule's travel is a plain
    // distance from the left edge, so it never depends on which way the row
    // reads. The tabs themselves are in mushaf order, right to left.
    val items = Tab.values().reversed()
    val index = items.indexOf(selected).coerceAtLeast(0)
    var capsuleWidth by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(t.canvas.copy(alpha = 0f), t.canvas.copy(alpha = 0.96f))))
    ) {
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides LayoutDirection.Ltr) {
            BoxWithConstraints(
                Modifier.fillMaxWidth().height(BarHeight + 24.dp).padding(horizontal = 10.dp, vertical = 12.dp)
            ) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val slot = with(density) { maxWidth.toPx() } / items.size
                // One Animatable drives the capsule. It is read inside offset{}
                // so a frame of movement re-places the capsule without
                // recomposing the bar or any of the screens behind it.
                val centre = remember { androidx.compose.animation.core.Animatable(0f) }
                var placed by remember { androidx.compose.runtime.mutableStateOf(false) }
                LaunchedEffect(index, slot) {
                    if (slot <= 0f) return@LaunchedEffect
                    val target = slot * (index + 0.5f)
                    if (!placed) {
                        centre.snapTo(target)
                        placed = true
                    } else {
                        centre.animateTo(
                            target,
                            androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 380f)
                        )
                    }
                }
                Box(Modifier.fillMaxSize()) {
                    // The bar and the pill share one radius and one inset, so the
                    // two curves nest: the pill is 4dp inside the bar on every
                    // side and its corner radius is the bar's radius minus that
                    // 4dp. Before this the pill was pinned to the top edge, sat on
                    // the outline and left a 20dp gap underneath.
                    Box(
                        Modifier.fillMaxSize()
                            .clip(RoundedCornerShape(BarRadius))
                            .background(t.canvasSoft.copy(alpha = 0.92f))
                            .border(1.dp, t.accent.copy(alpha = 0.28f), RoundedCornerShape(BarRadius))
                    )
                    Row(
                        Modifier.align(Alignment.CenterStart)
                            .offset { androidx.compose.ui.unit.IntOffset((centre.value - capsuleWidth / 2f).roundToInt(), 0) }
                            .onSizeChanged { capsuleWidth = it.width }
                            .height(BarHeight - BarInset * 2)
                            .clip(RoundedCornerShape(BarRadius - BarInset))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFFFBE8C4), t.accent, Nur.AmberDeep),
                                    start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                    end = androidx.compose.ui.geometry.Offset(150f, 130f)
                                )
                            )
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Icon(
                                items[index].icon, contentDescription = items[index].label,
                                tint = t.onAccent, modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                items[index].label, fontSize = 9.sp, letterSpacing = 0.4.sp,
                                fontFamily = PlexArabic, color = t.onAccent, maxLines = 1,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Row(Modifier.fillMaxSize()) {
                        items.forEach { item ->
                            val active = item == selected
                            Box(
                                Modifier.weight(1f).fillMaxHeight()
                                    .clip(RoundedCornerShape(percent = 50))
                                    .clickable { onSelect(item) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (!active) {
                                    Icon(
                                        item.icon, contentDescription = item.label,
                                        tint = Color(0x85F6F1E7), modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TasbeehPage(initialCount: Int, target: Int, save: (Int, Int) -> Unit, back: () -> Unit) {
    PerfRecompose("TasbeehPage"); PerfFirstFrame("TASBEEH")
    val adhkar = listOf(
        "سُبْحَانَ اللَّهِ" to 33, "الْحَمْدُ لِلَّهِ" to 33, "اللَّهُ أَكْبَرُ" to 34,
        "لَا إِلَهَ إِلَّا اللَّهُ" to 100, "أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ" to 100,
        "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ" to 100,
        "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ" to 100,
        "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ" to 100
    )
    var index by remember { mutableIntStateOf(0) }
    var count by remember(initialCount) { mutableIntStateOf(initialCount.coerceAtLeast(0)) }
    var goal by remember(target) { mutableIntStateOf(target.coerceIn(1, 1000)) }
    var completedRounds by remember { mutableIntStateOf(0) }
    val current = adhkar[index]
    val context = LocalContext.current
    val t = nur
    val tap: () -> Unit = {
        if (count + 1 >= goal) {
            count = 0
            completedRounds++
            index = (index + 1) % adhkar.size
            save(0, goal)
            Toast.makeText(context, "اكتمل الذكر، انتقلنا إلى الذكر التالي", Toast.LENGTH_SHORT).show()
        } else {
            count++
            save(count, goal)
        }
    }
    Page {
        Header("السبحة", "ورد متنوع وعدّاد يحفظ تقدمك", back)
        Column(
            Modifier.fillMaxWidth().nurHairlineTop(t.hair).padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("الذِكر الحالي", color = t.faint, fontSize = 8.5.sp, letterSpacing = 2.2.sp, fontFamily = PlexArabic)
            Text(
                current.first, color = t.text, fontFamily = Amiri, fontSize = 21.sp,
                lineHeight = 36.sp, textAlign = TextAlign.Center
            )
        }
        Box(
            Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(238.dp).clip(CircleShape).clickable(onClick = tap),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.fillMaxSize().border(1.5.dp, t.accent.copy(alpha = 0.16f), CircleShape))
            ProgressRing(
                (count.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f),
                Modifier.fillMaxSize().padding(7.dp), stroke = 2.dp, color = t.accent,
                track = t.accent.copy(alpha = 0.10f)
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    arabicDigits("$count"), color = t.accent, fontFamily = PlexArabic,
                    fontWeight = FontWeight.Light, fontSize = 78.sp, lineHeight = 84.sp
                )
                Text("من " + arabicDigits("$goal"), color = t.faint, fontSize = 11.sp, letterSpacing = 1.6.sp, fontFamily = PlexArabic)
            }
        }
        Text(
            "اختر العدد المستهدف", color = t.faint, fontSize = 8.5.sp, letterSpacing = 2.2.sp, fontFamily = PlexArabic,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp), textAlign = TextAlign.Center
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1000, 100, 99, 34, 33).forEach { amount ->
                Box(Modifier.weight(1f)) {
                    PillTab(arabicDigits("$amount"), goal == amount, { goal = amount; count = 0; save(0, amount) }, Modifier.fillMaxWidth())
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton("تخطي", { index = (index + 1) % adhkar.size; count = 0; save(0, goal) }, Modifier.weight(1f), Icons.Outlined.SkipNext)
            GlassButton("تصفير", { count = 0; save(0, goal) }, Modifier.weight(1f), Icons.Outlined.Refresh)
            GlassButton("تراجع", { if (count > 0) { count--; save(count, goal) } }, Modifier.weight(1f), Icons.Outlined.Undo)
        }
        Text(
            "الذكر " + arabicDigits("${index + 1}") + " من " + arabicDigits("${adhkar.size}") +
                " · مرات إتمام الورد " + arabicDigits("$completedRounds"),
            color = t.faint, fontSize = 9.sp, letterSpacing = 1.2.sp, fontFamily = PlexArabic,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun FavoritesPage(back: () -> Unit) {
    val t = nur
    Page {
        Header("المفضلة", "العناصر التي تحفظها للرجوع إليها", back)
        Column(
            Modifier.fillMaxWidth().nurHairlineTop(t.hair).padding(vertical = 46.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(Icons.Outlined.FavoriteBorder, null, tint = t.accent.copy(alpha = 0.6f), modifier = Modifier.size(26.dp))
            Text("لا توجد عناصر محفوظة حتى الآن", color = t.faint, fontSize = 11.sp, fontFamily = PlexArabic)
        }
    }
}

@Composable
private fun AboutPage(back: () -> Unit) {
    val t = nur
    Page {
        Header("عن التطبيق", "AL-SALAH BY MAS", back)
        Column(
            Modifier.fillMaxWidth().nurHairlineTop(t.hair).padding(vertical = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painterResource(R.drawable.logo_full), contentDescription = "شعار الصلاة",
                modifier = Modifier.size(96.dp).clip(CircleShape), contentScale = ContentScale.Fit
            )
            Text("المؤذن", color = t.text, fontFamily = Amiri, fontSize = 26.sp)
            Text(
                "مواقيت الصلاة، اتجاه القبلة، الأذكار والتنبيهات في مكان واحد.",
                color = t.mute, fontSize = 11.sp, lineHeight = 20.sp, fontFamily = PlexArabic,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp)
            )
            Text(
                "الإصدار 3.1.0", color = t.faint, fontSize = 9.sp, letterSpacing = 2.sp, fontFamily = PlexArabic
            )
        }
    }
}

@Composable
private fun CalendarPage(back: () -> Unit, hijriOffset: Int) {
    var displayedMonth by remember { mutableStateOf(YearMonth.now()) }
    val firstDay = displayedMonth.atDay(1)
    val leading = firstDay.dayOfWeek.value % 7
    val cells = (0 until 42).map { index ->
        val day = index - leading + 1
        if (day in 1..displayedMonth.lengthOfMonth()) displayedMonth.atDay(day) else null
    }
    val today = LocalDate.now()
    val t = nur
    Page {
        Header("التقويم الهجري", "الشهر كاملًا بالتاريخين معًا", back)
        Row(
            Modifier.fillMaxWidth().nurHairlineTop(t.hair).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconButton(Icons.Outlined.ChevronLeft, "الشهر السابق", { displayedMonth = displayedMonth.minusMonths(1) }, size = 40.dp)
            Text(
                displayedMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale("ar"))),
                fontFamily = Amiri, fontSize = 20.sp, color = t.text
            )
            GlassIconButton(Icons.Outlined.ChevronRight, "الشهر التالي", { displayedMonth = displayedMonth.plusMonths(1) }, size = 40.dp)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("ح", "ن", "ث", "ر", "خ", "ج", "س").forEach {
                Text(
                    it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 9.sp,
                    letterSpacing = 1.2.sp, color = t.accent.copy(alpha = 0.7f), fontFamily = PlexArabic
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                week.forEach { date ->
                    Box(
                        Modifier.weight(1f).height(56.dp)
                            .then(if (date == today) Modifier.border(1.dp, t.accent.copy(alpha = 0.5f), RoundedCornerShape(2.dp)) else Modifier)
                            .padding(3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (date != null) {
                            val hijri = HijrahDate.from(date).plus(hijriOffset.toLong(), ChronoUnit.DAYS)
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    date.dayOfMonth.toString(), fontSize = 14.sp, fontFamily = PlexArabic,
                                    fontWeight = if (date == today) FontWeight.Medium else FontWeight.Light,
                                    color = if (date == today) t.accent else t.text
                                )
                                Text(
                                    hijri.get(ChronoField.DAY_OF_MONTH).toString(), fontSize = 10.sp,
                                    fontFamily = PlexArabic, color = t.faint
                                )
                            }
                        }
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().nurHairlineTop(t.hair).padding(top = 14.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "اليوم: " + HijrahDate.now().plus(hijriOffset.toLong(), ChronoUnit.DAYS)
                    .format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale("ar"))) + " هـ",
                color = t.accent, fontFamily = Amiri, fontSize = 17.sp, textAlign = TextAlign.End
            )
            Text(
                LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale("ar"))) + " م",
                color = t.faint, fontSize = 10.sp, letterSpacing = 1.2.sp, fontFamily = PlexArabic, textAlign = TextAlign.End
            )
            Text(
                "الميلادي بالأعلى والهجري بالأسفل داخل كل يوم.",
                color = t.faint, fontSize = 9.sp, letterSpacing = 1.sp, fontFamily = PlexArabic, textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun DuasPage(back: () -> Unit) {
    val entries = listOf(
        "رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً وَفِي الْآخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ" to "البقرة: 201",
        "رَبِّ اشْرَحْ لِي صَدْرِي ۝ وَيَسِّرْ لِي أَمْرِي" to "طه: 25–26",
        "رَبَّنَا لَا تُزِغْ قُلُوبَنَا بَعْدَ إِذْ هَدَيْتَنَا وَهَبْ لَنَا مِن لَّدُنكَ رَحْمَةً" to "آل عمران: 8",
        "رَبِّ زِدْنِي عِلْمًا" to "طه: 114",
        "رَبَّنَا ظَلَمْنَا أَنْفُسَنَا وَإِنْ لَمْ تَغْفِرْ لَنَا وَتَرْحَمْنَا لَنَكُونَنَّ مِنَ الْخَاسِرِينَ" to "الأعراف: 23",
        "لَا إِلَهَ إِلَّا أَنْتَ سُبْحَانَكَ إِنِّي كُنْتُ مِنَ الظَّالِمِينَ" to "الأنبياء: 87",
        "رَبَّنَا هَبْ لَنَا مِنْ أَزْوَاجِنَا وَذُرِّيَّاتِنَا قُرَّةَ أَعْيُنٍ وَاجْعَلْنَا لِلْمُتَّقِينَ إِمَامًا" to "الفرقان: 74",
        "اللَّهُمَّ إِنِّي أَسْأَلُكَ الْهُدَى وَالتُّقَى وَالْعَفَافَ وَالْغِنَى" to "صحيح مسلم: 2721",
        "اللَّهُمَّ أَعِنِّي عَلَى ذِكْرِكَ وَشُكْرِكَ وَحُسْنِ عِبَادَتِكَ" to "أبو داود: 1522",
        "اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنَ الْهَمِّ وَالْحَزَنِ وَالْعَجْزِ وَالْكَسَلِ" to "صحيح البخاري: 6369",
        "يَا مُقَلِّبَ الْقُلُوبِ ثَبِّتْ قَلْبِي عَلَى دِينِكَ" to "الترمذي: 2140",
        "اللَّهُمَّ إِنَّكَ عَفُوٌّ تُحِبُّ الْعَفْوَ فَاعْفُ عَنِّي" to "الترمذي: 3513",
        "اللَّهُمَّ إِنِّي أَسْأَلُكَ الْعَفْوَ وَالْعَافِيَةَ فِي الدُّنْيَا وَالْآخِرَةِ" to "أبو داود: 5074",
        "رَبِّ اغْفِرْ لِي وَلِوَالِدَيَّ وَلِلْمُؤْمِنِينَ يَوْمَ يَقُومُ الْحِسَابُ" to "إبراهيم: 41",
        "رَبَّنَا أَفْرِغْ عَلَيْنَا صَبْرًا وَتَوَفَّنَا مُسْلِمِينَ" to "الأعراف: 126",
        "اللَّهُمَّ إِنِّي أَسْأَلُكَ مِنَ الْخَيْرِ كُلِّهِ عَاجِلِهِ وَآجِلِهِ" to "ابن ماجه: 3846"
    )
    var query by remember { mutableStateOf("") }
    val context = LocalContext.current
    val filtered = entries.filter { it.first.contains(query.trim()) || it.second.contains(query.trim()) }
    val t = nur
    Page {
        Header("الأدعية", "مختارات من القرآن الكريم والسنة النبوية", back)
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp), singleLine = true,
            shape = RoundedCornerShape(2.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = t.accent.copy(alpha = 0.6f), unfocusedBorderColor = t.hair,
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                cursorColor = t.accent
            ),
            textStyle = androidx.compose.ui.text.TextStyle(
                fontFamily = PlexArabic, fontSize = 13.sp, color = t.text, textAlign = TextAlign.End
            ),
            leadingIcon = { Icon(Icons.Outlined.Search, null, tint = t.faint, modifier = Modifier.size(16.dp)) },
            placeholder = { Text("ابحث في الأدعية", color = t.faint, fontSize = 12.sp, fontFamily = PlexArabic) }
        )
        Text(
            arabicDigits("${filtered.size}") + " دعاء", color = t.faint, fontSize = 8.5.sp,
            letterSpacing = 2.sp, fontFamily = PlexArabic
        )
        filtered.forEachIndexed { index, item ->
            Column(
                Modifier.fillMaxWidth().nurHairlineBottom(t.hair).padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.End
            ) {
                Text(
                    item.first, color = t.text, fontFamily = Amiri, fontSize = 20.sp, lineHeight = 38.sp,
                    textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        GlassIconButton(Icons.Outlined.ContentCopy, "نسخ الدعاء", { copyToClipboard(context, "دعاء", item.first) }, size = 34.dp)
                        GlassIconButton(Icons.Outlined.Share, "مشاركة الدعاء", { shareText(context, "دعاء", item.first) }, size = 34.dp)
                    }
                    Text(
                        item.second, color = t.faint, fontSize = 9.sp, letterSpacing = 1.4.sp, fontFamily = PlexArabic
                    )
                }
            }
        }
    }
}