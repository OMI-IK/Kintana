package com.omik.myapplication.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextField
import androidx.compose.material3.TextButton
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omik.myapplication.BuildConfig
import com.omik.myapplication.ui.i18n.LocalKintanaStrings
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaFondEcran
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr
import com.omik.myapplication.ui.theme.ThemeMode
import com.omik.myapplication.ui.components.FastScrollVerticalIndicator
import com.omik.myapplication.ui.whatsnew.WhatsNewDialog
import com.omik.myapplication.ui.whatsnew.WhatsNewRepository
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import com.omik.myapplication.ui.components.LocalKintanaBottomPadding
import com.omik.myapplication.ui.components.computeListBottomPadding
import com.omik.myapplication.ui.theme.PaletteClair
import com.omik.myapplication.ui.theme.PaletteSombre
import com.omik.myapplication.ui.theme.PaletteVinyle
import java.util.Locale

@Composable
fun EcranParametres(
    themeMode: ThemeMode,
    crossfadeActif: Boolean,
    crossfadeDureeSec: Int,
    equalizerEnabled: Boolean,
    equalizerBandsDb: List<Float>,
    identificationAuto: Boolean,
    groqAudioActif: Boolean,
    geminiAudioActif: Boolean,
    donneesMobilesAutorisees: Boolean,
    groqKeyConfigured: Boolean,
    groqProxyConfigured: Boolean = false,
    groqAccountSignedIn: Boolean = false,
    geminiKeyConfigured: Boolean,
    videoModuleEnabled: Boolean,
    totalSongs: Int,
    totalAlbums: Int,
    totalArtistes: Int,
    totalGenres: Int,
    totalVideos: Int,
    totalPlaylists: Int,
    totalNotes: Int,
    totalNonNotes: Int,
    onThemeChange: (ThemeMode) -> Unit,
    onCrossfadeToggle: (Boolean) -> Unit,
    onCrossfadeDureeChange: (Int) -> Unit,
    onEqualizerEnabledChange: (Boolean) -> Unit,
    onEqualizerBandChange: (Int, Float) -> Unit,
    onIdentificationAutoChange: (Boolean) -> Unit,
    onGroqAudioChange: (Boolean) -> Unit,
    onGeminiAudioChange: (Boolean) -> Unit,
    onDonneesMobilesChange: (Boolean) -> Unit,
    onVideoModuleEnabledChange: (Boolean) -> Unit,
    onSaveGroqKey: (String) -> Unit,
    onDeleteGroqKey: () -> Unit,
    onSaveGeminiKey: (String) -> Unit,
    onDeleteGeminiKey: () -> Unit,
    llmKeyConfigured: Boolean = false,
    llmProviderLabel: String? = null,
    onSaveLlmKey: (String) -> Unit = {},
    onDeleteLlmKey: () -> Unit = {},
    onRefresh: () -> Unit,
    onBackClick: () -> Unit,
    compteKintanaEmail: String? = null,
    synchronisationEnCours: Boolean = false,
    messageSynchro: String? = null,
    derniereSynchroMs: Long = 0L,
    cloudSyncActif: Boolean = false,
    partageCommunauteActif: Boolean = false,
    onCloudSyncChange: (Boolean) -> Unit = {},
    onPartageCommunauteChange: (Boolean) -> Unit = {},
    onSynchroniserMaintenant: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    onCheckUpdate: () -> Unit = {},
    decouverteEnLigneActif: Boolean = false,
    onDecouverteEnLigneChange: (Boolean) -> Unit = {},
    douteActif: Boolean = true,
    onDouteActifChange: (Boolean) -> Unit = {},
    onCheckDoubtNow: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val strings = LocalKintanaStrings.current
    val whatsNew = remember { WhatsNewRepository.load(context) }
    var afficherNouveautes by remember { mutableStateOf(false) }
    var afficherLicences by remember { mutableStateOf(false) }
    var afficherLicenceLgpl by remember { mutableStateOf(false) }
    val noticeJump3r = remember(context) {
        runCatching {
            context.assets.open("licenses/NOTICE-jump3r.txt").bufferedReader().use { it.readText() }
        }.getOrDefault("Notice jump3r indisponible.")
    }
    val noticeChromaprint = remember(context) {
        runCatching {
            context.assets.open("licenses/NOTICE-chromaprint.txt").bufferedReader().use { it.readText() }
        }.getOrDefault("Notice Chromaprint indisponible.")
    }
    val texteLicenceLgpl = remember(context) {
        runCatching {
            context.assets.open("licenses/LGPL-2.1.txt").bufferedReader().use { it.readText() }
        }.getOrDefault("Texte de licence LGPL 2.1 indisponible.")
    }
    var confirmerIdentification by remember { mutableStateOf(false) }
    var confirmerGroq by remember { mutableStateOf(false) }
    var confirmerGemini by remember { mutableStateOf(false) }
    var confirmerDonneesMobiles by remember { mutableStateOf(false) }
    var confirmerDecouverte by remember { mutableStateOf(false) }
    var confirmerSuppressionCleGroq by remember { mutableStateOf(false) }
    var dialogCleGroq by remember { mutableStateOf(false) }
    var cleGroqSaisie by remember { mutableStateOf("") }
    var confirmerSuppressionCleGemini by remember { mutableStateOf(false) }
    var dialogCleLlm by remember { mutableStateOf(false) }
    var cleLlmSaisie by remember { mutableStateOf("") }
    var dialogCleGemini by remember { mutableStateOf(false) }
    var cleGeminiSaisie by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()
    if (afficherLicences) {
        AlertDialog(
            onDismissRequest = { afficherLicences = false },
            containerColor = KintanaNoirSurface,
            title = {
                Text(
                    text = "Licences open source",
                    color = KintanaOr,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "KINTANA embarque ces bibliothèques libres ; chacune peut être remplacée en recompilant l'application depuis son code source public.",
                        color = KintanaGrisTexte,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "jump3r 1.0.5 — encodeur MP3 (portage Java de LAME) — LGPL-2.1+",
                        color = KintanaBlanc,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = noticeJump3r,
                        color = KintanaGrisTexte,
                        fontSize = 10.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { runCatching { uriHandler.openUri("https://git.iem.at/sciss/jump3r") } }) {
                            Text("Source jump3r", color = KintanaOr, fontSize = 11.sp)
                        }
                        TextButton(onClick = { runCatching { uriHandler.openUri("https://github.com/OMI-IK/Kintana") } }) {
                            Text("Source KINTANA", color = KintanaOr, fontSize = 11.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Chromaprint 1.6.2 — empreinte audio AcoustID — LGPL-2.1",
                        color = KintanaBlanc,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = noticeChromaprint,
                        color = KintanaGrisTexte,
                        fontSize = 10.sp
                    )
                    TextButton(onClick = { runCatching { uriHandler.openUri("https://github.com/acoustid/chromaprint") } }) {
                        Text("Source Chromaprint", color = KintanaOr, fontSize = 11.sp)
                    }
                    TextButton(
                        onClick = {
                            afficherLicences = false
                            afficherLicenceLgpl = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Lire le texte intégral de la LGPL 2.1", color = KintanaOr, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { afficherLicences = false }) {
                    Text("Fermer", color = KintanaOr, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
    if (afficherLicenceLgpl) {
        AlertDialog(
            onDismissRequest = { afficherLicenceLgpl = false },
            containerColor = KintanaNoirSurface,
            title = {
                Text(
                    text = "GNU LGPL 2.1",
                    color = KintanaOr,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = texteLicenceLgpl,
                        color = KintanaBlanc,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { afficherLicenceLgpl = false }) {
                    Text("Fermer", color = KintanaOr, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
    if (confirmerIdentification) {
        AlertDialog(
            onDismissRequest = { confirmerIdentification = false },
            title = { Text("Activer l’identification musicale ?") },
            text = {
                Text("KINTANA analyse localement les morceaux dont les informations sont incomplètes et envoie leur empreinte numérique et leur durée à AcoustID sur Wi-Fi, ou sur données mobiles si vous les avez autorisées. Aucun fichier audio n’est envoyé. Vous choisissez si les suggestions sont appliquées. Le service gratuit est réservé à un usage non commercial et ce consentement reste propre à cet appareil.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmerIdentification = false
                    onIdentificationAutoChange(true)
                }) { Text("J’accepte") }
            },
            dismissButton = {
                TextButton(onClick = { confirmerIdentification = false }) { Text("Annuler") }
            }
        )
    }
    if (confirmerGroq) {
        AlertDialog(
            onDismissRequest = { confirmerGroq = false },
            title = { Text("Autoriser l’analyse audio Groq ?") },
            text = {
                Text("Si AcoustID ne trouve rien, KINTANA enverra le fichier audio (jusqu’à 18 Mio) à Groq Whisper pour transcrire un extrait de paroles, puis demandera à un modèle Groq de proposer titre et artiste sur Wi-Fi ou sur données mobiles si vous les avez autorisées. N’activez pas cette option pour des enregistrements privés ou confidentiels. Les résultats sont vérifiés dans MusicBrainz et proposés à confirmer; rien ne modifie le fichier audio. Si Groq ne trouve pas de paroles exploitables (ex. instrumental) ou échoue, Gemini pourra prendre le relais uniquement si son autorisation distincte est active.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmerGroq = false
                    onGroqAudioChange(true)
                }) { Text("J’accepte et j’active") }
            },
            dismissButton = {
                TextButton(onClick = { confirmerGroq = false }) { Text("Annuler") }
            }
        )
    }
    if (confirmerGemini) {
        AlertDialog(
            onDismissRequest = { confirmerGemini = false },
            title = { Text("Autoriser l’analyse audio Gemini ?") },
            text = {
                Text("Si AcoustID (et Groq s’il est activé) ne trouvent rien, KINTANA enverra le fichier audio à Gemini sur Wi-Fi ou sur données mobiles si vous les avez autorisées. L’offre gratuite de Google peut utiliser les requêtes, les fichiers audio et les réponses pour améliorer ses produits; des personnes peuvent les examiner. N’activez pas cette option pour des enregistrements privés ou confidentiels. Gemini peut se tromper : les résultats seront vérifiés dans MusicBrainz et proposés à confirmer; rien ne modifie le fichier audio. Ce réglage reste propre à cet appareil.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmerGemini = false
                    onGeminiAudioChange(true)
                }) { Text("J’accepte et j’active") }
            },
            dismissButton = {
                TextButton(onClick = { confirmerGemini = false }) { Text("Annuler") }
            }
        )
    }
    if (confirmerDonneesMobiles) {
        AlertDialog(
            onDismissRequest = { confirmerDonneesMobiles = false },
            title = { Text("Autoriser les données mobiles ?") },
            text = {
                Text("Les fonctions de reconnaissance musicale et le téléchargement de pochettes pourront utiliser une connexion mobile validée. Cela peut consommer votre forfait. Groq et Gemini n’enverront de l’audio que si leurs autorisations distinctes sont actives. KINTANA reste utilisable hors ligne et ne bascule pas une requête en cours vers un autre réseau. Ce choix reste sur cet appareil et n’est pas inclus dans les sauvegardes.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmerDonneesMobiles = false
                    onDonneesMobilesChange(true)
                }) { Text("Autoriser les données mobiles") }
            },
            dismissButton = {
                TextButton(onClick = { confirmerDonneesMobiles = false }) { Text("Annuler") }
            }
        )
    }
    if (confirmerDecouverte) {
        AlertDialog(
            onDismissRequest = { confirmerDecouverte = false },
            title = { Text("Activer la découverte en ligne ?") },
            text = {
                Text("KINTANA enverra quelques noms d’artistes et de genres préférés (jamais d’audio ni de chemin de fichier) à Groq avec recherche web si Groq est prêt, et aux catalogues iTunes/Deezer sur Wi-Fi, ou sur données mobiles si vous les avez autorisées. L’Accueil proposera alors des chansons absentes de votre téléphone, avec un extrait officiel d’environ 30 secondes quand le catalogue en fournit; aucun morceau complet n’est téléchargé. Sans internet, seules vos suggestions déjà reçues restent affichées. Ce consentement reste propre à cet appareil.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmerDecouverte = false
                    onDecouverteEnLigneChange(true)
                }) { Text("J’accepte et j’active") }
            },
            dismissButton = {
                TextButton(onClick = { confirmerDecouverte = false }) { Text("Annuler") }
            }
        )
    }
    if (dialogCleLlm) {
        AlertDialog(
            onDismissRequest = {
                dialogCleLlm = false
                cleLlmSaisie = ""
            },
            title = { Text("Clé API") },
            text = {
                Column {
                    Text(
                        text = "Collez votre clé : le fournisseur est reconnu automatiquement (OpenRouter, Groq, Claude, Google…), la clé est vérifiée puis conservée chiffrée sur cet appareil.",
                        color = KintanaGrisTexte,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = cleLlmSaisie,
                        onValueChange = { cleLlmSaisie = it },
                        label = { Text("Clé API") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = cleLlmSaisie.isNotBlank(),
                    onClick = {
                        onSaveLlmKey(cleLlmSaisie)
                        cleLlmSaisie = ""
                        dialogCleLlm = false
                    }
                ) { Text("Enregistrer", color = KintanaOr) }
            },
            dismissButton = {
                TextButton(onClick = {
                    dialogCleLlm = false
                    cleLlmSaisie = ""
                }) { Text("Annuler") }
            }
        )
    }

    if (dialogCleGroq) {
        AlertDialog(
            onDismissRequest = {
                dialogCleGroq = false
                cleGroqSaisie = ""
            },
            title = { Text("Clé personnelle Groq") },
            text = {
                Column {
                    Text("La clé est chiffrée par le Keystore Android, conservée sur cet appareil et exclue des sauvegardes. Elle n’est jamais ajoutée au code de l’application.")
                    Spacer(Modifier.height(10.dp))
                    TextField(
                        value = cleGroqSaisie,
                        onValueChange = { cleGroqSaisie = it },
                        singleLine = true,
                        label = { Text("Clé API GroqCloud (gsk_…)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = cleGroqSaisie.isNotBlank(),
                    onClick = {
                        onSaveGroqKey(cleGroqSaisie)
                        cleGroqSaisie = ""
                        dialogCleGroq = false
                    }
                ) { Text("Enregistrer chiffrée") }
            },
            dismissButton = {
                TextButton(onClick = {
                    cleGroqSaisie = ""
                    dialogCleGroq = false
                }) { Text("Annuler") }
            }
        )
    }
    if (confirmerSuppressionCleGroq) {
        AlertDialog(
            onDismissRequest = { confirmerSuppressionCleGroq = false },
            title = { Text("Supprimer la clé Groq ?") },
            text = { Text("La clé sera supprimée de cet appareil et l’analyse Groq sera désactivée. Vous pourrez la saisir à nouveau plus tard.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmerSuppressionCleGroq = false
                    onDeleteGroqKey()
                }) { Text("Supprimer") }
            },
            dismissButton = {
                TextButton(onClick = { confirmerSuppressionCleGroq = false }) { Text("Annuler") }
            }
        )
    }
    if (dialogCleGemini) {
        AlertDialog(
            onDismissRequest = {
                dialogCleGemini = false
                cleGeminiSaisie = ""
            },
            title = { Text("Clé personnelle Gemini") },
            text = {
                Column {
                    Text("La clé est chiffrée par le Keystore Android, conservée sur cet appareil et exclue des sauvegardes. Elle n’est jamais ajoutée au code de l’application.")
                    Spacer(Modifier.height(10.dp))
                    TextField(
                        value = cleGeminiSaisie,
                        onValueChange = { cleGeminiSaisie = it },
                        singleLine = true,
                        label = { Text("Clé API Google AI Studio") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = cleGeminiSaisie.isNotBlank(),
                    onClick = {
                        onSaveGeminiKey(cleGeminiSaisie)
                        cleGeminiSaisie = ""
                        dialogCleGemini = false
                    }
                ) { Text("Enregistrer chiffrée") }
            },
            dismissButton = {
                TextButton(onClick = {
                    cleGeminiSaisie = ""
                    dialogCleGemini = false
                }) { Text("Annuler") }
            }
        )
    }
    if (confirmerSuppressionCleGemini) {
        AlertDialog(
            onDismissRequest = { confirmerSuppressionCleGemini = false },
            title = { Text("Supprimer la clé Gemini ?") },
            text = { Text("La clé sera supprimée de cet appareil et l’analyse Gemini sera désactivée. Vous pourrez la saisir à nouveau plus tard.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmerSuppressionCleGemini = false
                    onDeleteGeminiKey()
                }) { Text("Supprimer") }
            },
            dismissButton = {
                TextButton(onClick = { confirmerSuppressionCleGemini = false }) { Text("Annuler") }
            }
        )
    }
    if (afficherNouveautes && whatsNew != null) {
        WhatsNewDialog(
            content = whatsNew,
            onDismiss = {
                afficherNouveautes = false
                WhatsNewRepository.markSeen(context.applicationContext, whatsNew.version)
            }
        )
    }
    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KintanaFondEcran)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.back,
                    tint = KintanaBlanc
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.settingsTitle,
                    color = KintanaBlanc,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = strings.settingsHeaderSubtitle,
                    color = KintanaGrisTexte,
                    fontSize = 12.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Section(strings.sectionAppearance) {
            val haptics = LocalHapticFeedback.current
            val systemDark = isSystemInDarkTheme()
            val resolvedSystemLabel = if (systemDark) strings.themeDark else strings.themeLight
            val activeThemeLabel = when (themeMode) {
                ThemeMode.SOMBRE -> strings.themeDark
                ThemeMode.CLAIR -> strings.themeLight
                ThemeMode.VINYLE -> strings.themeVinyl
                ThemeMode.SYSTEME -> strings.themeSystemResolvedFormat.format(Locale.ROOT, resolvedSystemLabel)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.themeModeLabel,
                    color = KintanaBlanc,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = strings.themeActiveFormat.format(Locale.ROOT, activeThemeLabel),
                    color = KintanaOr,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(KintanaNoirSurface)
                    .border(1.dp, KintanaNoirBordure, RoundedCornerShape(22.dp))
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ThemeMode.entries.chunked(2).forEach { groupe ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        groupe.forEach { mode ->
                            val selectionne = mode == themeMode
                            val swatchFond = when (mode) {
                                ThemeMode.SOMBRE -> PaletteSombre.fond
                                ThemeMode.CLAIR -> PaletteClair.fond
                                ThemeMode.VINYLE -> PaletteVinyle.fond
                                ThemeMode.SYSTEME -> if (systemDark) PaletteSombre.fond else PaletteClair.fond
                            }
                            val swatchAccent = when (mode) {
                                ThemeMode.SOMBRE -> PaletteSombre.or
                                ThemeMode.CLAIR -> PaletteClair.or
                                ThemeMode.VINYLE -> PaletteVinyle.bordure
                                ThemeMode.SYSTEME -> if (systemDark) PaletteSombre.or else PaletteClair.or
                            }
                            val fondBouton by animateColorAsState(
                                targetValue = if (selectionne) KintanaOr else Color.Transparent,
                                animationSpec = spring(stiffness = 480f),
                                label = "theme-fond-${mode.name}"
                            )
                            val echelleBouton by animateFloatAsState(
                                targetValue = if (selectionne) 1.02f else 1f,
                                animationSpec = spring(dampingRatio = 0.6f, stiffness = 560f),
                                label = "theme-echelle-${mode.name}"
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(fondBouton)
                                    .graphicsLayer {
                                        scaleX = echelleBouton
                                        scaleY = echelleBouton
                                    }
                                    .clickable {
                                        if (!selectionne) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onThemeChange(mode)
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clip(CircleShape)
                                        .background(swatchFond)
                                        .border(1.5.dp, swatchAccent, CircleShape)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = mode.label,
                                    color = if (selectionne) KintanaNoirFond else KintanaBlanc,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    fontWeight = if (selectionne) FontWeight.Bold else FontWeight.Medium
                                )
                                if (selectionne) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = KintanaNoirFond,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "« Système » suit le réglage clair/sombre d'Android.",
                color = KintanaGrisTexte,
                fontSize = 11.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Section("Lecture") {
            LigneReglageAvecSwitch(
                titre = "Fondu enchaîné",
                sousTitre = "Superpose le morceau suivant pendant la durée choisie.",
                actif = crossfadeActif,
                onChange = onCrossfadeToggle
            )
            if (crossfadeActif) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Durée du fondu : $crossfadeDureeSec s",
                    color = KintanaBlanc,
                    fontSize = 13.sp
                )
                Slider(
                    value = crossfadeDureeSec.toFloat(),
                    onValueChange = { onCrossfadeDureeChange(it.toInt()) },
                    valueRange = 2f..12f,
                    steps = 9,
                    colors = SliderDefaults.colors(
                        thumbColor = KintanaOr,
                        activeTrackColor = KintanaOr,
                        inactiveTrackColor = KintanaNoirSurfaceElevee
                    )
                )
                Text(
                    text = "Deux pistes sont réellement lues en même temps. KINTANA affiche la raison si le titre suivant est absent, ne peut pas être préchargé ou si « Répéter le morceau » est actif. Le chevauchement en arrière-plan dépend du maintien du processus de lecture.",
                    color = KintanaGrisTexte,
                    fontSize = 11.sp
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            LigneReglageAvecSwitch(
                titre = "Égaliseur",
                sousTitre = "Ajustez les graves, les médiums et les aigus du lecteur.",
                actif = equalizerEnabled,
                onChange = onEqualizerEnabledChange
            )
            if (equalizerEnabled) {
                val bandLabels = listOf("60 Hz", "250 Hz", "1 kHz", "4 kHz", "16 kHz")
                equalizerBandsDb.forEachIndexed { index, valueDb ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${bandLabels.getOrElse(index) { "Bande ${index + 1}" }} · ${valueDb.toInt()} dB",
                        color = KintanaBlanc,
                        fontSize = 12.sp
                    )
                    Slider(
                        value = valueDb,
                        onValueChange = { onEqualizerBandChange(index, it) },
                        valueRange = -12f..12f,
                        steps = 23,
                        colors = SliderDefaults.colors(
                            thumbColor = KintanaOr,
                            activeTrackColor = KintanaOr,
                            inactiveTrackColor = KintanaNoirSurfaceElevee
                        )
                    )
                }
                Text(
                    text = "Les réglages sont conservés hors ligne. La disponibilité de l’effet audio dépend de l’appareil.",
                    color = KintanaGrisTexte,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Section("Réseau et données") {
            LigneReglageAvecSwitch(
                titre = "Autoriser les données mobiles",
                sousTitre = "Désactivé par défaut; autorise les fonctions en ligne à utiliser le réseau mobile (le Wi-Fi reste autorisé).",
                actif = donneesMobilesAutorisees,
                onChange = { actif ->
                    if (actif) confirmerDonneesMobiles = true else onDonneesMobilesChange(false)
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Les fonctions locales et la lecture hors ligne ne changent pas. Ce réglage n’autorise pas à lui seul l’envoi audio à Groq ou Gemini.",
                color = KintanaGrisTexte,
                fontSize = 11.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Section("Identification musicale") {
            LigneReglageAvecSwitch(
                titre = "Reconnaître les morceaux incomplets",
                sousTitre = "Empreinte locale; recherche sur Wi-Fi ou données mobiles autorisées.",
                actif = identificationAuto,
                onChange = { actif ->
                    if (actif) confirmerIdentification = true else onIdentificationAutoChange(false)
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "AcoustID reçoit seulement une empreinte, jamais le fichier audio. Les suggestions sont à vérifier.",
                color = KintanaGrisTexte,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text("Intelligence artificielle (LLM)", color = KintanaBlanc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (llmKeyConfigured) "Clé ${llmProviderLabel ?: ""} active." else "Ajoutez une clé API : fournisseur reconnu automatiquement.",
                color = KintanaGrisTexte,
                fontSize = 11.sp
            )
            TextButton(onClick = { dialogCleLlm = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (llmKeyConfigured) "Remplacer la clé API" else "Ajouter une clé API", color = KintanaOr)
            }
            if (llmKeyConfigured) {
                TextButton(onClick = onDeleteLlmKey, modifier = Modifier.fillMaxWidth()) {
                    Text("Supprimer la clé API de cet appareil", color = KintanaGrisTexte)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            val groqReady = groqKeyConfigured || (groqProxyConfigured && groqAccountSignedIn)
            Text("Groq prioritaire (rapide, facultatif)", color = KintanaBlanc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = when {
                    groqKeyConfigured -> "Clé Groq active sur cet appareil."
                    groqProxyConfigured && groqAccountSignedIn -> "Proxy KINTANA actif (aucune clé à saisir)."
                    groqProxyConfigured -> "Connectez le Compte KINTANA ou ajoutez une clé Groq."
                    else -> "Transcription et identification rapides des morceaux chantés."
                },
                color = KintanaGrisTexte,
                fontSize = 11.sp
            )
            TextButton(onClick = { dialogCleGroq = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (groqKeyConfigured) "Remplacer la clé Groq" else "Ajouter une clé Groq personnelle", color = KintanaOr)
            }
            if (groqKeyConfigured) {
                TextButton(onClick = { confirmerSuppressionCleGroq = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Supprimer la clé Groq de cet appareil", color = KintanaGrisTexte)
                }
            }
            LigneReglageAvecSwitch(
                titre = "Envoyer l’audio à Groq",
                sousTitre = "Prioritaire après AcoustID (Whisper + LLM); compatible proxy Cloudflare ou clé personnelle.",
                actif = groqAudioActif,
                onChange = { actif ->
                    if (!actif) onGroqAudioChange(false)
                    else if (!groqReady) {
                        if (groqProxyConfigured) onGroqAudioChange(true) else dialogCleGroq = true
                    } else confirmerGroq = true
                }
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text("Découverte en ligne (Accueil)", color = KintanaBlanc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Suggestions de chansons absentes de votre téléphone, vérifiées dans iTunes/Deezer avec extrait de 30 s si disponible. Groq peut chercher sur le web avec vos artistes/genres préférés si son accès est prêt.",
                color = KintanaGrisTexte,
                fontSize = 11.sp
            )
            LigneReglageAvecSwitch(
                titre = "Découvrir en ligne",
                sousTitre = "Consentement distinct; aucun audio envoyé, aucun morceau complet téléchargé.",
                actif = decouverteEnLigneActif,
                onChange = { actif ->
                    if (actif) confirmerDecouverte = true else onDecouverteEnLigneChange(false)
                }
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text("« Permets-moi d’en douter » (quotidien)", color = KintanaBlanc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            LigneReglageAvecSwitch(
                titre = "Vérifier titres et métadonnées",
                sousTitre = "Examine chaque jour les chansons non vérifiées (nouveautés en priorité), y compris les chansons malgaches, et propose ses corrections à confirmer.",
                actif = douteActif,
                onChange = onDouteActifChange
            )
            TextButton(onClick = onCheckDoubtNow, modifier = Modifier.fillMaxWidth()) {
                Text("Vérifier une chanson maintenant", color = KintanaOr)
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text("Gemini facultatif (secours)", color = KintanaBlanc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (geminiKeyConfigured) "Clé Gemini active sur cet appareil." else "Secours audio, par exemple pour les instrumentaux.",
                color = KintanaGrisTexte,
                fontSize = 11.sp
            )
            TextButton(onClick = { dialogCleGemini = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (geminiKeyConfigured) "Remplacer la clé Gemini" else "Ajouter une clé Gemini", color = KintanaOr)
            }
            if (geminiKeyConfigured) {
                TextButton(onClick = { confirmerSuppressionCleGemini = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Supprimer la clé de cet appareil", color = KintanaGrisTexte)
                }
            }
            LigneReglageAvecSwitch(
                titre = "Envoyer l’audio à Gemini",
                sousTitre = "Secours après AcoustID et Groq; réseau mobile soumis au réglage ci-dessus et consentement audio distinct.",
                actif = geminiAudioActif,
                onChange = { actif ->
                    if (!actif) onGeminiAudioChange(false)
                    else if (!geminiKeyConfigured) dialogCleGemini = true
                    else confirmerGemini = true
                }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Section("Compte KINTANA et synchronisation") {
            Text(
                text = compteKintanaEmail?.let { "Compte : $it" } ?: "Aucun compte KINTANA connecté (mode local uniquement).",
                color = KintanaBlanc,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Avec un compte KINTANA (e-mail ou Google) et votre accord, notes, écoutes, playlists, paroles, métadonnées corrigées, catégories et préférences sont sauvegardées dans Firestore et restaurées sur vos autres appareils. SQLite reste le cache hors ligne. Les fichiers audio, chemins et clés API ne sont jamais envoyés. Si vous partagez vos notes et titres avec la famille, KINTANA calcule sur l’appareil des recommandations communes (jamais vos e-mails ni vos paroles).",
                color = KintanaGrisTexte,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            LigneReglageAvecSwitch(
                titre = "Synchronisation cloud (Firestore)",
                sousTitre = if (compteKintanaEmail == null) "Connectez d’abord le compte KINTANA (Profil → Compte KINTANA)." else "Sauvegarder et restaurer vos données entre appareils.",
                actif = cloudSyncActif,
                onChange = onCloudSyncChange
            )
            Spacer(modifier = Modifier.height(8.dp))
            LigneReglageAvecSwitch(
                titre = "Partager notes et titres (recommandations famille)",
                sousTitre = "Seules vos notes et les titres/artistes sont visibles par les comptes famille ; aucun e-mail, aucune parole.",
                actif = partageCommunauteActif,
                onChange = onPartageCommunauteChange
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onSynchroniserMaintenant,
                enabled = compteKintanaEmail != null && cloudSyncActif && !synchronisationEnCours,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = KintanaOr, contentColor = KintanaNoirFond)
            ) { Text("Synchroniser maintenant") }
            TextButton(onClick = onOpenAssistant, modifier = Modifier.fillMaxWidth()) {
                Text("Revoir l’assistant de démarrage", color = KintanaOr)
            }
            if (synchronisationEnCours) {
                Text("Synchronisation en cours…", color = KintanaGrisTexte, fontSize = 12.sp)
            }
            if (derniereSynchroMs > 0L) {
                Text("Dernière synchro réussie : " + java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.ROOT).format(java.util.Date(derniereSynchroMs)), color = KintanaGrisTexte, fontSize = 12.sp)
            }
            if (!messageSynchro.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(messageSynchro, color = KintanaBlanc, fontSize = 12.sp)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Section("Lecture intelligente") {
            Text(
                text = "Les notes guident automatiquement la sélection. Les morceaux non notés restent inclus, et KINTANA évite les retours rapprochés en tenant compte de l'historique d'écoute. La règle est fixe et ne nécessite aucun réglage manuel.",
                color = KintanaGrisTexte,
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Section("Bibliothèque") {
            LigneReglageAvecSwitch(
                titre = "Module vidéos",
                sousTitre = "Afficher la bibliothèque vidéo, indépendante de la lecture musicale.",
                actif = videoModuleEnabled,
                onChange = onVideoModuleEnabledChange
            )
            Spacer(modifier = Modifier.height(10.dp))
            LigneStatistique("Morceaux", totalSongs)
            LigneStatistique("Albums", totalAlbums)
            LigneStatistique("Artistes", totalArtistes)
            LigneStatistique("Genres", totalGenres)
            LigneStatistique("Vidéos", totalVideos)
            LigneStatistique("Playlists", totalPlaylists)
            LigneStatistique("Morceaux notés", totalNotes)
            LigneStatistique("Pas encore notés", totalNonNotes)

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onRefresh,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KintanaOr,
                    contentColor = KintanaNoirFond
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.refreshLibraryButton, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Section(strings.aboutTitle) {
            Text(
                text = strings.aboutShortSubtitle,
                color = KintanaBlanc,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${strings.versionPrefix} ${BuildConfig.VERSION_NAME} · ${strings.aboutMetaSuffix}",
                color = KintanaGrisTexte,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = strings.aboutCreator,
                color = KintanaBlanc,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = strings.aboutLocalDataNote,
                color = KintanaGrisTexte,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Pour les curieux — IA : une seule clé API suffit (OpenRouter, Groq, Claude, Google, OpenAI). Le fournisseur est reconnu à la clé, puis les modèles sont classés automatiquement (gratuits déclarés d’abord chez OpenRouter, puis les plus capables) et reclassés à chaque appel sur la liste encore disponible : si un modèle disparaît ou ne répond pas, le suivant prend le relais. La transcription audio chantée reste assurée par Whisper chez Groq, et la recherche web n’est demandée qu’aux fournisseurs qui la proposent. La confiance affichée après une identification vient du score AcoustID quand il existe, sinon de l’accord entre sources vérifiables — jamais d’un pourcentage inventé. Aucun détail de fournisseur ni de clé n’apparaît dans les réglages.",
                color = KintanaGrisTexte,
                fontSize = 11.sp
            )
            Text(
                text = "File de lecture : le compteur inclut la chanson en cours et baisse à chaque fin. En boucle, le cycle complet reste affiché ; passer en boucle pendant une chanson en fait la première du nouveau cycle.",
                color = KintanaGrisTexte,
                fontSize = 11.sp
            )
            Text(
                text = "Licences open source : Chromaprint (AcoustID) et jump3r, portage Java de LAME pour le convertisseur MP3. Les notices complètes, les auteurs, le texte LGPL 2.1 et l'accès au code source sont disponibles ci-dessous.",
                color = KintanaGrisTexte,
                fontSize = 11.sp
            )
            TextButton(
                onClick = { afficherLicences = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Licences open source", color = KintanaOr, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Section(strings.sectionUpdate) {
            Text(
                text = strings.updateDescription,
                color = KintanaGrisTexte,
                fontSize = 12.sp
            )
            TextButton(
                onClick = onCheckUpdate,
                modifier = Modifier.fillMaxWidth()
            ) { Text(strings.checkUpdatesButton, color = KintanaOr) }
            if (whatsNew != null) {
                TextButton(
                    onClick = { afficherNouveautes = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("${strings.viewWhatsNewButton} (${whatsNew.version})", color = KintanaOr) }
            }
        }

        val bottomChromePadding = LocalKintanaBottomPadding.current
        Spacer(modifier = Modifier.height(computeListBottomPadding(bottomChromePadding, extraClearance = 20.dp)))
    }
    FastScrollVerticalIndicator(
        state = scrollState,
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(bottom = LocalKintanaBottomPadding.current)
            .width(26.dp)
    )
    }
}

@Composable
private fun Section(
    titre: String,
    contenu: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(KintanaNoirSurface)
            .border(1.dp, KintanaNoirBordure, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text(
            text = titre,
            color = KintanaOr,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        contenu()
    }
}

@Composable
private fun LigneReglageAvecSwitch(
    titre: String,
    sousTitre: String,
    actif: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(titre, color = KintanaBlanc, fontSize = 14.sp)
            Text(sousTitre, color = KintanaGrisTexte, fontSize = 11.sp)
        }
        Switch(
            checked = actif,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = KintanaNoirFond,
                checkedTrackColor = KintanaOr,
                uncheckedThumbColor = KintanaGrisTexte,
                uncheckedTrackColor = KintanaNoirSurfaceElevee
            )
        )
    }
}

@Composable
private fun LigneStatistique(libelle: String, valeur: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(libelle, color = KintanaGrisTexte, fontSize = 13.sp)
        Text(
            text = valeur.toString(),
            color = KintanaBlanc,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End
        )
    }
}
