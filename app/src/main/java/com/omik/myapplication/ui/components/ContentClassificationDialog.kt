package com.omik.myapplication.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omik.myapplication.data.model.ContentClassification
import com.omik.myapplication.data.model.ContentType
import com.omik.myapplication.data.model.CustomCategory
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaOr

@Composable
fun ContentClassificationDialog(
    selectedCount: Int,
    categories: List<CustomCategory> = emptyList(),
    initialClassification: ContentClassification? = null,
    onDismiss: () -> Unit,
    onSave: (ContentClassification) -> Unit
) {
    var podcast by remember(initialClassification) {
        mutableStateOf(initialClassification?.type == ContentType.PODCAST)
    }
    var classical by remember(initialClassification) {
        mutableStateOf(initialClassification?.isClassical == true)
    }
    var instrumental by remember(initialClassification) {
        mutableStateOf(initialClassification?.isInstrumental == true)
    }
    var selectedCategoryIds by remember(initialClassification, categories) {
        mutableStateOf(initialClassification?.customCategoryIds.orEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KintanaNoirSurface,
        title = { Text("Classer $selectedCount titre(s)", color = KintanaOr) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Le classement modifie uniquement la Bibliothèque. Les catégories personnalisées sont distinctes des playlists et restent sur cet appareil.",
                    color = KintanaGrisTexte
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = !podcast,
                        onClick = { podcast = false },
                        enabled = true
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Musique / Titres", color = KintanaBlanc)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = podcast,
                        onClick = {
                            podcast = true
                            classical = false
                            instrumental = false
                        }
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Podcast", color = KintanaBlanc)
                }
                if (!podcast) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = classical, onCheckedChange = { classical = it })
                        Spacer(Modifier.width(4.dp))
                        Text("Musique classique", color = KintanaBlanc)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = instrumental, onCheckedChange = { instrumental = it })
                        Spacer(Modifier.width(4.dp))
                        Text("Musique instrumentale", color = KintanaBlanc)
                    }
                }
                if (categories.isNotEmpty()) {
                    Text("Mes catégories", color = KintanaOr)
                    categories.forEach { category ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = category.id in selectedCategoryIds,
                                onCheckedChange = { checked ->
                                    selectedCategoryIds = if (checked) {
                                        selectedCategoryIds + category.id
                                    } else {
                                        selectedCategoryIds - category.id
                                    }
                                }
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(category.name, color = KintanaBlanc)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        ContentClassification(
                            type = if (podcast) ContentType.PODCAST else ContentType.MUSIC,
                            isClassical = !podcast && classical,
                            isInstrumental = !podcast && instrumental,
                            customCategoryIds = selectedCategoryIds
                        )
                    )
                }
            ) { Text("Enregistrer", color = KintanaOr) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler", color = KintanaGrisTexte) }
        }
    )
}
