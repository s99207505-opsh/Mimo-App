package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage

/**
 * Rounded 16:9 reference photo with centered italic attribution caption ("Legenda. Fonte: Site"),
 * using the project's pre-bundled Coil 2 dependency and LocalUriHandler for clickable links.
 */
@Composable
fun ChatPhotoWithSource(
    imageUrl: String,
    caption: String,
    sourceName: String,
    sourceUrl: String,
    modifier: Modifier = Modifier,
    contentDescription: String = caption
) {
    val safeImageUrl = imageUrl.trim()
    if (!safeImageUrl.startsWith("https://", ignoreCase = true) &&
        !safeImageUrl.startsWith("http://", ignoreCase = true)
    ) {
        return
    }

    val safeSourceUrl = sourceUrl.trim().takeIf {
        it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
    }.orEmpty()

    val uriHandler = LocalUriHandler.current
    var loadFailed by remember(safeImageUrl) { mutableStateOf(false) }

    if (loadFailed) return

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("chat_photo_with_source")
    ) {
        SubcomposeAsyncImage(
            model = safeImageUrl,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            loading = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Color(0xFF1A1A1A))
                )
            },
            error = {
                loadFailed = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF1A1A1A))
                .then(
                    if (safeSourceUrl.isNotBlank()) {
                        Modifier.clickable {
                            runCatching { uriHandler.openUri(safeSourceUrl) }
                        }
                    } else {
                        Modifier
                    }
                )
        )

        val trimmedCaption = caption.trim().trimEnd('.')
        val trimmedSource = sourceName.trim()

        if (trimmedCaption.isNotBlank() || trimmedSource.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))

            val captionText = buildAnnotatedString {
                if (trimmedCaption.isNotBlank()) {
                    append(trimmedCaption)
                    if (trimmedSource.isNotBlank()) {
                        append(". Fonte: ")
                    }
                } else if (trimmedSource.isNotBlank()) {
                    append("Fonte: ")
                }

                if (trimmedSource.isNotBlank()) {
                    if (safeSourceUrl.isNotBlank()) {
                        withLink(
                            LinkAnnotation.Url(
                                url = safeSourceUrl,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = Color(0xFFB0B3B8),
                                        fontStyle = FontStyle.Italic,
                                        textDecoration = TextDecoration.None
                                    ),
                                    pressedStyle = SpanStyle(
                                        color = Color.White,
                                        fontStyle = FontStyle.Italic,
                                        textDecoration = TextDecoration.Underline
                                    )
                                )
                            )
                        ) {
                            append(trimmedSource)
                        }
                    } else {
                        append(trimmedSource)
                    }
                }
            }

            Text(
                text = captionText,
                fontSize = 13.sp,
                fontStyle = FontStyle.Italic,
                color = Color(0xFFB0B3B8),
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("chat_photo_caption")
            )
        }
    }
}
