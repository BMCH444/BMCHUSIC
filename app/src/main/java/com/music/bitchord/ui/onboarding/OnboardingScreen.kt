package com.music.bitchord.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.bmchusic_logo
import com.music.bitchord.sharedui.resources.ic_google_g
import org.jetbrains.compose.resources.painterResource

/** The first launch: sign in, or go straight in without an account. */
@Composable
fun OnboardingScreen(signedIn: Boolean, onSignIn: () -> Unit, onFinish: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(signedIn) { if (signedIn) onFinish() }
    Box(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.fillMaxSize().widthIn(max = 480.dp).padding(horizontal = 28.dp)) {
            Spacer(Modifier.weight(1f))
            Image(
                painterResource(Res.drawable.bmchusic_logo),
                contentDescription = null,
                modifier = Modifier.size(84.dp).clip(MaterialTheme.shapes.extraLarge),
            )
            Text(
                stringResource(R.string.onboarding_connect_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 28.dp),
            )
            Text(
                stringResource(R.string.onboarding_connect_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
            Spacer(Modifier.weight(1.4f))
            Button(onSignIn, Modifier.fillMaxWidth().height(54.dp), shape = MaterialTheme.shapes.medium) {
                Box(Modifier.clip(MaterialTheme.shapes.extraSmall).background(MaterialTheme.colorScheme.onPrimary).padding(4.dp)) {
                    Image(painterResource(Res.drawable.ic_google_g), contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.onboarding_sign_in_google), style = MaterialTheme.typography.titleMedium)
            }
            TextButton(onFinish, Modifier.fillMaxWidth().padding(vertical = 8.dp).height(50.dp)) {
                Text(stringResource(R.string.onboarding_skip_sign_in))
            }
        }
    }
}
