package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.AppLinkAccessManager
import com.example.core.GoogleSignInButton
import com.example.core.attemptAutoSignIn
import com.example.ui.theme.DeepPine
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.CompassGoldLight

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val accessState by AppLinkAccessManager.state.collectAsStateWithLifecycle()
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var linkInput by remember { mutableStateOf("") }
    var linkSuccessNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(accessState.hasAccess) {
        if (accessState.hasAccess) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = onAuthSuccess,
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeepPine)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_auth_hero),
            contentDescription = "GeoMap AI topographic expedition illustration",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x66061A16),
                            Color(0xAA061A16),
                            Color(0xF5061613)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .padding(top = 24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = EmeraldLight.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "CARTOGRAPHIC INTELLIGENCE",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldLight,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "GeoMap AI",
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Navigate smarter with Gemini landmark vision, real-time turn-by-turn ETA, custom trails, and offline sector packs.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFFD6E6E1)
                )
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AuthFeatureRow(
                    icon = Icons.Default.AutoAwesome,
                    accent = CompassGoldLight,
                    title = "Gemini Landmark & Photo Lens",
                    subtitle = "Identify places from photos and uncover architectural & historical context."
                )
                AuthFeatureRow(
                    icon = Icons.Default.Route,
                    accent = EmeraldLight,
                    title = "Live Routing & Custom Paths",
                    subtitle = "Plot custom trails, preview turn-by-turn navigation, and track live ETA."
                )
                AuthFeatureRow(
                    icon = Icons.Default.CloudOff,
                    accent = Color(0xFF93C5FD),
                    title = "Cloud Sync & Offline Access",
                    subtitle = "Download map sectors offline and sync your saved trips across devices."
                )

                if (errorMessage != null) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (linkSuccessNotice != null) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = EmeraldLight.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = linkSuccessNotice!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmeraldLight,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (!accessState.hasAccess) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = Color(0xCC0D2420)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, tint = EmeraldLight)
                                Text(
                                    text = "App Link Required",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                            }
                            Text(
                                text = "This workspace is restricted to people with the GeoMap AI link. Open the link directly or paste it below.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFB3CCC5)
                            )
                            OutlinedTextField(
                                value = linkInput,
                                onValueChange = { linkInput = it },
                                placeholder = { Text("Paste app link or pass code…", color = Color(0xFF8AA8A0)) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = EmeraldLight,
                                    unfocusedBorderColor = Color(0xFF3E635B)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("invite_link_input")
                            )
                            Button(
                                onClick = {
                                    AppLinkAccessManager.verifyInputLinkOrCode(context, linkInput)
                                        .onSuccess { msg ->
                                            errorMessage = null
                                            linkSuccessNotice = msg
                                        }
                                        .onFailure { err ->
                                            errorMessage = err.message ?: "Invalid app link."
                                        }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("unlock_with_link_button")
                            ) {
                                Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Unlock with App Link")
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xAA0D2420),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = null,
                                tint = EmeraldLight,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (accessState.unlockedViaLink) "Unlocked via GeoMap AI Link"
                                else "Authorized GeoMap AI App Access",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldLight
                            )
                        }
                    }

                    GoogleSignInButton(
                        onAuthSuccess = {
                            errorMessage = null
                            onAuthSuccess()
                        },
                        onAuthError = { msg -> errorMessage = msg },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = Color.White.copy(alpha = 0.22f)
                        )
                        Text(
                            text = "OR",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFB3CCC5)
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = Color.White.copy(alpha = 0.22f)
                        )
                    }

                    OutlinedButton(
                        onClick = { AppLinkAccessManager.enterGuestMode(context) },
                        border = BorderStroke(1.dp, EmeraldLight.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("use_without_email_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonOff,
                            contentDescription = null,
                            tint = EmeraldLight,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Use without email",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    Text(
                        text = "Explore maps, satellite views, routes, AI guides & local saves with no email required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFA7C2BB)
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthFeatureRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = Color(0xB30D2420),
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFB3CCC5)
                )
            }
        }
    }
}
