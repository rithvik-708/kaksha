package `in`.kaksha.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.kaksha.app.ai.Route

val Saffron = Color(0xFFC2410C)
val Paper = Color(0xFFF7F2EA)
val Ink = Color(0xFF1F1A17)
val Leaf = Color(0xFF15803D)
val Sky = Color(0xFF1D4ED8)
val Plum = Color(0xFF7E22CE)

private val scheme = lightColorScheme(
    primary = Saffron,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE7D6),
    onPrimaryContainer = Color(0xFF5A1A00),
    secondary = Color(0xFF6B4F3A),
    secondaryContainer = Color(0xFFF0E4D7),
    background = Paper,
    surface = Paper,
    surfaceVariant = Color(0xFFEFE6DA),
    surfaceContainer = Color(0xFFF2EADF),
    surfaceContainerHigh = Color(0xFFEDE3D6),
    surfaceContainerLow = Color(0xFFFBF7F1),
    onBackground = Ink,
    onSurface = Ink,
)

@Composable
fun KakshaTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme, content = content)

fun routeColor(r: Route): Color = when (r) {
    Route.DEVICE_OCR -> Sky
    Route.DEVICE_LLM -> Leaf
    Route.DEVICE_LITE -> Color(0xFF4D7C0F)
    Route.CLOUD -> Plum
}

@Composable
fun RouteChip(r: Route, modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(routeColor(r).copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            (if (r == Route.CLOUD) "☁ " else "📱 ") + r.label,
            color = routeColor(r), fontSize = 12.sp, fontWeight = FontWeight.SemiBold
        )
    }
}
