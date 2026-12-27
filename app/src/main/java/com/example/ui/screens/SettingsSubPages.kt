package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AssistantMode
import com.example.data.model.MimoLocalSettings
import com.example.data.model.ResponseStyle
import com.example.data.model.ThemeStyle
import com.example.ui.components.IosSegmentedControl
import com.example.ui.components.IosToggleSwitch
import com.example.ui.components.UserAvatarSquare
import com.example.ui.theme.ErrorSoftRed
import com.example.ui.theme.MimoTextMuted
import com.example.ui.theme.MimoTextPrimary
import com.example.ui.theme.MimoTextSecondary

private val SubPageCanvasBg = Color(0xFF0B0C0E)
private val SubPageCardBg = Color(0xFF17171A)
private val SubPageMenuBg = Color(0xFF232427)
private val SubPageDivider = Color.White.copy(alpha = 0.08f)

@Composable
internal fun SettingsSubPageTopBar(
    title: String,
    onBack: () -> Unit,
    trailingAction: @Composable () -> Unit = { Spacer(modifier = Modifier.size(48.dp)) }
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("settings_subpage_back")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Voltar",
                tint = MimoTextPrimary,
                modifier = Modifier.size(23.dp)
            )
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp
            ),
            color = MimoTextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier.widthIn(min = 48.dp)
        ) {
            trailingAction()
        }
    }
}

/**
 * Full-screen "Perfil" sub-page matching IMG_4578:
 * - Back arrow | "Perfil" | "Salvar"
 * - Circular avatar + overlapping rounded "Editar >" pill
 * - Rounded card with Name & Last Name fields
 * - Rounded card with Birth Year dropdown
 * - Rounded card with E-mail + "Gerenciar Conta >"
 * - Caption: "Conectado com a conta Google."
 */
