package com.illustar0.teishucan.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.byValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.autofill.contentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.sensitiveContent
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.illustar0.teishucan.platform.PasswordCredentialData
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.electricity_meter_close
import com.illustar0.teishucan.resources.login_account
import com.illustar0.teishucan.resources.login_cas_notice
import com.illustar0.teishucan.resources.login_credentials_notice
import com.illustar0.teishucan.resources.login_password
import com.illustar0.teishucan.resources.login_submitting
import com.illustar0.teishucan.resources.login_use_saved_password
import com.illustar0.teishucan.resources.mfa_code
import com.illustar0.teishucan.resources.mfa_code_destination
import com.illustar0.teishucan.resources.mfa_code_destination_phone
import com.illustar0.teishucan.resources.mfa_code_sent
import com.illustar0.teishucan.resources.mfa_code_sent_phone
import com.illustar0.teishucan.resources.mfa_resend
import com.illustar0.teishucan.resources.mfa_resend_countdown
import com.illustar0.teishucan.resources.mfa_send
import com.illustar0.teishucan.resources.mfa_sending
import com.illustar0.teishucan.resources.mfa_title
import com.illustar0.teishucan.resources.mfa_trust_device
import com.illustar0.teishucan.resources.mfa_trust_device_summary
import com.illustar0.teishucan.resources.mfa_verify
import com.illustar0.teishucan.resources.mfa_verifying
import com.illustar0.teishucan.resources.navigate_back
import com.illustar0.teishucan.resources.settings_login
import com.illustar0.teishucan.ui.component.LoadingButton
import com.illustar0.teishucan.ui.component.SheetActionButton
import com.illustar0.teishucan.ui.component.SheetPageBackHandler
import com.illustar0.teishucan.ui.component.pageSlide
import com.illustar0.teishucan.ui.component.rememberShownContent
import com.illustar0.teishucan.ui.theme.ActionButtonSpacing
import com.illustar0.teishucan.ui.theme.LocalOverlayBackdrop
import kotlin.math.ceil
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.layout.BottomSheetDefaults
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val MfaResendInterval = 60.seconds

private val MfaCodeInput = InputTransformation.byValue { _, proposed ->
    proposed.filter(Char::isDigit)
}

/** 为进行中的 [attempt] 收集账号密码，登录要求验证码时切到验证码页；[attempt] 为 null 时面板关闭。 */
@Composable
fun LoginSheet(
    attempt: LoginAttempt?,
    passwordSave: PasswordCredentialData?,
    isSystemPasswordManagerSupported: Boolean,
    onSavePassword: suspend (PasswordCredentialData) -> Unit,
    onSubmitCredentials: () -> Unit,
    onChooseSavedPassword: (onPicked: () -> Unit) -> Unit,
    onSendMfaCode: () -> Unit,
    onVerifyMfa: () -> Unit,
    onLeaveMfa: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val autofillManager = LocalAutofillManager.current
    val focusManager = LocalFocusManager.current
    val currentOnSavePassword by rememberUpdatedState(onSavePassword)
    if (isSystemPasswordManagerSupported && passwordSave != null) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        // 界面重建打断这次保存时不确认，新的界面会重新发起。
        LaunchedEffect(lifecycle, passwordSave, autofillManager) {
            lifecycle.withResumed { autofillManager?.cancel() }
            currentOnSavePassword(passwordSave)
        }
    }

    val sheet = rememberShownContent(attempt)
    val shown = sheet.value ?: return
    val isBusy = shown.isSubmitting || shown.isChoosingPassword

    val dismissLogin: () -> Unit = {
        autofillManager?.cancel()
        onDismissRequest()
    }

    GlassBottomSheet(
        show = attempt != null,
        backdrop = LocalOverlayBackdrop.current,
        insideMargin = BottomSheetDefaults.insideMargin,
        title = stringResource(if (shown.mfa != null) Res.string.mfa_title else Res.string.settings_login),
        startAction = {
            if (shown.mfa != null) {
                SheetActionButton(
                    icon = MiuixIcons.Symbol.Back,
                    contentDescription = stringResource(Res.string.navigate_back),
                    enabled = !isBusy,
                    onClick = onLeaveMfa,
                )
            } else {
                SheetActionButton(
                    icon = MiuixIcons.Symbol.Close1,
                    contentDescription = stringResource(Res.string.electricity_meter_close),
                    enabled = !isBusy,
                    onClick = dismissLogin,
                )
            }
        },
        onDismissRequest = dismissLogin,
        onDismissFinished = sheet.release,
        allowDismiss = !isBusy,
    ) {
        SheetPageBackHandler(enabled = attempt != null && shown.mfa != null && !isBusy, onBack = onLeaveMfa)
        AnimatedContent(
            targetState = shown.mfa,
            modifier = Modifier
                .fillMaxWidth()
                .sensitiveContent()
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
            transitionSpec = { pageSlide(isForward = targetState != null) },
        ) { mfa ->
            if (mfa != null) {
                MfaCodePage(attempt = shown, mfa = mfa, onSendCode = onSendMfaCode, onVerifyCode = onVerifyMfa)
            } else {
                CredentialsPage(
                    attempt = shown,
                    isChoosingPassword = shown.isChoosingPassword,
                    onChooseSavedPassword = if (isSystemPasswordManagerSupported) {
                        {
                            focusManager.clearFocus()
                            onChooseSavedPassword { autofillManager?.cancel() }
                        }
                    } else {
                        null
                    },
                    onSubmit = { if (!shown.isChoosingPassword) onSubmitCredentials() },
                )
            }
        }
    }
}

