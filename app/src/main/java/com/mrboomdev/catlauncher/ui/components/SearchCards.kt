package com.mrboomdev.catlauncher.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex

private const val TAG = "SearchCard"

/** Same tone as the search bar itself. */
private val cardColor = Color(0xCC000000)

/**
 * Calculator preview of the typed arithmetic, shown above the search bar.
 */
@Composable
fun MathResultCard(
    expression: String,
    result: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = cardColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = expression,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = GoogleSansFlex.regular,
                fontSize = 14.sp,
                color = Color.White.copy(alpha = .6f)
            )

            Text(
                text = "= $result",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = GoogleSansFlex.regular,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                color = Color.White
            )
        }
    }
}

/**
 * Tells that the query cannot be matched to an installed app and will be
 * searched on Google instead. Tapping the card opens that search.
 */
@Composable
fun GoogleSearchCard(
    query: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = cardColor,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                modifier = Modifier.size(24.dp),
                painter = painterResource(R.drawable.ic_google),
                contentScale = ContentScale.Fit,
                contentDescription = null
            )

            Text(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.search_google, query),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontFamily = GoogleSansFlex.regular,
                fontSize = 16.sp,
                color = Color.White
            )
        }
    }
}

/** Opens the default browser on a Google search for [query]. */
fun openGoogleSearch(context: Context, query: String) {
    val url = "https://www.google.com/search?q=" + Uri.encode(query)

    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch(t: Throwable) {
        Log.e(TAG, "Failed to open $url", t)
    }
}