@Composable
internal fun ProfileSettingsSubPage(
    currentName: String,
    userEmail: String?,
    userPhotoUrl: String?,
    localSettings: MimoLocalSettings,
    onSaveProfile: (firstName: String, lastName: String, birthYear: Int, localPhotoUri: String?) -> Unit,
    onManageAccount: () -> Unit,
    onBack: () -> Unit
) {
    val initialFirst = remember(currentName) {
        currentName.trim().substringBefore(" ").ifBlank { currentName }
    }
    val initialLast = remember(currentName, localSettings.lastName) {
        localSettings.lastName.ifBlank {
            currentName.trim().substringAfter(" ", missingDelimiterValue = "")
        }
    }

    var firstName by remember(initialFirst) { mutableStateOf(initialFirst) }
    var lastName by remember(initialLast) { mutableStateOf(initialLast) }
    var birthYear by remember(localSettings.birthYear) { mutableIntStateOf(localSettings.birthYear) }
    var localPhotoUri by remember(localSettings.localPhotoUri) { mutableStateOf(localSettings.localPhotoUri) }
    var yearDropdownExpanded by remember { mutableStateOf(false) }

    val hasChanges = firstName.trim() != initialFirst.trim() ||
        lastName.trim() != initialLast.trim() ||
        birthYear != localSettings.birthYear ||
        localPhotoUri != localSettings.localPhotoUri

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            localPhotoUri = uri.toString()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SubPageCanvasBg)
            .testTag("settings_profile_subpage")
    ) {
        SettingsSubPageTopBar(
            title = "Perfil",
            onBack = onBack,
            trailingAction = {
                TextButton(
                    onClick = {
                        onSaveProfile(firstName.trim(), lastName.trim(), birthYear, localPhotoUri)
                        onBack()
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("settings_save_button")
                ) {
                    Text(
                        text = "Salvar",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.5.sp
                        ),
                        color = if (hasChanges) Color.White else MimoTextMuted
                    )
                }
            }
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 108.dp)
        ) {
            // Circular avatar with overlapping "Editar >" pill matching IMG_4578
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier.padding(top = 6.dp, bottom = 26.dp)
            ) {
                UserAvatarSquare(
                    photoUrl = localPhotoUri ?: userPhotoUrl,
                    userName = firstName.ifBlank { "M" },
                    circular = true,
                    modifier = Modifier
                        .size(86.dp)
                        .padding(bottom = 8.dp)
                )
                Surface(
                    onClick = {
                        avatarPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF26272B),
                    modifier = Modifier
                        .offset(y = 8.dp)
                        .testTag("profile_edit_photo_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Editar",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            ),
                            color = MimoTextPrimary
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MimoTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Card 1: Nome & Sobrenome
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SubPageCardBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ProfileInlineInputRow(
                        value = firstName,
                        onValueChange = { firstName = it.take(40) },
                        placeholder = "Nome",
                        testTag = "settings_name_input"
                    )
                    HorizontalDivider(
                        color = SubPageDivider,
                        thickness = 0.8.dp,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    ProfileInlineInputRow(
                        value = lastName,
                        onValueChange = { lastName = it.take(40) },
                        placeholder = "Sobrenome",
                        testTag = "settings_lastname_input"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Card 2: Ano de Nascimento
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = { yearDropdownExpanded = true },
                    shape = RoundedCornerShape(22.dp),
                    color = SubPageCardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_birth_year_row")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = "Ano de Nascimento",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = MimoTextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = birthYear.toString(),
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = MimoTextMuted
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.UnfoldMore,
                            contentDescription = "Selecionar ano",
                            tint = MimoTextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                    DropdownMenu(
                        expanded = yearDropdownExpanded,
                        onDismissRequest = { yearDropdownExpanded = false },
                        offset = DpOffset(0.dp, 6.dp),
                        shape = RoundedCornerShape(20.dp),
                        containerColor = SubPageMenuBg,
                        modifier = Modifier
                            .width(156.dp)
                            .heightIn(max = 280.dp)
                    ) {
                        val years = remember { (2020 downTo 1950).toList() }
                        years.forEachIndexed { index, year ->
                            if (index > 0) {
                                HorizontalDivider(color = SubPageDivider, thickness = 0.6.dp)
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = year.toString(),
                                        color = MimoTextPrimary,
                                        fontWeight = if (year == birthYear) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = {
                                    if (year == birthYear) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.size(18.dp))
                                    }
                                },
                                onClick = {
                                    birthYear = year
                                    yearDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Card 3: E-mail + Gerenciar Conta
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SubPageCardBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = "E-mail",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = MimoTextPrimary
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = userEmail?.takeIf { it.isNotBlank() } ?: "Modo prévia local",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                            color = MimoTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(
                        color = SubPageDivider,
                        thickness = 0.8.dp,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(onClick = onManageAccount)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("profile_manage_account_row")
                    ) {
                        Text(
                            text = "Gerenciar Conta",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = MimoTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MimoTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = if (!userEmail.isNullOrBlank()) {
                    "Conectado com a conta Google."
                } else {
                    "Conectado em modo prévia local."
                },
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MimoTextMuted,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            )
        }
    }
}

@Composable
private fun ProfileInlineInputRow(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTag: String
) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                color = MimoTextMuted
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = MimoTextPrimary,
                fontSize = 15.5.sp
            ),
            cursorBrush = SolidColor(Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

/**
 * Full-screen "Personalizar o Mimo" sub-page matching IMG_4579 & IMG_4580:
 * - Back arrow | "Personalizar o Mimo" | Rounded square Check button
 * - Rounded "Estilo" selector pill with dropdown (Padrão, Personalizado, Conciso, Formal, Tutor, Abrangente)
 * - "Instruções" section + large dark rounded text container
 * - Caption: "As alterações só se aplicarão a novas conversas, não às existentes."
 */
@Composable
internal fun PersonalizeMimoSubPage(
    currentStyle: ResponseStyle,
    currentInstructions: String,
    onSave: (ResponseStyle, String) -> Unit,
    onBack: () -> Unit
) {
    var selectedStyle by remember(currentStyle) { mutableStateOf(currentStyle) }
    var instructionsDraft by remember(currentInstructions) { mutableStateOf(currentInstructions) }
    var styleMenuExpanded by remember { mutableStateOf(false) }

    val hasChanges = selectedStyle != currentStyle ||
        instructionsDraft.trim() != currentInstructions.trim()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SubPageCanvasBg)
            .testTag("settings_personalize_subpage")
    ) {
        SettingsSubPageTopBar(
            title = "Personalizar o Mimo",
            onBack = onBack,
            trailingAction = {
                IconButton(
                    onClick = {
                        onSave(selectedStyle, instructionsDraft.trim())
                        onBack()
                    },
                    modifier = Modifier.testTag("personalize_save_button")
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (hasChanges) Color.White else Color(0xFF242529),
                        modifier = Modifier.size(width = 40.dp, height = 34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Salvar personalização",
                                tint = if (hasChanges) Color.Black else MimoTextMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp)
        ) {
            // Style Selector Card + Dropdown matching IMG_4579 & IMG_4580
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = { styleMenuExpanded = true },
                    shape = RoundedCornerShape(22.dp),
                    color = SubPageCardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("personalize_style_selector")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TheaterComedy,
                            contentDescription = null,
                            tint = MimoTextSecondary,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Estilo",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = MimoTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = selectedStyle.label,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                            color = MimoTextSecondary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.UnfoldMore,
                            contentDescription = "Escolher estilo",
                            tint = MimoTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                    DropdownMenu(
                        expanded = styleMenuExpanded,
                        onDismissRequest = { styleMenuExpanded = false },
                        offset = DpOffset(0.dp, 6.dp),
                        shape = RoundedCornerShape(20.dp),
                        containerColor = SubPageMenuBg,
                        modifier = Modifier
                            .width(235.dp)
                            .testTag("personalize_style_dropdown")
                    ) {
                        ResponseStyle.entries.forEachIndexed { idx, style ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = SubPageDivider,
                                    thickness = 0.7.dp
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = style.label,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontSize = 15.5.sp,
                                            fontWeight = if (style == selectedStyle) FontWeight.Medium else FontWeight.Normal
                                        ),
                                        color = MimoTextPrimary
                                    )
                                },
                                leadingIcon = {
                                    if (style == selectedStyle) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selecionado",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.size(18.dp))
                                    }
                                },
                                onClick = {
                                    selectedStyle = style
                                    styleMenuExpanded = false
                                },
                                modifier = Modifier.testTag("style_option_${style.id}")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Instruções",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.5.sp
                ),
                color = MimoTextSecondary,
                modifier = Modifier.padding(start = 10.dp, bottom = 10.dp)
            )

            // Large dark rounded Instructions box matching IMG_4579
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SubPageCardBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 165.dp)
                    .clickable(enabled = selectedStyle != ResponseStyle.CUSTOM) {
                        selectedStyle = ResponseStyle.CUSTOM
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    if (selectedStyle == ResponseStyle.CUSTOM) {
                        if (instructionsDraft.isEmpty()) {
                            Text(
                                text = "Escreva como você quer que o Mimo responda (ex.: seja direto, use exemplos práticos, responda em tópicos).",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.5.sp,
                                    lineHeight = 22.sp
                                ),
                                color = MimoTextMuted
                            )
                        }
                        BasicTextField(
                            value = instructionsDraft,
                            onValueChange = { instructionsDraft = it.take(1000) },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MimoTextPrimary,
                                fontSize = 15.5.sp,
                                lineHeight = 22.sp
                            ),
                            cursorBrush = SolidColor(Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 132.dp)
                                .testTag("settings_instructions_input")
                        )
                    } else {
                        Text(
                            text = selectedStyle.description,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 15.5.sp,
                                lineHeight = 22.sp
                            ),
                            color = MimoTextSecondary,
                            modifier = Modifier.testTag("personalize_style_description")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "As alterações só se aplicarão a novas conversas, não às existentes.",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                ),
                color = MimoTextMuted,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
        }
    }
}

