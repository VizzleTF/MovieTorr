package vizzletf.movietorr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import movietorr.core.Movie
import vizzletf.movietorr.R

private val radius = 26.dp

@Composable
fun Title(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier.semantics { heading() },
    fontSize = 32.sp,
    lineHeight = 38.sp,
    fontWeight = FontWeight.Bold,
)

@Composable
fun Strong(text: String, color: Color = Color.Unspecified) =
    Text(text, color = color, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)

@Composable
fun Quiet(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontSize = 14.sp,
    lineHeight = 19.sp,
)

@Composable
fun Label(text: String) = Text(
    text.uppercase(),
    Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontSize = 13.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.8.sp,
)

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().clip(RoundedCornerShape(radius)).background(MaterialTheme.colorScheme.surface).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    content = content,
)

/** One row of a list that looks like a single card: only the first and the last row are rounded. */
@Composable
fun ListRow(
    title: String,
    subtitle: String?,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    film: Movie? = null,
    badge: String? = null,
) {
    val top = if (index == 0) radius else 0.dp
    val bottom = if (index == count - 1) radius else 0.dp
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(top, top, bottom, bottom))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        if (index > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (film != null) Poster(film, Modifier.size(36.dp, 48.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontSize = 17.sp, lineHeight = 22.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrEmpty()) Quiet(subtitle)
            }
            if (badge != null) {
                Text(badge, color = MaterialTheme.colorScheme.tertiary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Icon(
                painterResource(R.drawable.ic_chevron),
                contentDescription = null,
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The mark under the picture stays when there is none. */
@Composable
fun Poster(movie: Movie, modifier: Modifier) = Box(
    modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF8E8E93)),
    contentAlignment = Alignment.Center,
) {
    Icon(painterResource(R.drawable.ic_film), contentDescription = null, Modifier.size(20.dp), tint = Color.White)
    AsyncImage(movie.poster, contentDescription = null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
}

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick,
    modifier.fillMaxWidth().heightIn(min = 52.dp),
    enabled = enabled,
) {
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick,
    modifier.heightIn(min = 52.dp),
    enabled = enabled,
    colors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ),
) {
    Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun Chip(text: String, on: Boolean, role: Role = Role.Checkbox, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.minimumInteractiveComponentSize()
            .clip(CircleShape)
            .toggleable(on, role = role, onValueChange = onChange)
            .background(if (on) colors.primary else colors.secondaryContainer)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text,
            color = if (on) colors.onPrimary else colors.onSecondaryContainer,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun Chips(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
fun BackBar(title: String?, onBack: () -> Unit) = Row(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
    if (title != null) Title(title)
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    options: KeyboardOptions = KeyboardOptions.Default,
    isSearch: Boolean = false,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    onDone: () -> Unit = {},
) = TextField(
    value,
    onChange,
    modifier.fillMaxWidth(),
    placeholder = { Text(hint) },
    leadingIcon = if (isSearch) {
        { Icon(painterResource(R.drawable.ic_search), contentDescription = null, Modifier.size(20.dp)) }
    } else {
        null
    },
    keyboardOptions = options,
    keyboardActions = KeyboardActions { onDone() },
    singleLine = true,
    shape = CircleShape,
    colors = TextFieldDefaults.colors(
        focusedContainerColor = container,
        unfocusedContainerColor = container,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
    ),
)