@Composable
private fun CredentialsPage(
    attempt: LoginAttempt,
    isChoosingPassword: Boolean,
    onChooseSavedPassword: (() -> Unit)?,
    onSubmit: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val isBusy = attempt.isSubmitting || isChoosingPassword
    val isManualLogin = attempt.activeAction == LoginAction.Login
    val isSavedPasswordLogin = attempt.activeAction == LoginAction.SavedPasswordLogin

    Column {
        LoginHelperText(
            text = stringResource(Res.string.login_cas_notice),
            topPadding = 0.dp,
            bottomPadding = 12.dp,
        )
        TextField(
            state = attempt.account,
            modifier = Modifier
                .fillMaxWidth()
                .contentType(ContentType.Username),
            label = stringResource(Res.string.login_account),
            enabled = !isBusy,
            lineLimits = TextFieldLineLimits.SingleLine,
        )
        TextField(
            state = attempt.password,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .contentType(ContentType.Password)
                .semantics { password() },
            label = stringResource(Res.string.login_password),
            enabled = !isBusy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            lineLimits = TextFieldLineLimits.SingleLine,
            outputTransformation = PasswordMask,
        )
        LoginFailureText(attempt.failure)
        LoginHelperText(stringResource(Res.string.login_credentials_notice))
        LoadingButton(
            text = stringResource(if (isManualLogin) Res.string.login_submitting else Res.string.settings_login),
            isLoading = isManualLogin,
            onClick = {
                focusManager.clearFocus()
                onSubmit()
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            enabled = attempt.account.text.isNotBlank() && attempt.password.text.isNotEmpty() && !isBusy,
            colors = ButtonDefaults.buttonColorsPrimary(),
        )
        if (onChooseSavedPassword != null) {
            LoadingButton(
                text = stringResource(
                    if (isSavedPasswordLogin) Res.string.login_submitting else Res.string.login_use_saved_password,
                ),
                isLoading = isChoosingPassword || isSavedPasswordLogin,
                onClick = onChooseSavedPassword,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(),
            )
            PasswordManagerFeedbackText(attempt.passwordManagerFeedback)
        }
    }
}

@Composable
private fun MfaCodePage(
    attempt: LoginAttempt,
    mfa: MfaVerification,
    onSendCode: () -> Unit,
    onVerifyCode: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    var resendSecondsLeft by remember(mfa.codeSentAt) { mutableIntStateOf(resendSecondsLeft(mfa.codeSentAt)) }
    val isCodeRequested = mfa.isCodeRequested
    val canEnterCode = isCodeRequested && !attempt.isSubmitting

    LaunchedEffect(canEnterCode) {
        if (canEnterCode) {
            focusRequester.requestFocus()
        }
    }
    LaunchedEffect(mfa.codeSentAt) {
        while (resendSecondsLeft > 0) {
            delay(1.seconds)
            resendSecondsLeft = resendSecondsLeft(mfa.codeSentAt)
        }
    }

    Column {
        TextField(
            state = mfa.code,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .contentType(ContentType.SmsOtpCode),
            label = stringResource(Res.string.mfa_code),
            enabled = canEnterCode,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = MfaCodeInput,
        )
        LoginHelperText(
            mfaHelperText(isCodeRequested = isCodeRequested, securePhone = mfa.securePhone),
        )
        LoginFailureText(attempt.failure)
        Card(
            modifier = Modifier.padding(top = 12.dp),
            colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.secondaryContainer),
        ) {
            CheckboxPreference(
                title = stringResource(Res.string.mfa_trust_device),
                summary = stringResource(Res.string.mfa_trust_device_summary),
                checked = mfa.shouldTrustDevice,
                onCheckedChange = { mfa.shouldTrustDevice = it },
                enabled = !attempt.isSubmitting,
            )
        }
        Row(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(ActionButtonSpacing),
        ) {
            LoadingButton(
                text = when {
                    attempt.activeAction == LoginAction.SendCode -> stringResource(Res.string.mfa_sending)
                    !isCodeRequested -> stringResource(Res.string.mfa_send)
                    resendSecondsLeft > 0 -> stringResource(Res.string.mfa_resend_countdown, resendSecondsLeft)
                    else -> stringResource(Res.string.mfa_resend)
                },
                isLoading = attempt.activeAction == LoginAction.SendCode,
                onClick = onSendCode,
                modifier = Modifier.weight(1f),
                enabled = resendSecondsLeft == 0 && !attempt.isSubmitting,
                colors = if (isCodeRequested) {
                    ButtonDefaults.buttonColors()
                } else {
                    ButtonDefaults.buttonColorsPrimary()
                },
            )
            LoadingButton(
                text = stringResource(
                    if (attempt.activeAction == LoginAction.VerifyCode) {
                        Res.string.mfa_verifying
                    } else {
                        Res.string.mfa_verify
                    },
                ),
                isLoading = attempt.activeAction == LoginAction.VerifyCode,
                onClick = {
                    focusManager.clearFocus()
                    onVerifyCode()
                },
                modifier = Modifier.weight(1f),
                enabled = canEnterCode && mfa.code.text.isNotEmpty(),
                colors = if (isCodeRequested) {
                    ButtonDefaults.buttonColorsPrimary()
                } else {
                    ButtonDefaults.buttonColors()
                },
            )
        }
    }
}

