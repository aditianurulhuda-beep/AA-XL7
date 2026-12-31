package dev.caraalink.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import dev.aditixl7.R
import dev.caraalink.sensor.PrayerSlot
import dev.caraalink.sensor.PrayerTimes
import dev.caraalink.sensor.activePrayer
import dev.caraalink.sensor.formatPrayerCountdown
import dev.caraalink.sensor.nextPrayerTime
import dev.caraalink.ui.theme.Dash
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.delay

private const val PRAYER_TIMES_COUNTDOWN_REFRESH_MS = 30_000L
private const val LANDSCAPE_PRAYER_PADDING_DP = 6

@Composable
internal fun PrayerTimesGroup(prayerTimes: PrayerTimes?, compact: Boolean = false) {
    DashGroup {
        if (prayerTimes != null) {
            Column(
                Modifier
                    .padding(if (compact) LANDSCAPE_PRAYER_PADDING_DP.dp else 16.dp)
                    .testTag(UiTags.QIBLA_PRAYER_TIMES),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                prayerTimes.fajr?.let { PrayerTimeRow(R.string.prayer_fajr, it) }
                prayerTimes.sunrise?.let { PrayerTimeRow(R.string.prayer_sunrise, it) }
                PrayerTimeRow(R.string.prayer_dhuhr, prayerTimes.dhuhr)
                prayerTimes.asr?.let { PrayerTimeRow(R.string.prayer_asr, it) }
                prayerTimes.maghrib?.let { PrayerTimeRow(R.string.prayer_maghrib, it) }
                prayerTimes.isha?.let { PrayerTimeRow(R.string.prayer_isha, it) }
                var now by remember(prayerTimes) { mutableStateOf(LocalTime.now()) }
                LaunchedEffect(prayerTimes) {
                    while (true) {
                        now = LocalTime.now()
                        delay(PRAYER_TIMES_COUNTDOWN_REFRESH_MS)
                    }
                }
                val current = prayerTimes.activePrayer(now)
                Spacer(Modifier.height(4.dp))
                val currentLabelRes = current?.labelRes
                val nextPrayer = nextPrayerTime(prayerTimes, now)
                val countdown = nextPrayer?.let {
                    formatPrayerCountdown(
                        now,
                        it,
                        hourSuffix = stringResource(R.string.qibla_prayer_countdown_hour_suffix),
                        minuteSuffix = stringResource(R.string.qibla_prayer_countdown_minute_suffix),
                        lessThanMinute = stringResource(R.string.qibla_prayer_countdown_less_than_minute),
                    )
                }
                PrayerTimesNowLabel(currentLabelRes, countdown)
                if (prayerTimes.fajr == null || prayerTimes.isha == null || prayerTimes.maghrib == null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.qibla_prayer_times_unavailable),
                        style = MaterialTheme.typography.labelSmall,
                        color = Dash.muted,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.qibla_prayer_times_method),
                    style = MaterialTheme.typography.labelSmall,
                    color = Dash.muted,
                )
            }
        } else {
            Text(
                text = stringResource(R.string.qibla_prayer_times_soon),
                style = MaterialTheme.typography.bodyMedium,
                color = Dash.muted,
                modifier = Modifier.padding(16.dp).testTag(UiTags.QIBLA_PRAYER_TIMES_WIP),
            )
        }
    }
}

@Composable
private fun PrayerTimesNowLabel(currentLabelRes: Int?, countdown: String?) {
    Text(
        text = if (currentLabelRes != null) {
            val base = stringResource(R.string.qibla_prayer_times_now, stringResource(currentLabelRes))
            if (countdown != null) {
                buildAnnotatedString {
                    append(base)
                    append(" · ")
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = Dash.amber,
                        ),
                    ) {
                        append(stringResource(R.string.qibla_prayer_times_remaining, countdown))
                    }
                }
            } else {
                AnnotatedString(base)
            }
        } else if (countdown != null) {
            buildAnnotatedString {
                append(stringResource(R.string.qibla_prayer_times_daytime))
                append(" · ")
                withStyle(
                    SpanStyle(
                        fontWeight = FontWeight.Bold,
                        color = Dash.amber,
                    ),
                ) {
                    append(stringResource(R.string.qibla_prayer_times_remaining, countdown))
                }
            }
        } else {
            AnnotatedString(stringResource(R.string.qibla_prayer_times_daytime))
        },
        style = MaterialTheme.typography.labelSmall,
        color = Dash.teal,
        modifier = Modifier.testTag(UiTags.QIBLA_PRAYER_TIMES_NOW),
    )
}

@Composable
private fun PrayerTimeRow(@StringRes labelRes: Int, time: LocalTime) {
    val configuration = LocalConfiguration.current
    val formatter = remember(configuration) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodyMedium,
            color = Dash.text,
        )
        Text(
            text = time.format(formatter),
            style = MaterialTheme.typography.bodyMedium,
            color = Dash.teal,
        )
    }
}

@get:StringRes
private val PrayerSlot.labelRes: Int
    get() = when (this) {
        PrayerSlot.FAJR -> R.string.prayer_fajr
        PrayerSlot.DHUHR -> R.string.prayer_dhuhr
        PrayerSlot.ASR -> R.string.prayer_asr
        PrayerSlot.MAGHRIB -> R.string.prayer_maghrib
        PrayerSlot.ISHA -> R.string.prayer_isha
    }
