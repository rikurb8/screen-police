package dev.riku.screenpolice

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

private const val SCENE_HEIGHT = 58

/** The top of a screen: the cop in his city, with the big number and what it is about in the sky. */
@Composable
fun Scene(mood: Mood, isNight: Boolean, number: String, numberColor: Color, title: String, detail: String) =
    Box(Modifier.fillMaxWidth()) {
        Cop(mood, isNight)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.SpaceBetween) {
            Text(
                number,
                color = numberColor,
                fontFamily = Arcade,
                fontSize = if (number.length > 5) 26.sp else 36.sp,
                lineHeight = 44.sp,
            )
            Column(Modifier.padding(top = 4.dp), horizontalAlignment = Alignment.End) {
                Text(title, fontFamily = Arcade, fontSize = 12.sp, lineHeight = 20.sp)
                Text(detail, lineHeight = 20.sp)
            }
        }
    }

@Composable
private fun Cop(mood: Mood, isNight: Boolean) {
    var frame by remember(mood) { mutableStateOf(if (ValueAnimator.areAnimatorsEnabled()) Frame.at(0, mood) else Frame.STILL) }
    val start = remember(mood) { SystemClock.uptimeMillis() }
    WhileVisible(mood) {
        frame = if (ValueAnimator.areAnimatorsEnabled()) Frame.at(SystemClock.uptimeMillis() - start, mood) else Frame.STILL
        delay(50)
    }
    Image(
        remember(frame, mood, isNight) { drawScene(SCENE_HEIGHT, isNight, mood, frame).asImageBitmap() },
        null,
        Modifier.fillMaxWidth().aspectRatio(SCENE_WIDTH / SCENE_HEIGHT.toFloat()),
        contentScale = ContentScale.FillBounds,
        filterQuality = FilterQuality.None,
    )
}

/** Runs [step] again and again, but only while the app is on screen. */
@Composable
fun WhileVisible(key: Any? = Unit, step: suspend () -> Unit) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(key, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) step() }
    }
}
