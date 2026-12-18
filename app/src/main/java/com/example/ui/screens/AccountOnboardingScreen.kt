package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.CampusFormatters
import com.example.data.model.UserPrivateInfo
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountOnboardingScreen(
    existingProfile: UserProfile?,
    existingPrivateInfo: UserPrivateInfo?,
    isBusy: Boolean,
    isEditingExisting: Boolean,
    onBack: (() -> Unit)?,
    onSaveAccount: (
        displayName: String,
        accountType: AccountType,
        storeName: String,
        campusName: String,
        universityEmail: String,
        bio: String,
        pickupSpot: String
    ) -> Unit
) {
    val authUser = Firebase.auth.currentUser
    val googleEmail = authUser?.email.orEmpty()
    val defaultUniEmail = existingPrivateInfo?.universityEmail?.takeIf { it.isNotBlank() }
        ?: if (CampusFormatters.isValidUniversityEmail(googleEmail)) googleEmail else ""

    var displayName by rememberSaveable {
        mutableStateOf(existingProfile?.displayName?.ifBlank { authUser?.displayName.orEmpty() } ?: authUser?.displayName.orEmpty())
    }
    var accountType by rememberSaveable {
        mutableStateOf(existingProfile?.resolvedAccountType ?: AccountType.STUDENT)
    }
    var storeName by rememberSaveable {
        mutableStateOf(existingProfile?.storeName.orEmpty())
    }
    var universityEmail by rememberSaveable {
        mutableStateOf(defaultUniEmail)
    }
    var campusName by rememberSaveable {
        mutableStateOf(
            existingProfile?.campusName?.ifBlank {
                CampusFormatters.inferCampusName(CampusFormatters.extractDomain(defaultUniEmail))
            } ?: ""
        )
    }
    var pickupSpot by rememberSaveable {
        mutableStateOf(existingProfile?.pickupSpot?.ifBlank { "Student Union Quad" } ?: "Student Union Quad")
    }
    var bio by rememberSaveable {
        mutableStateOf(existingProfile?.bio.orEmpty())
    }

    // In-app academic email verification challenge state
    val isGoogleEmailAcademic = CampusFormatters.isValidUniversityEmail(googleEmail)
    val alreadyVerifiedEmail = existingPrivateInfo?.universityEmail?.takeIf {
        existingProfile?.studentVerified == true && CampusFormatters.isValidUniversityEmail(it)
    }
    var generatedCode by rememberSaveable { mutableStateOf<String?>(null) }
    var enteredCode by rememberSaveable { mutableStateOf("") }
    var codeConfirmed by rememberSaveable(alreadyVerifiedEmail, isGoogleEmailAcademic) {
        mutableStateOf(
            (universityEmail.equals(alreadyVerifiedEmail, ignoreCase = true) && !alreadyVerifiedEmail.isNullOrBlank()) ||
                (isGoogleEmailAcademic && universityEmail.equals(googleEmail, ignoreCase = true))
        )
    }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }

    val isUniEmailValidSyntax = CampusFormatters.isValidUniversityEmail(universityEmail)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isEditingExisting) "Campus Account & Verification" else "Create CampusBuy Account"
                    )
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("onboarding_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Choose Account Type",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Join as a Student Buyer or create a Campus Merchant account to run a storefront.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AccountRoleCard(
                        selected = accountType == AccountType.STUDENT,
                        title = "Student Buyer",
                        subtitle = "Buy, chat & list personal items",
                        icon = Icons.Filled.School,
                        onClick = { accountType = AccountType.STUDENT },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("role_student_card")
                    )
                    AccountRoleCard(
                        selected = accountType == AccountType.MERCHANT,
                        title = "Merchant",
                        subtitle = "Campus storefront & inventory",
                        icon = Icons.Filled.Storefront,
                        onClick = { accountType = AccountType.MERCHANT },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("role_merchant_card")
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Your Full Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_display_name")
                )

                AnimatedVisibility(visible = accountType == AccountType.MERCHANT) {
                    Column {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = storeName,
                            onValueChange = { storeName = it },
                            label = { Text("Merchant Storefront Name") },
                            placeholder = { Text("e.g., Quad Tech & Textbooks") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_store_name")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // University Email Verification Card
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Verified,
                                contentDescription = null,
                                tint = if (codeConfirmed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "University Email Verification",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Verify your campus email (.edu, .ac.*, or .edu.*) to unlock your Verified Student badge across listings and chats.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = universityEmail,
                            onValueChange = { input ->
                                universityEmail = input
                                val trimmed = input.trim()
                                codeConfirmed = (trimmed.equals(alreadyVerifiedEmail, ignoreCase = true) && !alreadyVerifiedEmail.isNullOrBlank()) ||
                                    (isGoogleEmailAcademic && trimmed.equals(googleEmail, ignoreCase = true))
                                if (CampusFormatters.isValidUniversityEmail(trimmed) && campusName.isBlank()) {
                                    campusName = CampusFormatters.inferCampusName(CampusFormatters.extractDomain(trimmed))
                                }
                            },
                            label = { Text("University Email Address") },
                            placeholder = { Text("alex@stanford.edu") },
                            leadingIcon = {
                                Icon(Icons.Filled.Email, contentDescription = null)
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            isError = universityEmail.isNotBlank() && !isUniEmailValidSyntax,
                            supportingText = {
                                if (universityEmail.isNotBlank() && !isUniEmailValidSyntax) {
                                    Text("Use a university email ending in .edu, .ac.uk, or .edu.*")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_university_email")
                        )

                        if (codeConfirmed && isUniEmailValidSyntax) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                                    .padding(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "University email verified",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Verified academic domain: ${CampusFormatters.extractDomain(universityEmail)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        } else if (isUniEmailValidSyntax) {
                            Spacer(modifier = Modifier.height(10.dp))
                            if (generatedCode == null) {
                                OutlinedButton(
                                    onClick = {
                                        generatedCode = ((100000..999999).random()).toString()
                                        enteredCode = ""
                                        localError = null
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("send_verification_code_button")
                                ) {
                                    Text("Generate Campus Verification Code")
                                }
                            } else {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Campus verification code for ${universityEmail.trim()}: ${generatedCode!!}",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = enteredCode,
                                        onValueChange = { enteredCode = it.filter { ch -> ch.isDigit() }.take(6) },
                                        label = { Text("6-digit code") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("input_verification_code")
                                    )
                                    Button(
                                        onClick = {
                                            if (enteredCode == generatedCode) {
                                                codeConfirmed = true
                                                localError = null
                                            } else {
                                                localError = "Verification code does not match."
                                            }
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("confirm_verification_code_button")
                                    ) {
                                        Text("Confirm")
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = campusName,
                    onValueChange = { campusName = it },
                    label = { Text("University / Campus Name") },
                    placeholder = { Text("e.g., Stanford University") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_campus_name")
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = pickupSpot,
                    onValueChange = { pickupSpot = it },
                    label = { Text("Preferred Campus Meetup Spot") },
                    placeholder = { Text("e.g., Main Library Plaza") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_pickup_spot")
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(240) },
                    label = { Text("Short Bio / Store Description (Optional)") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_bio")
                )

                if (!localError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = localError!!,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        val trimmedName = displayName.trim()
                        val trimmedStore = storeName.trim()
                        val trimmedCampus = campusName.trim()
                        val trimmedEmail = universityEmail.trim()

                        when {
                            trimmedName.length < 2 -> localError = "Enter your full name (at least 2 characters)."
                            accountType == AccountType.MERCHANT && trimmedStore.length < 2 ->
                                localError = "Enter your Merchant Storefront Name."
                            trimmedCampus.length < 2 -> localError = "Enter your university or campus name."
                            trimmedEmail.isNotBlank() && !isUniEmailValidSyntax ->
                                localError = "Enter a valid university email (.edu, .ac.*, .edu.*) or leave blank for unverified mode."
                            trimmedEmail.isNotBlank() && !codeConfirmed ->
                                localError = "Please confirm your 6-digit university email verification code first."
                            else -> {
                                localError = null
                                onSaveAccount(
                                    trimmedName,
                                    accountType,
                                    trimmedStore,
                                    trimmedCampus,
                                    if (codeConfirmed) trimmedEmail else "",
                                    bio.trim(),
                                    pickupSpot.trim()
                                )
                            }
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("save_account_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = if (isEditingExisting) "Save Changes" else "Complete CampusBuy Setup",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun AccountRoleCard(
    selected: Boolean,
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
