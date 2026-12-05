package org.example.project.ui.bgremover

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.project.i18n.tr

/**
 * The one-time notice before Ai Magic's first upload, shown inside a
 * [org.example.project.ui.common.GlassDialogHost]. App Store guideline 5.1.2 asks apps to say
 * clearly what personal data goes to an AI service and to get permission first; the photo is the
 * only thing this app sends off the device. Nothing is uploaded unless the user taps Allow.
 */
@Composable
internal fun AiUploadConsentDialog(
    onAllow: () -> Unit,
    onNotNow: () -> Unit,
    onPrivacyPolicy: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.CloudUpload,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = tr("Allow photo upload?"),
            color = colors.onSurface,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = tr("Ai Magic sends this photo securely to our server to remove the background. It is used only for this and deleted within 1 hour."),
            color = colors.onSurface.copy(alpha = 0.75f),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = onNotNow,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = CircleShape,
                border = BorderStroke(1.dp, colors.onSurface.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
            ) {
                Text(text = tr("Not now"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            Button(
                onClick = onAllow,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
            ) {
                Text(text = tr("Allow"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        TextButton(onClick = onPrivacyPolicy) {
            Text(
                text = tr("Privacy Policy"),
                color = colors.onSurface.copy(alpha = 0.6f),
                fontSize = 13.sp,
                textDecoration = TextDecoration.Underline,
            )
        }
    }
}
