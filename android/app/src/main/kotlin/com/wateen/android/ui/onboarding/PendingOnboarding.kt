package com.wateen.android.ui.onboarding

import androidx.compose.runtime.Composable
import com.wateen.android.data.S
import com.wateen.android.ui.PrimaryButton
import com.wateen.android.ui.Screen

@Composable fun OnboardingScreen() = Screen("Wateen") { PrimaryButton("Start") { S.onboarded = true } }
