package com.t0x5.thermal

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun AuthorRow() {
    val mi = LocalMi.current
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Image(
            painterResource(R.drawable.author_avatar),
            null,
            Modifier.size(42.dp).clip(if (mi) CircleShape else RoundedCornerShape(14.dp)),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "苏疫杆菌",
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                color = if (mi) MiuixTheme.colorScheme.onSurface else c.onSurface,
            )
            Text(
                "@Asphyxia",
                fontSize = 14.sp,
                color =
                    if (mi) MiuixTheme.colorScheme.onSurfaceVariantSummary else c.onSurfaceVariant,
            )
        }
        Text(
            "原作者",
            color = if (mi) MiuixTheme.colorScheme.primary else c.primary,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
internal fun MaintainerRow() {
    val mi = LocalMi.current
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(42.dp)
                .clip(if (mi) CircleShape else RoundedCornerShape(14.dp))
                .background(if (mi) c.primary.copy(alpha = .14f) else c.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "T",
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = if (mi) c.primary else c.onPrimaryContainer,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "T0X5",
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                color = if (mi) MiuixTheme.colorScheme.onSurface else c.onSurface,
            )
            Text(
                "@T0X5 · Eclipse-Thermal-T",
                fontSize = 14.sp,
                color =
                    if (mi) MiuixTheme.colorScheme.onSurfaceVariantSummary else c.onSurfaceVariant,
            )
        }
        Text(
            "二开维护",
            color = if (mi) MiuixTheme.colorScheme.primary else c.primary,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
