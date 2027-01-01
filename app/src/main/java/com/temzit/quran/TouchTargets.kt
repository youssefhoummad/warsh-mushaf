package com.temzit.quran

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * هدف لمس 48dp بلا ما يتبدل الرسم: الأيقونة كتبرك ف الوسط بنفس المقاس القديم،
 * و المساحة اللي كتستجيب للمس كتولي 48dp (طلب المستخدم، المقترح 21).
 * كنحطوها ف ملفها باش تبقى الميزة معزولة، و كنستعملوها ف كل بلاصة فيها هدف صغير.
 */
@Composable
internal fun TouchTarget(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.size(size), contentAlignment = contentAlignment, content = content)
}
