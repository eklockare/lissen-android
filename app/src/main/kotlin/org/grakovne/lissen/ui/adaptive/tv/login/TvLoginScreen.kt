package org.grakovne.lissen.ui.adaptive.tv.login

import android.content.Intent
import android.widget.Toast
import android.widget.Toast.LENGTH_SHORT
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import org.grakovne.lissen.R
import org.grakovne.lissen.channel.common.AuthMethod
import org.grakovne.lissen.channel.common.makeText
import org.grakovne.lissen.ui.adaptive.tv.TV_OVERSCAN_HORIZONTAL
import org.grakovne.lissen.ui.adaptive.tv.TV_OVERSCAN_VERTICAL
import org.grakovne.lissen.ui.adaptive.tv.tvContentWidth
import org.grakovne.lissen.ui.navigation.AppNavigationService
import org.grakovne.lissen.ui.screens.common.hasLocalNetworkPermission
import org.grakovne.lissen.ui.screens.common.localNetworkPermission
import org.grakovne.lissen.viewmodel.LoginViewModel
import org.grakovne.lissen.viewmodel.LoginViewModel.LoginState

/**
 * D-pad/remote-IME login: server, username and password fields in natural top-down focus order
 * with the server field focused first. Browser-based OAuth is offered only when the device can
 * actually resolve a browser intent — many TV devices cannot.
 */
@OptIn(FlowPreview::class)
@Composable
fun TvLoginScreen(
  navController: AppNavigationService,
  viewModel: LoginViewModel = hiltViewModel(),
) {
  val loginState by viewModel.loginState.collectAsState()

  val host by viewModel.host.collectAsState()
  val username by viewModel.username.collectAsState()
  val password by viewModel.password.collectAsState()

  val authMethods by viewModel.authMethods.collectAsState()
  val customOAuthLoginButton by viewModel.customOAuthLoginButtonText.collectAsState()

  val context = LocalContext.current

  val browserAvailable =
    remember {
      val probe = Intent(Intent.ACTION_VIEW, "https://example.com".toUri())
      probe.resolveActivity(context.packageManager) != null
    }

  val pendingAction = remember { mutableStateOf<(() -> Unit)?>(null) }

  val permissionRequestLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.RequestPermission(),
    ) {
      pendingAction.value?.invoke()
      pendingAction.value = null
    }

  fun withNetworkPermission(action: () -> Unit) {
    when (hasLocalNetworkPermission(context)) {
      true -> {
        action()
      }

      false -> {
        pendingAction.value = action
        permissionRequestLauncher.launch(localNetworkPermission())
      }
    }
  }

  LaunchedEffect(loginState) {
    when (loginState) {
      is LoginState.Success -> {
        navController.showLibrary(clearHistory = true)
        viewModel.readyToLogin()
      }

      is LoginState.Error -> {
        val message = (loginState as LoginState.Error).message
        Toast.makeText(context, message.makeText(context), LENGTH_SHORT).show()
        viewModel.readyToLogin()
      }

      else -> {}
    }
  }

  LaunchedEffect(Unit) {
    snapshotFlow { host }
      .debounce(150)
      .collect { viewModel.updateAuthData() }
  }

  val hostFocusRequester = remember { FocusRequester() }
  val focusManager = LocalFocusManager.current

  LaunchedEffect(Unit) {
    runCatching { hostFocusRequester.requestFocus() }
  }

  // Compose text fields hold d-pad focus on TV; move it explicitly so the remote can leave
  // the field without opening the IME.
  fun Modifier.dpadFocusMove(): Modifier =
    onPreviewKeyEvent { event ->
      if (event.type != KeyEventType.KeyDown) {
        return@onPreviewKeyEvent false
      }

      when (event.key) {
        Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
        Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
        else -> false
      }
    }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .padding(
          horizontal = TV_OVERSCAN_HORIZONTAL,
          vertical = TV_OVERSCAN_VERTICAL,
        ),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier
          .width(tvContentWidth(520.dp))
          .verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(R.string.login_screen_title),
        style =
          MaterialTheme.typography.headlineMedium.copy(
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
          ),
        modifier = Modifier.padding(bottom = 16.dp),
      )

      OutlinedTextField(
        value = host,
        onValueChange = { viewModel.setHost(it.trim()) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        label = { Text(stringResource(R.string.hint_server_url_input)) },
        singleLine = true,
        modifier =
          Modifier
            .fillMaxWidth()
            .focusRequester(hostFocusRequester)
            .dpadFocusMove(),
      )

      OutlinedTextField(
        value = username,
        onValueChange = { viewModel.setUsername(it.trim()) },
        label = { Text(stringResource(R.string.login_screen_login_input)) },
        singleLine = true,
        modifier =
          Modifier
            .fillMaxWidth()
            .dpadFocusMove(),
      )

      OutlinedTextField(
        value = password,
        onValueChange = { viewModel.setPassword(it) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        label = { Text(stringResource(R.string.login_screen_password_input)) },
        singleLine = true,
        modifier =
          Modifier
            .fillMaxWidth()
            .dpadFocusMove(),
      )

      Spacer(modifier = Modifier.height(8.dp))

      var connectFocused by remember { mutableStateOf(false) }

      Button(
        onClick = { withNetworkPermission { viewModel.login() } },
        modifier =
          Modifier
            .fillMaxWidth()
            .onFocusChanged { connectFocused = it.isFocused }
            .border(
              width = 3.dp,
              color =
                when (connectFocused) {
                  true -> MaterialTheme.colorScheme.onBackground
                  false -> Color.Transparent
                },
              shape = ButtonDefaults.shape,
            ),
      ) {
        Text(text = stringResource(R.string.login_screen_connect_button_text))
      }

      if (browserAvailable && authMethods.contains(AuthMethod.O_AUTH)) {
        var oauthFocused by remember { mutableStateOf(false) }

        TextButton(
          onClick = { withNetworkPermission { viewModel.startOAuth() } },
          modifier =
            Modifier
              .fillMaxWidth()
              .onFocusChanged { oauthFocused = it.isFocused }
              .border(
                width = 2.dp,
                color =
                  when (oauthFocused) {
                    true -> MaterialTheme.colorScheme.primary
                    false -> Color.Transparent
                  },
                shape = ButtonDefaults.textShape,
              ),
        ) {
          Text(
            text =
              customOAuthLoginButton
                ?: stringResource(R.string.login_screen_open_id_button),
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      var settingsFocused by remember { mutableStateOf(false) }

      TextButton(
        onClick = { navController.showSettings() },
        modifier =
          Modifier
            .fillMaxWidth()
            .onFocusChanged { settingsFocused = it.isFocused }
            .border(
              width = 2.dp,
              color =
                when (settingsFocused) {
                  true -> MaterialTheme.colorScheme.primary
                  false -> Color.Transparent
                },
              shape = ButtonDefaults.textShape,
            ),
      ) {
        Text(
          text = stringResource(R.string.a11y_settings),
          color = MaterialTheme.colorScheme.primary,
        )
      }

      CircularProgressIndicator(
        color = MaterialTheme.colorScheme.primary,
        modifier =
          Modifier
            .padding(top = 8.dp)
            .alpha(if (loginState !is LoginState.Idle) 1f else 0f),
      )
    }
  }
}
