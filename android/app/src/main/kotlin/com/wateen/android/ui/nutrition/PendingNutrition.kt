package com.wateen.android.ui.nutrition

import androidx.compose.runtime.Composable
import com.wateen.android.ui.WSheet

@Composable fun AddFoodSheet(onDismiss: () -> Unit, onLog: (String, Double, Double?, Double?, Double?, Long) -> Unit) = WSheet(onDismiss) {}
@Composable fun CustomCaffeineSheet(onDismiss: () -> Unit, onSave: (Double, Long) -> Unit) = WSheet(onDismiss) {}
@Composable fun NutritionScreen() = com.wateen.android.ui.Screen("Nutrition") {}