@Composable
internal fun AppearanceSubPage(
    currentTheme: ThemeStyle,
    onSelectTheme: (ThemeStyle) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SubPageCanvasBg)
    ) {
        SettingsSubPageTopBar(title = "Aparência", onBack = onBack)
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            val themeOptions = ThemeStyle.entries.map { it to it.label }
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = SubPageCardBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Tema da interface",
                        style = MaterialTheme.typography.labelLarge,
                        color = MimoTextSecondary
                    )
                    IosSegmentedControl(
                        options = themeOptions,
                        selected = currentTheme,
                        onSelected = onSelectTheme,
                        modifier = Modifier.testTag("appearance_segmented_control"),
                        optionTestTag = { style ->
                            if (style == ThemeStyle.OBSIDIAN) "theme_obsidian_card" else "theme_cobalt_card"
                        }
                    )
                    Text(
                        text = currentTheme.description,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        ),
                        color = MimoTextMuted,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun VoiceSettingsSubPage(
    localSettings: MimoLocalSettings,
    onSaveVoice: (autoSpeak: Boolean, rate: Float) -> Unit,
    onTestVoice: (Float) -> Unit,
    onBack: () -> Unit
) {
    var autoSpeak by remember(localSettings) { mutableStateOf(localSettings.autoSpeakReplies) }
    var rate by remember(localSettings) { mutableFloatStateOf(localSettings.voiceRate) }
    val rateOptions = listOf(0.9f to "0.9x", 1.04f to "1.0x", 1.22f to "1.2x")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SubPageCanvasBg)
    ) {
        SettingsSubPageTopBar(
            title = "Voz e leitura",
            onBack = onBack,
            trailingAction = {
                IconButton(
                    onClick = {
                        onSaveVoice(autoSpeak, rate)
                        onBack()
                    }
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        modifier = Modifier.size(width = 40.dp, height = 34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Salvar voz",
                                tint = Color.Black,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SubPageCardBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { autoSpeak = !autoSpeak }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ler respostas automaticamente",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = MimoTextPrimary
                        )
                        Text(
                            text = "Falar em voz alta ao concluir respostas",
                            style = MaterialTheme.typography.bodySmall,
                            color = MimoTextSecondary
                        )
                    }
                    IosToggleSwitch(
                        checked = autoSpeak,
                        onCheckedChange = { autoSpeak = it },
                        modifier = Modifier.testTag("settings_auto_speak")
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SubPageCardBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Velocidade da voz",
                        style = MaterialTheme.typography.labelLarge,
                        color = MimoTextSecondary
                    )
                    val selectedRate = rateOptions
                        .minByOrNull { kotlin.math.abs(rate - it.first) }
                        ?.first ?: 1.04f
                    IosSegmentedControl(
                        options = rateOptions,
                        selected = selectedRate,
                        onSelected = { rate = it },
                        modifier = Modifier.testTag("voice_rate_segmented_control"),
                        optionTestTag = { value ->
                            val label = rateOptions.firstOrNull { it.first == value }?.second ?: ""
                            "voice_rate_${label.replace(".", "_")}"
                        }
                    )

                    Surface(
                        onClick = { onTestVoice(rate) },
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF24252A),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_test_voice")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GraphicEq,
                                contentDescription = null,
                                tint = MimoTextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Testar voz do Mimo",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = MimoTextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DefaultModelSubPage(
    currentMode: AssistantMode,
    onSelectModel: (AssistantMode) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SubPageCanvasBg)
    ) {
        SettingsSubPageTopBar(title = "Modelo padrão", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            val modelOptions = AssistantMode.primaryModels.map { model ->
                model to model.label.removePrefix("Mimo ").trim()
            }
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = SubPageCardBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Modelo inicial",
                        style = MaterialTheme.typography.labelLarge,
                        color = MimoTextSecondary
                    )
                    IosSegmentedControl(
                        options = modelOptions,
                        selected = if (currentMode in AssistantMode.primaryModels) currentMode else AssistantMode.GENERAL,
                        onSelected = onSelectModel,
                        modifier = Modifier.testTag("default_model_segmented_control"),
                        optionTestTag = { model -> "default_model_option_${model.name.lowercase()}" }
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = currentMode.label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.5.sp
                            ),
                            color = MimoTextPrimary
                        )
                        Text(
                            text = currentMode.shortDescription,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            ),
                            color = MimoTextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LanguageSubPage(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SubPageCanvasBg)
    ) {
        SettingsSubPageTopBar(title = "Idioma do aplicativo", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SubPageCardBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Português (Brasil)",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = MimoTextPrimary
                        )
                        Text(
                            text = "Idioma principal da interface",
                            style = MaterialTheme.typography.bodySmall,
                            color = MimoTextSecondary
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selecionado",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Você pode conversar com o Mimo em qualquer idioma diretamente no chat.",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MimoTextMuted,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}

@Composable
internal fun HistoryDataSubPage(
    conversationCount: Int,
    onClearHistory: () -> Unit,
    onBack: () -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SubPageCanvasBg)
    ) {
        SettingsSubPageTopBar(title = "Histórico e dados", onBack = onBack)
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SubPageCardBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = "Conversas salvas",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = MimoTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$conversationCount",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MimoTextSecondary
                        )
                    }
                    HorizontalDivider(
                        color = SubPageDivider,
                        thickness = 0.8.dp,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable {
                                if (confirmClear) {
                                    confirmClear = false
                                    onClearHistory()
                                } else {
                                    confirmClear = true
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_clear_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = ErrorSoftRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = if (confirmClear) "Toque novamente para confirmar" else "Limpar todo o histórico",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = ErrorSoftRed,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Text(
                text = "Ao limpar o histórico, todas as conversas serão removidas permanentemente.",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MimoTextMuted,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}
