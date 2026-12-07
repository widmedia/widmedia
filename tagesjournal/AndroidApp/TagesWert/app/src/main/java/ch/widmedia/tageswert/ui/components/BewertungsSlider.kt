package ch.widmedia.tageswert.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.widmedia.tageswert.R
import ch.widmedia.tageswert.ui.theme.AppCardDefaults
import ch.widmedia.tageswert.ui.theme.DeepForest
import ch.widmedia.tageswert.ui.theme.SlateGray
import ch.widmedia.tageswert.ui.theme.TagesWertTheme
import ch.widmedia.tageswert.ui.theme.ratingColor
import kotlin.math.roundToInt

@Composable
fun BewertungsSlider(
    bewertung: Int,
    onBewertungChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ratingCol by animateColorAsState(
        targetValue = ratingColor(bewertung),
        animationSpec = tween(300),
        label = "ratingColorAnim"
    )

    Column(modifier = modifier) {
        // Label + value
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.app_subtitle),
                style = MaterialTheme.typography.titleMedium,
                color = DeepForest
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(AppCardDefaults.smallShape)
                        .background(ratingCol.copy(alpha = 0.15f))
                ) {
                    Text(
                        text = bewertung.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = ratingCol,
                        fontWeight = FontWeight.Normal,
                        fontSize = 18.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Slider
        val sliderState = rememberSliderState(
            value = bewertung.toFloat(),
            steps = 8,
            trackRange = 1f..10f
        )
        // Keep slider in sync when the rating changes from outside (e.g. loaded entry)
        LaunchedEffect(bewertung) {
            sliderState.value = bewertung.toFloat()
        }
        Slider(
            state = sliderState,
            onValueChange = {
                sliderState.value = it
                onBewertungChange(it.roundToInt())
            },
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = ratingCol,
                activeTrackColor = ratingCol,
                activeTickColor = ratingCol.copy(alpha = 0.5f),
                inactiveTrackColor = ratingCol.copy(alpha = 0.2f),
                inactiveTickColor = Color.Transparent
            )
        )

        // Scale indicators
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            (1..10).forEach { n ->
                Text(
                    text = n.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (n == bewertung) ratingCol else SlateGray.copy(alpha = 0.5f),
                    fontWeight = FontWeight.Normal,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun BewertungsSliderPreview() {
    TagesWertTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            BewertungsSlider(
                bewertung = 7,
                onBewertungChange = {}
            )
        }
    }
}
