package com.fitaa.seal

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/** The Seal "S" mark, from res/drawable-nodpi/seal_mark.png. */
@Composable
fun SealLogo(modifier: Modifier = Modifier.size(40.dp)) {
    Image(
        painter = painterResource(R.drawable.seal_mark),
        contentDescription = "Seal",
        modifier = modifier,
        contentScale = ContentScale.Fit
    )
}