private fun resendSecondsLeft(codeSentAt: TimeMark?): Int {
    val remaining = MfaResendInterval - (codeSentAt ?: return 0).elapsedNow()
    return ceil(remaining / 1.seconds).toInt().coerceAtLeast(0)
}

@Composable
private fun mfaHelperText(isCodeRequested: Boolean, securePhone: String?): String = when {
    isCodeRequested && securePhone != null -> stringResource(Res.string.mfa_code_sent_phone, securePhone)
    isCodeRequested -> stringResource(Res.string.mfa_code_sent)
    securePhone != null -> stringResource(Res.string.mfa_code_destination_phone, securePhone)
    else -> stringResource(Res.string.mfa_code_destination)
}

@Composable
private fun LoginFailureText(failure: LoginFailure?) {
    if (failure != null) {
        LoginHelperText(
            text = failure.reason ?: stringResource(failure.fallbackMessage),
            color = MiuixTheme.colorScheme.error,
        )
    }
}

@Composable
private fun PasswordManagerFeedbackText(feedback: PasswordManagerFeedback?) {
    if (feedback != null) {
        LoginHelperText(
            text = stringResource(feedback.messageRes),
            color = if (feedback.isError) {
                MiuixTheme.colorScheme.error
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            },
        )
    }
}

@Composable
private fun LoginHelperText(
    text: String,
    color: Color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    topPadding: Dp = 8.dp,
    bottomPadding: Dp = 0.dp,
) {
    Text(
        text = text,
        modifier = Modifier.padding(
            PaddingValues(
                start = TextFieldDefaults.InsideMargin.width,
                end = TextFieldDefaults.InsideMargin.width,
                top = topPadding,
                bottom = bottomPadding,
            ),
        ),
        style = MiuixTheme.textStyles.footnote1,
        color = color,
    )
}
