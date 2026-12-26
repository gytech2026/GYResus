package com.gytech.gyresus.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gytech.gyresus.ui.theme.GyBrandColors
import com.gytech.gyresus.ui.theme.LocalGySizes
import com.gytech.gyresus.ui.theme.LocalHighContrast

enum class GyButtonStyle { PRIMARY, SECONDARY, TONAL, DANGER, SUCCESS }

@Composable
fun GyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    style: GyButtonStyle = GyButtonStyle.PRIMARY,
    contentDescription: String? = null,
) {
    val minHeight = LocalGySizes.current.buttonMinHeight
    val padding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
    val label: @Composable () -> Unit = {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
    }
    val m = modifier
        .heightIn(min = maxOf(minHeight, 48.dp))
        .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
    when (style) {
        GyButtonStyle.PRIMARY -> Button(onClick = onClick, enabled = enabled, modifier = m, contentPadding = padding) { label() }
        GyButtonStyle.SECONDARY -> OutlinedButton(
            onClick = onClick, enabled = enabled, modifier = m, contentPadding = padding,
            border = BorderStroke(1.4.dp, MaterialTheme.colorScheme.outline),
        ) { label() }
        GyButtonStyle.TONAL -> FilledTonalButton(onClick = onClick, enabled = enabled, modifier = m, contentPadding = padding) { label() }
        GyButtonStyle.DANGER -> Button(
            onClick = onClick, enabled = enabled, modifier = m, contentPadding = padding,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (LocalHighContrast.current) GyBrandColors.EmergencyHighContrast else GyBrandColors.Emergency,
                contentColor = Color.White,
            ),
        ) { label() }
        GyButtonStyle.SUCCESS -> Button(
            onClick = onClick, enabled = enabled, modifier = m, contentPadding = padding,
            colors = ButtonDefaults.buttonColors(containerColor = GyBrandColors.Success, contentColor = Color.White),
        ) { label() }
    }
}

@Composable
fun EmergencyCallButton(
    emergencyNumber: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GyButton(
        text = label,
        onClick = onClick,
        modifier = modifier,
        icon = Icons.Filled.Phone,
        style = GyButtonStyle.DANGER,
        contentDescription = null,
    )
}

@Composable
fun GyCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = if (LocalHighContrast.current) 0.dp else 1.dp,
        border = BorderStroke(
            if (LocalHighContrast.current) 2.dp else 1.dp,
            if (LocalHighContrast.current) MaterialTheme.colorScheme.outline
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        ),
    ) {
        Column(Modifier.padding(LocalGySizes.current.cardPadding)) { content() }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = if (color == Color.Unspecified) MaterialTheme.colorScheme.primary else color,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
fun StatusBanner(
    title: String,
    background: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    liveRegion: Boolean = false,
) {
    Surface(
        color = background,
        contentColor = Color.White,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .then(if (liveRegion) Modifier.semantics { this.liveRegion = LiveRegionMode.Assertive } else Modifier),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White)
            }
        }
    }
}

@Composable
fun TrainingBanner(modifier: Modifier = Modifier, subtitle: String? = null) {
    StatusBanner(
        title = androidx.compose.ui.res.stringResource(com.gytech.gyresus.R.string.training_banner),
        subtitle = subtitle,
        background = if (LocalHighContrast.current) GyBrandColors.TrainingBannerHighContrast else GyBrandColors.TrainingBanner,
        modifier = modifier,
    )
}

@Composable
fun DocumentationBanner(modifier: Modifier = Modifier) {
    StatusBanner(
        title = androidx.compose.ui.res.stringResource(com.gytech.gyresus.R.string.doc_banner),
        subtitle = androidx.compose.ui.res.stringResource(com.gytech.gyresus.R.string.doc_banner_sub),
        background = if (LocalHighContrast.current) GyBrandColors.DocBannerHighContrast else GyBrandColors.DocBanner,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { if (enabled) onSelect(option) },
                enabled = enabled,
                label = { Text(label(option), style = MaterialTheme.typography.labelLarge) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

@Composable
fun IconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(LocalGySizes.current.iconButtonSize),
        enabled = enabled,
    ) {
        Icon(icon, contentDescription = contentDescription)
    }
}

@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}
