package app.foldup.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.foldup.files.Targets
import java.io.File

/** "Déplacer vers…" / "Copier vers…": the usual folders in one tap, or browse to another. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TargetSheet(move: Boolean, count: Int, targets: List<Targets.Target>, onPick: (File) -> Unit, onOther: () -> Unit, onDismiss: () -> Unit) {
    val c = MemoTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.bg2, contentColor = c.text) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                "${if (move) "Déplacer" else "Copier"} ${if (count > 1) "$count éléments" else "1 élément"} vers…",
                fontFamily = MemoTheme.type.display, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = c.text,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            )
            targets.forEach { t ->
                TargetRow(Icons.folder, c.accent, t.label, t.dir.parent ?: "") { onPick(t.dir) }
            }
            TargetRow(Icons.search, c.primary, "Autre dossier…", "Ouvre le dossier voulu, puis « ${if (move) "Déplacer" else "Coller"} ici »", onOther)
        }
    }
}

@Composable
private fun TargetRow(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: androidx.compose.ui.graphics.Color, title: String, sub: String, onClick: () -> Unit) {
    val c = MemoTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.14f)), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.padding(start = 10.dp).size(22.dp))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, color = c.text, fontFamily = Fonts.body, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, color = c.muted, fontFamily = Fonts.body, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
