package com.eclipse.thermal

import androidx.compose.foundation.Image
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

@Composable
internal fun AuthorCard(modifier: Modifier = Modifier) {
    val mi = LocalMi.current
    val c = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxWidth().padding(top = 18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "作者",
            Modifier.padding(start = if (mi) 16.dp else 10.dp),
            color = if (mi) c.onSurfaceVariant else c.primary,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Surface(
            shape = if (mi) MiCorners.cardShape else RoundedCornerShape(26.dp),
            color = if (mi) c.surfaceContainer.copy(alpha = .85f) else c.surfaceContainer,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Image(
                    painterResource(R.drawable.author_avatar),
                    null,
                    Modifier.size(48.dp).clip(if (mi) CircleShape else RoundedCornerShape(16.dp)),
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        "苏疫杆菌",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = c.onSurface,
                    )
                    Text("@Asphyxia", fontSize = 14.sp, color = c.onSurfaceVariant)
                }
            }
        }
    }
}
