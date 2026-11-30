package app.zapitch.tv.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.zapitch.tv.R

@Composable
internal fun checkedTitle(
    title: String,
    checked: Boolean,
): String = if (checked) stringResource(R.string.checked, title) else title
